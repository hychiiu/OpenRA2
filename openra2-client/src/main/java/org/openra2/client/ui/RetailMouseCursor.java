package org.openra2.client.ui;

import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.client.app.CameraController;
import org.openra2.client.app.TacticalInputController;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.scene.FogRenderOptions;
import org.openra2.renderer.scene.IsoScenePicker;
import org.openra2.renderer.scene.RgbTint;
import org.openra2.renderer.scene.SceneAssets;
import org.openra2.sim.world.GridGameMap;

/**
 * 原版 {@code mouse.sha}/{@code mouse.shp} 光标。
 *
 * <p>帧号、动画拍和热点来自 {@code gamemd.exe} 的光标描述表：热点 {@code 0} 贴边，{@code 12345} 为帧中心，{@code 54321}
 * 为远边。只覆盖当前已实现的点选、移动、攻击、出售和维修，不提前做 M16 的驻军、占领和强制开火。
 */
public final class RetailMouseCursor {

    /** 注册进界面资源表的光标精灵标识。优先装 {@code mouse.sha}，否则装 {@code mouse.shp}。 */
    public static final AssetId SPRITE_ID = AssetId.of(AssetKind.SHP, "mouse.sha");

    /** 原版光标调色盘。不能用 {@code unittem.pal}，否则箭头、移动和攻击会染成单位色。 */
    public static final AssetId PALETTE_ID = AssetId.of(AssetKind.PAL, "mousepal.pal");
    /** 光标画在侧边栏之上。 */
    public static final int CURSOR_Z = RetailSidebarSkin.UI_Z + 20;

    /** 原版动画拍长，单位毫秒。 */
    private static final long RATE_STEP_MILLIS = 16L;

    private static final int HOT_EDGE = 0;
    private static final int HOT_CENTER = 12345;
    private static final int HOT_FAR = 54321;

    /** 当前应显示的原版光标。 */
    public enum Kind {
        /** 默认箭头。 */
        DEFAULT(0, 1, 0, HOT_EDGE, HOT_EDGE),
        /** 向上滚屏。 */
        SCROLL_N(2, 1, 0, HOT_CENTER, HOT_EDGE),
        /** 向右上滚屏。 */
        SCROLL_NE(3, 1, 0, HOT_FAR, HOT_EDGE),
        /** 向右滚屏。 */
        SCROLL_E(4, 1, 0, HOT_FAR, HOT_CENTER),
        /** 向右下滚屏。 */
        SCROLL_SE(5, 1, 0, HOT_FAR, HOT_FAR),
        /** 向下滚屏。 */
        SCROLL_S(6, 1, 0, HOT_CENTER, HOT_FAR),
        /** 向左下滚屏。 */
        SCROLL_SW(7, 1, 0, HOT_EDGE, HOT_FAR),
        /** 向左滚屏。 */
        SCROLL_W(8, 1, 0, HOT_EDGE, HOT_CENTER),
        /** 向左上滚屏。 */
        SCROLL_NW(9, 1, 0, HOT_EDGE, HOT_EDGE),
        /** 点选友方。 */
        SELECT(18, 13, 4, HOT_CENTER, HOT_CENTER),
        /** 移动。 */
        MOVE(31, 10, 4, HOT_CENTER, HOT_CENTER),
        /** 不可移动。 */
        MOVE_BLOCKED(41, 1, 0, HOT_CENTER, HOT_CENTER),
        /** 攻击。 */
        ATTACK(53, 5, 4, HOT_CENTER, HOT_CENTER),
        /** 出售。 */
        SELL(129, 10, 4, HOT_CENTER, HOT_CENTER),
        /** 不可出售。 */
        SELL_BLOCKED(149, 1, 0, HOT_CENTER, HOT_CENTER),
        /** 维修。 */
        REPAIR(170, 20, 4, HOT_CENTER, HOT_CENTER),
        /** 不可维修。 */
        REPAIR_BLOCKED(190, 1, 0, HOT_CENTER, HOT_CENTER);

        private final int frame;
        private final int count;
        private final int rate;
        private final int hotspotX;
        private final int hotspotY;

        Kind(int frame, int count, int rate, int hotspotX, int hotspotY) {
            this.frame = frame;
            this.count = count;
            this.rate = rate;
            this.hotspotX = hotspotX;
            this.hotspotY = hotspotY;
        }

        /**
         * 按墙钟取当前帧。{@code rate} 为 0 时停在起始帧。
         *
         * @param nowNanos 单调纳秒时间
         * @param frameCount 精灵总帧数，必须为正
         * @return 钳制在精灵范围内的帧下标
         */
        public int frameAt(long nowNanos, int frameCount) {
            int index = 0;
            if (rate > 0 && count > 1) {
                long step = rate * RATE_STEP_MILLIS * 1_000_000L;
                index = (int) (Math.floorDiv(Math.max(0L, nowNanos), step) % count);
            }
            int resolved = frame + index;
            if (resolved < 0 || resolved >= frameCount) {
                return 0;
            }
            return resolved;
        }

