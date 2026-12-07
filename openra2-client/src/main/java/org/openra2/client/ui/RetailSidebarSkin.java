package org.openra2.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.fnt.FntFile;
import org.openra2.assets.fnt.FntGlyph;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.Rules;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;

/**
 * 用盟军原版侧边栏铬件、资金条字体、电力格和生产图标绘制右侧界面。
 *
 * <p>铬件与文字使用 {@code sidebar.pal}，生产图标与生产时钟使用对应调色盘。宽度固定为 168
 * 像素，按原尺寸叠画，不做缩放。布局与原版盟军侧边栏一致：资金条与顶部按钮、雷达、中段修理/出售/页签，再在 {@code Y=227} 起用 {@code side2}/{@code
 * side2b} 铺行，并以 {@code side3} 与 {@code addon} 收口，避免图标区与底栏之间露出战场背景。
 */
public final class RetailSidebarSkin implements SidebarSkin {

    /** 界面精灵的起始深度，保证画在世界层之上。 */
    public static final int UI_Z = 10_000;

    /** 原版界面主体（中段面板）的顶边。 */
    public static final int BODY_Y = 158;

    /** 生产图标网格的顶边。 */
    public static final int CAMEOS_Y = 227;

    private static final int CREDITS_Y = 0;
    private static final int MONEY_Y = 2;
    private static final int TOP_Y = 16;
    private static final int DIPLOMACY_X = 11;
    private static final int TOP_BUTTON_Y = 4;
    private static final int OPTIONS_X = 83;
    private static final int RADAR_Y = 48;
    private static final int REPAIR_X = 20;
    private static final int REPAIR_WIDTH = 56;
    private static final int SELL_X = 84;
    private static final int SELL_WIDTH = 56;
    private static final int MIDDLE_BUTTON_Y = 8;
    private static final int MIDDLE_BUTTON_HEIGHT = 26;
    private static final int TABS_X = 26;
    private static final int TABS_Y = 39;
    private static final int TAB_STEP = 29;
    private static final int TAB_HEIGHT = 26;
    private static final int CELL_X = 22;
    private static final int CELL_Y = 1;
    private static final int CAMEO_WIDTH = 60;
    private static final int CAMEO_HEIGHT = 48;
    private static final int COLUMN_WIDTH = 63;
    private static final int ROW_HEIGHT = 50;
    private static final int FOOTER = 33;
    private static final int SCROLL_Y_OFFSET = 7;
    private static final int SCROLL_DOWN_X = 39;
    private static final int SCROLL_UP_X = 85;
    private static final int SCROLL_WIDTH = 40;
    private static final int SCROLL_HEIGHT = 22;
    private static final int POWER_X = 5;
    private static final int POWER_STEP = 3;
    private static final int COLUMNS = 2;
    private static final int TAB_FRAME_IDLE = 0;
    private static final int TAB_FRAME_ACTIVE = 1;
    private static final int CLOCK_FIRST_VISIBLE_FRAME = 1;

    private final FntFile creditsFont;
    private final FntFile labelFont;
    private final Map<Integer, AssetId> cameosByType;
    private final java.util.Set<AssetId> availableSprites;
    private final Map<Integer, Integer> productionTicksByType;
    private final int clockFrameCount;

    /**
     * 用已解析的字体和类型图标表构造皮肤，不叠画生产时钟。
     *
     * @param creditsFont 资金条字体（{@code grad6fnt}），不得为 {@code null}
     * @param labelFont 说明文字字体；没有时为 {@code null}
     * @param cameosByType 类型到图标精灵的映射，不得为 {@code null}
     * @param availableSprites 已注册的界面精灵，不得为 {@code null}
     * @throws NullPointerException 若资金字体、图标表或精灵集合为 {@code null}
     */
    public RetailSidebarSkin(
            FntFile creditsFont,
            FntFile labelFont,
            Map<Integer, AssetId> cameosByType,
            java.util.Set<AssetId> availableSprites) {
        this(creditsFont, labelFont, cameosByType, availableSprites, Map.of(), 0);
    }

