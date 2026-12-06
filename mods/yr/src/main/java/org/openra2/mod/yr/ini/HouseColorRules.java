package org.openra2.mod.yr.ini;

import java.util.Objects;
import java.util.Optional;

/**
 * 解析规则与艺术表中的阵营颜色、重映射开关与 HSV 色值。
 *
 * <p>{@code Neutral} 与 {@code Special} 按原版规则固定使用 {@code LightGrey}，而建筑与单位默认可重映射，只有 {@code
 * TerrainPalette=yes} 或 {@code AnimPalette=yes} 会关闭阵营染色。
 */
public final class HouseColorRules {

    /** {@code Neutral} 与 {@code Special} 在规则缺失 {@code LightGrey} 时的缺省 HSV。 */
    public static final HsvColor LIGHT_GREY_FALLBACK = new HsvColor(0, 0, 240);

    /** 禁止实例化。 */
    private HouseColorRules() {}

    /**
     * 规则 {@code [Colors]} 节里的 0–255 刻度 HSV 三元组。
     *
     * @param hue 色相，位于 {@code [0, 255]}
     * @param saturation 饱和度，位于 {@code [0, 255]}
     * @param value 明度，位于 {@code [0, 255]}
     */
    public record HsvColor(int hue, int saturation, int value) {

        /**
         * 校验 HSV 分量范围。
         *
         * @throws IllegalArgumentException 若任一分量越出 {@code [0, 255]}
         */
        public HsvColor {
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
     * 解析 {@code h,s,v} 文本。
     *
     * @param raw 规则值，不得为 {@code null}
     * @return 颜色；格式不合法时为空
     * @throws NullPointerException 若 {@code raw} 为 {@code null}
     */
    public static Optional<HsvColor> parseHsv(String raw) {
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
            return Optional.of(new HsvColor(hue, saturation, value));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    /**
     * 读取规则 {@code [Colors]} 里的命名颜色。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param colorName 颜色名，例如 {@code LightGrey}
     * @return 颜色；找不到或格式无效时为空
     */
    public static Optional<HsvColor> namedColor(IniDocument rules, String colorName) {
        if (rules == null || colorName == null || colorName.isBlank()) {
            return Optional.empty();
        }
        Optional<IniSection> colors = rules.section("Colors");
        if (colors.isEmpty()) {
            return Optional.empty();
        }
        return colors.get().get(colorName).flatMap(HouseColorRules::parseHsv);
    }

    /**
     * 按阵营/国家规则解析所属方颜色。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param owner 所属方名称，不得为 {@code null} 或空白
     * @return 解析得到的 HSV；缺失时回退为浅灰
     * @throws NullPointerException 若 {@code owner} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code owner} 为空白
     */
    public static HsvColor houseColor(IniDocument rules, String owner) {
        String name = requireOwner(owner);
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
     * 判断是否为固定使用浅灰颜色的中立所属方。
     *
     * @param owner 所属方名称，可为 {@code null}
     * @return 若为 {@code Neutral} 或 {@code Special} 返回 {@code true}
     */
    public static boolean isNeutralHouse(String owner) {
        if (owner == null) {
            return false;
        }
        String name = owner.strip();
        return name.equalsIgnoreCase("Neutral") || name.equalsIgnoreCase("Special");
    }

    /**
     * 判断对象艺术节是否允许阵营重映射。RA2/YR 中建筑与单位默认可重映射，仅在启用 {@code TerrainPalette} 或 {@code AnimPalette} 时关闭。
     *
     * @param art 艺术表文档，可为 {@code null}
     * @param typeName 类型名
     * @param image 图像名
     * @return 若应执行阵营色重映射返回 {@code true}
     */
    public static boolean isRemappable(IniDocument art, String typeName, String image) {
        Optional<IniSection> section = UnitVisualRules.artSection(art, typeName, image);
        if (section.isEmpty()) {
            return true;
        }
        IniSection body = section.get();
        return !body.getBoolean("TerrainPalette", false) && !body.getBoolean("AnimPalette", false);
    }

    /**
     * 读取指定所属方或国家条目中配置的原始颜色名称。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param owner 所属方名称，不可为 {@code null}
     * @return 配置的颜色名称；未配置或规则文档为空时返回 {@code null}
     */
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

    /**
     * 校验并规范化所属方名称。
     *
     * @param owner 待校验的所属方名称
     * @return 去除首尾空白后的所属方名称
     * @throws NullPointerException 当 {@code owner} 为 {@code null} 时抛出
     * @throws IllegalArgumentException 当 {@code owner} 去除空白后为空时抛出
     */
    private static String requireOwner(String owner) {
        Objects.requireNonNull(owner, "owner");
        String name = owner.strip();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("所属方名称不能为空白");
        }
        return name;
    }
}
