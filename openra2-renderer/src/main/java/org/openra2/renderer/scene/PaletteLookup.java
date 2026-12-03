package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.assets.pal.Palette;

/**
 * 把调色盘索引转换为 ARGB 颜色。
 *
 * <p>索引 0 永远视为透明，返回 {@code 0}，不使用调色盘第 0 项的颜色。其余索引写成不透明的 {@code 0xFFRRGGBB}。
 */
public final class PaletteLookup {

    /** 透明像素的 ARGB 值。 */
    public static final int TRANSPARENT = 0;

    private final int[] argb;

    /**
     * 从调色盘构造查找表。
     *
     * @param palette 调色盘，不得为 {@code null}
     * @return 查找表，永不为 {@code null}
     * @throws NullPointerException 若 {@code palette} 为 {@code null}
     */
    public static PaletteLookup of(Palette palette) {
        Objects.requireNonNull(palette, "palette");
        int[] argb = new int[Palette.SIZE];
        argb[0] = TRANSPARENT;
        for (int index = 1; index < Palette.SIZE; index++) {
            argb[index] =
                    0xFF000000
                            | (palette.red(index) << 16)
                            | (palette.green(index) << 8)
                            | palette.blue(index);
        }
        return new PaletteLookup(argb);
    }

    /**
     * 保存已经计算好的颜色表。
     *
     * @param argb 256 项 ARGB
     */
    private PaletteLookup(int[] argb) {
        this.argb = argb;
    }

    /**
     * 把索引转换为 ARGB。
     *
     * @param index 调色盘下标，必须位于 {@code [0, 256)}
     * @return ARGB 颜色；索引 0 为 0
     * @throws IllegalArgumentException 若下标越界
     */
    public int argb(int index) {
        if (index < 0 || index >= argb.length) {
            throw new IllegalArgumentException("调色盘下标越界: " + index);
        }
        return argb[index];
    }

    /**
     * 把 256 项颜色按 R、G、B、A 顺序写成 1024 字节，供上传为调色盘表的一行。
     *
     * <p>索引 0 写成全 0，以便采样后仍视为透明。
     *
     * @param destination 目标数组，不得为 {@code null}
     * @param offset 起始偏移，必须使 {@code offset + 1024} 不超过数组长度
     * @throws NullPointerException 若 {@code destination} 为 {@code null}
     * @throws IndexOutOfBoundsException 若区间不足
     */
    public void copyRgbaRow(byte[] destination, int offset) {
        Objects.requireNonNull(destination, "destination");
        int need = Palette.SIZE * 4;
        if (offset < 0 || offset > destination.length - need) {
            throw new IndexOutOfBoundsException("调色盘行写入区间不足: offset=" + offset + ", need=" + need);
        }
        for (int index = 0; index < Palette.SIZE; index++) {
            int color = argb[index];
            int base = offset + index * 4;
            destination[base] = (byte) ((color >>> 16) & 0xFF);
            destination[base + 1] = (byte) ((color >>> 8) & 0xFF);
            destination[base + 2] = (byte) (color & 0xFF);
            destination[base + 3] = (byte) ((color >>> 24) & 0xFF);
        }
    }
}
