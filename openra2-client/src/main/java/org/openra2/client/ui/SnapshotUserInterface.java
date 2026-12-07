package org.openra2.client.ui;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;

/**
 * 只根据只读 {@link WorldView} 和客户端本地选中状态，把侧边栏与菜单追加到绘制计划的界面实现。
 *
 * <p>绘制委托给 {@link SidebarSkin}：没有原版资源时使用合成皮肤；加载了盟军侧边栏与生产图标后使用原版皮肤。界面全部由调色盘精灵构成，不使用 JavaFX。
 */
public final class SnapshotUserInterface implements UserInterface {

    private int width;
    private int height;
    private final int localPlayerId;
    private final SidebarSkin skin;
    private final Map<Integer, AssetId> cameosByType;
    private final Rules rules;
    private final SidebarState sidebarState;
    private int selectedEntityId;

    /**
     * 使用合成侧边栏皮肤构造界面。
     *
     * @param width 视口宽度，必须为正
     * @param height 视口高度，必须为正
     * @param localPlayerId 本地玩家标识，必须非负
     * @param selectedEntityId 初始选中实体，未选中时为 {@link org.openra2.client.app.InputContext#NO_TARGET}
     * @throws IllegalArgumentException 若尺寸非正或玩家标识为负
     */
    public SnapshotUserInterface(int width, int height, int localPlayerId, int selectedEntityId) {
        this(
                width,
                height,
                localPlayerId,
                selectedEntityId,
                SyntheticSidebarSkin.INSTANCE,
                Map.of());
    }

    /**
     * 使用指定皮肤与生产图标表构造界面。
     *
     * @param width 视口宽度，必须为正
     * @param height 视口高度，必须为正
     * @param localPlayerId 本地玩家标识，必须非负
     * @param selectedEntityId 初始选中实体，未选中时为负数
     * @param skin 侧边栏皮肤，不得为 {@code null}
     * @param cameosByType 类型标识到生产图标精灵的映射，不得为 {@code null}
     * @throws NullPointerException 若皮肤或图标表为 {@code null}
     * @throws IllegalArgumentException 若尺寸非正或玩家标识为负
     */
    public SnapshotUserInterface(
            int width,
            int height,
            int localPlayerId,
            int selectedEntityId,
            SidebarSkin skin,
            Map<Integer, AssetId> cameosByType) {
        this(
                width,
                height,
                localPlayerId,
                selectedEntityId,
                skin,
                cameosByType,
                null,
                new SidebarState());
    }

