package org.openra2.client.ui;

import java.util.List;
import java.util.Objects;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.scene.MemorySceneAssets;

/**
 * 实时雷达小地图使用的调色盘与动态精灵槽位资产定义。
 *
 * <p>调色盘索引 {@code 0..31} 保留给黑幕、底框、固定地形类型色与单位/视口高亮色，{@code 32..247} 映射为 6×6×6 RGB 量化色立方（{@code 32 +
 * r * 36 + g * 6 + b}），可直接渲染原版 {@code TMP} 图块的逐格雷达配色及战争迷雾压暗色。
 */
public final class RadarMinimapAssets {

    /** 默认原版侧边栏雷达绘图内框宽度（像素）。 */
    public static final int DEFAULT_WIDTH = 144;

    /** 默认侧边栏雷达绘图内框高度（像素）。 */
    public static final int DEFAULT_HEIGHT = 96;

    /** 雷达专用调色盘资产标识。 */
    public static final AssetId RADAR_PALETTE_ID = AssetId.of(AssetKind.PAL, "openra2-radar.pal");

    /** 雷达动态小地图单帧精灵资产标识。 */
    public static final AssetId RADAR_SPRITE_ID =
            AssetId.of(AssetKind.SHP, "openra2-radar-map.shp");

    /** 索引 0：透明像素。 */
    public static final int INDEX_TRANSPARENT = 0;

    /** 索引 1：未探索黑幕（纯黑）。 */
    public static final int INDEX_SHROUD = 1;

    /** 索引 2：雷达底盘背景深灰蓝。 */
    public static final int INDEX_BACKGROUND = 2;

    /** 索引 3：雷达外框描边灰蓝。 */
    public static final int INDEX_BORDER = 3;

    /** 索引 4：普通平地（当前视野内）。 */
    public static final int INDEX_CLEAR_VISIBLE = 4;

    /** 索引 5：普通平地（已探索迷雾）。 */
    public static final int INDEX_CLEAR_FOG = 5;

    /** 索引 6：水域地形（当前视野内）。 */
    public static final int INDEX_WATER_VISIBLE = 6;

    /** 索引 7：水域地形（已探索迷雾）。 */
    public static final int INDEX_WATER_FOG = 7;

    /** 索引 8：崖壁/不可通行障碍（当前视野内）。 */
    public static final int INDEX_BLOCKED_VISIBLE = 8;

    /** 索引 9：崖壁/不可通行障碍（已探索迷雾）。 */
    public static final int INDEX_BLOCKED_FOG = 9;

    /** 索引 10：矿石区（当前视野内）。 */
    public static final int INDEX_ORE_VISIBLE = 10;

    /** 索引 11：矿石区（已探索迷雾）。 */
    public static final int INDEX_ORE_FOG = 11;

    /** 索引 12：本地己方单位/建筑亮点（亮蓝）。 */
    public static final int INDEX_FRIENDLY = 12;

    /** 索引 13：本地已选中己方单位亮点（高亮白）。 */
    public static final int INDEX_FRIENDLY_SELECTED = 13;

    /** 索引 14：视野内或已侦测敌方单位/建筑亮点（亮红）。 */
    public static final int INDEX_ENEMY = 14;

    /** 索引 15：中立单位或建筑亮点（淡黄）。 */
    public static final int INDEX_NEUTRAL = 15;

    /** 索引 16：摄像机当前世界视口矩形框（纯白）。 */
    public static final int INDEX_VIEWPORT = 16;

    private static final int CUBE_OFFSET = 32;
    private static final int CUBE_STEPS = 6;

    /** 禁止实例化。 */
    private RadarMinimapAssets() {}

