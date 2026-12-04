package org.openra2.tools.inspect;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.pal.Palette;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniSection;
import org.openra2.mod.yr.map.YrMapDocument;

/**
 * 按官方 {@code Palette.ApplyLighting}（仅 Ambient，不加地表/高度染色）再 {@code AddLight}，用于体素单位调色盘。
 *
 * <p>对齐 ccmaps-net {@code Map.LoadPalettes}：载具与飞机调色盘的 {@code LightingType} 都是 {@code Ambient}，先算
 * {@code Ambient - Ground + Level * z}，再给 {@code UnitObject} 加上 {@code ExtraUnitLight}、给 {@code
 * AircraftObject} 加上 {@code ExtraAircraftLight}，最后经 {@code QuantizeTsIntensity} 压到 31 档。颜色 240–254
 * 保持原值（对象盘约定）。本类只作用于体素；建筑与 SHP 载具仍用未加光的阵营盘。
 */
public final class OfficialAmbientLighting {

    /** 对象调色盘中不参与加光的起始下标（含）。 */
    public static final int OBJECT_UNLIT_START = 240;

    /** 对象调色盘中不参与加光的结束下标（含）。 */
    public static final int OBJECT_UNLIT_END = 254;

    /** 官方 {@code QuantizeTsIntensity} 的分母。 */
    public static final int TS_INTENSITY_STEPS = 31;

    private final double ambient;
    private final double ground;
    private final double level;
    private final double red;
    private final double green;
    private final double blue;
    private final double extraUnitLight;
    private final double extraAircraftLight;

    private OfficialAmbientLighting(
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
     * 从地图 {@code [Lighting]} 与规则 {@code [AudioVisual]} 读出官方加光参数。缺省与游戏一致：环境光与 RGB 倍率为 1，{@code
     * Ground}/{@code Level} 与额外光为 0。
     *
     * @param document 地图，不得为 {@code null}
     * @param rules 规则，可为 {@code null}
     * @return 加光参数，永不为 {@code null}
     */
    public static OfficialAmbientLighting from(YrMapDocument document, IniDocument rules) {
        Objects.requireNonNull(document, "document");
        return fromSections(
                document.section("Lighting"),
                rules == null ? Optional.empty() : rules.section("AudioVisual"));
    }

    /**
     * 从已解析的 INI 节构造，供测试或调用方已经取到节时使用。
     *
     * @param lighting 地图 {@code [Lighting]}，可空
     * @param audio 规则 {@code [AudioVisual]}，可空
     * @return 加光参数，永不为 {@code null}
     */
    public static OfficialAmbientLighting fromSections(
            Optional<IniSection> lighting, Optional<IniSection> audio) {
        Optional<IniSection> light = lighting == null ? Optional.empty() : lighting;
        Optional<IniSection> audiovisual = audio == null ? Optional.empty() : audio;
        return of(
                readDouble(light, "Ambient", 1.0),
                readDouble(light, "Ground", 0.0),
                readDouble(light, "Level", 0.0),
                readDouble(light, "Red", 1.0),
                readDouble(light, "Green", 1.0),
                readDouble(light, "Blue", 1.0),
                readDouble(audiovisual, "ExtraUnitLight", 0.0),
                readDouble(audiovisual, "ExtraAircraftLight", 0.0));
    }

    /**
     * 用显式参数构造，供测试或无地图调用。
     *
     * @param ambient 地图 Ambient
     * @param ground 地图 Ground
     * @param level 地图 Level
     * @param red 红色倍率
     * @param green 绿色倍率
     * @param blue 蓝色倍率
     * @param extraUnitLight {@code ExtraUnitLight}
     * @param extraAircraftLight {@code ExtraAircraftLight}
     * @return 加光参数，永不为 {@code null}
     */
    public static OfficialAmbientLighting of(
            double ambient,
            double ground,
            double level,
            double red,
            double green,
            double blue,
            double extraUnitLight,
            double extraAircraftLight) {
        return new OfficialAmbientLighting(
                ambient, ground, level, red, green, blue, extraUnitLight, extraAircraftLight);
    }

    /**
     * 规则里给地面载具（含放在 {@code [Units]} 的飞机）加的额外光。
     *
     * @return {@code ExtraUnitLight}
     */
    public double extraUnitLight() {
        return extraUnitLight;
    }

    /**
     * 规则里给 {@code [Aircraft]} 节预放飞机加的额外光。
     *
     * @return {@code ExtraAircraftLight}
     */
    public double extraAircraftLight() {
        return extraAircraftLight;
    }

    /**
     * 地图 {@code Level} 是否随高度变化。为假时加光盘不必按格子高度分份。
     *
     * @return 若 {@code Level} 非零返回 {@code true}
     */
    public boolean usesLevel() {
        return level != 0.0;
    }

    /**
     * 官方 {@code PaletteHelpers.QuantizeTsIntensity}：把连续亮度压到 31 档后再还原。
     *
     * @param intensity 连续亮度
     * @return 量化后的亮度
     */
    public static double quantizeTsIntensity(double intensity) {
        int brightness = (int) (intensity * 1000.0);
        if (brightness < 0) {
            brightness = 0;
        } else if (brightness > 2000) {
            brightness = 2000;
        }
        int shade = Math.min(254, (261 * brightness) >> 11);
        int quantized = Math.min(62, 127 * shade * 62 / 32258);
        return quantized / (double) TS_INTENSITY_STEPS;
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
     * 把源盘按 Ambient + 额外光重算为 8 位 RGB。源盘应已是 8 位（含阵营重映射后的盘）。
     *
     * @param source 源调色盘，不得为 {@code null}
     * @param id 结果标识，不得为 {@code null}
     * @param extraLight {@code ExtraUnitLight} 或 {@code ExtraAircraftLight}
     * @param cellZ 所在格高度
     * @return 加光后的调色盘，永不为 {@code null}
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
            double intensity = quantizeTsIntensity(Math.min(ambientMult * biggest, 2.0));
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
     * 按官方 {@code Recalculate} 把 8 位通道乘以倍率并截断到 {@code [0, 255]}。
     *
     * @param channel 8 位通道
     * @param multiplier 量化后的通道倍率
     * @return 结果通道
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

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double readDouble(Optional<IniSection> section, String key, double fallback) {
        if (section.isEmpty()) {
            return fallback;
        }
        Optional<String> raw = section.get().get(key);
        if (raw.isEmpty() || raw.get().isBlank()) {
            return fallback;
        }
        try {
            return Double.parseDouble(raw.get().strip());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
