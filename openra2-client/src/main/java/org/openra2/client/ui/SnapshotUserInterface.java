package org.openra2.client.ui;

import java.util.Objects;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.MissionView;
import org.openra2.core.api.PlacementQueueView;
import org.openra2.core.api.PlayerEconomyView;
import org.openra2.core.api.ProductionJobView;
import org.openra2.core.api.ProductionQueueView;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;

/**
 * 只根据只读 {@link WorldView} 和客户端本地选中状态，把侧边栏与菜单追加到绘制计划的界面实现。
 *
 * <p>界面全部由调色盘精灵构成，不使用 JavaFX，也不把调试文字层当作正式侧边栏。电力供应与消耗按快照原样画出；当前模拟尚未建模电力时，快照值为 0。
 */
public final class SnapshotUserInterface implements UserInterface {

    private final int width;
    private final int height;
    private final int localPlayerId;
    private int selectedEntityId;

    /**
     * 构造界面。
     *
     * @param width 视口宽度，必须为正
     * @param height 视口高度，必须为正
     * @param localPlayerId 本地玩家标识，必须非负
     * @param selectedEntityId 初始选中实体，未选中时为 {@link org.openra2.client.app.InputContext#NO_TARGET}
     * @throws IllegalArgumentException 若尺寸非正或玩家标识为负
     */
    public SnapshotUserInterface(int width, int height, int localPlayerId, int selectedEntityId) {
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
     * 更新本地选中实体。选中不是模拟状态，不会写回快照。
     *
     * @param selectedEntityId 实体标识，未选中时可为负数
     */
    public void setSelectedEntityId(int selectedEntityId) {
        this.selectedEntityId = selectedEntityId;
    }

    /**
     * 返回侧边栏左边缘的屏幕 X 坐标。
     *
     * @return 左边缘
     */
    public int sidebarLeft() {
        return Math.max(0, width - SyntheticUiAssets.SIDEBAR_WIDTH);
    }

    @Override
    public void contribute(WorldView view, DrawPlan.Builder builder) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(builder, "builder");
        int left = sidebarLeft();
        drawPanel(builder, left, 0, width - left, height);
        int textX = left + 12;
        int y = 8;
        drawIcon(builder, textX, y, SyntheticUiAssets.ICON_CREDITS);
        drawText(builder, textX + 14, y + 2, "CREDITS");
        y += 14;
        if (localPlayerId < view.playerCount()) {
            PlayerEconomyView economy = view.economy(localPlayerId);
            drawText(builder, textX, y, Integer.toString(economy.resources()));
            y += 16;
            drawIcon(builder, textX, y, SyntheticUiAssets.ICON_POWER);
            drawText(builder, textX + 14, y + 2, "POWER");
            y += 14;
            drawText(builder, textX, y, economy.powerSupplied() + "/" + economy.powerConsumed());
            y += 16;
            drawIcon(builder, textX, y, SyntheticUiAssets.ICON_QUEUE);
            drawText(builder, textX + 14, y + 2, "QUEUE");
            y += 14;
            ProductionQueueView queue = view.production(localPlayerId);
            if (queue.size() == 0) {
                drawText(builder, textX, y, "NONE");
                y += 12;
            } else {
                int shown = Math.min(queue.size(), 6);
                for (int i = 0; i < shown; i++) {
                    ProductionJobView job = queue.job(i);
                    drawText(builder, textX, y, "T" + job.typeId() + " " + job.remainingTicks());
                    y += 10;
                }
            }
            y += 8;
            drawIcon(builder, textX, y, SyntheticUiAssets.ICON_QUEUE);
            drawText(builder, textX + 14, y + 2, "READY");
            y += 14;
            PlacementQueueView ready = view.placement(localPlayerId);
            if (ready.size() == 0) {
                drawText(builder, textX, y, "NONE");
                y += 12;
            } else {
                int shown = Math.min(ready.size(), 6);
                for (int i = 0; i < shown; i++) {
                    drawText(builder, textX, y, "T" + ready.typeId(i));
                    y += 10;
                }
            }
        }
        y += 8;
        MissionView mission = view.mission();
        if (mission.present()) {
            drawIcon(builder, textX, y, SyntheticUiAssets.ICON_QUEUE);
            drawText(builder, textX + 14, y + 2, "MISSION");
            y += 14;
            drawText(builder, textX, y, mission.status().name().replace('_', ' '));
            y += 12;
            if (mission.objectiveCount() > 0) {
                drawText(builder, textX, y, mission.objective(0).satisfied() ? "DONE" : "OPEN");
                y += 12;
            }
        }
        EntityView selected = findSelected(view);
        if (selected != null) {
            drawIcon(builder, textX, y, SyntheticUiAssets.ICON_HEALTH);
            drawText(builder, textX + 14, y + 2, "UNIT " + selected.id());
            y += 14;
            drawText(builder, textX, y, "HP " + selected.health() + "/" + selected.maxHealth());
            y += 12;
            drawText(
                    builder,
                    textX,
                    y,
                    selected.footprintWidth() + "X" + selected.footprintHeight());
            y += 12;
            drawHealthBar(builder, textX, y, selected.health(), selected.maxHealth());
        }
    }

