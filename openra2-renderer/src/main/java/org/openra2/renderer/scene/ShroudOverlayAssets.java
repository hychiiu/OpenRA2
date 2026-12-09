package org.openra2.renderer.scene;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.IsoDiamondLayout;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.Camera;

/**
 * 战争迷雾与黑幕（Shroud / Fog）的程序生成等距菱形图元资源与边缘过渡遮罩（16 帧 4 向连通掩码 {@code N=1, E=2, S=4, W=8}）。
 *
 * <p>严格复用 {@link IsoDiamondLayout} 与 60×30 等距单元格对齐像素（居中锚点 {@code Y+15}），可在合成地图与原版零售地图双后端无缝叠加。
 */
public final class ShroudOverlayAssets {

    /** 黑幕调色盘标识（索引 0 透明，索引 1 为纯黑 {@code 0x000000}）。 */
    public static final AssetId SHROUD_PALETTE_ID = AssetId.of(AssetKind.PAL, "openra2-shroud.pal");

    /** 60×30 纯黑未探索菱形遮罩精灵。 */
    public static final AssetId SHROUD_SPRITE_ID =
            AssetId.of(AssetKind.SHP, "openra2-shroud-tile.shp");

    /** 47 帧（8 邻域去重正规掩码）60×30 等距菱形平滑圆角阴影边缘精灵（基于 {@code ALPHA_IMAGE} 明暗指数）。 */
    public static final AssetId SHROUD_EDGE_SPRITE_ID =
            AssetId.of(AssetKind.SHP, "openra2-shroud-edge.shp");

    /** 右上边（世界坐标 {@code wy - 1}，局部 {@code v = 0}）边缘位。 */
    public static final int EDGE_TR = 1;

    /** 右下边（世界坐标 {@code wx + 1}，局部 {@code u = 1}）边缘位。 */
    public static final int EDGE_BR = 2;

    /** 左下边（世界坐标 {@code wy + 1}，局部 {@code v = 1}）边缘位。 */
    public static final int EDGE_BL = 4;

    /** 左上边（世界坐标 {@code wx - 1}，局部 {@code u = 0}）边缘位。 */
    public static final int EDGE_TL = 8;

    /** 顶角（世界坐标 {@code (wx - 1, wy - 1)}，局部 {@code (0, 0)}）斜角位。 */
    public static final int CORNER_T = 16;

    /** 右角（世界坐标 {@code (wx + 1, wy - 1)}，局部 {@code (1, 0)}）斜角位。 */
    public static final int CORNER_R = 32;

    /** 底角（世界坐标 {@code (wx + 1, wy + 1)}，局部 {@code (1, 1)}）斜角位。 */
    public static final int CORNER_B = 64;

    /** 左角（世界坐标 {@code (wx - 1, wy + 1)}，局部 {@code (0, 1)}）斜角位。 */
    public static final int CORNER_L = 128;

    /** 将 60×30 精灵中心垂直对齐到等距单元格菱形区所需的屏幕 Y 偏移。 */
    public static final int SHROUD_SCREEN_OFFSET_Y = Camera.CLASSIC_TILE_HEIGHT / 2;

    /** 已探索但不在当前视野内的迷雾边缘过渡层深度。高于矿石、木桥、单位和建筑，迷雾必须盖住这些物件。 */
    public static final int FOG_EDGE_Z = 41;

    /** 已探索格与未探索黑幕格交界处的边缘过渡遮罩深度。必须盖住桥面和矿石，不能让它们穿出迷雾。 */
    public static final int SHROUD_EDGE_Z = 42;

    /** 完全未探索格上的纯黑黑幕菱形遮罩深度。世界物件的最上层，只低于 HUD。 */
    public static final int SHROUD_Z = 43;

    private static final int TILE_WIDTH = Camera.CLASSIC_TILE_WIDTH;
    private static final int TILE_HEIGHT = Camera.CLASSIC_TILE_HEIGHT;
    private static final float FEATHER_RADIUS = 0.68f;
    private static final int[] CANONICAL_MASKS;
    private static final int[] MASK_TO_FRAME = new int[256];

