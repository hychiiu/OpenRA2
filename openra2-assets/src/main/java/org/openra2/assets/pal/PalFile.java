package org.openra2.assets.pal;

import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;

/**
 * 已解析的 256 色 RGB 调色盘。
 *
 * <p>标准 PAL 文件恰好 768 字节，按索引连续存放红、绿、蓝三个通道。若全部通道都不超过 63，则按 VGA 6 位色扩展为 8 位，扩展公式为 {@code (c << 2) | (c
 * >> 4)}，使 63 映射为 255；否则视为已经是 8 位色，原样保留。
 */
public final class PalFile implements Palette {

    /** 调色盘文件的固定长度（256 色 × 3 通道）。 */
    public static final int FILE_SIZE = SIZE * 3;

    private final AssetId id;
    private final int[] reds;
    private final int[] greens;
    private final int[] blues;
    private final boolean sixBitSource;

    /**
     * 从资源字节解析调色盘。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 调色盘字节，不得为 {@code null}
     * @return 解析结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若长度不是 768 字节
     */
    public static PalFile parse(AssetId id, AssetBytes bytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() != FILE_SIZE) {
            throw new AssetFormatException(
                    "PAL 文件长度必须为 " + FILE_SIZE + " 字节，实际为 " + bytes.size() + "：" + id.name());
        }
        byte[] raw = bytes.toByteArray();
        boolean sixBit = true;
        for (int i = 0; i < raw.length; i++) {
            if ((raw[i] & 0xFF) > 63) {
                sixBit = false;
                break;
            }
        }
        int[] reds = new int[SIZE];
        int[] greens = new int[SIZE];
        int[] blues = new int[SIZE];
        for (int i = 0; i < SIZE; i++) {
            int red = raw[i * 3] & 0xFF;
            int green = raw[i * 3 + 1] & 0xFF;
            int blue = raw[i * 3 + 2] & 0xFF;
            if (sixBit) {
                red = expandSixBit(red);
                green = expandSixBit(green);
                blue = expandSixBit(blue);
            }
            reds[i] = red;
            greens[i] = green;
            blues[i] = blue;
        }
        return new PalFile(id, reds, greens, blues, sixBit);
    }

    /**
     * 用已经是 8 位的 RGB 数组构造调色盘。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param reds 256 个红色分量，不得为 {@code null}
     * @param greens 256 个绿色分量，不得为 {@code null}
     * @param blues 256 个蓝色分量，不得为 {@code null}
     * @return 调色盘，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若数组长度不是 256，或分量越界
     */
    public static PalFile ofRgb(AssetId id, int[] reds, int[] greens, int[] blues) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(reds, "reds");
        Objects.requireNonNull(greens, "greens");
        Objects.requireNonNull(blues, "blues");
        requireSize(reds, "reds");
        requireSize(greens, "greens");
        requireSize(blues, "blues");
        int[] redCopy = new int[SIZE];
        int[] greenCopy = new int[SIZE];
        int[] blueCopy = new int[SIZE];
        for (int i = 0; i < SIZE; i++) {
            redCopy[i] = requireChannel(reds[i], "reds", i);
            greenCopy[i] = requireChannel(greens[i], "greens", i);
            blueCopy[i] = requireChannel(blues[i], "blues", i);
        }
        return new PalFile(id, redCopy, greenCopy, blueCopy, false);
    }

    /**
     * 把本调色盘写成 768 字节的 8 位 RGB PAL。
     *
     * @return 文件字节，永不为 {@code null}
     */
    public AssetBytes toAssetBytes() {
        byte[] raw = new byte[FILE_SIZE];
        for (int i = 0; i < SIZE; i++) {
            raw[i * 3] = (byte) reds[i];
            raw[i * 3 + 1] = (byte) greens[i];
            raw[i * 3 + 2] = (byte) blues[i];
        }
        return new AssetBytes(raw);
    }

    /**
     * 判断源文件是否按 6 位 VGA 值存储。
     *
     * @return 若源数据全部通道不超过 63 并已扩展为 8 位则返回 {@code true}
     */
    public boolean sixBitSource() {
        return sixBitSource;
    }

    /**
     * 把 8 位 RGB 打包为 {@code 0xFFRRGGBB}，供图像写出使用。
     *
     * @param index 条目下标，必须位于 {@code [0, 256)}
     * @return 不透明 ARGB 颜色
     * @throws IllegalArgumentException 若下标越界
     */
    public int argb(int index) {
        checkIndex(index);
        return 0xFF000000 | (reds[index] << 16) | (greens[index] << 8) | blues[index];
    }

    private PalFile(AssetId id, int[] reds, int[] greens, int[] blues, boolean sixBitSource) {
        this.id = id;
        this.reds = reds;
        this.greens = greens;
        this.blues = blues;
        this.sixBitSource = sixBitSource;
    }

    @Override
    public AssetId id() {
        return id;
    }

    @Override
    public int red(int index) {
        checkIndex(index);
        return reds[index];
    }

    @Override
    public int green(int index) {
        checkIndex(index);
        return greens[index];
    }

    @Override
    public int blue(int index) {
        checkIndex(index);
        return blues[index];
    }

    /**
     * 将 6 位通道扩展到 8 位，使 0 仍为 0、63 成为 255。
     *
     * @param value 位于 {@code [0, 63]} 的通道
     * @return 扩展后的 8 位值
     */
    private static int expandSixBit(int value) {
        return (value << 2) | (value >> 4);
    }

    /**
     * 校验数组长度为 256。
     *
     * @param values 通道数组
     * @param label 参数名
     */
    private static void requireSize(int[] values, String label) {
        if (values.length != SIZE) {
            throw new IllegalArgumentException(label + " 长度必须为 " + SIZE + "，实际为 " + values.length);
        }
    }

    /**
     * 校验单个通道位于 {@code [0, 255]}。
     *
     * @param value 通道值
     * @param label 参数名
     * @param index 下标
     * @return 原值
     */
    private static int requireChannel(int value, String label, int index) {
        if (value < 0 || value > 255) {
            throw new IllegalArgumentException(label + "[" + index + "] 超出 [0, 255]: " + value);
        }
        return value;
    }

    /**
     * 校验调色盘下标。
     *
     * @param index 下标
     */
    private void checkIndex(int index) {
        if (index < 0 || index >= SIZE) {
            throw new IllegalArgumentException("调色盘下标越界: " + index);
        }
    }
}