        /**
         * 把描述表热点换成帧内像素偏移。
         *
         * @param axisExtent 该轴帧尺寸，必须为正
         * @param code 描述表热点码
         * @return 从帧左上角到热点的像素
         */
        static int hotspotPixel(int code, int axisExtent) {
            if (code == HOT_CENTER) {
                return axisExtent / 2;
            }
            if (code == HOT_FAR) {
                return Math.max(0, axisExtent - 1);
            }
            return 0;
        }
    }

    private RetailMouseCursor() {}

    /**
     * 界面资源表里是否已有原版光标精灵。
     *
     * @param assets 界面资源表，不得为 {@code null}
     * @return 能取出 {@link #SPRITE_ID} 时返回 {@code true}
     */
    public static boolean available(SceneAssets assets) {
        Objects.requireNonNull(assets, "assets");
        try {
            assets.sprite(SPRITE_ID);
            assets.palette(PALETTE_ID);
            return true;
        } catch (RenderException ex) {
            return false;
        }
    }

    /**
     * 按当前已实现的点击结果选择光标。边缘滚屏只在常规模式下盖过默认箭头。
     *
     * @param mode 当前命令模式
     * @param edgeX 边缘滚屏水平方向，{@code -1}/{@code 0}/{@code 1}
     * @param edgeY 边缘滚屏垂直方向，{@code -1}/{@code 0}/{@code 1}
     * @param ordering 已选中可移动单位且当前点击会下达命令
     * @param overEnemy 指针下是敌方或中立实体
     * @param overFriendly 指针下是己方实体
     * @param overRepairable 指针下是己方受损建筑
     * @param overSellable 指针下是己方建筑
     * @param walkable 指针下的格子可走
     * @return 光标种类，永不为 {@code null}
     */
    public static Kind choose(
            TacticalInputController.CommandMode mode,
            int edgeX,
            int edgeY,
            boolean ordering,
            boolean overEnemy,
            boolean overFriendly,
            boolean overRepairable,
            boolean overSellable,
            boolean walkable) {
        if (mode == TacticalInputController.CommandMode.SELL_MODE) {
            return overSellable ? Kind.SELL : Kind.SELL_BLOCKED;
        }
        if (mode == TacticalInputController.CommandMode.REPAIR_MODE) {
            return overRepairable ? Kind.REPAIR : Kind.REPAIR_BLOCKED;
        }
        if (mode == TacticalInputController.CommandMode.ATTACK_MOVE) {
            return Kind.ATTACK;
        }
        if (mode == TacticalInputController.CommandMode.NORMAL && (edgeX != 0 || edgeY != 0)) {
            return scrollKind(edgeX, edgeY);
        }
        if (ordering) {
            if (overEnemy) {
                return Kind.ATTACK;
            }
            if (overFriendly) {
                return Kind.SELECT;
            }
            return walkable ? Kind.MOVE : Kind.MOVE_BLOCKED;
        }
        if (overFriendly || overEnemy) {
            return Kind.SELECT;
        }
        return Kind.DEFAULT;
    }

    /**
     * 把原版光标画到指针上。没有零售精灵时什么都不画，调用方继续用系统箭头。
     *
     * @param builder 界面绘制计划，不得为 {@code null}
     * @param assets 界面资源表，不得为 {@code null}
     * @param previous 上一逻辑帧，可为 {@code null}
     * @param current 当前逻辑帧，不得为 {@code null}
     * @param alpha 插值系数
     * @param camera 摄像机，不得为 {@code null}
     * @param scenario 当前场景，不得为 {@code null}
     * @param input 战术输入，不得为 {@code null}
     * @param windowWidth 窗口宽度
     * @param windowHeight 窗口高度
     * @param nowNanos 单调纳秒时间
     * @param cursorX 指针 X
     * @param cursorY 指针 Y
     * @param cursorInside 指针是否在窗口内
     */
    public static void contribute(
            DrawPlan.Builder builder,
            SceneAssets assets,
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            PlayableScenario scenario,
            TacticalInputController input,
            int windowWidth,
            int windowHeight,
            long nowNanos,
            float cursorX,
            float cursorY,
            boolean cursorInside) {
        Objects.requireNonNull(builder, "builder");
        Objects.requireNonNull(assets, "assets");
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(scenario, "scenario");
        Objects.requireNonNull(input, "input");
        if (!cursorInside || windowWidth <= 0 || windowHeight <= 0 || !available(assets)) {
            return;
        }
        ShpSprite sprite = assets.sprite(SPRITE_ID);
        Kind kind =
                resolve(
                        scenario,
                        input,
                        previous,
                        current,
                        alpha,
                        camera,
                        windowWidth,
                        windowHeight,
                        cursorX,
                        cursorY);
        int frame = kind.frameAt(nowNanos, sprite.frameCount());
        int hotX = Kind.hotspotPixel(kind.hotspotX, sprite.width(frame));
        int hotY = Kind.hotspotPixel(kind.hotspotY, sprite.height(frame));
        builder.addSprite(
                new SpriteDraw(
                        SPRITE_ID,
                        frame,
                        cursorX - hotX,
                        cursorY - hotY,
                        CURSOR_Z,
                        PALETTE_ID,
                        SpriteDraw.NO_FACTION_COLOR,
                        cursorY,
                        BlendMode.ALPHA,
                        1.0f,
                        RgbTint.NEUTRAL,
                        1.0f));
    }

