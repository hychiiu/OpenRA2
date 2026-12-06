package org.openra2.client.ui;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.DrawPlan;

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
        Objects.requireNonNull(skin, "skin");
        Objects.requireNonNull(cameosByType, "cameosByType");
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
     * 返回侧边栏左边缘的屏幕 X 坐标。
     *
     * @return 左边缘
     */
    public int sidebarLeft() {
        int left = width - skin.width();
        return left < 0 ? 0 : left;
    }

    @Override
    public void contribute(WorldView view, DrawPlan.Builder builder) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(builder, "builder");
        SidebarSnapshot snapshot =
                SidebarSnapshot.from(view, localPlayerId, selectedEntityId, cameosByType);
        skin.paint(builder, sidebarLeft(), height, snapshot);
    }

    @Override
    public void contributeMenu(DrawPlan.Builder builder) {
        Objects.requireNonNull(builder, "builder");
        skin.paintMenu(builder, width, height);
    }
}
