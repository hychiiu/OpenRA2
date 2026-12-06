package org.openra2.renderer.palette;

import java.util.Locale;
import java.util.Objects;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.pal.Palette;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/**
 * 按地图环境光、高度梯度与单位额外光参数为体素单位计算加光调色盘。
 *
 * <p>计算 {@code Ambient - Ground + Level * z + Extra*Light} 并量化到 31 档强度，再对源调色盘缩放；对象调色盘中的特殊保留段
 * 240–254 保持原值。
 */
public final class AmbientPaletteLighting {

    /** 对象调色盘中不参与加光的起始下标（含）。 */
    public static final int OBJECT_UNLIT_START = 240;

    /** 对象调色盘中不参与加光的结束下标（含）。 */
    public static final int OBJECT_UNLIT_END = 254;

    /** 亮度量化阶梯分母。 */
    public static final int INTENSITY_STEPS = 31;

    private final double ambient;
    private final double ground;
    private final double level;
    private final double red;
    private final double green;
    private final double blue;
    private final double extraUnitLight;
    private final double extraAircraftLight;

    /**
     * 构造不可变的地图环境光与实体加亮计算器。
     *
     * @param ambient 基础环境光强度
     * @param ground 地面额外光照强度
     * @param level 高度光照缩放系数
     * @param red 红色通道环境光倍率
     * @param green 绿色通道环境光倍率
     * @param blue 蓝色通道环境光倍率
     * @param extraUnitLight 地面单位额外亮度偏移
     * @param extraAircraftLight 空中单位额外亮度偏移
     */
    private AmbientPaletteLighting(
            double ambient,
            double ground,
            double level,
            double red,
            double green,
            double blue,
            double extraUnitLight,
            double extraAircraftLight) {
        this.ambient = ambient;
        this.ground = ground;
        this.level = level;
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.extraUnitLight = extraUnitLight;
        this.extraAircraftLight = extraAircraftLight;
    }

    /**
     * 用显式环境光与额外光参数构造光照计算器。
     *
     * @param ambient 地图 Ambient
     * @param ground 地图 Ground
     * @param level 地图 Level
     * @param red 红色倍率
     * @param green 绿色倍率
     * @param blue 蓝色倍率
     * @param extraUnitLight 地面载具额外光 {@code ExtraUnitLight}
     * @param extraAircraftLight 飞行器额外光 {@code ExtraAircraftLight}
     * @return 光照计算器，永不为 {@code null}
     */
    public static AmbientPaletteLighting of(
            double ambient,
            double ground,
            double level,
            double red,
            double green,
            double blue,
            double extraUnitLight,
            double extraAircraftLight) {
        return new AmbientPaletteLighting(
                ambient, ground, level, red, green, blue, extraUnitLight, extraAircraftLight);
    }

    /**
     * 返回地面载具使用的额外光参数。
     *
     * @return {@code ExtraUnitLight}
     */
    public double extraUnitLight() {
        return extraUnitLight;
    }

    /**
     * 返回飞行器使用的额外光参数。
     *
     * @return {@code ExtraAircraftLight}
     */
    public double extraAircraftLight() {
        return extraAircraftLight;
    }

    /**
     * 判断地图 {@code Level} 是否随单元格高度变化。
     *
     * @return 若 {@code Level} 非零返回 {@code true}
     */
    public boolean usesLevel() {
        return level != 0.0;
    }

    /**
     * 把连续亮度值量化到 31 档后再还原为浮点倍率。
     *
     * @param intensity 连续亮度
     * @return 量化后的亮度倍率
     */
    public static double quantizeIntensity(double intensity) {
        int brightness = (int) (intensity * 1000.0);
        if (brightness < 0) {
            brightness = 0;
        } else if (brightness > 2000) {
            brightness = 2000;
        }
        int shade = Math.min(254, (261 * brightness) >> 11);
        int quantized = Math.min(62, 127 * shade * 62 / 32258);
        return quantized / (double) INTENSITY_STEPS;
    }

    /**
     * 为体素调色盘生成稳定标识，便于按所属方、额外光和高度缓存。
     *
     * @param ownerKey 所属方，未重映射时用 {@code "-"}
     * @param extraLight 本次叠加的额外光
     * @param cellZ 所在格高度
     * @return 调色盘标识，永不为 {@code null}
     */
    public AssetId paletteId(String ownerKey, double extraLight, int cellZ) {
        String owner = ownerKey == null || ownerKey.isBlank() ? "-" : ownerKey.strip();
        int zKey = usesLevel() ? cellZ : 0;
        return AssetId.of(
                AssetKind.PAL,
                String.format(
                        Locale.ROOT,
                        "openra2-voxellight:%s:e%.6f:z%d.pal",
                        owner.toLowerCase(Locale.ROOT),
                        extraLight,
                        zKey));
    }

    /**
     * 把源调色盘按环境光与额外光重算为 8 位 RGB 调色盘。
     *
     * @param source 源调色盘，不得为 {@code null}
     * @param id 结果标识，不得为 {@code null}
     * @param extraLight {@code ExtraUnitLight} 或 {@code ExtraAircraftLight}
     * @param cellZ 所在格高度
     * @return 加光后的调色盘，永不为 {@code null}
     * @throws NullPointerException 若 {@code source} 或 {@code id} 为 {@code null}
     */
    public PalFile apply(PalFile source, AssetId id, double extraLight, int cellZ) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(id, "id");
        double ambientMult =
                clamp(ambient - ground + level * (double) cellZ + extraLight, 0.0, 2.0);
        double redMult = clamp(red, 0.0, 2.0);
        double greenMult = clamp(green, 0.0, 2.0);
        double blueMult = clamp(blue, 0.0, 2.0);
        double biggest = Math.max(redMult, Math.max(greenMult, blueMult));
        final double rm;
        final double gm;
        final double bm;
        if (biggest < 0.001) {
            rm = 0.0;
            gm = 0.0;
            bm = 0.0;
        } else {
            double intensity = quantizeIntensity(Math.min(ambientMult * biggest, 2.0));
            rm = intensity * (redMult / biggest);
            gm = intensity * (greenMult / biggest);
            bm = intensity * (blueMult / biggest);
        }
        int[] reds = new int[Palette.SIZE];
        int[] greens = new int[Palette.SIZE];
        int[] blues = new int[Palette.SIZE];
        for (int i = 0; i < Palette.SIZE; i++) {
            if (i >= OBJECT_UNLIT_START && i <= OBJECT_UNLIT_END) {
                reds[i] = source.red(i);
                greens[i] = source.green(i);
                blues[i] = source.blue(i);
            } else {
                reds[i] = scaleChannel(source.red(i), rm);
                greens[i] = scaleChannel(source.green(i), gm);
                blues[i] = scaleChannel(source.blue(i), bm);
            }
        }
        return PalFile.ofRgb(id, reds, greens, blues);
    }

    /**
     * 按浮点亮度倍率缩放单个 8 位颜色通道并裁剪至 {@code [0, 255]}。
     *
     * @param channel 原始 8 位颜色通道值
     * @param multiplier 亮度缩放倍率
     * @return 裁剪后的 8 位通道值
     */
    static int scaleChannel(int channel, double multiplier) {
        int scaled = (int) (channel * multiplier);
        if (scaled < 0) {
            return 0;
        }
        if (scaled > 255) {
            return 255;
        }
        return scaled;
    }

    /**
     * 将双精度浮点值限制在闭区间 {@code [min, max]} 内。
     *
     * @param value 待裁剪的输入值
     * @param min 允许的最小值
     * @param max 允许的最大值
     * @return 钳位后的双精度浮点结果
     */
    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