    static {
        List<Integer> unique = new ArrayList<>(48);
        int[] map = new int[256];
        java.util.Arrays.fill(map, -1);
        for (int mask = 0; mask < 256; mask++) {
            int canon = canonicalMask(mask);
            int frame = map[canon];
            if (frame < 0) {
                frame = unique.size();
                unique.add(canon);
                map[canon] = frame;
            }
            MASK_TO_FRAME[mask] = frame;
        }
        CANONICAL_MASKS = new int[unique.size()];
        for (int i = 0; i < unique.size(); i++) {
            CANONICAL_MASKS[i] = unique.get(i);
        }
    }

    /** 禁止实例化。 */
    private ShroudOverlayAssets() {}

    /**
     * 将任意 8 位世界邻域黑幕/迷雾掩码归一化并映射至 {@link #SHROUD_EDGE_SPRITE_ID} 中的帧下标。
     *
     * @param mask8 8 位邻域掩码（bits 0..3 为四条菱形边，bits 4..7 为四个角）
     * @return 帧下标（位于 {@code [0, 46]}）
     */
    public static int edgeFrameForMask(int mask8) {
        return MASK_TO_FRAME[mask8 & 0xFF];
    }

    /**
     * 幂等地将黑幕调色盘、纯黑菱形遮罩与 8 邻域平滑圆角边缘遮罩注册到场景资源构建器。
     *
     * @param builder 场景资源构建器，不得为 {@code null}
     * @throws NullPointerException 若 {@code builder} 为 {@code null}
     */
    public static void register(MemorySceneAssets.Builder builder) {
        Objects.requireNonNull(builder, "builder");
        if (builder.hasSprite(SHROUD_SPRITE_ID)) {
            return;
        }
        builder.addPalette(palette()).addSprite(solidDiamondSprite()).addSprite(edgeMaskSprite());
    }

    /** 消去被相邻边掩盖的冗余斜角位，得到正规唯一掩码。 */
    private static int canonicalMask(int mask) {
        int edges = mask & 0xF;
        int corners = mask & 0xF0;
        if ((edges & (EDGE_TL | EDGE_TR)) != 0) {
            corners &= ~CORNER_T;
        }
        if ((edges & (EDGE_TR | EDGE_BR)) != 0) {
            corners &= ~CORNER_R;
        }
        if ((edges & (EDGE_BR | EDGE_BL)) != 0) {
            corners &= ~CORNER_B;
        }
        if ((edges & (EDGE_BL | EDGE_TL)) != 0) {
            corners &= ~CORNER_L;
        }
        return edges | corners;
    }