    /**
     * 用已解析的字体、类型图标表和生产总帧数构造皮肤。
     *
     * @param creditsFont 资金条字体（{@code grad6fnt}），不得为 {@code null}
     * @param labelFont 说明文字字体；没有时为 {@code null}
     * @param cameosByType 类型到图标精灵的映射，不得为 {@code null}
     * @param availableSprites 已注册的界面精灵，不得为 {@code null}
     * @param productionTicksByType 类型到生产总逻辑帧的映射，不得为 {@code null}
     * @param clockFrameCount 生产时钟帧数；资源缺失或非正时不画时钟
     * @throws NullPointerException 若资金字体、图标表、精灵集合或总帧表为 {@code null}
     */
    public RetailSidebarSkin(
            FntFile creditsFont,
            FntFile labelFont,
            Map<Integer, AssetId> cameosByType,
            java.util.Set<AssetId> availableSprites,
            Map<Integer, Integer> productionTicksByType,
            int clockFrameCount) {
        this.creditsFont = Objects.requireNonNull(creditsFont, "creditsFont");
        this.labelFont = labelFont;
        this.cameosByType = Map.copyOf(Objects.requireNonNull(cameosByType, "cameosByType"));
        this.availableSprites =
                java.util.Set.copyOf(Objects.requireNonNull(availableSprites, "availableSprites"));
        this.productionTicksByType =
                Map.copyOf(Objects.requireNonNull(productionTicksByType, "productionTicksByType"));
        this.clockFrameCount = clockFrameCount;
    }

    @Override
    public int width() {
        return RetailUiAssets.SIDEBAR_WIDTH;
    }

    @Override
    public float preferredScale(int viewportWidth, int viewportHeight) {
        if (viewportWidth >= 640 && viewportHeight >= 480) {
            return 1.0f;
        }
        float scale = Math.min(viewportWidth / 640.0f, viewportHeight / 480.0f);
        if (scale < 0.35f) {
            return 0.35f;
        }
        return scale > 1.0f ? 1.0f : scale;
    }

    @Override
    public Optional<RadarRect> radarRect(int left, int height) {
        if (height < BODY_Y) {
            return Optional.empty();
        }
        return Optional.of(
                new RadarRect(
                        left + 12,
                        RADAR_Y + 6,
                        RadarMinimapAssets.DEFAULT_WIDTH,
                        RadarMinimapAssets.DEFAULT_HEIGHT));
    }

    @Override
    public void paint(DrawPlan.Builder builder, int left, int height, SidebarSnapshot snapshot) {
        paint(builder, left, height, snapshot, new SidebarState(), null);
    }