    /**
     * 使用指定皮肤、生产图标表、可选规则表与共享本地侧边栏状态构造界面。
     *
     * @param width 视口宽度，必须为正
     * @param height 视口高度，必须为正
     * @param localPlayerId 本地玩家标识，必须非负
     * @param selectedEntityId 初始选中实体，未选中时为负数
     * @param skin 侧边栏皮肤，不得为 {@code null}
     * @param cameosByType 类型标识到生产图标精灵的映射，不得为 {@code null}
     * @param rules 可选规则表，用于分栏页签筛选可建造项目
     * @param sidebarState 本地侧边栏状态，不得为 {@code null}
     * @throws NullPointerException 若皮肤、图标表或侧边栏状态为 {@code null}
     * @throws IllegalArgumentException 若尺寸非正或玩家标识为负
     */
    public SnapshotUserInterface(
            int width,
            int height,
            int localPlayerId,
            int selectedEntityId,
            SidebarSkin skin,
            Map<Integer, AssetId> cameosByType,
            Rules rules,
            SidebarState sidebarState) {
        Objects.requireNonNull(skin, "skin");
        Objects.requireNonNull(cameosByType, "cameosByType");
        Objects.requireNonNull(sidebarState, "sidebarState");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("视口尺寸必须为正: " + width + "x" + height);
        }
        if (localPlayerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + localPlayerId);
        }
        this.width = width;
        this.height = height;
        this.localPlayerId = localPlayerId;
        this.selectedEntityId = selectedEntityId;
        this.skin = skin;
        this.rules = rules;
        this.sidebarState = sidebarState;
        LinkedHashMap<Integer, AssetId> copy = new LinkedHashMap<>();
        for (Map.Entry<Integer, AssetId> entry : cameosByType.entrySet()) {
            copy.put(
                    Objects.requireNonNull(entry.getKey(), "typeId"),
                    Objects.requireNonNull(entry.getValue(), "cameo"));
        }
        this.cameosByType = Map.copyOf(copy);
    }

    /**
     * 返回视口宽度。
     *
     * @return 宽度
     */
    public int width() {
        return width;
    }

    /**
     * 返回视口高度。
     *
     * @return 高度
     */
    public int height() {
        return height;
    }

    /**
     * 返回本地玩家标识。
     *
     * @return 玩家标识
     */
    public int localPlayerId() {
        return localPlayerId;
    }

    /**
     * 返回当前选中的实体标识。
     *
     * @return 实体标识，未选中时为负数
     */
    public int selectedEntityId() {
        return selectedEntityId;
    }

    /**
     * 返回正在使用的侧边栏皮肤。
     *
     * @return 皮肤，永不为 {@code null}
     */
    public SidebarSkin skin() {
        return skin;
    }

    /**
     * 返回可选的规则表（缺失时为 {@code null}）。
     *
     * @return 规则表或 {@code null}
     */
    public Rules rules() {
        return rules;
    }

    /**
     * 返回本地侧边栏交互状态。
     *
     * @return 侧边栏状态，永不为 {@code null}
     */
    public SidebarState sidebarState() {
        return sidebarState;
    }

    /**
     * 按当前快照与皮肤布局对指定屏幕坐标执行侧边栏命中测试。
     *
     * @param view 世界只读快照，不得为 {@code null}
     * @param screenX 屏幕 X
     * @param screenY 屏幕 Y
     * @return 命中控件；未命中可交互区时为空
     * @throws NullPointerException 若 {@code view} 为 {@code null}
     */
    public Optional<SidebarHit> hitTest(WorldView view, float screenX, float screenY) {
        Objects.requireNonNull(view, "view");
        int left = sidebarLeft();
        if (screenX < left || screenX >= width || screenY < 0.0f || screenY >= height) {
            return Optional.empty();
        }
        SidebarSnapshot snapshot =
                SidebarSnapshot.from(view, localPlayerId, selectedEntityId, cameosByType);
        float scale = sidebarScale();
        if (scale == 1.0f) {
            return skin.hitTest(left, height, snapshot, sidebarState, rules, screenX, screenY);
        }
        float virtualX = (screenX - left) / scale;
        float virtualY = screenY / scale;
        return skin.hitTest(
                0, virtualSidebarHeight(), snapshot, sidebarState, rules, virtualX, virtualY);
    }

    /**
     * 计算当前激活页签在当前视口高度下的最大可滚动行数。
     *
     * @param view 世界只读快照，不得为 {@code null}
     * @return 最大滚动行数
     * @throws NullPointerException 若 {@code view} 为 {@code null}
     */
    public int maxScrollRow(WorldView view) {
        Objects.requireNonNull(view, "view");
        SidebarSnapshot snapshot =
                SidebarSnapshot.from(view, localPlayerId, selectedEntityId, cameosByType);
        return skin.maxScrollRow(virtualSidebarHeight(), snapshot, sidebarState, rules);
    }

    /**
     * 更新本地选中实体。选中不是模拟状态，不会写回快照。
     *
     * @param selectedEntityId 实体标识，未选中时可为负数
     */
    public void setSelectedEntityId(int selectedEntityId) {
        this.selectedEntityId = selectedEntityId;
    }

    /**
     * 更新窗口逻辑视口尺寸，使侧边栏在窗口缩放后继续紧贴右侧。
     *
     * @param newWidth 新的视口宽度（像素），必须为正
     * @param newHeight 新的视口高度（像素），必须为正
     * @throws IllegalArgumentException 若任一尺寸非正
     */
    public void resize(int newWidth, int newHeight) {
        if (newWidth <= 0 || newHeight <= 0) {
            throw new IllegalArgumentException("视口尺寸必须为正: " + newWidth + "x" + newHeight);
        }
        this.width = newWidth;
        this.height = newHeight;
    }

    /**
     * 返回当前窗口尺寸下侧边栏应用的缩放比例（位于 {@code (0, 1]}）。
     *
     * @return 侧边栏缩放倍数
     */
    public float sidebarScale() {
        float scale = skin.preferredScale(width, height);
        return Float.isFinite(scale) && scale > 0.0f ? scale : 1.0f;
    }

    /**
     * 返回缩放后侧边栏实际占用的屏幕宽度（像素）。
     *
     * @return 屏幕宽度，恒为正
     */
    public int scaledSidebarWidth() {
        float scale = sidebarScale();
        if (scale == 1.0f) {
            return skin.width();
        }
        return Math.max(1, Math.round(skin.width() * scale));
    }

    /**
     * 返回侧边栏在虚拟未缩放坐标系下的可用高度。
     *
     * @return 虚拟高度，恒为正
     */
    public int virtualSidebarHeight() {
        float scale = sidebarScale();
        if (scale == 1.0f) {
            return height;
        }
        return Math.max(1, Math.round(height / scale));
    }

    /**
     * 返回缩放与定位后侧边栏内置雷达小地图的屏幕热区矩形；当前高度不足以显示雷达时返回空。
     *
     * @return 雷达屏幕热区矩形，不可用时为空
     */
    public Optional<SidebarSkin.RadarRect> radarRect() {
        float scale = sidebarScale();
        int left = sidebarLeft();
        if (scale == 1.0f) {
            return skin.radarRect(left, height);
        }
        return skin.radarRect(0, virtualSidebarHeight())
                .map(
                        r ->
                                new SidebarSkin.RadarRect(
                                        left + Math.round(r.x() * scale),
                                        Math.round(r.y() * scale),
                                        Math.max(1, Math.round(r.width() * scale)),
                                        Math.max(1, Math.round(r.height() * scale))));
    }

    /**
     * 返回侧边栏左边缘的屏幕 X 坐标。
     *
     * @return 左边缘
     */
    public int sidebarLeft() {
        int left = width - scaledSidebarWidth();
        return left < 0 ? 0 : left;
    }

    @Override
    public void contribute(WorldView view, DrawPlan.Builder builder) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(builder, "builder");
        SidebarSnapshot snapshot =
                SidebarSnapshot.from(view, localPlayerId, selectedEntityId, cameosByType);
        float scale = sidebarScale();
        int left = sidebarLeft();
        if (scale == 1.0f) {
            skin.paint(builder, left, height, snapshot, sidebarState, rules);
            return;
        }
        DrawPlan.Builder local = DrawPlan.builder();
        skin.paint(local, 0, virtualSidebarHeight(), snapshot, sidebarState, rules);
        DrawPlan virtualPlan = local.build();
        for (int i = 0; i < virtualPlan.spriteCount(); i++) {
            SpriteDraw draw = virtualPlan.sprites().get(i);
            builder.addSprite(
                    draw.withScreenAndScale(
                            left + draw.screenX() * scale,
                            draw.screenY() * scale,
                            draw.scale() * scale));
        }
    }

    @Override
    public void contributeMenu(DrawPlan.Builder builder) {
        Objects.requireNonNull(builder, "builder");
        skin.paintMenu(builder, width, height);
    }
}
