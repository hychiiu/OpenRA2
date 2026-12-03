package org.openra2.client.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.SyntheticIsoScenes;

/**
 * 合成界面资源：在演示调色盘未使用的下标上增加界面色，并提供面板、点阵字体与图标精灵。
 *
 * <p>下标 1 到 6 与 {@link SyntheticIsoScenes#palette()} 保持一致，以免世界图块和标记颜色发生变化。仓库只包含合成像素，不含原版美术。
 */
public final class SyntheticUiAssets {

    /** 与演示场景共用的调色盘标识。 */
    public static final AssetId PALETTE_ID = SyntheticIsoScenes.PALETTE_ID;

    /** 8×8 面板图块精灵。 */
    public static final AssetId PANEL_ID = AssetId.of(AssetKind.SHP, "ui-panel.shp");

    /** 5×7 点阵字体精灵，帧顺序见 {@link #FONT_CHARS}。 */
    public static final AssetId FONT_ID = AssetId.of(AssetKind.SHP, "ui-font.shp");

    /** 10×10 图标精灵。 */
    public static final AssetId ICON_ID = AssetId.of(AssetKind.SHP, "ui-icons.shp");

    /** 1×1 像素精灵，用于边框和生命条。 */
    public static final AssetId PIXEL_ID = AssetId.of(AssetKind.SHP, "ui-pixel.shp");

    /** 字体字符表，帧下标与字符一一对应。 */
    public static final String FONT_CHARS = " 0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ:/-.";

    /** 字体宽度。 */
    public static final int FONT_WIDTH = 5;

    /** 字体高度。 */
    public static final int FONT_HEIGHT = 7;

    /** 字符水平步进。 */
    public static final int FONT_ADVANCE = 6;

    /** 面板图块边长。 */
    public static final int PANEL_SIZE = 8;

    /** 图标边长。 */
    public static final int ICON_SIZE = 10;

    /** 侧边栏宽度，以屏幕像素计。 */
    public static final int SIDEBAR_WIDTH = 160;

    /** 界面图层深度，保证画在世界内容之上。 */
    public static final int UI_Z = 10_000;

    /** 面板填充色对应的调色盘下标。 */
    public static final int PANEL_INDEX = 7;

    /** 面板边框色对应的调色盘下标。 */
    public static final int BORDER_INDEX = 8;

    /** 正文字色对应的调色盘下标。 */
    public static final int TEXT_INDEX = 9;

    /** 生命条背景（红）下标。 */
    public static final int HEALTH_BACK_INDEX = 13;

    /** 生命条前景（绿）下标。 */
    public static final int HEALTH_FILL_INDEX = 14;

    /** 面板填充的 ARGB 颜色，便于软件渲染验收。 */
    public static final int PANEL_ARGB = 0xFF24283C;

    /** 面板填充帧。 */
    public static final int PANEL_FILL_FRAME = 0;

    /** 面板边框帧。 */
    public static final int PANEL_BORDER_FRAME = 1;

    /** 资源图标帧。 */
    public static final int ICON_CREDITS = 0;

    /** 电力图标帧。 */
    public static final int ICON_POWER = 1;

    /** 生产队列图标帧。 */
    public static final int ICON_QUEUE = 2;

    /** 生命值图标帧。 */
    public static final int ICON_HEALTH = 3;

    /** 像素精灵：面板填充。 */
    public static final int PIXEL_PANEL = 0;

    /** 像素精灵：边框。 */
    public static final int PIXEL_BORDER = 1;

    /** 像素精灵：正文。 */
    public static final int PIXEL_TEXT = 2;

    /** 像素精灵：生命条背景。 */
    public static final int PIXEL_HEALTH_BACK = 3;

    /** 像素精灵：生命条前景。 */
    public static final int PIXEL_HEALTH_FILL = 4;

    private SyntheticUiAssets() {}

    /**
     * 构造包含地形、单位标记和界面精灵的资源表。
     *
     * @return 资源表，永不为 {@code null}
     */
    public static MemorySceneAssets worldAndUiAssets() {
        return MemorySceneAssets.builder()
                .addPalette(palette())
                .addTileset(SyntheticIsoScenes.tileset())
                .addSprite(SyntheticIsoScenes.marker())
                .addSprite(panel())
                .addSprite(font())
                .addSprite(icons())
                .addSprite(pixels())
                .build();
    }

