package org.openra2.renderer.palette;

import java.util.Objects;
import java.util.Optional;

/**
 * 阵营色的 HSV 三元组，各分量按 0–255 量化。
 *
 * @param hue 色相，位于 {@code [0, 255]}
 * @param saturation 饱和度，位于 {@code [0, 255]}
 * @param value 明度，位于 {@code [0, 255]}
 */
public record HouseColorHsv(int hue, int saturation, int value) {

    /** 中立势力找不到 {@code LightGrey} 时的缺省浅灰。 */
    public static final HouseColorHsv LIGHT_GREY_FALLBACK = new HouseColorHsv(0, 0, 240);

    /**
     * 校验 HSV 分量范围。
     *
     * @throws IllegalArgumentException 若任一分量越出 {@code [0, 255]}
     */
    public HouseColorHsv {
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

    /**
     * 解析 {@code h,s,v} 逗号分隔文本。
     *
     * @param raw 原始文本，不得为 {@code null}
     * @return 解析结果；格式或范围不合法时为空
     * @throws NullPointerException 若 {@code raw} 为 {@code null}
     */
    public static Optional<HouseColorHsv> parse(String raw) {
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
            return Optional.of(new HouseColorHsv(hue, saturation, value));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }
}
