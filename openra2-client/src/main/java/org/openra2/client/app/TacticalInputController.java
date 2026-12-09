package org.openra2.client.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import org.openra2.client.audio.AudioCue;
import org.openra2.client.audio.AudioCueKind;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.ui.SidebarState;
import org.openra2.core.api.Command;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldView;
import org.openra2.mod.retail.RetailAudioCatalog;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.FixedConversions;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.FogRenderOptions;
import org.openra2.renderer.scene.IsoScenePicker;
import org.openra2.renderer.scene.WorldViewIsoScene;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.world.BuildingPlacement;

/**
 * 桌面实时战术输入控制器：把鼠标与键盘事件转译为本地选中、编队切换、镜头回中与确定性模拟指令。
 *
 * <p>本类不依赖 GLFW 原生符号，可同时驱动经典 RA2 左键方案（{@link ControlScheme#CLASSIC}，默认）与现代右键方案（{@link
 * ControlScheme#MODERN}），所有模拟交互严格经 {@link CommandSink} 提交 {@link org.openra2.core.api.Command}。
 */
public final class TacticalInputController {

    /** 判定为拖拽（而非点选）的像素距离阈值。 */
    public static final float DRAG_THRESHOLD_PX = 6.0f;

    /** 双击同类全选的时间窗口（350 毫秒）。 */
    public static final long DOUBLE_CLICK_NANOS = 350_000_000L;

    /** 双击允许的指针最大位移（像素）。 */
    public static final float DOUBLE_CLICK_RADIUS_PX = 8.0f;

    /** 地面/目标指令回馈动画持续时长（600 毫秒）。 */
    public static final long ORDER_MARKER_DURATION_NANOS = 600_000_000L;

    /** 原版风格单位→目的地指令连线的最长显示时长（4 秒），到达、改令、死亡或取消选中时提前移除。 */
    public static final long ORDER_LINE_MAX_NANOS = 4_000_000_000L;

    /** 判定单位已抵达连线目的格的矩形格距离阈值。 */
    private static final float ORDER_LINE_ARRIVAL_CELLS = 0.25f;

    /** 战术命令接收端，将延迟命令工厂投递至独立模拟线程。 */
    @FunctionalInterface
    public interface CommandSink {

        /**
         * 提交一条按模拟实际执行帧构造命令的工厂。
         *
         * @param factory 命令工厂，不得为 {@code null}
         */
        void submit(RealtimeGameSession.CommandFactory factory);
    }

    /** 当前光标交互命令模式。 */
    public enum CommandMode {
        /** 常规点选、框选与上下文移动/攻击模式。 */
        NORMAL,
        /** 等待左键确认攻击或攻击移动目标的瞄准模式。 */
        ATTACK_MOVE,
        /** 等待在地图左键确认放置已完成建筑的模式。 */
        PLACE_BUILDING,
        /** 等待左键点击己方建筑将其出售的模式。 */
        SELL_MODE,
        /** 等待左键点击己方受损建筑进行维修的模式。 */
        REPAIR_MODE
    }

    /** HUD 回馈标记种类。 */
    public enum OrderMarkerKind {
        /** 移动目的地标记。 */
        MOVE,
        /** 攻击目标标记。 */
        ATTACK,
        /** 攻击移动目的地标记。 */
        ATTACK_MOVE,
        /** 原地警戒标记。 */
        GUARD,
        /** 停止动作标记。 */
        STOP
    }

    /**
     * 用于在世界上短时显示一次指令落点的 HUD 回馈标记。
     *
     * @param kind 标记种类，不得为 {@code null}
     * @param worldX 显示世界 X（已经过地形外观变换）
     * @param worldY 显示世界 Y（已经过地形外观变换）
     * @param elevation 所在高度等级
     * @param createdNanos 创建单调纳秒时间戳
     * @param durationNanos 持续纳秒时长，必须为正
     */
    public record OrderMarker(
            OrderMarkerKind kind,
            float worldX,
            float worldY,
            int elevation,
            long createdNanos,
            long durationNanos) {

        /**
         * 校验标记参数。
         *
         * @throws NullPointerException 若 {@code kind} 为 {@code null}
         * @throws IllegalArgumentException 若坐标非有限或时长非正
         */
        public OrderMarker {
            Objects.requireNonNull(kind, "kind");
            if (!Float.isFinite(worldX) || !Float.isFinite(worldY)) {
                throw new IllegalArgumentException("标记世界坐标必须是有限值: " + worldX + "," + worldY);
            }
            if (durationNanos <= 0L) {
                throw new IllegalArgumentException("标记持续时间必须为正: " + durationNanos);
            }
        }

        /**
         * 返回给定时刻下归一化到 {@code [0, 1]} 的动画进度。
         *
         * @param nowNanos 当前纳秒时间戳
         * @return 进度比例，恒位于 {@code [0.0f, 1.0f]}
         */
        public float progress(long nowNanos) {
            if (nowNanos <= createdNanos) {
                return 0.0f;
            }
            long elapsed = nowNanos - createdNanos;
            if (elapsed >= durationNanos) {
                return 1.0f;
            }
            return (float) ((double) elapsed / (double) durationNanos);
        }
    }

    /**
     * 原版 RA2 风格的单位指令连线：从被命令单位的实时位置连到移动目的格中心或攻击目标实体，单位移动时终点不变、起点随单位刷新。
     *
     * @param kind 连线种类（{@link OrderMarkerKind#MOVE}、{@link OrderMarkerKind#ATTACK} 或 {@link
     *     OrderMarkerKind#ATTACK_MOVE}），不得为 {@code null}
     * @param unitId 被命令单位实体标识
     * @param targetEntityId 攻击目标实体标识；地面目的地时为 {@link InputContext#NO_TARGET}
     * @param targetCellX 目的地矩形格 X（攻击实体时为下令时目标所在格）
     * @param targetCellY 目的地矩形格 Y（攻击实体时为下令时目标所在格）
     * @param createdNanos 创建单调纳秒时间戳
     */
    public record OrderLine(
            OrderMarkerKind kind,
            int unitId,
            int targetEntityId,
            int targetCellX,
            int targetCellY,
            long createdNanos) {

        /**
         * 校验连线种类非空。
         *
         * @throws NullPointerException 若 {@code kind} 为 {@code null}
         */
        public OrderLine {
            Objects.requireNonNull(kind, "kind");
        }

        /**
         * 判断连线是否指向实体目标（而非地面目的格）。
         *
         * @return 若指向实体返回 {@code true}
         */
        public boolean targetsEntity() {
            return targetEntityId != InputContext.NO_TARGET;
        }
    }