    @Override
    public void contributeMenu(DrawPlan.Builder builder) {
        Objects.requireNonNull(builder, "builder");
        drawPanel(builder, 0, 0, width, height);
        String title = "OPENRA2";
        int titleWidth = title.length() * SyntheticUiAssets.FONT_ADVANCE;
        int titleX = Math.max(8, (width - titleWidth) / 2);
        int titleY = Math.max(8, height / 2 - 16);
        drawText(builder, titleX, titleY, title);
        drawText(builder, titleX, titleY + 14, "MENU");
    }

    /**
     * 在快照中查找当前选中的实体。
     *
     * @param view 快照
     * @return 实体；未选中或不存在时为 {@code null}
     */
    private EntityView findSelected(WorldView view) {
        if (selectedEntityId < 0) {
            return null;
        }
        int[] ids = view.entityIds();
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == selectedEntityId) {
                return view.entity(selectedEntityId);
            }
        }
        return null;
    }

    /**
     * 用面板图块铺满矩形，并画一像素宽的边框。
     *
     * @param builder 构建器
     * @param left 左
     * @param top 上
     * @param panelWidth 宽
     * @param panelHeight 高
     */
    private void drawPanel(
            DrawPlan.Builder builder, int left, int top, int panelWidth, int panelHeight) {
        for (int y = top; y < top + panelHeight; y += SyntheticUiAssets.PANEL_SIZE) {
            for (int x = left; x < left + panelWidth; x += SyntheticUiAssets.PANEL_SIZE) {
                add(
                        builder,
                        SyntheticUiAssets.PANEL_ID,
                        SyntheticUiAssets.PANEL_FILL_FRAME,
                        x,
                        y,
                        SyntheticUiAssets.UI_Z);
            }
        }
        for (int x = left; x < left + panelWidth; x++) {
            addPixel(builder, x, top, SyntheticUiAssets.PIXEL_BORDER, SyntheticUiAssets.UI_Z + 1);
            addPixel(
                    builder,
                    x,
                    top + panelHeight - 1,
                    SyntheticUiAssets.PIXEL_BORDER,
                    SyntheticUiAssets.UI_Z + 1);
        }
        for (int y = top; y < top + panelHeight; y++) {
            addPixel(builder, left, y, SyntheticUiAssets.PIXEL_BORDER, SyntheticUiAssets.UI_Z + 1);
            addPixel(
                    builder,
                    left + panelWidth - 1,
                    y,
                    SyntheticUiAssets.PIXEL_BORDER,
                    SyntheticUiAssets.UI_Z + 1);
        }
    }

    /**
     * 把一行大写点阵文字追加到计划中。
     *
     * @param builder 构建器
     * @param x 左上 X
     * @param y 左上 Y
     * @param text 文本，不得为 {@code null}
     */
    private void drawText(DrawPlan.Builder builder, int x, int y, String text) {
        int cursor = x;
        for (int i = 0; i < text.length(); i++) {
            int frame = SyntheticUiAssets.fontFrame(text.charAt(i));
            if (frame >= 0) {
                add(
                        builder,
                        SyntheticUiAssets.FONT_ID,
                        frame,
                        cursor,
                        y,
                        SyntheticUiAssets.UI_Z + 2);
            }
            cursor += SyntheticUiAssets.FONT_ADVANCE;
        }
    }

    /**
     * 画一个图标。
     *
     * @param builder 构建器
     * @param x 左上 X
     * @param y 左上 Y
     * @param frame 图标帧
     */
    private void drawIcon(DrawPlan.Builder builder, int x, int y, int frame) {
        add(builder, SyntheticUiAssets.ICON_ID, frame, x, y, SyntheticUiAssets.UI_Z + 2);
    }

    /**
     * 按当前生命值与上限画出生命条。
     *
     * @param builder 构建器
     * @param x 左
     * @param y 上
     * @param health 当前生命值
     * @param maxHealth 上限
     */
    private void drawHealthBar(DrawPlan.Builder builder, int x, int y, int health, int maxHealth) {
        int barWidth = 80;
        int barHeight = 6;
        int filled = 0;
        if (maxHealth > 0 && health > 0) {
            filled = (barWidth * health) / maxHealth;
            if (filled > barWidth) {
                filled = barWidth;
            }
        }
        for (int row = 0; row < barHeight; row++) {
            for (int column = 0; column < barWidth; column++) {
                int frame =
                        column < filled
                                ? SyntheticUiAssets.PIXEL_HEALTH_FILL
                                : SyntheticUiAssets.PIXEL_HEALTH_BACK;
                addPixel(builder, x + column, y + row, frame, SyntheticUiAssets.UI_Z + 3);
            }
        }
    }

    /**
     * 追加一颗界面像素。
     *
     * @param builder 构建器
     * @param x X
     * @param y Y
     * @param frame 像素帧
     * @param z 深度
     */
    private void addPixel(DrawPlan.Builder builder, int x, int y, int frame, int z) {
        add(builder, SyntheticUiAssets.PIXEL_ID, frame, x, y, z);
    }

    /**
     * 追加一条界面精灵。
     *
     * @param builder 构建器
     * @param sprite 精灵
     * @param frame 帧
     * @param x 屏幕 X
     * @param y 屏幕 Y
     * @param z 深度
     */
    private void add(
            DrawPlan.Builder builder,
            org.openra2.core.api.AssetId sprite,
            int frame,
            int x,
            int y,
            int z) {
        builder.addSprite(
                new SpriteDraw(
                        sprite,
                        frame,
                        x,
                        y,
                        z,
                        SyntheticUiAssets.PALETTE_ID,
                        SpriteDraw.NO_FACTION_COLOR));
    }
}
