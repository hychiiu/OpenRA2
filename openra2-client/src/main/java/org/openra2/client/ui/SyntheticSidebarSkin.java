package org.openra2.client.ui;

import java.util.List;
import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;

/**
 * 用合成面板、5×7 点阵字和图标绘制侧边栏，供没有原版界面资源时使用。
 *
 * <p>布局与文案与早期演示侧边栏保持一致，以便既有测试继续核对 {@code CREDITS}/{@code POWER} 等文字。带原版资源的验收不得使用本皮肤冒充官方界面。
 */
public final class SyntheticSidebarSkin implements SidebarSkin {

    /** 共享实例。 */
    public static final SyntheticSidebarSkin INSTANCE = new SyntheticSidebarSkin();

    /** 构造皮肤。 */
    public SyntheticSidebarSkin() {}

    @Override
    public int width() {
        return SyntheticUiAssets.SIDEBAR_WIDTH;
    }

    @Override
    public void paint(DrawPlan.Builder builder, int left, int height, SidebarSnapshot snapshot) {
        Objects.requireNonNull(builder, "builder");
        Objects.requireNonNull(snapshot, "snapshot");
        int panelWidth = width();
        drawPanel(builder, left, 0, panelWidth, height);
        int textX = left + 12;
        int y = 8;
        drawIcon(builder, textX, y, SyntheticUiAssets.ICON_CREDITS);
        drawText(builder, textX + 14, y + 2, "CREDITS");
        y += 14;
        if (snapshot.economyPresent()) {
            drawText(builder, textX, y, Integer.toString(snapshot.credits()));
            y += 16;
            drawIcon(builder, textX, y, SyntheticUiAssets.ICON_POWER);
            drawText(builder, textX + 14, y + 2, "POWER");
            y += 14;
            drawText(builder, textX, y, snapshot.powerSupplied() + "/" + snapshot.powerConsumed());
            y += 16;
            drawIcon(builder, textX, y, SyntheticUiAssets.ICON_QUEUE);
            drawText(builder, textX + 14, y + 2, "QUEUE");
            y += 14;
            List<SidebarSnapshot.QueueItem> queue = snapshot.queue();
            if (queue.isEmpty()) {
                drawText(builder, textX, y, "NONE");
                y += 12;
            } else {
                int shown = Math.min(queue.size(), 6);
                for (int i = 0; i < shown; i++) {
                    SidebarSnapshot.QueueItem job = queue.get(i);
                    drawText(builder, textX, y, "T" + job.typeId() + " " + job.remainingTicks());
                    y += 10;
                }
            }
            y += 8;
            drawIcon(builder, textX, y, SyntheticUiAssets.ICON_QUEUE);
            drawText(builder, textX + 14, y + 2, "READY");
            y += 14;
            List<Integer> ready = snapshot.readyTypeIds();
            if (ready.isEmpty()) {
                drawText(builder, textX, y, "NONE");
                y += 12;
            } else {
                int shown = Math.min(ready.size(), 6);
                for (int i = 0; i < shown; i++) {
                    drawText(builder, textX, y, "T" + ready.get(i));
                    y += 10;
                }
            }
        }
        y += 8;
        if (snapshot.mission().isPresent()) {
            SidebarSnapshot.MissionSummary mission = snapshot.mission().orElseThrow();
            drawIcon(builder, textX, y, SyntheticUiAssets.ICON_QUEUE);
            drawText(builder, textX + 14, y + 2, "MISSION");
            y += 14;
            drawText(builder, textX, y, mission.statusName().replace('_', ' '));
            y += 12;
            drawText(builder, textX, y, mission.firstObjectiveDone() ? "DONE" : "OPEN");
            y += 12;
        }
        if (snapshot.selected().isPresent()) {
            SidebarSnapshot.SelectedUnit selected = snapshot.selected().orElseThrow();
            drawIcon(builder, textX, y, SyntheticUiAssets.ICON_HEALTH);
            drawText(builder, textX + 14, y + 2, "UNIT " + selected.entityId());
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
    public void paintMenu(DrawPlan.Builder builder, int width, int height) {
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
    private void add(DrawPlan.Builder builder, AssetId sprite, int frame, int x, int y, int z) {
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
