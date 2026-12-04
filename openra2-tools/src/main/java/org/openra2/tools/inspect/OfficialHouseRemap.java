package org.openra2.tools.inspect;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.pal.PalFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniSection;

/**
 * 按原版 {@code Palette::Remap} 把单位调色盘第 16–31 项换成所属阵营颜色。
 *
 * <p>RA2/YR 把建筑、载具、步兵和飞行器默认视为可重映射；艺术节里的 {@code Remapable=} 只在 TS 生效，本引擎按 RA2 处理时忽略它。{@code
 * TerrainPalette} 或 {@code AnimPalette} 会关掉重映射。{@code Neutral} 与 {@code Special} 在游戏里被写死为 {@code
 * LightGrey}，不读他们自己的 {@code Color=}。
 */
public final class OfficialHouseRemap {

    /** 原版写入阵营色的起始调色盘下标。 */
    public static final int REMAP_START = 16;

    /** 阵营色阶数量。 */
    public static final int REMAP_COUNT = 16;

    /** {@code Neutral}/{@code Special} 在规则里找不到 {@code LightGrey} 时的后备 HSV。 */
    public static final Hsv LIGHT_GREY_FALLBACK = new Hsv(0, 0, 240);

    /** 禁止实例化。 */
    private OfficialHouseRemap() {}

    /**
     * 一个规则 {@code [Colors]} 里的 HSV 三元组，分量与原版一样按 0–255 解释。
     *
     * @param hue 色相
     * @param saturation 饱和度
     * @param value 明度
     */
    public record Hsv(int hue, int saturation, int value) {

        /**
         * 校验分量范围。
         *
         * @throws IllegalArgumentException 若任一分量越出 {@code [0, 255]}
         */
        public Hsv {
            if (hue < 0
                    || hue > 255
                    || saturation < 0
                    || saturation > 255
                    || value < 0
                    || value > 255) {
                throw new IllegalArgumentException(
                        "HSV 分量必须位于 [0, 255]: " + hue + "," + saturation + "," + value);
            }
        }
    }

    /**
     * 为阵营色调色盘构造逻辑标识。
     *
     * @param owner 所属方名称，不得为 {@code null} 或空白
     * @return 标识，永不为 {@code null}
     */
    public static AssetId paletteId(String owner) {
        String name = requireName(owner);
        return AssetId.of(AssetKind.PAL, "openra2-house:" + name.toLowerCase(Locale.ROOT) + ".pal");
    }