    /** 构造黑幕调色盘，表项 1 为纯黑。 */
    private static PalFile palette() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = 0;
        greens[1] = 0;
        blues[1] = 0;
        return PalFile.ofRgb(SHROUD_PALETTE_ID, reds, greens, blues);
    }

    /** 构造单帧 60×30 等距纯黑菱形填充精灵，精确对齐 {@link IsoDiamondLayout}。 */
    private static ShpFile solidDiamondSprite() {
        byte[] pixels = new byte[TILE_WIDTH * TILE_HEIGHT];
        for (int y = 0; y < TILE_HEIGHT; y++) {
            for (int x = 0; x < TILE_WIDTH; x++) {
                if (IsoDiamondLayout.packedIndex(x, y, TILE_WIDTH, TILE_HEIGHT) >= 0) {
                    pixels[y * TILE_WIDTH + x] = 1;
                }
            }
        }
        return ShpFile.ofFrames(SHROUD_SPRITE_ID, TILE_WIDTH, TILE_HEIGHT, List.of(pixels));
    }

    /**
     * 构造全 8 邻域平滑圆角黑幕/迷雾梯度遮罩，以 {@code BlendMode.ALPHA_IMAGE} 索引 {@code 1..127} 对下方地形作连续圆弧衰减（1
     * 最暗接近黑，127 接近透明）。
     */
    private static ShpFile edgeMaskSprite() {
        List<byte[]> frames = new ArrayList<>(CANONICAL_MASKS.length);
        for (int mask : CANONICAL_MASKS) {
            byte[] pixels = new byte[TILE_WIDTH * TILE_HEIGHT];
            if (mask == 0) {
                frames.add(pixels);
                continue;
            }
            boolean hasTR = (mask & EDGE_TR) != 0;
            boolean hasBR = (mask & EDGE_BR) != 0;
            boolean hasBL = (mask & EDGE_BL) != 0;
            boolean hasTL = (mask & EDGE_TL) != 0;
            boolean hasCornerT = (mask & CORNER_T) != 0;
            boolean hasCornerR = (mask & CORNER_R) != 0;
            boolean hasCornerB = (mask & CORNER_B) != 0;
            boolean hasCornerL = (mask & CORNER_L) != 0;
            float r = FEATHER_RADIUS;
            for (int y = 0; y < TILE_HEIGHT; y++) {
                for (int x = 0; x < TILE_WIDTH; x++) {
                    if (IsoDiamondLayout.packedIndex(x, y, TILE_WIDTH, TILE_HEIGHT) < 0) {
                        continue;
                    }
                    float px = (x + 0.5f) - (TILE_WIDTH * 0.5f);
                    float py = y + 0.5f;
                    float u = clamp01((py / 15.0f + px / 30.0f) * 0.5f);
                    float v = clamp01((py / 15.0f - px / 30.0f) * 0.5f);
                    float minDist = 10.0f;
                    if (hasTR) {
                        minDist = Math.min(minDist, v);
                    }
                    if (hasBR) {
                        minDist = Math.min(minDist, 1.0f - u);
                    }
                    if (hasBL) {
                        minDist = Math.min(minDist, 1.0f - v);
                    }
                    if (hasTL) {
                        minDist = Math.min(minDist, u);
                    }
                    if (hasTL && hasTR && u < r && v < r) {
                        minDist =
                                Math.min(
                                        minDist,
                                        Math.max(0.0f, r - (float) Math.hypot(r - u, r - v)));
                    }
                    if (hasTR && hasBR && (1.0f - u) < r && v < r) {
                        minDist =
                                Math.min(
                                        minDist,
                                        Math.max(
                                                0.0f,
                                                r - (float) Math.hypot(r - (1.0f - u), r - v)));
                    }
                    if (hasBR && hasBL && (1.0f - u) < r && (1.0f - v) < r) {
                        minDist =
                                Math.min(
                                        minDist,
                                        Math.max(
                                                0.0f,
                                                r
                                                        - (float)
                                                                Math.hypot(
                                                                        r - (1.0f - u),
                                                                        r - (1.0f - v))));
                    }
                    if (hasBL && hasTL && u < r && (1.0f - v) < r) {
                        minDist =
                                Math.min(
                                        minDist,
                                        Math.max(
                                                0.0f,
                                                r - (float) Math.hypot(r - u, r - (1.0f - v))));
                    }
                    if (hasCornerT) {
                        minDist = Math.min(minDist, (float) Math.hypot(u, v));
                    }
                    if (hasCornerR) {
                        minDist = Math.min(minDist, (float) Math.hypot(1.0f - u, v));
                    }
                    if (hasCornerB) {
                        minDist = Math.min(minDist, (float) Math.hypot(1.0f - u, 1.0f - v));
                    }
                    if (hasCornerL) {
                        minDist = Math.min(minDist, (float) Math.hypot(u, 1.0f - v));
                    }
                    if (minDist >= r) {
                        continue;
                    }
                    float t = clamp01(minDist / r);
                    float smooth = t * t * (3.0f - 2.0f * t);
                    if (smooth >= 0.995f) {
                        continue;
                    }
                    int idx = Math.round(1.0f + smooth * 126.0f);
                    if (idx < 1) {
                        idx = 1;
                    } else if (idx > 127) {
                        idx = 127;
                    }
                    pixels[y * TILE_WIDTH + x] = (byte) idx;
                }
            }
            frames.add(pixels);
        }
        return ShpFile.ofFrames(SHROUD_EDGE_SPRITE_ID, TILE_WIDTH, TILE_HEIGHT, frames);
    }

    /** 将浮点标量钳制到 {@code [0.0f, 1.0f]}。 */
    private static float clamp01(float value) {
        if (value <= 0.0f) {
            return 0.0f;
        }
        if (value >= 1.0f) {
            return 1.0f;
        }
        return value;
    }
}
