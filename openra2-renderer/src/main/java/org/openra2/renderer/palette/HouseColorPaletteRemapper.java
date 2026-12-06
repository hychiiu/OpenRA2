package org.openra2.renderer.palette;

import java.util.Locale;
import java.util.Objects;
import org.openra2.assets.pal.PalFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/** 把单位调色盘第 16–31 项重映射为所属阵营色阶。 */
public final class HouseColorPaletteRemapper {

    /** 写入阵营色阶的起始调色盘下标。 */
    public static final int REMAP_START = 16;

    /** 阵营色阶数量。 */
    public static final int REMAP_COUNT = 16;

    /** 禁止实例化。 */
    private HouseColorPaletteRemapper() {}

    /**
     * 为所属方构造阵营调色盘逻辑标识。
     *
     * @param owner 所属方名称，不得为 {@code null} 或空白
     * @return 调色盘标识，永不为 {@code null}
     * @throws NullPointerException 若 {@code owner} 为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     */
    public static AssetId paletteId(String owner) {
        Objects.requireNonNull(owner, "owner");
        String name = owner.strip();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("所属方名称不能为空白");
        }
        return AssetId.of(AssetKind.PAL, "openra2-house:" + name.toLowerCase(Locale.ROOT) + ".pal");
    }

    /**
     * 复制源调色盘并将下标 16–31 替换为指定阵营色的 16 档色阶。
     *
     * @param source 源调色盘，不得为 {@code null}
     * @param color 阵营 HSV，不得为 {@code null}
     * @param id 新调色盘标识，不得为 {@code null}
     * @return 重映射后的调色盘，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static PalFile remap(PalFile source, HouseColorHsv color, AssetId id) {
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
            double valueAngle =
                    i == 0 ? 0.19634954084936207 : i * 0.08144869842640204 + 0.3490658503988659;
            double saturationAngle = i * 0.046542113386515455 + 0.8726646259971648;
            int[] rgb =
                    hsvToRgb(
                            color.hue(),
                            (int) (Math.sin(saturationAngle) * color.saturation()),
                            (int) (Math.cos(valueAngle) * color.value()));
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
     * 整数 HSV 到 8 位 RGB 换算，色相按 255 等分。
     *
     * @param hue 色相 0–255
     * @param saturation 饱和度（可超出范围，内部钳位到 0–255）
     * @param value 明度（可超出范围，内部钳位到 0–255）
     * @return 长度为 3 的 8 位 RGB 数组，永不为 {@code null}
     */
    public static int[] hsvToRgb(int hue, int saturation, int value) {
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
     * 将颜色通道值裁剪到 8 位无符号范围 {@code [0, 255]}。
     *
     * @param value 待裁剪的通道值
     * @return 位于 {@code [0, 255]} 内的通道值
     */
    private static int clampChannel(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > 255) {
            return 255;
        }
        return value;
    }

    /**
     * 将 6 位 VGA 调色盘通道分量线性扩展为完整的 8 位通道值。
     *
     * @param value 输入的 6 位亮度分量（若超出 8 位范围会先裁剪）
     * @return 扩展后的 8 位通道值
     */
    private static int expandSixBit(int value) {
        int clamped = clampChannel(value);
        return (clamped << 2) | (clamped >> 4);
    }
}
