package org.openra2.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.fnt.FntFile;
import org.openra2.assets.fnt.FntGlyph;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;

/**
 * 用盟军原版侧边栏铬件、资金条字体、电力格和生产图标绘制右侧界面。
 *
 * <p>铬件与文字使用 {@code sidebar.pal}，生产图标使用 {@code cameo.pal}。宽度固定为 168 像素，按原尺寸叠画，不做缩放。
 */
public final class RetailSidebarSkin implements SidebarSkin {

    /** 界面精灵的起始深度，保证画在世界层之上。 */
    public static final int UI_Z = 10_000;

    private static final int CAMEO_WIDTH = 60;
    private static final int CAMEO_HEIGHT = 48;
    private static final int CAMEO_GAP = 2;
    private static final int POWER_COLUMN = 14;
    private static final int TAB_WIDTH = 28;

    private final FntFile creditsFont;
    private final FntFile labelFont;
    private final Map<Integer, AssetId> cameosByType;
    private final java.util.Set<AssetId> availableSprites;

    /**
     * 用已解析的字体和类型图标表构造皮肤。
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
        this.creditsFont = Objects.requireNonNull(creditsFont, "creditsFont");
        this.labelFont = labelFont;
        this.cameosByType = Map.copyOf(Objects.requireNonNull(cameosByType, "cameosByType"));
        this.availableSprites =
                java.util.Set.copyOf(Objects.requireNonNull(availableSprites, "availableSprites"));
    }

    @Override
    public int width() {
        return RetailUiAssets.SIDEBAR_WIDTH;
    }

    @Override
    public void paint(DrawPlan.Builder builder, int left, int height, SidebarSnapshot snapshot) {
        Objects.requireNonNull(builder, "builder");
        Objects.requireNonNull(snapshot, "snapshot");
        int z = UI_Z;
        int y = 0;
        add(builder, RetailUiAssets.SIDE1_ID, 0, left, y, z, RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.OPTBTN_ID,
                0,
                left + width() - 76,
                y + 4,
                z + 1,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        y += 69;
        addOptional(
                builder, RetailUiAssets.TABS_ID, 0, left, y, z, RetailUiAssets.SIDEBAR_PALETTE_ID);
        int tabY = y - 11;
        addOptional(
                builder,
                RetailUiAssets.TAB01_ID,
                1,
                left + 8,
                tabY,
                z + 1,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.TAB02_ID,
                0,
                left + 8 + TAB_WIDTH,
                tabY,
                z + 1,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.TAB03_ID,
                0,
                left + 8 + TAB_WIDTH * 2,
                tabY,
                z + 1,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        y += 16;
        addOptional(
                builder, RetailUiAssets.RADAR_ID, 0, left, y, z, RetailUiAssets.SIDEBAR_PALETTE_ID);
        y += 110;
        add(builder, RetailUiAssets.CREDITS_ID, 0, left, y, z, RetailUiAssets.SIDEBAR_PALETTE_ID);
        if (snapshot.economyPresent()) {
            paintCredits(builder, left, y, snapshot.credits(), z + 2);
        }
        y += 16;
        addOptional(
                builder, RetailUiAssets.SIDE3_ID, 0, left, y, z, RetailUiAssets.SIDEBAR_PALETTE_ID);
        if (hasSprite(RetailUiAssets.SIDE3_ID)) {
            y += 26;
        }
        int bottom = height - 50;
        if (bottom < y + CAMEO_HEIGHT) {
            bottom = height;
        }
        paintPowerAndCameos(builder, left, y, bottom, snapshot, z + 1);
        int side2Y = height - 50;
        if (side2Y < 0) {
            side2Y = 0;
        }
        add(
                builder,
                RetailUiAssets.SIDE2_ID,
                0,
                left,
                side2Y,
                z + 3,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.REPAIR_ID,
                0,
                left + 8,
                side2Y + 8,
                z + 4,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        addOptional(
                builder,
                RetailUiAssets.SELL_ID,
                0,
                left + 80,
                side2Y + 8,
                z + 4,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        if (snapshot.selected().isPresent() && labelFont != null) {
            SidebarSnapshot.SelectedUnit selected = snapshot.selected().orElseThrow();
            String line = selected.health() + "/" + selected.maxHealth();
            paintLabel(builder, left + 8, side2Y + 36, line, z + 5);
        }
    }

    @Override
    public void paintMenu(DrawPlan.Builder builder, int width, int height) {
        Objects.requireNonNull(builder, "builder");
        int left = width > this.width() ? width - this.width() : 0;
        add(builder, RetailUiAssets.SIDE1_ID, 0, left, 0, UI_Z, RetailUiAssets.SIDEBAR_PALETTE_ID);
        if (labelFont != null) {
            paintLabel(builder, 16, height / 2 - 16, "OPENRA2", UI_Z + 2);
            paintLabel(builder, 16, height / 2, "MENU", UI_Z + 2);
        }
    }

    /**
     * 在资金条上右对齐绘制数字。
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
        int x = left + width() - 8 - textWidth;
        if (x < left + 4) {
            x = left + 4;
        }
        int y = barY + 1;
        paintFont(
                builder,
                creditsFont,
                RetailUiAssets.CREDITS_FONT_ID,
                RetailUiAssets.SIDEBAR_PALETTE_ID,
                x,
                y,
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
     * 在资金条与底栏之间绘制电力格和两列生产图标。
     *
     * @param builder 构建器
     * @param left 侧边栏左缘
     * @param top 区域顶
     * @param bottom 区域底
     * @param snapshot 状态
     * @param z 深度
     */
    private void paintPowerAndCameos(
            DrawPlan.Builder builder,
            int left,
            int top,
            int bottom,
            SidebarSnapshot snapshot,
            int z) {
        int areaHeight = bottom - top;
        if (areaHeight <= 0) {
            return;
        }
        addOptional(
                builder,
                RetailUiAssets.POWER_ID,
                snapshot.economyPresent() && snapshot.powerSupplied() < snapshot.powerConsumed()
                        ? 1
                        : 0,
                left + 1,
                top,
                z,
                RetailUiAssets.SIDEBAR_PALETTE_ID);
        int pipTop = top + 30;
        int pipBottom = bottom - 2;
        if (pipBottom > pipTop && snapshot.economyPresent()) {
            paintPowerPips(
                    builder,
                    left + 2,
                    pipTop,
                    pipBottom,
                    snapshot.powerSupplied(),
                    snapshot.powerConsumed(),
                    z);
        }
        int cameoX = left + POWER_COLUMN + 2;
        int cameoY = top + 2;
        int columns = 2;
        int rowHeight = CAMEO_HEIGHT + CAMEO_GAP;
        int maxRows = (bottom - cameoY) / rowHeight;
        if (maxRows < 1) {
            maxRows = 1;
        }
        List<AssetId> icons = visibleCameos(snapshot);
        int limit = maxRows * columns;
        if (icons.size() > limit) {
            icons = icons.subList(0, limit);
        }
        for (int i = 0; i < icons.size(); i++) {
            int column = i % columns;
            int row = i / columns;
            int x = cameoX + column * (CAMEO_WIDTH + CAMEO_GAP);
            int y = cameoY + row * rowHeight;
            add(builder, icons.get(i), 0, x, y, z + 2, RetailUiAssets.CAMEO_PALETTE_ID);
        }
    }