    /**
     * 当前正在拖拽中的屏幕框选矩形。
     *
     * @param left 左缘（像素）
     * @param top 上缘（像素）
     * @param right 右缘（像素）
     * @param bottom 下缘（像素）
     */
    public record MarqueeRect(float left, float top, float right, float bottom) {}

    private final ControlScheme controlScheme;
    private final PlayableScenario scenario;
    private final CameraController cameraController;
    private final SelectionManager selection;
    private final SidebarState sidebarState;
    private final Consumer<AudioCue> audioSink;
    private final List<OrderMarker> orderMarkers = new ArrayList<>();
    private final List<OrderLine> orderLines = new ArrayList<>();

    private CommandMode commandMode = CommandMode.NORMAL;
    private int hoveredEntityId = InputContext.NO_TARGET;

    private boolean leftPressed;
    private boolean leftStartedInWorld;
    private float leftPressX;
    private float leftPressY;
    private float leftCurrentX;
    private float leftCurrentY;

    private boolean rightPressed;
    private boolean rightStartedInWorld;
    private float rightPressX;
    private float rightPressY;
    private float rightMaxDistSq;

    private int lastClickedEntityId = InputContext.NO_TARGET;
    private long lastClickNanos = Long.MIN_VALUE;
    private float lastClickX;
    private float lastClickY;

    /**
     * 构造战术输入控制器（使用独立的默认侧边栏状态，且不发送声音提示）。
     *
     * @param controlScheme 鼠标与命令操作方案，不得为 {@code null}
     * @param scenario 已装配场景，不得为 {@code null}
     * @param cameraController 摄像机控制器，不得为 {@code null}
     * @param selection 本地选集与编队管理器，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public TacticalInputController(
            ControlScheme controlScheme,
            PlayableScenario scenario,
            CameraController cameraController,
            SelectionManager selection) {
        this(
                controlScheme,
                scenario,
                cameraController,
                selection,
                new SidebarState(),
                ignored -> {});
    }

    /**
     * 构造并与侧边栏共享交互状态的战术输入控制器（不发送声音提示）。
     *
     * @param controlScheme 鼠标与命令操作方案，不得为 {@code null}
     * @param scenario 已装配场景，不得为 {@code null}
     * @param cameraController 摄像机控制器，不得为 {@code null}
     * @param selection 本地选集与编队管理器，不得为 {@code null}
     * @param sidebarState 共享本地侧边栏状态，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public TacticalInputController(
            ControlScheme controlScheme,
            PlayableScenario scenario,
            CameraController cameraController,
            SelectionManager selection,
            SidebarState sidebarState) {
        this(controlScheme, scenario, cameraController, selection, sidebarState, ignored -> {});
    }

    /**
     * 构造与侧边栏及音频输出联动的战术输入控制器。
     *
     * @param controlScheme 鼠标与命令操作方案，不得为 {@code null}
     * @param scenario 已装配场景，不得为 {@code null}
     * @param cameraController 摄像机控制器，不得为 {@code null}
     * @param selection 本地选集与编队管理器，不得为 {@code null}
     * @param sidebarState 共享本地侧边栏状态，不得为 {@code null}
     * @param audioSink 声音与单位语音提示回调，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public TacticalInputController(
            ControlScheme controlScheme,
            PlayableScenario scenario,
            CameraController cameraController,
            SelectionManager selection,
            SidebarState sidebarState,
            Consumer<AudioCue> audioSink) {
        this.controlScheme = Objects.requireNonNull(controlScheme, "controlScheme");
        this.scenario = Objects.requireNonNull(scenario, "scenario");
        this.cameraController = Objects.requireNonNull(cameraController, "cameraController");
        this.selection = Objects.requireNonNull(selection, "selection");
        this.sidebarState = Objects.requireNonNull(sidebarState, "sidebarState");
        this.audioSink = Objects.requireNonNull(audioSink, "audioSink");
    }

    /**
     * 返回正在使用的鼠标/键盘操作方案。
     *
     * @return 操作方案，永不为 {@code null}
     */
    public ControlScheme controlScheme() {
        return controlScheme;
    }

    /**
     * 返回本地选集与编队管理器。
     *
     * @return 选集管理器，永不为 {@code null}
     */
    public SelectionManager selection() {
        return selection;
    }

    /**
     * 返回与侧边栏共享的本地状态对象。
     *
     * @return 侧边栏状态，永不为 {@code null}
     */
    public SidebarState sidebarState() {
        return sidebarState;
    }

    /**
     * 返回当前等待在地图上放置的建筑类型标识；非放置模式时为 {@link Command#NO_TYPE}。
     *
     * @return 类型标识或 {@link Command#NO_TYPE}
     */
    public int placingTypeId() {
        return sidebarState.placingTypeId();
    }

    /** 根据侧边栏当前修理、出售或建筑放置模式同步世界命令光标模式。 */
    public void syncWithSidebar() {
        // 只在模式切换的瞬间清除左键按下状态（丢弃切换前开始的框选）；本方法每帧且每个输入事件后都会调用，
        // 若无条件清除，放置/出售/维修模式下左键按下会在抬起前被抹掉，导致点击永远不生效。
        if (sidebarState.isPlacing()) {
            enterSidebarMode(CommandMode.PLACE_BUILDING);
        } else if (sidebarState.isSellMode()) {
            enterSidebarMode(CommandMode.SELL_MODE);
        } else if (sidebarState.isRepairMode()) {
            enterSidebarMode(CommandMode.REPAIR_MODE);
        } else if (commandMode == CommandMode.PLACE_BUILDING
                || commandMode == CommandMode.SELL_MODE
                || commandMode == CommandMode.REPAIR_MODE) {
            commandMode = CommandMode.NORMAL;
        }
    }

    /** 切换到侧边栏驱动的交互模式；仅在模式实际变化时丢弃尚未完成的左键按下。 */
    private void enterSidebarMode(CommandMode mode) {
        if (commandMode != mode) {
            commandMode = mode;
            leftPressed = false;
            leftStartedInWorld = false;
        }
    }

    /**
     * 返回当前命令光标模式。
     *
     * @return 命令模式，永不为 {@code null}
     */
    public CommandMode commandMode() {
        return commandMode;
    }

    /**
     * 返回最近更新的指针悬停实体标识；无悬停时为 {@link InputContext#NO_TARGET}。
     *
     * @return 实体标识或 {@link InputContext#NO_TARGET}
     */
    public int hoveredEntityId() {
        return hoveredEntityId;
    }