    /**
     * 幂等地向目标场景资产构建器注册雷达调色盘与占位动态精灵。
     *
     * @param builder 场景资产构建器，不得为 {@code null}
     * @throws NullPointerException 若 {@code builder} 为 {@code null}
     */
    public static void register(MemorySceneAssets.Builder builder) {
        Objects.requireNonNull(builder, "builder");
        if (builder.hasSprite(RADAR_SPRITE_ID)) {
            return;
        }
        byte[] blank = new byte[DEFAULT_WIDTH * DEFAULT_HEIGHT];
        builder.addPalette(palette())
                .addSprite(
                        ShpFile.ofFrames(
                                RADAR_SPRITE_ID, DEFAULT_WIDTH, DEFAULT_HEIGHT, List.of(blank)));
    }

    /**
     * 将 {@code [0, 255]} RGB 颜色量化到保留区之外的 6×6×6 雷达调色盘索引。
     *
     * @param red 红通道，将钳制至 {@code [0, 255]}
     * @param green 绿通道，将钳制至 {@code [0, 255]}
     * @param blue 蓝通道，将钳制至 {@code [0, 255]}
     * @return 落在 {@code [32, 247]} 范围内的调色盘字节索引
     */
    public static byte quantizeRgb(int red, int green, int blue) {
        int qr = quantizeChannel(red);
        int qg = quantizeChannel(green);
        int qb = quantizeChannel(blue);
        return (byte) (CUBE_OFFSET + qr * 36 + qg * 6 + qb);
    }

    /** 构造 256 色雷达专用调色盘。 */
    private static PalFile palette() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];

        setColor(reds, greens, blues, INDEX_SHROUD, 0, 0, 0);
        setColor(reds, greens, blues, INDEX_BACKGROUND, 14, 18, 24);
        setColor(reds, greens, blues, INDEX_BORDER, 84, 96, 112);

        setColor(reds, greens, blues, INDEX_CLEAR_VISIBLE, 74, 108, 62);
        setColor(reds, greens, blues, INDEX_CLEAR_FOG, 38, 56, 32);

        setColor(reds, greens, blues, INDEX_WATER_VISIBLE, 46, 94, 162);
        setColor(reds, greens, blues, INDEX_WATER_FOG, 24, 50, 86);

        setColor(reds, greens, blues, INDEX_BLOCKED_VISIBLE, 110, 96, 78);
        setColor(reds, greens, blues, INDEX_BLOCKED_FOG, 56, 48, 40);

        setColor(reds, greens, blues, INDEX_ORE_VISIBLE, 224, 184, 52);
        setColor(reds, greens, blues, INDEX_ORE_FOG, 118, 96, 28);

        setColor(reds, greens, blues, INDEX_FRIENDLY, 64, 168, 255);
        setColor(reds, greens, blues, INDEX_FRIENDLY_SELECTED, 255, 255, 255);
        setColor(reds, greens, blues, INDEX_ENEMY, 236, 52, 52);
        setColor(reds, greens, blues, INDEX_NEUTRAL, 224, 212, 96);
        setColor(reds, greens, blues, INDEX_VIEWPORT, 255, 255, 255);

        for (int r = 0; r < CUBE_STEPS; r++) {
            for (int g = 0; g < CUBE_STEPS; g++) {
                for (int b = 0; b < CUBE_STEPS; b++) {
                    int idx = CUBE_OFFSET + r * 36 + g * 6 + b;
                    reds[idx] = r * 51;
                    greens[idx] = g * 51;
                    blues[idx] = b * 51;
                }
            }
        }
        return PalFile.ofRgb(RADAR_PALETTE_ID, reds, greens, blues);
    }

    /** 将 0–255 单通道颜色量化至 {@code [0, 5]}。 */
    private static int quantizeChannel(int value) {
        int clamped = Math.max(0, Math.min(255, value));
        return (clamped * (CUBE_STEPS - 1) + 127) / 255;
    }

    /** 设置指定调色盘项的 8 位 RGB 分量。 */
    private static void setColor(
            int[] reds, int[] greens, int[] blues, int index, int red, int green, int blue) {
        reds[index] = red;
        greens[index] = green;
        blues[index] = blue;
    }
}
