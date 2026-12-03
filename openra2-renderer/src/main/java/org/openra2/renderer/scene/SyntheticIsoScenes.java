package org.openra2.renderer.scene;

import java.util.ArrayList;
import java.util.List;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.IsoDiamondLayout;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.Camera;

/**
 * 用于演示和测试的合成等距小地图，不依赖任何原版游戏文件。
 *
 * <p>默认场景是 5×5 的棋盘地形，使用经典 60×30 菱形图块，并在三个单元格上放置红色标记精灵。
 */
public final class SyntheticIsoScenes {

    /** 默认演示视口宽度。 */
    public static final int DEFAULT_WIDTH = 640;

    /** 默认演示视口高度。 */
    public static final int DEFAULT_HEIGHT = 480;

    /** 默认背景色，不透明深蓝灰。 */
    public static final int DEFAULT_BACKGROUND = 0xFF101428;

    /** 浅色草地（调色盘索引 1）。 */
    public static final int LIGHT_GRASS_ARGB = 0xFF3CB44B;

    /** 深色草地（调色盘索引 2）。 */
    public static final int DARK_GRASS_ARGB = 0xFF2A7A32;

    /** 标记精灵（调色盘索引 3）。 */
    public static final int MARKER_ARGB = 0xFFC41E3A;

    /** 调色盘资源标识。 */
    public static final AssetId PALETTE_ID = AssetId.of(AssetKind.PAL, "demo.pal");

    /** 地形模板资源标识。 */
    public static final AssetId TILESET_ID = AssetId.of(AssetKind.TMP, "demo.tmp");

    /** 标记精灵资源标识。 */
    public static final AssetId SPRITE_ID = AssetId.of(AssetKind.SHP, "marker.shp");

    /** 默认地图边长。 */
    public static final int MAP_EDGE = 5;

    /** 标记精灵画布边长。 */
    public static final int MARKER_SIZE = 16;

    private SyntheticIsoScenes() {}

    /**
     * 构造默认演示所用的内存资源。
     *
     * @return 资源表，永不为 {@code null}
     */
    public static MemorySceneAssets assets() {
        return MemorySceneAssets.builder()
                .addPalette(palette())
                .addTileset(tileset())
                .addSprite(marker())
                .build();
    }

    /**
     * 构造默认 5×5 棋盘场景，并在 (1,1)、(3,0)、(2,3) 放置标记。
     *
     * @return 场景，永不为 {@code null}
     */
    public static IsoScene scene() {
        IsoScene.Builder builder = IsoScene.builder();
        for (int y = 0; y < MAP_EDGE; y++) {
            for (int x = 0; x < MAP_EDGE; x++) {
                int variant = (x + y) & 1;
                builder.addCell(new CellPlacement(x, y, TILESET_ID, variant, 0, 0, PALETTE_ID));
            }
        }
        builder.addSprite(new SpritePlacement(1.0f, 1.0f, SPRITE_ID, 0, 1, PALETTE_ID));
        builder.addSprite(new SpritePlacement(3.0f, 0.0f, SPRITE_ID, 0, 1, PALETTE_ID));
        builder.addSprite(new SpritePlacement(2.0f, 3.0f, SPRITE_ID, 0, 1, PALETTE_ID));
        return builder.build();
    }

    /**
     * 用经典 RA2 投影构造已居中的摄像机。
     *
     * @param width 视口宽度，必须为正
     * @param height 视口高度，必须为正
     * @param zoom 缩放，必须为正的有限值
     * @return 摄像机，永不为 {@code null}
     * @throws IllegalArgumentException 若尺寸或缩放不合法
     */
    public static Camera camera(int width, int height, float zoom) {
        Camera camera = Camera.classicRa2(width, height);
        camera.setZoom(zoom);
        return camera;
    }

    /**
     * 构造 256 色演示调色盘。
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
        return PalFile.ofRgb(PALETTE_ID, reds, greens, blues);
    }

    /**
     * 构造包含浅色与深色两个图块的 2×1 模板。
     *
     * @return 模板，永不为 {@code null}
     */
    public static TmpFile tileset() {
        List<TmpTile> tiles = new ArrayList<>();
        tiles.add(solidDiamond(0, 0, 1));
        tiles.add(solidDiamond(1, 0, 2));
        return TmpFile.ofTiles(
                TILESET_ID, 2, 1, Camera.CLASSIC_TILE_WIDTH, Camera.CLASSIC_TILE_HEIGHT, tiles);
    }

    /**
     * 构造 16×16 的十字标记精灵。
     *
     * @return 精灵，永不为 {@code null}
     */
    public static ShpFile marker() {
        byte[] pixels = new byte[MARKER_SIZE * MARKER_SIZE];
        int mid = MARKER_SIZE / 2;
        for (int i = 3; i < MARKER_SIZE - 3; i++) {
            pixels[i * MARKER_SIZE + mid] = 3;
            pixels[i * MARKER_SIZE + mid - 1] = 3;
            pixels[mid * MARKER_SIZE + i] = 3;
            pixels[(mid - 1) * MARKER_SIZE + i] = 3;
        }
        return ShpFile.ofFrames(SPRITE_ID, MARKER_SIZE, MARKER_SIZE, List.of(pixels));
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
     * 构造一个菱形内部填充为指定索引的图块。
     *
     * @param column 列
     * @param row 行
     * @param colorIndex 填充索引
     * @return 图块
     */
    private static TmpTile solidDiamond(int column, int row, int colorIndex) {
        int width = Camera.CLASSIC_TILE_WIDTH;
        int height = Camera.CLASSIC_TILE_HEIGHT;
        byte[] pixels = new byte[width * height];
        for (int y = 0; y < height; y++) {
            int span = IsoDiamondLayout.rowWidth(y, width, height);
            int startX = IsoDiamondLayout.rowStartX(y, width, height);
            for (int x = 0; x < span; x++) {
                pixels[y * width + startX + x] = (byte) colorIndex;
            }
        }
        return new TmpTile(
                AssetId.of(AssetKind.TMP, TILESET_ID.name() + "#" + column + "," + row),
                column,
                row,
                width,
                height,
                column,
                row,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                pixels,
                null,
                null);
    }
}