    /**
     * 若左键正处于框选拖拽中且已超过阈值，返回当前规范化屏幕框选矩形。
     *
     * @return 框选矩形；未框选或处于交互命令模式时为空
     */
    public Optional<MarqueeRect> activeMarquee() {
        if (commandMode != CommandMode.NORMAL || !leftPressed || !leftStartedInWorld) {
            return Optional.empty();
        }
        if (!exceedsDragThreshold(leftPressX, leftPressY, leftCurrentX, leftCurrentY)) {
            return Optional.empty();
        }
        return Optional.of(
                new MarqueeRect(
                        Math.min(leftPressX, leftCurrentX),
                        Math.min(leftPressY, leftCurrentY),
                        Math.max(leftPressX, leftCurrentX),
                        Math.max(leftPressY, leftCurrentY)));
    }

    /**
     * 清理已经过期的指令反馈标记并返回当前仍在生效的列表快照。
     *
     * @param nowNanos 当前单调纳秒时间戳
     * @return 活动标记列表，永不为 {@code null}
     */
    public List<OrderMarker> activeOrderMarkers(long nowNanos) {
        Iterator<OrderMarker> it = orderMarkers.iterator();
        while (it.hasNext()) {
            OrderMarker marker = it.next();
            if (nowNanos - marker.createdNanos() >= marker.durationNanos()) {
                it.remove();
            }
        }
        return List.copyOf(orderMarkers);
    }

    /**
     * 移除已抵达、已改令、已死亡、已取消选中或超时的指令连线，并返回仍需绘制的连线快照。
     *
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param nowNanos 当前单调纳秒时间戳
     * @return 活动连线列表，永不为 {@code null}
     * @throws NullPointerException 若 {@code current} 为 {@code null}
     */
    public List<OrderLine> activeOrderLines(WorldView current, long nowNanos) {
        Objects.requireNonNull(current, "current");
        int[] ids = current.entityIds();
        Iterator<OrderLine> it = orderLines.iterator();
        while (it.hasNext()) {
            OrderLine line = it.next();
            if (nowNanos - line.createdNanos() >= ORDER_LINE_MAX_NANOS
                    || !selection.isSelected(line.unitId())
                    || !isLiveEntity(current, ids, line.unitId())) {
                it.remove();
                continue;
            }
            if (line.targetsEntity()) {
                if (!isLiveEntity(current, ids, line.targetEntityId())) {
                    it.remove();
                }
                continue;
            }
            EntityView unit = current.entity(line.unitId());
            float dx = FixedConversions.toFloat(unit.x()) - line.targetCellX();
            float dy = FixedConversions.toFloat(unit.y()) - line.targetCellY();
            if (Math.abs(dx) <= ORDER_LINE_ARRIVAL_CELLS
                    && Math.abs(dy) <= ORDER_LINE_ARRIVAL_CELLS) {
                it.remove();
            }
        }
        return List.copyOf(orderLines);
    }

    /** 判断标识是否为快照中存活的实体（二分查找有序实体标识表）。 */
    private static boolean isLiveEntity(WorldView current, int[] sortedIds, int entityId) {
        return entityId >= 0
                && Arrays.binarySearch(sortedIds, entityId) >= 0
                && current.entity(entityId).isAlive();
    }

    /** 为单位登记新的指令连线，并替换该单位此前的旧连线。 */
    private void recordOrderLine(
            OrderMarkerKind kind,
            int unitId,
            int targetEntityId,
            int targetCellX,
            int targetCellY,
            long nowNanos) {
        orderLines.removeIf(line -> line.unitId() == unitId);
        orderLines.add(
                new OrderLine(kind, unitId, targetEntityId, targetCellX, targetCellY, nowNanos));
    }

    /**
     * 按当前指针位置和插值快照刷新世界内的实体悬停命中结果。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数
     * @param cursorInside 光标是否在窗口客户区内
     * @param cursorX 指针 X 坐标（像素）
     * @param cursorY 指针 Y 坐标（像素）
     * @param worldViewportWidth 世界视口宽度（像素）
     * @param viewportHeight 视口高度（像素）
     * @throws NullPointerException 若 {@code current} 为 {@code null}
     */
    public void updateHover(
            WorldView previous,
            WorldView current,
            float alpha,
            boolean cursorInside,
            float cursorX,
            float cursorY,
            int worldViewportWidth,
            int viewportHeight) {
        Objects.requireNonNull(current, "current");
        if (!cursorInside
                || cursorX < 0.0f
                || cursorX >= worldViewportWidth
                || cursorY < 0.0f
                || cursorY >= viewportHeight) {
            hoveredEntityId = InputContext.NO_TARGET;
            return;
        }
        OptionalInt hit =
                IsoScenePicker.pickEntity(
                        previous,
                        current,
                        alpha,
                        cameraController.camera(),
                        scenario.sceneBinding(),
                        scenario.worldAssets(),
                        scenario.terrainAppearance(),
                        fogOptions(),
                        cursorX,
                        cursorY);
        hoveredEntityId = hit.isPresent() ? hit.getAsInt() : InputContext.NO_TARGET;
    }