    /**
     * 自下而上绘制电力格：供电为亮格，耗电位置用对比帧标出，其余为空槽。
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
        int pipHeight = 2;
        int count = (bottom - top) / pipHeight;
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
            int y = bottom - (i + 1) * pipHeight;
            add(
                    builder,
                    RetailUiAssets.POWERP_ID,
                    frame,
                    x,
                    y,
                    z + 1,
                    RetailUiAssets.SIDEBAR_PALETTE_ID);
        }
    }

    /**
     * 按队列、待放置、已有单位的顺序收集能找到图标的类型。
     *
     * @param snapshot 状态
     * @return 图标列表
     */
    private List<AssetId> visibleCameos(SidebarSnapshot snapshot) {
        List<AssetId> icons = new ArrayList<>();
        List<Integer> types = snapshot.displayedTypeIds();
        for (int i = 0; i < types.size(); i++) {
            int typeId = types.get(i);
            Optional<AssetId> fromSnapshot = snapshot.cameoFor(typeId);
            AssetId id = fromSnapshot.orElse(cameosByType.get(typeId));
            if (id == null || icons.contains(id)) {
                continue;
            }
            icons.add(id);
        }
        return icons;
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
     * 判断本皮肤是否打算绘制该精灵；可选铬件在资源缺失时由渲染器在打包阶段才会暴露，这里只避免对空标识提交。
     *
     * @param sprite 标识
     * @return 恒为 {@code true}，可选件通过 {@link #addOptional} 在调用处判断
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
     * 追加一条可选界面精灵。缺失的可选铬件在绘制计划中仍会提交，由 {@code SimPng} 加载阶段保证存在的才注册；此处与 {@link #add} 相同，便于统一坐标。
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
}
