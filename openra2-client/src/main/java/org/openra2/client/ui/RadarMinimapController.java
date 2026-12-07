package org.openra2.client.ui;

import java.util.Objects;
import java.util.Optional;
import org.openra2.client.app.CameraController;
import org.openra2.client.app.KeyCodes;
import org.openra2.client.app.TacticalInputController;
import org.openra2.client.app.WindowInputEvent;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.core.api.WorldView;

/**
 * 侧边栏实时雷达小地图鼠标交互控制器。
 *
 * <p>左键单击或按住拖拽可在小地图范围内平滑跳转主战场摄像机；右键单击小地图则对当前已选中己方单位下达移动到对应地图格（或在 {@link
 * TacticalInputController.CommandMode#ATTACK_MOVE} 模式下下达攻击移动）命令，与主画面视角无缝联动。
 */
public final class RadarMinimapController {

    private final PlayableScenario scenario;
    private final CameraController cameraController;
    private final TacticalInputController tacticalInput;
    private final SnapshotUserInterface ui;

    private boolean draggingLeft;
    private boolean rightPressedInRadar;

    /**
     * 构造实时雷达小地图交互控制器。
     *
     * @param scenario 当前可玩场景，不得为 {@code null}
     * @param cameraController 主视口摄像机控制器，不得为 {@code null}
     * @param tacticalInput 战术输入控制器，不得为 {@code null}
     * @param ui 侧边栏状态界面持有者，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public RadarMinimapController(
            PlayableScenario scenario,
            CameraController cameraController,
            TacticalInputController tacticalInput,
            SnapshotUserInterface ui) {
        this.scenario = Objects.requireNonNull(scenario, "scenario");
        this.cameraController = Objects.requireNonNull(cameraController, "cameraController");
        this.tacticalInput = Objects.requireNonNull(tacticalInput, "tacticalInput");
        this.ui = Objects.requireNonNull(ui, "ui");
    }

    /**
     * 判断当前是否正在按住雷达小地图左键拖拽镜头。
     *
     * @return 若正在雷达拖拽返回 {@code true}
     */
    public boolean isDragging() {
        return draggingLeft;
    }

    /**
     * 处理一条输入事件；若事件落入当前皮肤可见雷达热区或属于进行中的雷达拖拽，则消费并执行相应镜头跳转/战术指令。
     *
     * @param event 输入事件，不得为 {@code null}
     * @param current 当前逻辑帧世界快照，不得为 {@code null}
     * @param nowNanos 当前单调纳秒时间戳
     * @param commandSink 模拟指令接收器，不得为 {@code null}
     * @return 若事件已被雷达小地图消费返回 {@code true}
     * @throws NullPointerException 若 {@code event}、{@code current} 或 {@code commandSink} 为 {@code
     *     null}
     */
    public boolean handle(
            WindowInputEvent event,
            WorldView current,
            long nowNanos,
            TacticalInputController.CommandSink commandSink) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(commandSink, "commandSink");

        int left = ui.width() - ui.skin().width();
        Optional<SidebarSkin.RadarRect> optRect = ui.skin().radarRect(left, ui.height());
        if (optRect.isEmpty()) {
            draggingLeft = false;
            rightPressedInRadar = false;
            return false;
        }
        SidebarSkin.RadarRect rect = optRect.get();

        return switch (event) {
            case WindowInputEvent.MouseMove move -> handleMove(move, rect, current);
            case WindowInputEvent.MouseButton button ->
                    handleButton(button, rect, current, nowNanos, commandSink);
            case WindowInputEvent.Key key -> false;
        };
    }

    /** 处理左键拖拽期间的光标移动以持续更新摄像机焦点。 */
    private boolean handleMove(
            WindowInputEvent.MouseMove move, SidebarSkin.RadarRect rect, WorldView current) {
        if (!draggingLeft) {
            return false;
        }
        jumpCamera(rect, current, move.x(), move.y());
        return true;
    }

    /** 处理雷达热区内的鼠标左右键点击。 */
    private boolean handleButton(
            WindowInputEvent.MouseButton button,
            SidebarSkin.RadarRect rect,
            WorldView current,
            long nowNanos,
            TacticalInputController.CommandSink commandSink) {
        if (button.button() == KeyCodes.MOUSE_LEFT) {
            if (button.pressed()) {
                if (!rect.contains(button.x(), button.y())) {
                    return false;
                }
                draggingLeft = true;
                jumpCamera(rect, current, button.x(), button.y());
                return true;
            }
            if (!draggingLeft) {
                return false;
            }
            draggingLeft = false;
            jumpCamera(rect, current, button.x(), button.y());
            return true;
        }
        if (button.button() == KeyCodes.MOUSE_RIGHT) {
            if (button.pressed()) {
                if (!rect.contains(button.x(), button.y())) {
                    return false;
                }
                rightPressedInRadar = true;
                return true;
            }
            if (!rightPressedInRadar) {
                return false;
            }
            rightPressedInRadar = false;
            if (rect.contains(button.x(), button.y())) {
                Optional<RadarMinimapRenderer.RadarPoint> point =
                        RadarMinimapRenderer.screenToMap(
                                rect,
                                current.map(),
                                scenario.terrainAppearance(),
                                button.x(),
                                button.y(),
                                true);
                point.ifPresent(
                        pt ->
                                tacticalInput.issueRadarCommand(
                                        current, pt.cellX(), pt.cellY(), nowNanos, commandSink));
            }
            return true;
        }
        return false;
    }

    /** 将屏幕雷达坐标反算为地图坐标并立即聚焦主摄像机。 */
    private void jumpCamera(
            SidebarSkin.RadarRect rect, WorldView current, float screenX, float screenY) {
        RadarMinimapRenderer.screenToMap(
                        rect, current.map(), scenario.terrainAppearance(), screenX, screenY, true)
                .ifPresent(pt -> cameraController.lookAt(pt.worldX(), pt.worldY(), pt.elevation()));
    }
}