    /**
     * 通过雷达小地图点击向当前已选中的本地玩家单位下达全图移动（或攻击移动模式下的攻击移动）指令。
     *
     * @param current 当前逻辑帧世界快照，不得为 {@code null}
     * @param cellX 目标单元格 X
     * @param cellY 目标单元格 Y
     * @param nowNanos 当前单调纳秒时间戳
     * @param commandSink 模拟指令接收器，不得为 {@code null}
     * @return 若存在可控单位且目标单元格有效并已下达指令返回 {@code true}
     * @throws NullPointerException 若 {@code current} 或 {@code commandSink} 为 {@code null}
     */
    public boolean issueRadarCommand(
            WorldView current, int cellX, int cellY, long nowNanos, CommandSink commandSink) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(commandSink, "commandSink");
        if (!current.map().inBounds(cellX, cellY)) {
            return false;
        }
        int localPlayerId = scenario.localPlayerId();
        selection.pruneDead(current);
        selection.pruneHidden(current, localPlayerId, scenario.rules());
        List<Integer> owned = selection.selectedOwnedIds(current, localPlayerId);
        if (owned.isEmpty()) {
            return false;
        }
        IsoScenePicker.PickedCell pickedCell =
                new IsoScenePicker.PickedCell(
                        cellX, cellY, elevationAt(scenario.terrainAppearance(), cellX, cellY));
        List<Integer> units = movableOrAll(owned, current);
        if (commandMode == CommandMode.ATTACK_MOVE) {
            commandMode = CommandMode.NORMAL;
            lastClickedEntityId = InputContext.NO_TARGET;
            issueAttackMove(units, pickedCell, current, nowNanos, commandSink);
        } else {
            issueMove(units, pickedCell, current, nowNanos, commandSink);
        }
        return true;
    }

    /**
     * 处理一条桌面输入事件，并在需要时更新选中/模式/镜头或发出模拟指令。
     *
     * @param event 输入事件，不得为 {@code null}
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数
     * @param worldViewportWidth 世界视口宽度（右侧栏以此为界）
     * @param viewportHeight 视口高度
     * @param nowNanos 当前单调纳秒时间戳
     * @param commandSink 模拟指令接收器，不得为 {@code null}
     * @return 若该事件被世界战术控制消费返回 {@code true}；若落在侧边栏或无绑定效果返回 {@code false}
     * @throws NullPointerException 若必选参数为 {@code null}
     */
    public boolean handle(
            WindowInputEvent event,
            WorldView previous,
            WorldView current,
            float alpha,
            int worldViewportWidth,
            int viewportHeight,
            long nowNanos,
            CommandSink commandSink) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(commandSink, "commandSink");
        selection.pruneDead(current);
        selection.pruneHidden(current, scenario.localPlayerId(), scenario.rules());
        return switch (event) {
            case WindowInputEvent.MouseMove move ->
                    handleMouseMove(move, worldViewportWidth, viewportHeight);
            case WindowInputEvent.MouseButton button ->
                    handleMouseButton(
                            button,
                            previous,
                            current,
                            alpha,
                            worldViewportWidth,
                            viewportHeight,
                            nowNanos,
                            commandSink);
            case WindowInputEvent.Key key -> handleKey(key, current, nowNanos, commandSink);
        };
    }

    /** 处理鼠标移动：更新拖拽框选终点与右键平移判定位移。 */
    private boolean handleMouseMove(
            WindowInputEvent.MouseMove move, int worldViewportWidth, int viewportHeight) {
        if (leftPressed && leftStartedInWorld && commandMode == CommandMode.NORMAL) {
            this.leftCurrentX = clamp(move.x(), 0.0f, Math.max(0.0f, worldViewportWidth - 1.0f));
            this.leftCurrentY = clamp(move.y(), 0.0f, Math.max(0.0f, viewportHeight - 1.0f));
        }
        if (rightPressed && rightStartedInWorld) {
            float d2 = distSq(move.x(), move.y(), rightPressX, rightPressY);
            if (d2 > rightMaxDistSq) {
                rightMaxDistSq = d2;
            }
        }
        return leftPressed && leftStartedInWorld;
    }

    /** 处理鼠标按键按下与抬起。 */
    private boolean handleMouseButton(
            WindowInputEvent.MouseButton button,
            WorldView previous,
            WorldView current,
            float alpha,
            int worldViewportWidth,
            int viewportHeight,
            long nowNanos,
            CommandSink commandSink) {
        if (button.button() == KeyCodes.MOUSE_LEFT) {
            return handleLeftButton(
                    button,
                    previous,
                    current,
                    alpha,
                    worldViewportWidth,
                    viewportHeight,
                    nowNanos,
                    commandSink);
        }
        if (button.button() == KeyCodes.MOUSE_RIGHT) {
            return handleRightButton(
                    button,
                    previous,
                    current,
                    alpha,
                    worldViewportWidth,
                    viewportHeight,
                    nowNanos,
                    commandSink);
        }
        return false;
    }

    /** 处理鼠标左键：放置建筑、出售/维修目标、框选、点选、双击同类与左键确认攻击移动/经典左键指令。 */
    private boolean handleLeftButton(
            WindowInputEvent.MouseButton button,
            WorldView previous,
            WorldView current,
            float alpha,
            int worldViewportWidth,
            int viewportHeight,
            long nowNanos,
            CommandSink commandSink) {
        if (button.pressed()) {
            if (!inWorldViewport(button.x(), button.y(), worldViewportWidth, viewportHeight)) {
                leftPressed = false;
                leftStartedInWorld = false;
                return false;
            }
            leftPressed = true;
            leftStartedInWorld = true;
            leftPressX = button.x();
            leftPressY = button.y();
            leftCurrentX = button.x();
            leftCurrentY = button.y();
            return true;
        }
        if (!leftPressed || !leftStartedInWorld) {
            leftPressed = false;
            leftStartedInWorld = false;
            return false;
        }
        float startX = leftPressX;
        float startY = leftPressY;
        float endX = clamp(button.x(), 0.0f, Math.max(0.0f, worldViewportWidth - 1.0f));
        float endY = clamp(button.y(), 0.0f, Math.max(0.0f, viewportHeight - 1.0f));
        boolean wasDrag = exceedsDragThreshold(startX, startY, endX, endY);
        leftPressed = false;
        leftStartedInWorld = false;
        boolean shiftHeld = (button.modifiers() & KeyCodes.MOD_SHIFT) != 0;

        Camera camera = cameraController.camera();
        CellTerrainAppearance terrain = scenario.terrainAppearance();
        if (wasDrag && commandMode == CommandMode.NORMAL) {
            lastClickedEntityId = InputContext.NO_TARGET;
            List<IsoScenePicker.EntityScreenBounds> projected =
                    IsoScenePicker.projectEntities(
                            previous,
                            current,
                            alpha,
                            camera,
                            scenario.sceneBinding(),
                            scenario.worldAssets(),
                            terrain,
                            fogOptions());
            selection.selectMarquee(
                    current,
                    scenario.rules(),
                    projected,
                    scenario.localPlayerId(),
                    startX,
                    startY,
                    endX,
                    endY,
                    shiftHeld);
            emitSelectionVoice(current);
            return true;
        }

        int localPlayerId = scenario.localPlayerId();
        if (commandMode == CommandMode.PLACE_BUILDING) {
            int typeId = sidebarState.placingTypeId();
            Optional<IsoScenePicker.CursorCell> cursor =
                    IsoScenePicker.cursorCell(
                            camera, current.map(), terrain, button.x(), button.y());
            if (typeId != Command.NO_TYPE
                    && scenario.rules().hasUnit(typeId)
                    && cursor.isPresent()) {
                var placingRules = scenario.rules().unit(typeId);
                int originX = placementOriginX(cursor.get().cellX(), placingRules.footprintWidth());
                int originY =
                        placementOriginY(cursor.get().cellY(), placingRules.footprintHeight());
                if (BuildingPlacement.canPlaceStructure(
                        current, scenario.rules(), localPlayerId, typeId, originX, originY)) {
                    commandSink.submit(
                            tick ->
                                    ScenarioCommands.place(
                                            tick, localPlayerId, typeId, originX, originY));
                    emitUiCue(
                            AudioCueKind.UI_PLACE,
                            current.tick(),
                            typeId,
                            "PlaceBuilding",
                            "BuildingSlam");
                    sidebarState.clearActionModes();
                    commandMode = CommandMode.NORMAL;
                } else {
                    emitUiCue(
                            AudioCueKind.UI_CANCEL,
                            current.tick(),
                            typeId,
                            "CannotDeployHere",
                            "PlaceBuildingError",
                            "Cancel");
                }
            }
            return true;
        }

        OptionalInt hit =
                IsoScenePicker.pickEntity(
                        previous,
                        current,
                        alpha,
                        camera,
                        scenario.sceneBinding(),
                        scenario.worldAssets(),
                        terrain,
                        fogOptions(),
                        button.x(),
                        button.y());

        if (commandMode == CommandMode.SELL_MODE) {
            if (hit.isPresent()) {
                EntityView target = current.entity(hit.getAsInt());
                if (target.isAlive()
                        && target.ownerId() == localPlayerId
                        && scenario.rules().hasUnit(target.typeId())
                        && scenario.rules().unit(target.typeId()).isStructure()) {
                    int targetId = target.id();
                    commandSink.submit(
                            tick -> ScenarioCommands.sell(tick, localPlayerId, targetId));
                    emitUiCue(AudioCueKind.UI_SELL, current.tick(), targetId, "SellSound");
                    recordMarkerOnEntity(OrderMarkerKind.STOP, target, nowNanos);
                }
            }
            return true;
        }

        if (commandMode == CommandMode.REPAIR_MODE) {
            if (hit.isPresent()) {
                EntityView target = current.entity(hit.getAsInt());
                if (target.isAlive()
                        && target.ownerId() == localPlayerId
                        && scenario.rules().hasUnit(target.typeId())
                        && scenario.rules().unit(target.typeId()).isStructure()
                        && target.health() < target.maxHealth()) {
                    int targetId = target.id();
                    commandSink.submit(
                            tick -> ScenarioCommands.repair(tick, localPlayerId, targetId));
                    emitUiCue(AudioCueKind.UI_REPAIR, current.tick(), targetId, "RepairSound");
                    recordMarkerOnEntity(OrderMarkerKind.GUARD, target, nowNanos);
                }
            }
            return true;
        }

        List<Integer> owned = selection.selectedOwnedIds(current, localPlayerId);
        if (commandMode == CommandMode.ATTACK_MOVE) {
            commandMode = CommandMode.NORMAL;
            lastClickedEntityId = InputContext.NO_TARGET;
            if (!owned.isEmpty()) {
                if (hit.isPresent()) {
                    EntityView target = current.entity(hit.getAsInt());
                    if (target.ownerId() != localPlayerId) {
                        issueAttack(owned, target, current, nowNanos, commandSink);
                        return true;
                    }
                }
                Optional<IsoScenePicker.PickedCell> pickedCell =
                        IsoScenePicker.pickCell(
                                camera, current.map(), terrain, button.x(), button.y());
                if (pickedCell.isPresent()) {
                    issueAttackMove(
                            movableOrAll(owned, current),
                            pickedCell.get(),
                            current,
                            nowNanos,
                            commandSink);
                }
                return true;
            }
        }

        if (controlScheme == ControlScheme.MODERN) {
            handleModernLeftClick(
                    hit,
                    previous,
                    current,
                    alpha,
                    camera,
                    terrain,
                    worldViewportWidth,
                    viewportHeight,
                    button.x(),
                    button.y(),
                    shiftHeld,
                    nowNanos);
            return true;
        }

        // CLASSIC 方案（原版 RA2）：若已选中我方可移动单位且未按住 Shift，左键点击地面移动、敌方攻击、友方切换选中或双击全选；
        // 仅选中建筑时左键地面与现代方案一致视为取消选择。
        if (hasMovable(owned, current) && !shiftHeld) {
            if (hit.isPresent()) {
                EntityView target = current.entity(hit.getAsInt());
                if (target.ownerId() != localPlayerId) {
                    lastClickedEntityId = InputContext.NO_TARGET;
                    issueAttack(owned, target, current, nowNanos, commandSink);
                } else {
                    selectOrDoubleClickFriendly(
                            hit.getAsInt(),
                            target,
                            previous,
                            current,
                            alpha,
                            camera,
                            terrain,
                            worldViewportWidth,
                            viewportHeight,
                            button.x(),
                            button.y(),
                            false,
                            nowNanos);
                }
                return true;
            }
            lastClickedEntityId = InputContext.NO_TARGET;
            Optional<IsoScenePicker.PickedCell> pickedCell =
                    IsoScenePicker.pickCell(camera, current.map(), terrain, button.x(), button.y());
            if (pickedCell.isPresent()) {
                issueMove(
                        movableOrAll(owned, current),
                        pickedCell.get(),
                        current,
                        nowNanos,
                        commandSink);
            }
            return true;
        }

        handleModernLeftClick(
                hit,
                previous,
                current,
                alpha,
                camera,
                terrain,
                worldViewportWidth,
                viewportHeight,
                button.x(),
                button.y(),
                shiftHeld,
                nowNanos);
        return true;
    }

    /** 现代左键点击与经典无选中左键点击的共用选择逻辑。 */
    private void handleModernLeftClick(
            OptionalInt hit,
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            CellTerrainAppearance terrain,
            int worldViewportWidth,
            int viewportHeight,
            float x,
            float y,
            boolean shiftHeld,
            long nowNanos) {
        if (hit.isEmpty()) {
            lastClickedEntityId = InputContext.NO_TARGET;
            if (!shiftHeld) {
                selection.clear();
            }
            return;
        }
        int entityId = hit.getAsInt();
        EntityView target = current.entity(entityId);
        if (target.ownerId() == scenario.localPlayerId()) {
            selectOrDoubleClickFriendly(
                    entityId,
                    target,
                    previous,
                    current,
                    alpha,
                    camera,
                    terrain,
                    worldViewportWidth,
                    viewportHeight,
                    x,
                    y,
                    shiftHeld,
                    nowNanos);
        } else {
            lastClickedEntityId = InputContext.NO_TARGET;
            selection.selectSingle(entityId, shiftHeld);
        }
    }

    /** 执行友方单选或双击同屏同类全选。 */
    private void selectOrDoubleClickFriendly(
            int entityId,
            EntityView target,
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            CellTerrainAppearance terrain,
            int worldViewportWidth,
            int viewportHeight,
            float x,
            float y,
            boolean shiftHeld,
            long nowNanos) {
        boolean isDoubleClick =
                entityId == lastClickedEntityId
                        && lastClickNanos != Long.MIN_VALUE
                        && nowNanos >= lastClickNanos
                        && (nowNanos - lastClickNanos) <= DOUBLE_CLICK_NANOS
                        && distSq(x, y, lastClickX, lastClickY)
                                <= DOUBLE_CLICK_RADIUS_PX * DOUBLE_CLICK_RADIUS_PX;
        if (isDoubleClick) {
            List<IsoScenePicker.EntityScreenBounds> projected =
                    IsoScenePicker.projectEntities(
                            previous,
                            current,
                            alpha,
                            camera,
                            scenario.sceneBinding(),
                            scenario.worldAssets(),
                            terrain,
                            fogOptions());
            selection.selectAllVisibleOfType(
                    current,
                    projected,
                    scenario.localPlayerId(),
                    target.typeId(),
                    worldViewportWidth,
                    viewportHeight,
                    shiftHeld);
            lastClickedEntityId = InputContext.NO_TARGET;
        } else {
            selection.selectSingle(entityId, shiftHeld);
            lastClickedEntityId = entityId;
            lastClickNanos = nowNanos;
            lastClickX = x;
            lastClickY = y;
        }
        emitSelectionVoice(current);
    }

    /** 处理鼠标右键：长按拖屏松手不触发命令；短按在现代模式下发移动/攻击，经典模式下取消选择。 */
    private boolean handleRightButton(
            WindowInputEvent.MouseButton button,
            WorldView previous,
            WorldView current,
            float alpha,
            int worldViewportWidth,
            int viewportHeight,
            long nowNanos,
            CommandSink commandSink) {
        if (button.pressed()) {
            if (!inWorldViewport(button.x(), button.y(), worldViewportWidth, viewportHeight)) {
                rightPressed = false;
                rightStartedInWorld = false;
                return false;
            }
            rightPressed = true;
            rightStartedInWorld = true;
            rightPressX = button.x();
            rightPressY = button.y();
            rightMaxDistSq = 0.0f;
            return true;
        }
        if (!rightPressed || !rightStartedInWorld) {
            rightPressed = false;
            rightStartedInWorld = false;
            return false;
        }
        float finalDistSq =
                Math.max(rightMaxDistSq, distSq(button.x(), button.y(), rightPressX, rightPressY));
        rightPressed = false;
        rightStartedInWorld = false;
        if (finalDistSq >= DRAG_THRESHOLD_PX * DRAG_THRESHOLD_PX) {
            return true;
        }
        if (commandMode != CommandMode.NORMAL || sidebarState.hasActionMode()) {
            commandMode = CommandMode.NORMAL;
            sidebarState.clearActionModes();
            return true;
        }
        if (controlScheme == ControlScheme.CLASSIC) {
            selection.clear();
            return true;
        }
        int localPlayerId = scenario.localPlayerId();
        List<Integer> owned = selection.selectedOwnedIds(current, localPlayerId);
        if (owned.isEmpty()) {
            return true;
        }
        Camera camera = cameraController.camera();
        CellTerrainAppearance terrain = scenario.terrainAppearance();
        OptionalInt hit =
                IsoScenePicker.pickEntity(
                        previous,
                        current,
                        alpha,
                        camera,
                        scenario.sceneBinding(),
                        scenario.worldAssets(),
                        terrain,
                        fogOptions(),
                        button.x(),
                        button.y());
        if (hit.isPresent()) {
            EntityView target = current.entity(hit.getAsInt());
            if (target.ownerId() != localPlayerId) {
                issueAttack(owned, target, current, nowNanos, commandSink);
                return true;
            }
        }
        Optional<IsoScenePicker.PickedCell> pickedCell =
                IsoScenePicker.pickCell(camera, current.map(), terrain, button.x(), button.y());
        if (pickedCell.isPresent()) {
            issueMove(
                    movableOrAll(owned, current), pickedCell.get(), current, nowNanos, commandSink);
        }
        return true;
    }

    /** 处理战术键盘快捷键：编队、攻击移动、停止、警戒、部署、卖建筑、回基地与 Esc 取消。 */
    private boolean handleKey(
            WindowInputEvent.Key key, WorldView current, long nowNanos, CommandSink commandSink) {
        if (!key.pressed()) {
            return false;
        }
        int code = key.keyCode();
        int mods = key.modifiers();
        boolean ctrlHeld = (mods & KeyCodes.MOD_CTRL) != 0;
        boolean shiftHeld = (mods & KeyCodes.MOD_SHIFT) != 0;
        int localPlayerId = scenario.localPlayerId();
        CellTerrainAppearance terrain = scenario.terrainAppearance();

        if (code >= KeyCodes.DIGIT_1 && code <= KeyCodes.DIGIT_9) {
            int group = code - KeyCodes.DIGIT_0;
            if (ctrlHeld) {
                selection.assignGroup(group, current, localPlayerId);
                return true;
            }
            SelectionManager.RecallResult result =
                    selection.recallGroup(group, current, shiftHeld, nowNanos);
            emitSelectionVoice(current);
            if (result.doubleTapCenter()) {
                float wx =
                        terrain == null
                                ? result.centerCellX()
                                : terrain.displayX(result.centerCellX(), result.centerCellY());
                float wy =
                        terrain == null
                                ? result.centerCellY()
                                : terrain.displayY(result.centerCellX(), result.centerCellY());
                int elev =
                        elevationAt(
                                terrain,
                                Math.round(result.centerCellX()),
                                Math.round(result.centerCellY()));
                cameraController.lookAt(wx, wy, elev);
            }
            return true;
        }

        List<Integer> owned = selection.selectedOwnedIds(current, localPlayerId);
        if (code == KeyCodes.A) {
            if (!owned.isEmpty()) {
                sidebarState.clearActionModes();
                commandMode = CommandMode.ATTACK_MOVE;
                return true;
            }
            return false;
        }
        if (code == KeyCodes.S) {
            if (owned.isEmpty()) {
                return false;
            }
            for (int i = 0; i < owned.size(); i++) {
                int id = owned.get(i);
                commandSink.submit(tick -> ScenarioCommands.stop(tick, localPlayerId, id));
                orderLines.removeIf(line -> line.unitId() == id);
            }
            emitUnitVoice(AudioCueKind.VOICE_MOVE, current, owned.get(0));
            recordMarkerOnEntity(OrderMarkerKind.STOP, current.entity(owned.get(0)), nowNanos);
            return true;
        }
        if (code == KeyCodes.G) {
            if (owned.isEmpty()) {
                return false;
            }
            for (int i = 0; i < owned.size(); i++) {
                int id = owned.get(i);
                commandSink.submit(tick -> ScenarioCommands.guard(tick, localPlayerId, id));
            }
            emitUnitVoice(AudioCueKind.VOICE_MOVE, current, owned.get(0));
            recordMarkerOnEntity(OrderMarkerKind.GUARD, current.entity(owned.get(0)), nowNanos);
            return true;
        }
        if (code == KeyCodes.D) {
            if (owned.isEmpty()) {
                return false;
            }
            for (int i = 0; i < owned.size(); i++) {
                int id = owned.get(i);
                commandSink.submit(tick -> ScenarioCommands.deploy(tick, localPlayerId, id));
            }
            emitUnitVoice(AudioCueKind.VOICE_MOVE, current, owned.get(0));
            return true;
        }
        if (code == KeyCodes.X) {
            List<Integer> structures = ownedStructures(owned, current);
            if (structures.isEmpty()) {
                return false;
            }
            for (int i = 0; i < structures.size(); i++) {
                int id = structures.get(i);
                commandSink.submit(tick -> ScenarioCommands.sell(tick, localPlayerId, id));
            }
            emitUiCue(AudioCueKind.UI_SELL, current.tick(), structures.get(0), "SellSound");
            return true;
        }
        if (code == KeyCodes.H) {
            focusHome(current);
            return true;
        }
        if (code == KeyCodes.ESCAPE) {
            if (commandMode != CommandMode.NORMAL || sidebarState.hasActionMode()) {
                commandMode = CommandMode.NORMAL;
                sidebarState.clearActionModes();
                return true;
            }
            if (!selection.isEmpty()) {
                selection.clear();
                return true;
            }
            return false;
        }
        return false;
    }

    /** 对指定目标实体下达集火攻击指令并添加红色反馈标记。 */
    private void issueAttack(
            List<Integer> attackers,
            EntityView target,
            WorldView current,
            long nowNanos,
            CommandSink commandSink) {
        int localPlayerId = scenario.localPlayerId();
        int targetId = target.id();
        int firstAttacker = InputContext.NO_TARGET;
        for (int i = 0; i < attackers.size(); i++) {
            int id = attackers.get(i);
            if (id != targetId) {
                if (firstAttacker == InputContext.NO_TARGET) {
                    firstAttacker = id;
                }
                commandSink.submit(
                        tick -> ScenarioCommands.attack(tick, localPlayerId, id, targetId));
                recordOrderLine(
                        OrderMarkerKind.ATTACK,
                        id,
                        targetId,
                        target.occupiedCellX(),
                        target.occupiedCellY(),
                        nowNanos);
            }
        }
        if (firstAttacker != InputContext.NO_TARGET) {
            emitUnitVoice(AudioCueKind.VOICE_ATTACK, current, firstAttacker);
        }
    }

    /** 对选中单位下达攻击移动指令并添加琥珀色反馈标记。 */
    private void issueAttackMove(
            List<Integer> units,
            IsoScenePicker.PickedCell cell,
            WorldView current,
            long nowNanos,
            CommandSink commandSink) {
        int localPlayerId = scenario.localPlayerId();
        for (int i = 0; i < units.size(); i++) {
            int id = units.get(i);
            commandSink.submit(
                    tick ->
                            ScenarioCommands.attackMove(
                                    tick, localPlayerId, id, cell.cellX(), cell.cellY()));
            recordOrderLine(
                    OrderMarkerKind.ATTACK_MOVE,
                    id,
                    InputContext.NO_TARGET,
                    cell.cellX(),
                    cell.cellY(),
                    nowNanos);
        }
        if (!units.isEmpty()) {
            emitUnitVoice(AudioCueKind.VOICE_ATTACK, current, units.get(0));
        }
    }

    /** 对选中单位下达移动指令并添加绿色反馈标记。 */
    private void issueMove(
            List<Integer> units,
            IsoScenePicker.PickedCell cell,
            WorldView current,
            long nowNanos,
            CommandSink commandSink) {
        int localPlayerId = scenario.localPlayerId();
        for (int i = 0; i < units.size(); i++) {
            int id = units.get(i);
            commandSink.submit(
                    tick ->
                            ScenarioCommands.move(
                                    tick, localPlayerId, id, cell.cellX(), cell.cellY()));
            recordOrderLine(
                    OrderMarkerKind.MOVE,
                    id,
                    InputContext.NO_TARGET,
                    cell.cellX(),
                    cell.cellY(),
                    nowNanos);
        }
        if (!units.isEmpty()) {
            emitUnitVoice(AudioCueKind.VOICE_MOVE, current, units.get(0));
        }
    }

    private void emitSelectionVoice(WorldView current) {
        List<Integer> owned = selection.selectedOwnedIds(current, scenario.localPlayerId());
        if (!owned.isEmpty()) {
            emitUnitVoice(AudioCueKind.VOICE_SELECT, current, owned.get(0));
        }
    }

    private void emitUnitVoice(AudioCueKind kind, WorldView current, int entityId) {
        EntityView entity = current.entity(entityId);
        if (!entity.isAlive()) {
            return;
        }
        Optional<RetailAudioCatalog.UnitAudioSpec> audioOpt =
                scenario.soundBank().catalog().unitAudio(entity.typeId());
        String soundId =
                audioOpt.map(
                                spec ->
                                        switch (kind) {
                                            case VOICE_SELECT -> spec.voiceSelect();
                                            case VOICE_MOVE -> spec.voiceMove();
                                            case VOICE_ATTACK -> spec.voiceAttack();
                                            default -> null;
                                        })
                        .orElse(null);
        audioSink.accept(AudioCue.ofSound(kind, current.tick(), entityId, soundId));
    }

    private void emitUiCue(AudioCueKind kind, long tick, int subjectId, String... uiKeys) {
        RetailAudioCatalog catalog = scenario.soundBank().catalog();
        String soundId = null;
        for (int i = 0; i < uiKeys.length; i++) {
            Optional<String> found = catalog.uiSound(uiKeys[i]);
            if (found.isPresent()) {
                soundId = found.get();
                break;
            }
        }
        audioSink.accept(AudioCue.ofSound(kind, tick, subjectId, soundId));
    }

    /** 聚焦镜头至首个己方建筑（优先）或单位，否则回到场景初始焦点。 */
    private void focusHome(WorldView current) {
        int localPlayerId = scenario.localPlayerId();
        Rules rules = scenario.rules();
        EntityView firstStructure = null;
        EntityView firstUnit = null;
        int[] ids = current.entityIds();
        for (int i = 0; i < ids.length; i++) {
            EntityView entity = current.entity(ids[i]);
            if (!entity.isAlive() || entity.ownerId() != localPlayerId) {
                continue;
            }
            boolean isStructure =
                    rules.hasUnit(entity.typeId()) && rules.unit(entity.typeId()).isStructure();
            if (isStructure && firstStructure == null) {
                firstStructure = entity;
                break;
            }
            if (!isStructure && firstUnit == null) {
                firstUnit = entity;
            }
        }
        EntityView focus = firstStructure != null ? firstStructure : firstUnit;
        if (focus == null) {
            cameraController.lookAt(
                    scenario.focusWorldX(), scenario.focusWorldY(), scenario.focusElevation());
            return;
        }
        CellTerrainAppearance terrain = scenario.terrainAppearance();
        float cellX = FixedConversions.toFloat(focus.x());
        float cellY = FixedConversions.toFloat(focus.y());
        float worldX = terrain == null ? cellX : terrain.displayX(cellX, cellY);
        float worldY = terrain == null ? cellY : terrain.displayY(cellX, cellY);
        int elev = elevationAt(terrain, Math.round(cellX), Math.round(cellY));
        cameraController.lookAt(worldX, worldY, elev);
    }

    /** 判断选集中是否至少包含一个可移动（非建筑）单位。 */
    private boolean hasMovable(List<Integer> owned, WorldView current) {
        Rules rules = scenario.rules();
        for (int i = 0; i < owned.size(); i++) {
            int typeId = current.entity(owned.get(i)).typeId();
            if (!(rules.hasUnit(typeId) && rules.unit(typeId).isStructure())) {
                return true;
            }
        }
        return false;
    }

    /** 过滤出可移动单位；若选集中没有任何可移动单位则返回原集合。 */
    private List<Integer> movableOrAll(List<Integer> owned, WorldView current) {
        Rules rules = scenario.rules();
        List<Integer> movable = new ArrayList<>();
        for (int i = 0; i < owned.size(); i++) {
            int id = owned.get(i);
            int typeId = current.entity(id).typeId();
            boolean isStructure = rules.hasUnit(typeId) && rules.unit(typeId).isStructure();
            if (!isStructure) {
                movable.add(id);
            }
        }
        return movable.isEmpty() ? owned : List.copyOf(movable);
    }

    /** 过滤出当前选中的己方存活建筑标识。 */
    private List<Integer> ownedStructures(List<Integer> owned, WorldView current) {
        Rules rules = scenario.rules();
        List<Integer> structures = new ArrayList<>();
        for (int i = 0; i < owned.size(); i++) {
            int id = owned.get(i);
            int typeId = current.entity(id).typeId();
            if (rules.hasUnit(typeId) && rules.unit(typeId).isStructure()) {
                structures.add(id);
            }
        }
        return List.copyOf(structures);
    }

    /** 在指定实体中心记录反馈标记。 */
    private void recordMarkerOnEntity(OrderMarkerKind kind, EntityView entity, long nowNanos) {
        CellTerrainAppearance terrain = scenario.terrainAppearance();
        float cellX = FixedConversions.toFloat(entity.x());
        float cellY = FixedConversions.toFloat(entity.y());
        float centre =
                entity.footprintWidth() == 1 && entity.footprintHeight() == 1
                        ? WorldViewIsoScene.UNIT_DISPLAY_CENTRE_OFFSET
                        : 0.0f;
        float worldX = (terrain == null ? cellX : terrain.displayX(cellX, cellY)) + centre;
        float worldY = (terrain == null ? cellY : terrain.displayY(cellX, cellY)) + centre;
        int elev = elevationAt(terrain, Math.round(cellX), Math.round(cellY));
        addOrderMarker(
                new OrderMarker(kind, worldX, worldY, elev, nowNanos, ORDER_MARKER_DURATION_NANOS));
    }

    /** 添加反馈标记（自动裁剪过期项以控制上限）。 */
    private void addOrderMarker(OrderMarker marker) {
        activeOrderMarkers(marker.createdNanos());
        orderMarkers.add(marker);
    }

    /** 返回针对当前本地玩家的战争迷雾可见性过滤选项。 */
    private FogRenderOptions fogOptions() {
        Rules rules = scenario.rules();
        return FogRenderOptions.forPlayer(
                scenario.localPlayerId(),
                typeId -> rules.hasUnit(typeId) && rules.unit(typeId).isStructure());
    }

    /** 读取指定格海拔。 */
    private static int elevationAt(CellTerrainAppearance terrain, int cellX, int cellY) {
        if (terrain == null) {
            return 0;
        }
        return terrain.placement(cellX, cellY).map(CellPlacement::elevation).orElse(0);
    }

    /** 判断点是否位于世界视口之内（排除右侧栏）。 */
    private static boolean inWorldViewport(
            float x, float y, int worldViewportWidth, int viewportHeight) {
        return x >= 0.0f && x < worldViewportWidth && y >= 0.0f && y < viewportHeight;
    }

    /** 判断起点与当前点欧氏距离是否达到拖拽阈值。 */
    private static boolean exceedsDragThreshold(float x1, float y1, float x2, float y2) {
        return distSq(x1, y1, x2, y2) >= DRAG_THRESHOLD_PX * DRAG_THRESHOLD_PX;
    }

    /** 计算两点距离平方。 */
    private static float distSq(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        return dx * dx + dy * dy;
    }

    /**
     * 按光标连续格坐标与建筑占地宽度计算居中后的西北角 X。
     *
     * <p>占地中心是 {@code origin + (width - 1) / 2}。先把光标取整再减半宽，偶数占地的中心会固定偏在光标东南。
     *
     * @param cellX 光标连续格 X，整数表示菱形中心
     * @param footprintWidth 建筑占地宽度（格）
     * @return 使占地中心最接近光标的西北角单元格 X
     */
    public static int placementOriginX(float cellX, int footprintWidth) {
        return Math.round(cellX - (footprintWidth - 1) * 0.5f);
    }

    /**
     * 按光标连续格坐标与建筑占地高度计算居中后的西北角 Y。
     *
     * @param cellY 光标连续格 Y，整数表示菱形中心
     * @param footprintHeight 建筑占地高度（格）
     * @return 使占地中心最接近光标的西北角单元格 Y
     */
    public static int placementOriginY(float cellY, int footprintHeight) {
        return Math.round(cellY - (footprintHeight - 1) * 0.5f);
    }

    /** 钳制浮点坐标。 */
    private static float clamp(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
