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

    /** 16 帧（4 位四邻掩码 {@code N=1, E=2, S=4, W=8}）60×30 等距菱形羽化边缘遮罩精灵。 */
    public static final AssetId SHROUD_EDGE_SPRITE_ID =
            AssetId.of(AssetKind.SHP, "openra2-shroud-edge.shp");

    /** 将 60×30 精灵中心垂直对齐到等距单元格菱形区所需的屏幕 Y 偏移。 */
    public static final int SHROUD_SCREEN_OFFSET_Y = Camera.CLASSIC_TILE_HEIGHT / 2;

    /** 已探索但不在当前视野内的迷雾边缘过渡层深度。 */
    public static final int FOG_EDGE_Z = 41;

    /** 已探索格与未探索黑幕格交界处的边缘过渡遮罩深度。 */
    public static final int SHROUD_EDGE_Z = 42;

    /** 完全未探索格上的纯黑黑幕菱形遮罩深度（高于地表、单位与地形物件，低于 UI/HUD）。 */
    public static final int SHROUD_Z = 43;

    private static final int TILE_WIDTH = Camera.CLASSIC_TILE_WIDTH;
    private static final int TILE_HEIGHT = Camera.CLASSIC_TILE_HEIGHT;
    private static final int MASK_VARIANTS = 16;

    /** 禁止实例化。 */
    private ShroudOverlayAssets() {}

    /**
     * 幂等地将黑幕调色盘、纯黑菱形遮罩与 16 帧边缘过渡遮罩注册到场景资源构建器。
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
     * 构造 16 帧 4 向邻接黑幕/迷雾边缘羽化遮罩：{@code mask} 的 bit0=N(y-1, v=0)、bit1=E(x+1, u=1)、bit2=S(y+1,
     * v=1)、bit3=W(x-1, u=0)。
     */
    private static ShpFile edgeMaskSprite() {
        List<byte[]> frames = new ArrayList<>(MASK_VARIANTS);
        for (int mask = 0; mask < MASK_VARIANTS; mask++) {
            byte[] pixels = new byte[TILE_WIDTH * TILE_HEIGHT];
            for (int y = 0; y < TILE_HEIGHT; y++) {
                for (int x = 0; x < TILE_WIDTH; x++) {
                    if (IsoDiamondLayout.packedIndex(x, y, TILE_WIDTH, TILE_HEIGHT) < 0) {
                        continue;
                    }
                    float px = (x + 0.5f) - (TILE_WIDTH * 0.5f);
                    float py = y + 0.5f;
                    float u = (py / 15.0f + px / 30.0f) * 0.5f;
                    float v = (py / 15.0f - px / 30.0f) * 0.5f;
                    int jitter = Math.abs((x * 37 + y * 17) % 3);
                    float feather = 0.28f + jitter * 0.06f;
                    boolean hit =
                            ((mask & 1) != 0 && v <= feather)
                                    || ((mask & 2) != 0 && (1.0f - u) <= feather)
                                    || ((mask & 4) != 0 && (1.0f - v) <= feather)
                                    || ((mask & 8) != 0 && u <= feather);
                    if (hit) {
                        pixels[y * TILE_WIDTH + x] = 1;
                    }
                }
            }
            frames.add(pixels);
        }
        return ShpFile.ofFrames(SHROUD_EDGE_SPRITE_ID, TILE_WIDTH, TILE_HEIGHT, frames);
    }
}