    /**
     * 解析 {@code h,s,v} 文本。
     *
     * @param raw 规则值，不得为 {@code null}
     * @return 颜色；格式不合法时为空
     */
    public static Optional<Hsv> parseHsv(String raw) {
        Objects.requireNonNull(raw, "raw");
        String[] parts = raw.split(",", -1);
        if (parts.length < 3) {
            return Optional.empty();
        }
        try {
            int hue = Integer.parseInt(parts[0].strip());
            int saturation = Integer.parseInt(parts[1].strip());
            int value = Integer.parseInt(parts[2].strip());
            if (hue < 0
                    || hue > 255
                    || saturation < 0
                    || saturation > 255
                    || value < 0
                    || value > 255) {
                return Optional.empty();
            }
            return Optional.of(new Hsv(hue, saturation, value));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    /**
     * 读取规则里某个命名颜色。
     *
     * @param rules 规则，可为 {@code null}
     * @param colorName 颜色名，例如 {@code LightGrey}
     * @return 颜色；找不到时为空
     */
    public static Optional<Hsv> namedColor(IniDocument rules, String colorName) {
        if (rules == null || colorName == null || colorName.isBlank()) {
            return Optional.empty();
        }
        Optional<IniSection> colors = rules.section("Colors");
        if (colors.isEmpty()) {
            return Optional.empty();
        }
        return colors.get().get(colorName).flatMap(OfficialHouseRemap::parseHsv);
    }

    /**
     * 按官方房屋逻辑解析所属方颜色。
     *
     * @param rules 规则，可为 {@code null}
     * @param owner 所属方，不得为 {@code null}
     * @return HSV，永不为 {@code null}
     */
    public static Hsv houseColor(IniDocument rules, String owner) {
        String name = requireName(owner);
        if (isNeutralHouse(name)) {
            return namedColor(rules, "LightGrey").orElse(LIGHT_GREY_FALLBACK);
        }
        String colorName = countryColorName(rules, name);
        if (colorName == null || colorName.isBlank()) {
            return namedColor(rules, "LightGrey").orElse(LIGHT_GREY_FALLBACK);
        }
        return namedColor(rules, colorName)
                .orElse(namedColor(rules, "LightGrey").orElse(LIGHT_GREY_FALLBACK));
    }

    /**
     * 判断是否为游戏写死成浅灰的中立房屋。
     *
     * @param owner 所属方
     * @return 若为 Neutral 或 Special 返回 {@code true}
     */
    public static boolean isNeutralHouse(String owner) {
        if (owner == null) {
            return false;
        }
        String name = owner.strip();
        return name.equalsIgnoreCase("Neutral") || name.equalsIgnoreCase("Special");
    }

    /**
     * 复制单位调色盘并把第 16–31 项换成阵营色阶，算法对齐 ccmaps-net {@code Palette.Remap} / gamemd {@code 0x0068C3B0}。
     *
     * @param source 原调色盘，不得为 {@code null}
     * @param color 阵营 HSV，不得为 {@code null}
     * @param id 新调色盘标识，不得为 {@code null}
     * @return 重映射后的调色盘，永不为 {@code null}
     */
    public static PalFile remap(PalFile source, Hsv color, AssetId id) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(color, "color");
        Objects.requireNonNull(id, "id");
        int[] reds = new int[PalFile.SIZE];
        int[] greens = new int[PalFile.SIZE];
        int[] blues = new int[PalFile.SIZE];
        for (int i = 0; i < PalFile.SIZE; i++) {
            reds[i] = source.red(i);
            greens[i] = source.green(i);
            blues[i] = source.blue(i);
        }
        for (int i = 0; i < REMAP_COUNT; i++) {
            // 明度角：i=0 时为 11.25°，其余为 20 + 14i/3 度；饱和度角为 50 + 8i/3 度。下面是二进制里的弧度双精度常数。
            double valueAngle =
                    i == 0 ? 0.19634954084936207 : i * 0.08144869842640204 + 0.3490658503988659;
            double saturationAngle = i * 0.046542113386515455 + 0.8726646259971648;
            int[] rgb =
                    engineHsvToRgb(
                            color.hue(),
                            (int) (Math.sin(saturationAngle) * color.saturation()),
                            (int) (Math.cos(valueAngle) * color.value()));
            // 引擎先把 8 位结果压回 6 位再写入 PAL，这里按同样公式扩展回 8 位，以免与 six-bit 源盘混用。
            int red6 = rgb[0] * 63 / 255;
            int green6 = rgb[1] * 63 / 255;
            int blue6 = rgb[2] * 63 / 255;
            reds[REMAP_START + i] = expandSixBit(red6);
            greens[REMAP_START + i] = expandSixBit(green6);
            blues[REMAP_START + i] = expandSixBit(blue6);
        }
        return PalFile.ofRgb(id, reds, greens, blues);
    }

    /**
     * 原版 {@code 0x00517440} 的整数 HSV→RGB，色相按 255 而不是 256 或 360 分割。
     *
     * @param hue 色相 0–255
     * @param saturation 饱和度（已乘正弦后可能为负，按原版截断到 int）
     * @param value 明度（已乘余弦后可能为负）
     * @return 长度为 3 的 8 位 RGB
     */
    public static int[] engineHsvToRgb(int hue, int saturation, int value) {
        int h = hue & 0xFF;
        int s = clampChannel(saturation);
        int v = clampChannel(value);
        int sector = h * 6 / 255;
        int frac = h * 6 % 255;
        int p = (255 - s) * v / 255;
        int q = (255 - frac * s / 255) * v / 255;
        int t = (255 - (255 - frac) * s / 255) * v / 255;
        return switch (sector) {
            case 1 -> new int[] {q, v, p};
            case 2 -> new int[] {p, v, t};
            case 3 -> new int[] {p, q, v};
            case 4 -> new int[] {t, p, v};
            case 5 -> new int[] {v, p, q};
            default -> new int[] {v, t, p};
        };
    }

    /**
     * 艺术节是否关掉重映射。RA2 默认建筑/载具可重映射，只有地形盘或动画盘会取消。
     *
     * @param art 艺术表，可为 {@code null}
     * @param typeName 类型名
     * @param image 图像名
     * @return 若应重映射返回 {@code true}
     */
    public static boolean isRemappable(IniDocument art, String typeName, String image) {
        Optional<IniSection> section = artSection(art, typeName, image);
        if (section.isEmpty()) {
            return true;
        }
        IniSection body = section.get();
        return !body.getBoolean("TerrainPalette", false) && !body.getBoolean("AnimPalette", false);
    }

    private static Optional<IniSection> artSection(IniDocument art, String typeName, String image) {
        if (art == null) {
            return Optional.empty();
        }
        if (typeName != null && !typeName.isBlank()) {
            Optional<IniSection> section = art.section(typeName);
            if (section.isPresent()) {
                return section;
            }
        }
        if (image != null && !image.isBlank()) {
            return art.section(image);
        }
        return Optional.empty();
    }

    private static String countryColorName(IniDocument rules, String owner) {
        if (rules == null) {
            return null;
        }
        Optional<IniSection> country = rules.section(owner);
        if (country.isPresent()) {
            String color = country.get().get("Color").orElse("").strip();
            if (!color.isEmpty()) {
                return color;
            }
        }
        return null;
    }

    private static String requireName(String owner) {
        Objects.requireNonNull(owner, "owner");
        String name = owner.strip();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("所属方名称不能为空白");
        }
        return name;
    }

    private static int clampChannel(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > 255) {
            return 255;
        }
        return value;
    }

    private static int expandSixBit(int value) {
        int clamped = clampChannel(value);
        return (clamped << 2) | (clamped >> 4);
    }
}