    /**
     * 把合成侧边栏所用的调色盘与界面精灵注册到已有资源表中，不覆盖世界地形或单位精灵。
     *
     * @param builder 资源表构建器，不得为 {@code null}
     * @return 同一构建器，永不为 {@code null}
     * @throws NullPointerException 若 {@code builder} 为 {@code null}
     * @throws IllegalArgumentException 若某一界面标识已被注册
     */
    public static MemorySceneAssets.Builder addChrome(MemorySceneAssets.Builder builder) {
        Objects.requireNonNull(builder, "builder");
        return builder.addPalette(palette())
                .addSprite(panel())
                .addSprite(font())
                .addSprite(icons())
                .addSprite(pixels());
    }

    /**
     * 构造扩展后的演示调色盘。下标 1 到 6 与世界演示色一致。
     *
     * @return 调色盘，永不为 {@code null}
     */
    public static PalFile palette() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        setRgb(reds, greens, blues, 1, 0x3C, 0xB4, 0x4B);
        setRgb(reds, greens, blues, 2, 0x2A, 0x7A, 0x32);
        setRgb(reds, greens, blues, 3, 0xC4, 0x1E, 0x3A);
        setRgb(reds, greens, blues, 4, 0xF4, 0xD0, 0x3F);
        setRgb(reds, greens, blues, 5, 0x5D, 0xAD, 0xE2);
        setRgb(reds, greens, blues, 6, 0xFF, 0xFF, 0xFF);
        setRgb(reds, greens, blues, PANEL_INDEX, 0x24, 0x28, 0x3C);
        setRgb(reds, greens, blues, BORDER_INDEX, 0x14, 0x16, 0x24);
        setRgb(reds, greens, blues, TEXT_INDEX, 0xF4, 0xD0, 0x3F);
        setRgb(reds, greens, blues, 10, 0x3C, 0xB4, 0x4B);
        setRgb(reds, greens, blues, 11, 0x5D, 0xAD, 0xE2);
        setRgb(reds, greens, blues, 12, 0xE0, 0x7A, 0x20);
        setRgb(reds, greens, blues, HEALTH_BACK_INDEX, 0xC4, 0x1E, 0x3A);
        setRgb(reds, greens, blues, HEALTH_FILL_INDEX, 0x3C, 0xB4, 0x4B);
        setRgb(reds, greens, blues, 15, 0xFF, 0xFF, 0xFF);
        return PalFile.ofRgb(PALETTE_ID, reds, greens, blues);
    }

    /**
     * 返回指定字符在字体精灵中的帧下标。
     *
     * @param character 字符
     * @return 帧下标；未收录时为 {@code -1}
     */
    public static int fontFrame(char character) {
        char upper = character;
        if (upper >= 'a' && upper <= 'z') {
            upper = (char) ('A' + (upper - 'a'));
        }
        return FONT_CHARS.indexOf(upper);
    }

    /**
     * 构造 8×8 面板图块：第 0 帧为填充，第 1 帧为边框色实心块。
     *
     * @return 精灵，永不为 {@code null}
     */
    public static ShpFile panel() {
        return ShpFile.ofFrames(
                PANEL_ID,
                PANEL_SIZE,
                PANEL_SIZE,
                List.of(solid(PANEL_SIZE, PANEL_INDEX), solid(PANEL_SIZE, BORDER_INDEX)));
    }

    /**
     * 构造 5×7 点阵字体。
     *
     * @return 精灵，永不为 {@code null}
     */
    public static ShpFile font() {
        // 字符顺序见 FONT_CHARS
        byte[][] glyphs = {
            {
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0
            }, // SPC
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 1, 1, 1, 0, 1, 0, 1, 1, 1, 0, 0, 1, 1, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // 0
            {
                0, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1,
                0, 0, 0, 1, 1, 1, 0
            }, // 1
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0,
                0, 0, 1, 1, 1, 1, 1
            }, // 2
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 1, 1, 1, 0, 0, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // 3
            {
                0, 0, 0, 1, 0, 0, 0, 1, 1, 0, 0, 1, 0, 1, 0, 1, 0, 0, 1, 0, 1, 1, 1, 1, 1, 0, 0, 0,
                1, 0, 0, 0, 0, 1, 0
            }, // 4
            {
                1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 1, 1, 1, 1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // 5
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // 6
            {
                1, 1, 1, 1, 1, 0, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1,
                0, 0, 0, 0, 1, 0, 0
            }, // 7
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // 8
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 0, 1, 1, 1, 1, 0, 0, 0, 0, 1, 0, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // 9
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 1, 0, 0, 0, 1
            }, // A
            {
                1, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 1, 1, 1, 1, 0
            }, // B
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // C
            {
                1, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 1, 1, 1, 1, 0
            }, // D
            {
                1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 1, 1, 1, 0, 1, 0, 0, 0, 0, 1, 0, 0,
                0, 0, 1, 1, 1, 1, 1
            }, // E
            {
                1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 1, 1, 1, 0, 1, 0, 0, 0, 0, 1, 0, 0,
                0, 0, 1, 0, 0, 0, 0
            }, // F
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 0, 1, 0, 1, 1, 1, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // G
            {
                1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 1, 0, 0, 0, 1
            }, // H
            {
                0, 1, 1, 1, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1,
                0, 0, 0, 1, 1, 1, 0
            }, // I
            {
                0, 0, 1, 1, 1, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 1, 0, 0,
                1, 0, 0, 1, 1, 0, 0
            }, // J
            {
                1, 0, 0, 0, 1, 1, 0, 0, 1, 0, 1, 0, 1, 0, 0, 1, 1, 0, 0, 0, 1, 0, 1, 0, 0, 1, 0, 0,
                1, 0, 1, 0, 0, 0, 1
            }, // K
            {
                1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0,
                0, 0, 1, 1, 1, 1, 1
            }, // L
            {
                1, 0, 0, 0, 1, 1, 1, 0, 1, 1, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 1, 0, 0, 0, 1
            }, // M
            {
                1, 0, 0, 0, 1, 1, 1, 0, 0, 1, 1, 0, 1, 0, 1, 1, 0, 0, 1, 1, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 1, 0, 0, 0, 1
            }, // N
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // O
            {
                1, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 1, 1, 1, 0, 1, 0, 0, 0, 0, 1, 0, 0,
                0, 0, 1, 0, 0, 0, 0
            }, // P
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 1, 0, 1, 1, 0, 0,
                1, 0, 0, 1, 1, 0, 1
            }, // Q
            {
                1, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 1, 1, 1, 0, 1, 0, 1, 0, 0, 1, 0, 0,
                1, 0, 1, 0, 0, 0, 1
            }, // R
            {
                0, 1, 1, 1, 0, 1, 0, 0, 0, 1, 1, 0, 0, 0, 0, 0, 1, 1, 1, 0, 0, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // S
            {
                1, 1, 1, 1, 1, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1,
                0, 0, 0, 0, 1, 0, 0
            }, // T
            {
                1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0,
                0, 1, 0, 1, 1, 1, 0
            }, // U
            {
                1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 0, 1, 0,
                1, 0, 0, 0, 1, 0, 0
            }, // V
            {
                1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 1, 0, 1, 0, 1, 1, 0, 1, 0, 1, 1, 1, 0,
                1, 1, 1, 0, 0, 0, 1
            }, // W
            {
                1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 0, 1, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 0, 1, 0, 0,
                0, 1, 1, 0, 0, 0, 1
            }, // X
            {
                1, 0, 0, 0, 1, 1, 0, 0, 0, 1, 0, 1, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1,
                0, 0, 0, 0, 1, 0, 0
            }, // Y
            {
                1, 1, 1, 1, 1, 0, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0,
                0, 0, 1, 1, 1, 1, 1
            }, // Z
            {
                0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1,
                0, 0, 0, 0, 0, 0, 0
            }, // :
            {
                0, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0,
                0, 0, 1, 0, 0, 0, 0
            }, // /
            {
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0
            }, // -
            {
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 1, 0, 0
            }, // .
        };
        List<byte[]> frames = new ArrayList<>(glyphs.length);
        for (int i = 0; i < glyphs.length; i++) {
            byte[] pixels = new byte[FONT_WIDTH * FONT_HEIGHT];
            for (int p = 0; p < glyphs[i].length; p++) {
                pixels[p] = glyphs[i][p] == 0 ? 0 : (byte) TEXT_INDEX;
            }
            frames.add(pixels);
        }
        return ShpFile.ofFrames(FONT_ID, FONT_WIDTH, FONT_HEIGHT, frames);
    }

    /**
     * 构造资源、电力、队列和生命值图标。
     *
     * @return 精灵，永不为 {@code null}
     */
    public static ShpFile icons() {
        return ShpFile.ofFrames(
                ICON_ID,
                ICON_SIZE,
                ICON_SIZE,
                List.of(creditIcon(), powerIcon(), queueIcon(), healthIcon()));
    }

    /**
     * 构造 1×1 像素精灵，帧顺序对应面板、边框、正文、生命条背景与前景。
     *
     * @return 精灵，永不为 {@code null}
     */
    public static ShpFile pixels() {
        return ShpFile.ofFrames(
                PIXEL_ID,
                1,
                1,
                List.of(
                        new byte[] {(byte) PANEL_INDEX},
                        new byte[] {(byte) BORDER_INDEX},
                        new byte[] {(byte) TEXT_INDEX},
                        new byte[] {(byte) HEALTH_BACK_INDEX},
                        new byte[] {(byte) HEALTH_FILL_INDEX}));
    }

    /**
     * 写入一个 RGB 条目。
     *
     * @param reds 红
     * @param greens 绿
     * @param blues 蓝
     * @param index 下标
     * @param red 红分量
     * @param green 绿分量
     * @param blue 蓝分量
     */
    private static void setRgb(
            int[] reds, int[] greens, int[] blues, int index, int red, int green, int blue) {
        reds[index] = red;
        greens[index] = green;
        blues[index] = blue;
    }

    /**
     * 构造实心方块。
     *
     * @param size 边长
     * @param index 调色盘下标
     * @return 像素，永不为 {@code null}
     */
    private static byte[] solid(int size, int index) {
        byte[] pixels = new byte[size * size];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = (byte) index;
        }
        return pixels;
    }

    /**
     * 画一个像素。
     *
     * @param pixels 像素缓冲
     * @param x 横坐标
     * @param y 纵坐标
     * @param index 调色盘下标
     */
    private static void put(byte[] pixels, int x, int y, int index) {
        if (x >= 0 && x < ICON_SIZE && y >= 0 && y < ICON_SIZE) {
            pixels[y * ICON_SIZE + x] = (byte) index;
        }
    }

    /**
     * 资源图标：一枚圆形钱币。
     *
     * @return 像素
     */
    private static byte[] creditIcon() {
        byte[] pixels = new byte[ICON_SIZE * ICON_SIZE];
        for (int y = 0; y < ICON_SIZE; y++) {
            for (int x = 0; x < ICON_SIZE; x++) {
                int dx = x - 4;
                int dy = y - 4;
                if (dx * dx + dy * dy <= 16) {
                    put(pixels, x, y, 10);
                }
            }
        }
        put(pixels, 4, 2, TEXT_INDEX);
        put(pixels, 4, 3, TEXT_INDEX);
        put(pixels, 4, 4, TEXT_INDEX);
        put(pixels, 4, 5, TEXT_INDEX);
        put(pixels, 4, 6, TEXT_INDEX);
        return pixels;
    }

    /**
     * 电力图标：一道闪电。
     *
     * @return 像素
     */
    private static byte[] powerIcon() {
        byte[] pixels = new byte[ICON_SIZE * ICON_SIZE];
        int[][] marks = {{5, 1}, {4, 2}, {3, 3}, {4, 4}, {5, 5}, {4, 6}, {3, 7}, {6, 3}, {2, 6}};
        for (int i = 0; i < marks.length; i++) {
            put(pixels, marks[i][0], marks[i][1], 11);
        }
        return pixels;
    }

    /**
     * 队列图标：一个方框。
     *
     * @return 像素
     */
    private static byte[] queueIcon() {
        byte[] pixels = new byte[ICON_SIZE * ICON_SIZE];
        for (int i = 2; i <= 7; i++) {
            put(pixels, i, 2, 12);
            put(pixels, i, 7, 12);
            put(pixels, 2, i, 12);
            put(pixels, 7, i, 12);
        }
        put(pixels, 4, 4, 12);
        put(pixels, 5, 5, 12);
        return pixels;
    }

    /**
     * 生命值图标：一个十字。
     *
     * @return 像素
     */
    private static byte[] healthIcon() {
        byte[] pixels = new byte[ICON_SIZE * ICON_SIZE];
        for (int i = 2; i <= 7; i++) {
            put(pixels, 4, i, HEALTH_FILL_INDEX);
            put(pixels, 5, i, HEALTH_FILL_INDEX);
            put(pixels, i, 4, HEALTH_FILL_INDEX);
            put(pixels, i, 5, HEALTH_FILL_INDEX);
        }
        return pixels;
    }
}