    @Override
    public void paint(
            DrawPlan.Builder builder,
            int left,
            int height,
            SidebarSnapshot snapshot,
            SidebarState state,
            Rules rules) {
        Objects.requireNonNull(builder, "builder");
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(state, "state");
        int z = UI_Z;
        add(
                builder,
                RetailUiAssets.CREDITS_ID,
                0,
                left,
                CREDITS_Y,
                z,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        if (snapshot.economyPresent()) {
            paintCredits(builder, left, CREDITS_Y, snapshot.credits(), z + 2);
        }
        addOptional(
                builder,
                RetailUiAssets.TOP_ID,
                0,
                left,
                TOP_Y,
                z,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.DIPLOBTN_ID,
                0,
                left + DIPLOMACY_X,
                TOP_Y + TOP_BUTTON_Y,
                z + 1,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.OPTBTN_ID,
                0,
                left + OPTIONS_X,
                TOP_Y + TOP_BUTTON_Y,
                z + 1,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.RADAR_ID,
                0,
                left,
                RADAR_Y,
                z,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        add(
                builder,
                RetailUiAssets.SIDE1_ID,
                0,
                left,
                BODY_Y,
                z,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.REPAIR_ID,
                0,
                left + REPAIR_X,
                BODY_Y + MIDDLE_BUTTON_Y,
                z + 1,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        if (state.isRepairMode()) {
            paintLabel(builder, left + REPAIR_X + 6, BODY_Y + MIDDLE_BUTTON_Y + 4, "ON", z + 2);
        }
        addOptional(
                builder,
                RetailUiAssets.SELL_ID,
                0,
                left + SELL_X,
                BODY_Y + MIDDLE_BUTTON_Y,
                z + 1,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        if (state.isSellMode()) {
            paintLabel(builder, left + SELL_X + 6, BODY_Y + MIDDLE_BUTTON_Y + 4, "ON", z + 2);
        }
        paintTabs(builder, left, state.activeTab().index(), z + 1);
        paintCameoGrid(builder, left, height, snapshot, state, rules, z + 1);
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
        if (screenX < left || screenX >= left + width() || screenY < 0 || screenY >= height) {
            return Optional.empty();
        }
        if (inRect(
                screenX,
                screenY,
                left + REPAIR_X,
                BODY_Y + MIDDLE_BUTTON_Y,
                REPAIR_WIDTH,
                MIDDLE_BUTTON_HEIGHT)) {
            return Optional.of(new SidebarHit.RepairButton());
        }
        if (inRect(
                screenX,
                screenY,
                left + SELL_X,
                BODY_Y + MIDDLE_BUTTON_Y,
                SELL_WIDTH,
                MIDDLE_BUTTON_HEIGHT)) {
            return Optional.of(new SidebarHit.SellButton());
        }
        for (int i = 0; i < SidebarTab.values().length; i++) {
            int tabX = left + TABS_X + i * TAB_STEP;
            if (inRect(screenX, screenY, tabX, BODY_Y + TABS_Y, TAB_STEP, TAB_HEIGHT)) {
                return Optional.of(new SidebarHit.Tab(SidebarTab.fromIndex(i)));
            }
        }
        int rows = cameoRows(height);
        int gridBottom = CAMEOS_Y + rows * ROW_HEIGHT;
        if (inRect(
                screenX,
                screenY,
                left + SCROLL_DOWN_X,
                gridBottom + SCROLL_Y_OFFSET,
                SCROLL_WIDTH,
                SCROLL_HEIGHT)) {
            return Optional.of(new SidebarHit.ScrollDown());
        }
        if (inRect(
                screenX,
                screenY,
                left + SCROLL_UP_X,
                gridBottom + SCROLL_Y_OFFSET,
                SCROLL_WIDTH,
                SCROLL_HEIGHT)) {
            return Optional.of(new SidebarHit.ScrollUp());
        }
        List<VisibleCameo> visible = scrolledCameos(height, snapshot, state, rules);
        for (int i = 0; i < visible.size(); i++) {
            int col = i % COLUMNS;
            int row = i / COLUMNS;
            int x = left + CELL_X + col * COLUMN_WIDTH;
            int y = CAMEOS_Y + CELL_Y + row * ROW_HEIGHT;
            if (inRect(screenX, screenY, x, y, CAMEO_WIDTH, CAMEO_HEIGHT)) {
                return Optional.of(new SidebarHit.Cameo(visible.get(i).typeId()));
            }
        }
        return Optional.empty();
    }

    @Override
    public int maxScrollRow(int height, SidebarSnapshot snapshot, SidebarState state, Rules rules) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(state, "state");
        int rows = cameoRows(height);
        if (rows <= 0) {
            return 0;
        }
        List<VisibleCameo> all = allCameos(snapshot, state, rules);
        int totalRows = (all.size() + COLUMNS - 1) / COLUMNS;
        int maxScroll = totalRows - rows;
        return maxScroll > 0 ? maxScroll : 0;
    }

    @Override
    public void paintMenu(DrawPlan.Builder builder, int width, int height) {
        Objects.requireNonNull(builder, "builder");
        int left = width > this.width() ? width - this.width() : 0;
        add(
                builder,
                RetailUiAssets.CREDITS_ID,
                0,
                left,
                CREDITS_Y,
                UI_Z,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.TOP_ID,
                0,
                left,
                TOP_Y,
                UI_Z,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.RADAR_ID,
                0,
                left,
                RADAR_Y,
                UI_Z,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        add(
                builder,
                RetailUiAssets.SIDE1_ID,
                0,
                left,
                BODY_Y,
                UI_Z,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        if (labelFont != null) {
            paintLabel(builder, 16, height / 2 - 16, "OPENRA2", UI_Z + 2);
            paintLabel(builder, 16, height / 2, "MENU", UI_Z + 2);
        }
    }

    /**
     * 在中段面板上绘制四个页签，并高亮当前激活页签。
     *
     * @param builder 构建器
     * @param left 侧边栏左缘
     * @param activeIndex 当前激活页签下标
     * @param z 深度
     */
    private void paintTabs(DrawPlan.Builder builder, int left, int activeIndex, int z) {
        int x = left + TABS_X;
        int y = BODY_Y + TABS_Y;
        AssetId[] tabs =
                new AssetId[] {
                    RetailUiAssets.TAB00_ID,
                    RetailUiAssets.TAB01_ID,
                    RetailUiAssets.TAB02_ID,
                    RetailUiAssets.TAB03_ID
                };
        for (int i = 0; i < tabs.length; i++) {
            int frame = i == activeIndex ? TAB_FRAME_ACTIVE : TAB_FRAME_IDLE;
            addOptional(
                    builder,
                    tabs[i],
                    frame,
                    x + i * TAB_STEP,
                    y,
                    z,
                    RetailUiAssets.SIDEBAR_PALETTE_ID);
        }
    }

    /**
     * 在资金条上居中绘制数字。
     *
     * @param builder 构建器
     * @param left 侧边栏左缘
     * @param barY 资金条顶部
     * @param credits 资源数
     * @param z 深度
     */
    private void paintCredits(DrawPlan.Builder builder, int left, int barY, int credits, int z) {
        String text = Integer.toString(credits);
        int textWidth = measure(creditsFont, text);
        int x = left + (width() - textWidth) / 2;
        if (x < left) {
            x = left;
        }
        paintFont(
                builder,
                creditsFont,
                RetailUiAssets.CREDITS_FONT_ID,
                RetailUiAssets.SIDEBAR_PALETTE_ID,
                x,
                barY + MONEY_Y,
                text,
                z);
    }

    /**
     * 用说明字体绘制一行文字。
     *
     * @param builder 构建器
     * @param x 左
     * @param y 上
     * @param text 文本
     * @param z 深度
     */
    private void paintLabel(DrawPlan.Builder builder, int x, int y, String text, int z) {
        if (labelFont == null) {
            return;
        }
        paintFont(
                builder,
                labelFont,
                RetailUiAssets.LABEL_FONT_ID,
                RetailUiAssets.SIDEBAR_PALETTE_ID,
                x,
                y,
                text,
                z);
    }

    /**
     * 铺设图标行底板、收口铬件、滚动按钮、电力格与按当前页签和滚动偏移裁剪后的生产图标，并在进行中的任务上叠画时钟。
     *
     * @param builder 构建器
     * @param left 侧边栏左缘
     * @param height 画面高度
     * @param snapshot 状态
     * @param state 本地侧边栏状态
     * @param rules 可选规则表
     * @param z 深度
     */
    private void paintCameoGrid(
            DrawPlan.Builder builder,
            int left,
            int height,
            SidebarSnapshot snapshot,
            SidebarState state,
            Rules rules,
            int z) {
        int rows = cameoRows(height);
        List<VisibleCameo> icons = scrolledCameos(height, snapshot, state, rules);
        int usedRows = (icons.size() + COLUMNS - 1) / COLUMNS;
        for (int row = 0; row < rows; row++) {
            AssetId rowArt =
                    row < usedRows && hasSprite(RetailUiAssets.SIDE2_ID)
                            ? RetailUiAssets.SIDE2_ID
                            : (hasSprite(RetailUiAssets.SIDE2B_ID)
                                    ? RetailUiAssets.SIDE2B_ID
                                    : RetailUiAssets.SIDE2_ID);
            add(
                    builder,
                    rowArt,
                    0,
                    left,
                    CAMEOS_Y + row * ROW_HEIGHT,
                    z,
                    RetailUiAssets.SIDEBAR_PALETTE_ID);
        }
        int gridBottom = CAMEOS_Y + rows * ROW_HEIGHT;
        addOptional(
                builder,
                RetailUiAssets.SIDE3_ID,
                0,
                left,
                gridBottom,
                z,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.ADDON_ID,
                0,
                left,
                gridBottom,
                z + 1,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.SCROLL_DOWN_ID,
                0,
                left + SCROLL_DOWN_X,
                gridBottom + SCROLL_Y_OFFSET,
                z + 2,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.SCROLL_UP_ID,
                0,
                left + SCROLL_UP_X,
                gridBottom + SCROLL_Y_OFFSET,
                z + 2,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        if (snapshot.economyPresent() && rows > 0) {
            paintPowerPips(
                    builder,
                    left + POWER_X,
                    CAMEOS_Y,
                    gridBottom,
                    snapshot.powerSupplied(),
                    snapshot.powerConsumed(),
                    z + 3);
        }
        for (int i = 0; i < icons.size(); i++) {
            VisibleCameo icon = icons.get(i);
            int column = i % COLUMNS;
            int row = i / COLUMNS;
            int x = left + CELL_X + column * COLUMN_WIDTH;
            int y = CAMEOS_Y + CELL_Y + row * ROW_HEIGHT;
            add(builder, icon.sprite(), 0, x, y, z + 4, RetailUiAssets.CAMEO_PALETTE_ID);
            paintClock(builder, x, y, icon.typeId(), icon.remainingTicks(), z + 5);
            if (state.placingTypeId() == icon.typeId()) {
                paintLabel(builder, x + 4, y + 4, "PLACE", z + 6);
            } else if (snapshot.readyTypeIds().contains(icon.typeId())) {
                paintLabel(builder, x + 4, y + 4, "READY", z + 6);
            }
        }
    }

    /**
     * 在进行中的生产图标上叠画 {@code gclock2.shp}。第 0 帧全透明，第 1 帧盖满，随后随进度减少覆盖。
     *
     * @param builder 构建器
     * @param x 图标左
     * @param y 图标上
     * @param typeId 类型标识
     * @param remainingTicks 剩余逻辑帧；不在队列中为负
     * @param z 深度
     */
    private void paintClock(
            DrawPlan.Builder builder, int x, int y, int typeId, int remainingTicks, int z) {
        if (!hasSprite(RetailUiAssets.CLOCK_ID) || clockFrameCount < 2) {
            return;
        }
        if (remainingTicks <= 0) {
            return;
        }
        Integer totalBox = productionTicksByType.get(typeId);
        if (totalBox == null) {
            return;
        }
        int total = totalBox.intValue();
        if (total <= 0 || remainingTicks > total) {
            return;
        }
        int elapsed = total - remainingTicks;
        int last = clockFrameCount - 1;
        int frame =
                CLOCK_FIRST_VISIBLE_FRAME + (elapsed * (last - CLOCK_FIRST_VISIBLE_FRAME)) / total;
        if (frame < CLOCK_FIRST_VISIBLE_FRAME) {
            frame = CLOCK_FIRST_VISIBLE_FRAME;
        }
        if (frame > last) {
            frame = last;
        }
        add(builder, RetailUiAssets.CLOCK_ID, frame, x, y, z, RetailUiAssets.SIDEBAR_PALETTE_ID);
    }

    /**
     * 自下而上按 3 像素步长绘制电力格：供电为亮格，超载时改用耗电帧，其余为空槽。
     *
     * @param builder 构建器
     * @param x 左
     * @param top 区域顶
     * @param bottom 区域底
     * @param supplied 供电
     * @param consumed 耗电
     * @param z 深度
     */
    private void paintPowerPips(
            DrawPlan.Builder builder,
            int x,
            int top,
            int bottom,
            int supplied,
            int consumed,
            int z) {
        int count = (bottom - top) / POWER_STEP;
        if (count <= 0) {
            return;
        }
        int scale = supplied > consumed ? supplied : consumed;
        if (scale < 1) {
            scale = 1;
        }
        int supplyPips = (supplied * count) / scale;
        int demandPips = (consumed * count) / scale;
        boolean drain = supplied < consumed;
        for (int i = 0; i < count; i++) {
            int frame;
            if (i < supplyPips && !drain) {
                frame = 1;
            } else if (i < supplyPips) {
                frame = 3;
            } else {
                frame = 0;
            }
            if (i == demandPips && demandPips > 0 && demandPips < count) {
                frame = 2;
            }
            int y = bottom - (i + 1) * POWER_STEP;
            add(
                    builder,
                    RetailUiAssets.POWERP_ID,
                    frame,
                    x,
                    y,
                    z,
                    RetailUiAssets.SIDEBAR_PALETTE_ID);
        }
    }

    /** 计算当前窗口高度下侧边栏可容纳生产图标的行数。 */
    private static int cameoRows(int height) {
        int available = height - CAMEOS_Y - FOOTER;
        int rows = available / ROW_HEIGHT;
        return rows < 0 ? 0 : rows;
    }

    /** 根据滚动行偏移裁出当前页签可见区域内的图标切片。 */
    private List<VisibleCameo> scrolledCameos(
            int height, SidebarSnapshot snapshot, SidebarState state, Rules rules) {
        int rows = cameoRows(height);
        if (rows <= 0) {
            return List.of();
        }
        List<VisibleCameo> all = allCameos(snapshot, state, rules);
        int totalRows = (all.size() + COLUMNS - 1) / COLUMNS;
        int maxScroll = totalRows - rows;
        if (maxScroll < 0) {
            maxScroll = 0;
        }
        int startRow = state.scrollRow();
        if (startRow < 0) {
            startRow = 0;
        }
        if (startRow > maxScroll) {
            startRow = maxScroll;
        }
        int startIndex = startRow * COLUMNS;
        if (startIndex >= all.size()) {
            return List.of();
        }
        int endIndex = startIndex + rows * COLUMNS;
        if (endIndex > all.size()) {
            endIndex = all.size();
        }
        return all.subList(startIndex, endIndex);
    }

    /** 收集指定状态与可选规则下的全部候选图标：带规则时按当前页签筛选，无规则时退回快照可见序列。 */
    private List<VisibleCameo> allCameos(
            SidebarSnapshot snapshot, SidebarState state, Rules rules) {
        if (rules == null) {
            return visibleCameos(snapshot);
        }
        List<VisibleCameo> icons = new ArrayList<>();
        int[] unitIds = rules.unitTypeIds();
        SidebarTab activeTab = state.activeTab();
        for (int i = 0; i < unitIds.length; i++) {
            int typeId = unitIds[i];
            org.openra2.core.api.UnitRules unitRules = rules.unit(typeId);
            if (SidebarTab.classify(unitRules) != activeTab) {
                continue;
            }
            if (unitRules.cost() <= 0 && !isQueuedOrReady(snapshot, typeId)) {
                continue;
            }
            AssetId cameo = snapshot.cameoFor(typeId).orElse(cameosByType.get(typeId));
            if (cameo == null) {
                continue;
            }
            icons.add(new VisibleCameo(typeId, cameo, remainingTicksFor(snapshot, typeId)));
        }
        return icons;
    }

    /** 判断某类型是否正处于生产队列或已完成待放置队列中。 */
    private static boolean isQueuedOrReady(SidebarSnapshot snapshot, int typeId) {
        if (snapshot.readyTypeIds().contains(typeId)) {
            return true;
        }
        List<SidebarSnapshot.QueueItem> queue = snapshot.queue();
        for (int i = 0; i < queue.size(); i++) {
            if (queue.get(i).typeId() == typeId) {
                return true;
            }
        }
        return false;
    }

    /** 判断屏幕坐标是否在指定半开矩形框内。 */
    private static boolean inRect(float x, float y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    /**
     * 按队列、待放置、已有单位的顺序收集能找到图标的类型，并记下队列中的剩余帧数。
     *
     * @param snapshot 状态
     * @return 可见图标列表
     */
    private List<VisibleCameo> visibleCameos(SidebarSnapshot snapshot) {
        List<VisibleCameo> icons = new ArrayList<>();
        List<Integer> types = snapshot.displayedTypeIds();
        for (int i = 0; i < types.size(); i++) {
            int typeId = types.get(i);
            Optional<AssetId> fromSnapshot = snapshot.cameoFor(typeId);
            AssetId id = fromSnapshot.orElse(cameosByType.get(typeId));
            if (id == null) {
                continue;
            }
            boolean already = false;
            for (int n = 0; n < icons.size(); n++) {
                if (icons.get(n).sprite().equals(id)) {
                    already = true;
                    break;
                }
            }
            if (already) {
                continue;
            }
            icons.add(new VisibleCameo(typeId, id, remainingTicksFor(snapshot, typeId)));
        }
        return icons;
    }

    /**
     * 返回该类型在生产队列中的剩余帧数。
     *
     * @param snapshot 状态
     * @param typeId 类型标识
     * @return 剩余帧数；不在队列中为 {@code -1}
     */
    private static int remainingTicksFor(SidebarSnapshot snapshot, int typeId) {
        List<SidebarSnapshot.QueueItem> queue = snapshot.queue();
        for (int i = 0; i < queue.size(); i++) {
            SidebarSnapshot.QueueItem item = queue.get(i);
            if (item.typeId() == typeId) {
                return item.remainingTicks();
            }
        }
        return -1;
    }

    /**
     * 按字形宽度绘制一行文字。
     *
     * @param builder 构建器
     * @param font 字体
     * @param sprite 字体精灵
     * @param palette 调色盘
     * @param x 左
     * @param y 上
     * @param text 文本
     * @param z 深度
     */
    private void paintFont(
            DrawPlan.Builder builder,
            FntFile font,
            AssetId sprite,
            AssetId palette,
            int x,
            int y,
            String text,
            int z) {
        int cursor = x;
        for (int i = 0; i < text.length(); i++) {
            int code = text.charAt(i);
            if (font.hasGlyph(code)) {
                add(builder, sprite, code, cursor, y, z, palette);
                FntGlyph glyph = font.glyph(code).orElseThrow();
                cursor += glyph.width() + 1;
            } else {
                cursor += font.maxWidth() / 2;
            }
        }
    }

    /**
     * 计算一行文字的像素宽度（含字距）。
     *
     * @param font 字体
     * @param text 文本
     * @return 宽度
     */
    private static int measure(FntFile font, String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            int code = text.charAt(i);
            if (font.hasGlyph(code)) {
                width += font.glyph(code).orElseThrow().width() + 1;
            } else {
                width += font.maxWidth() / 2;
            }
        }
        return width;
    }

    /**
     * 判断本皮肤是否已注册该精灵。
     *
     * @param sprite 标识
     * @return 已注册时返回 {@code true}
     */
    private boolean hasSprite(AssetId sprite) {
        return availableSprites.contains(sprite);
    }

    /**
     * 追加一条界面精灵。
     *
     * @param builder 构建器
     * @param sprite 精灵
     * @param frame 帧
     * @param x 左
     * @param y 上
     * @param z 深度
     * @param palette 调色盘
     */
    private static void add(
            DrawPlan.Builder builder,
            AssetId sprite,
            int frame,
            int x,
            int y,
            int z,
            AssetId palette) {
        builder.addSprite(
                new SpriteDraw(sprite, frame, x, y, z, palette, SpriteDraw.NO_FACTION_COLOR));
    }

    /**
     * 追加一条可选界面精灵；资源未注册时跳过。
     *
     * @param builder 构建器
     * @param sprite 精灵
     * @param frame 帧
     * @param x 左
     * @param y 上
     * @param z 深度
     * @param palette 调色盘
     */
    private void addOptional(
            DrawPlan.Builder builder,
            AssetId sprite,
            int frame,
            int x,
            int y,
            int z,
            AssetId palette) {
        if (!hasSprite(sprite)) {
            return;
        }
        add(builder, sprite, frame, x, y, z, palette);
    }

    /**
     * 侧边栏中一枚可见的生产图标。
     *
     * @param typeId 类型标识
     * @param sprite 图标精灵
     * @param remainingTicks 队列剩余逻辑帧；不在队列中为负
     */
    private record VisibleCameo(int typeId, AssetId sprite, int remainingTicks) {}
}
