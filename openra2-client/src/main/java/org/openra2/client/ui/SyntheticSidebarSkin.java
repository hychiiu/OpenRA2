package org.openra2.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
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

    private static final int INTERACTIVE_MIN_HEIGHT = 260;
    private static final int ACTION_HEIGHT = 16;
    private static final int TAB_WIDTH = 35;
    private static final int TAB_HEIGHT = 16;
    private static final int ROW_STEP = 18;
    private static final int BOTTOM_SCROLL_HEIGHT = 18;

    /** 构造皮肤。 */
    public SyntheticSidebarSkin() {}

    @Override
    public int width() {
        return SyntheticUiAssets.SIDEBAR_WIDTH;
    }

    @Override
    public float preferredScale(int viewportWidth, int viewportHeight) {
        if (viewportWidth >= 480 && viewportHeight >= 300) {
            return 1.0f;
        }
        float scale = Math.min(viewportWidth / 480.0f, viewportHeight / 300.0f);
        if (scale < 0.4f) {
            return 0.4f;
        }
        return scale > 1.0f ? 1.0f : scale;
    }

    @Override
    public Optional<RadarRect> radarRect(int left, int height) {
        if (height < 400) {
            return Optional.empty();
        }
        return Optional.of(
                new RadarRect(
                        left + 8,
                        Math.max(8, barTop(height) - 104),
                        RadarMinimapAssets.DEFAULT_WIDTH,
                        RadarMinimapAssets.DEFAULT_HEIGHT));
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
    public void paint(
            DrawPlan.Builder builder,
            int left,
            int height,
            SidebarSnapshot snapshot,
            SidebarState state,
            Rules rules) {
        Objects.requireNonNull(state, "state");
        paint(builder, left, height, snapshot);
        if (rules == null || height < INTERACTIVE_MIN_HEIGHT) {
            return;
        }
        int barTop = barTop(height);
        drawPanel(builder, left + 1, barTop - 4, width() - 2, height - barTop + 3);
        int repairX = left + 8;
        int sellX = left + 80;
        drawHighlightBox(builder, repairX, barTop, 68, ACTION_HEIGHT, state.isRepairMode());
        drawText(builder, repairX + 4, barTop + 4, state.isRepairMode() ? "REP ON" : "REPAIR");
        drawHighlightBox(builder, sellX, barTop, 72, ACTION_HEIGHT, state.isSellMode());
        drawText(builder, sellX + 4, barTop + 4, state.isSellMode() ? "SELL ON" : "SELL");

        int tabsY = barTop + 20;
        SidebarTab[] tabs = SidebarTab.values();
        for (int i = 0; i < tabs.length; i++) {
            int tx = left + 8 + i * (TAB_WIDTH + 1);
            boolean active = tabs[i] == state.activeTab();
            drawHighlightBox(builder, tx, tabsY, TAB_WIDTH, TAB_HEIGHT, active);
            drawText(builder, tx + 4, tabsY + 4, tabs[i].label());
        }

        List<Integer> visible = visibleTypes(height, snapshot, state, rules);
        int listTop = tabsY + 20;
        for (int i = 0; i < visible.size(); i++) {
            int typeId = visible.get(i);
            UnitRules unitRules = rules.unit(typeId);
            int rowY = listTop + i * ROW_STEP;
            boolean ready = snapshot.readyTypeIds().contains(typeId);
            boolean placing = state.placingTypeId() == typeId;
            drawHighlightBox(builder, left + 8, rowY, 144, ROW_STEP - 2, ready || placing);
            drawText(
                    builder,
                    left + 12,
                    rowY + 5,
                    formatSyntheticEntry(unitRules, snapshot, typeId, ready, placing));
        }

        int scrollY = height - BOTTOM_SCROLL_HEIGHT - 2;
        drawHighlightBox(builder, left + 8, scrollY, 68, 14, false);
        drawText(builder, left + 28, scrollY + 4, "UP");
        drawHighlightBox(builder, left + 80, scrollY, 72, 14, false);
        drawText(builder, left + 100, scrollY + 4, "DOWN");
    }

    @Override
    public Optional<SidebarHit> hitTest(
            int left,
            int height,
            SidebarSnapshot snapshot,
            SidebarState state,
            Rules rules,
            float screenX,
            float screenY) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(state, "state");
        if (rules == null
                || height < INTERACTIVE_MIN_HEIGHT
                || screenX < left
                || screenX >= left + width()
                || screenY < 0
                || screenY >= height) {
            return Optional.empty();
        }
        int barTop = barTop(height);
        if (inRect(screenX, screenY, left + 8, barTop, 68, ACTION_HEIGHT)) {
            return Optional.of(new SidebarHit.RepairButton());
        }
        if (inRect(screenX, screenY, left + 80, barTop, 72, ACTION_HEIGHT)) {
            return Optional.of(new SidebarHit.SellButton());
        }
        int tabsY = barTop + 20;
        for (int i = 0; i < SidebarTab.values().length; i++) {
            int tx = left + 8 + i * (TAB_WIDTH + 1);
            if (inRect(screenX, screenY, tx, tabsY, TAB_WIDTH, TAB_HEIGHT)) {
                return Optional.of(new SidebarHit.Tab(SidebarTab.fromIndex(i)));
            }
        }
        int scrollY = height - BOTTOM_SCROLL_HEIGHT - 2;
        if (inRect(screenX, screenY, left + 8, scrollY, 68, 14)) {
            return Optional.of(new SidebarHit.ScrollUp());
        }
        if (inRect(screenX, screenY, left + 80, scrollY, 72, 14)) {
            return Optional.of(new SidebarHit.ScrollDown());
        }
        List<Integer> visible = visibleTypes(height, snapshot, state, rules);
        int listTop = tabsY + 20;
        for (int i = 0; i < visible.size(); i++) {
            int rowY = listTop + i * ROW_STEP;
            if (inRect(screenX, screenY, left + 8, rowY, 144, ROW_STEP - 2)) {
                return Optional.of(new SidebarHit.Cameo(visible.get(i)));
            }
        }
        return Optional.empty();
    }

    @Override
    public int maxScrollRow(int height, SidebarSnapshot snapshot, SidebarState state, Rules rules) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(state, "state");
        if (rules == null || height < INTERACTIVE_MIN_HEIGHT) {
            return 0;
        }
        int rows = listRows(height);
        if (rows <= 0) {
            return 0;
        }
        List<Integer> all = buildableTypesForTab(snapshot, state.activeTab(), rules);
        int maxScroll = all.size() - rows;
        return maxScroll > 0 ? maxScroll : 0;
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

    private static int barTop(int height) {
        return Math.max(220, height - 168);
    }

    private static int listRows(int height) {
        int listTop = barTop(height) + 40;
        int listBottom = height - BOTTOM_SCROLL_HEIGHT - 4;
        int available = listBottom - listTop;
        return available > 0 ? available / ROW_STEP : 0;
    }

    private static List<Integer> visibleTypes(
            int height, SidebarSnapshot snapshot, SidebarState state, Rules rules) {
        int rows = listRows(height);
        if (rows <= 0) {
            return List.of();
        }
        List<Integer> all = buildableTypesForTab(snapshot, state.activeTab(), rules);
        int maxStart = Math.max(0, all.size() - rows);
        int start = state.scrollRow();
        if (start < 0) {
            start = 0;
        }
        if (start > maxStart) {
            start = maxStart;
        }
        int end = Math.min(all.size(), start + rows);
        return all.subList(start, end);
    }

    private static List<Integer> buildableTypesForTab(
            SidebarSnapshot snapshot, SidebarTab tab, Rules rules) {
        List<Integer> result = new ArrayList<>();
        int[] ids = rules.unitTypeIds();
        for (int i = 0; i < ids.length; i++) {
            int typeId = ids[i];
            UnitRules unitRules = rules.unit(typeId);
            if (SidebarTab.classify(unitRules) != tab) {
                continue;
            }
            if (unitRules.cost() > 0 || isQueuedOrReady(snapshot, typeId)) {
                result.add(typeId);
            }
        }
        return result;
    }

    private static boolean isQueuedOrReady(SidebarSnapshot snapshot, int typeId) {
        if (snapshot.readyTypeIds().contains(typeId)) {
            return true;
        }
        for (int i = 0; i < snapshot.queue().size(); i++) {
            if (snapshot.queue().get(i).typeId() == typeId) {
                return true;
            }
        }
        return false;
    }

    private static String formatSyntheticEntry(
            UnitRules unitRules,
            SidebarSnapshot snapshot,
            int typeId,
            boolean ready,
            boolean placing) {
        String name = unitRules.logicalId().toUpperCase(Locale.ROOT);
        if (name.length() > 8) {
            name = name.substring(0, 8);
        }
        if (placing) {
            return name + " PLACE";
        }
        if (ready) {
            return name + " READY";
        }
        int queuedTicks = -1;
        for (int i = 0; i < snapshot.queue().size(); i++) {
            SidebarSnapshot.QueueItem item = snapshot.queue().get(i);
            if (item.typeId() == typeId) {
                queuedTicks = item.remainingTicks();
                break;
            }
        }
        if (queuedTicks >= 0) {
            return name + " Q:" + queuedTicks;
        }
        return name + " " + unitRules.cost();
    }

    private void drawHighlightBox(
            DrawPlan.Builder builder, int x, int y, int width, int height, boolean active) {
        int pixelFrame =
                active ? SyntheticUiAssets.PIXEL_HEALTH_FILL : SyntheticUiAssets.PIXEL_BORDER;
        for (int px = x; px < x + width; px++) {
            addPixel(builder, px, y, pixelFrame, SyntheticUiAssets.UI_Z + 1);
            addPixel(builder, px, y + height - 1, pixelFrame, SyntheticUiAssets.UI_Z + 1);
        }
        for (int py = y; py < y + height; py++) {
            addPixel(builder, x, py, pixelFrame, SyntheticUiAssets.UI_Z + 1);
            addPixel(builder, x + width - 1, py, pixelFrame, SyntheticUiAssets.UI_Z + 1);
        }
    }

    private static boolean inRect(float x, float y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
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