    private static Kind resolve(
            PlayableScenario scenario,
            TacticalInputController input,
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            int windowWidth,
            int windowHeight,
            float cursorX,
            float cursorY) {
        int edgeX = 0;
        int edgeY = 0;
        int margin = CameraController.DEFAULT_EDGE_MARGIN_PIXELS;
        if (cursorX <= margin) {
            edgeX = -1;
        } else if (cursorX >= windowWidth - margin) {
            edgeX = 1;
        }
        if (cursorY <= margin) {
            edgeY = -1;
        } else if (cursorY >= windowHeight - margin) {
            edgeY = 1;
        }
        int localPlayerId = scenario.localPlayerId();
        Rules rules = scenario.rules();
        boolean ordering =
                input.commandMode() == TacticalInputController.CommandMode.NORMAL
                        && hasMovable(input, current, localPlayerId, rules);
        OptionalInt hit = pick(scenario, previous, current, alpha, camera, cursorX, cursorY);
        boolean overEnemy = false;
        boolean overFriendly = false;
        boolean overRepairable = false;
        boolean overSellable = false;
        if (hit.isPresent()) {
            EntityView target = current.entity(hit.getAsInt());
            boolean structure = isStructure(rules, target.typeId());
            if (target.ownerId() == localPlayerId) {
                overFriendly = true;
                overSellable = structure;
                overRepairable = structure && target.health() < target.maxHealth();
            } else {
                overEnemy = true;
            }
        }
        boolean walkable = walkableCell(scenario, current, camera, cursorX, cursorY);
        return choose(
                input.commandMode(),
                edgeX,
                edgeY,
                ordering,
                overEnemy,
                overFriendly,
                overRepairable,
                overSellable,
                walkable);
    }

    private static OptionalInt pick(
            PlayableScenario scenario,
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            float cursorX,
            float cursorY) {
        Rules rules = scenario.rules();
        FogRenderOptions fog =
                FogRenderOptions.forPlayer(
                        scenario.localPlayerId(), typeId -> isStructure(rules, typeId));
        return IsoScenePicker.pickEntity(
                previous,
                current,
                alpha,
                camera,
                scenario.sceneBinding(),
                scenario.worldAssets(),
                scenario.terrainAppearance(),
                fog,
                cursorX,
                cursorY);
    }

    private static boolean walkableCell(
            PlayableScenario scenario,
            WorldView current,
            Camera camera,
            float cursorX,
            float cursorY) {
        var picked =
                IsoScenePicker.pickCell(
                        camera, current.map(), scenario.terrainAppearance(), cursorX, cursorY);
        if (picked.isEmpty()) {
            return false;
        }
        MapView map = current.map();
        int cellX = picked.get().cellX();
        int cellY = picked.get().cellY();
        if (!map.inBounds(cellX, cellY)) {
            return false;
        }
        return GridGameMap.isWalkableTerrain(map.terrainId(cellX, cellY));
    }

    private static boolean hasMovable(
            TacticalInputController input, WorldView current, int localPlayerId, Rules rules) {
        List<Integer> owned = input.selection().selectedOwnedIds(current, localPlayerId);
        for (int i = 0; i < owned.size(); i++) {
            if (!isStructure(rules, current.entity(owned.get(i)).typeId())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isStructure(Rules rules, int typeId) {
        return rules.hasUnit(typeId) && rules.unit(typeId).isStructure();
    }

    private static Kind scrollKind(int edgeX, int edgeY) {
        if (edgeY < 0 && edgeX == 0) {
            return Kind.SCROLL_N;
        }
        if (edgeY < 0) {
            return edgeX > 0 ? Kind.SCROLL_NE : Kind.SCROLL_NW;
        }
        if (edgeY > 0 && edgeX == 0) {
            return Kind.SCROLL_S;
        }
        if (edgeY > 0) {
            return edgeX > 0 ? Kind.SCROLL_SE : Kind.SCROLL_SW;
        }
        return edgeX > 0 ? Kind.SCROLL_E : Kind.SCROLL_W;
    }
}
