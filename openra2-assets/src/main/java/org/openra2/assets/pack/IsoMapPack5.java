package org.openra2.assets.pack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;

/**
 * IsoMapPack5 节的清洁室解码器。
 *
 * <p>调用方把按编号排列的 Base64 片段传入后；解码后再按 Format5 分块 LZO1X 解压。解压流按 11 字节切分为单元格：两个小端 {@code uint16} 等距坐标、小端
 * {@code uint32} 图块编号、子图块、高度和结冰标志。末尾不足 11 字节的全零填充会被忽略。
 */
public final class IsoMapPack5 {

    /** 单个单元格记录的字节数。 */
    public static final int RECORD_SIZE = 11;

    /** 禁止实例化。 */
    private IsoMapPack5() {}

    /**
     * 把编号后的 Base64 片段按编号排序、拼接、解压并切成单元格。
     *
     * @param numbers 键编号，不得为 {@code null}，长度必须与 {@code payloads} 一致
     * @param payloads 对应的 Base64 文本，不得为 {@code null}
     * @return 单元格列表，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若两个数组长度不一致或没有有效片段
     * @throws AssetFormatException 若 Base64、分块压缩或记录长度不合法
     */
    public static List<IsoMapCell> decode(int[] numbers, String[] payloads) {
        Objects.requireNonNull(numbers, "numbers");
        Objects.requireNonNull(payloads, "payloads");
        if (numbers.length != payloads.length) {
            throw new IllegalArgumentException(
                    "IsoMapPack5 编号与载荷数量不一致: " + numbers.length + " / " + payloads.length);
        }
        byte[] packed = decodeBase64(numbers, payloads);
        byte[] unpacked = Format5Pack.unpack(packed);
        return parseRecords(unpacked);
    }

    /**
     * 把编号键按数值顺序拼接并做 Base64 解码。
     *
     * @param numbers 编号
     * @param payloads 载荷
     * @return 压缩字节
     */
    static byte[] decodeBase64(int[] numbers, String[] payloads) {
        int count = numbers.length;
        if (count == 0) {
            throw new IllegalArgumentException("IsoMapPack5 节没有编号的 Base64 键");
        }
        Integer[] order = new Integer[count];
        for (int i = 0; i < count; i++) {
            Objects.requireNonNull(payloads[i], "payloads");
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Integer.compare(numbers[a], numbers[b]));
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < count; i++) {
            joined.append(payloads[order[i]].strip());
        }
        String raw = joined.toString();
        int pad = (4 - (raw.length() % 4)) % 4;
        if (pad != 0) {
            raw = raw + "=".repeat(pad);
        }
        try {
            return Base64.getDecoder().decode(raw);
        } catch (IllegalArgumentException ex) {
            throw new AssetFormatException("IsoMapPack5 的 Base64 无法解码", ex);
        }
    }

    /**
     * 把解压字节切成 11 字节记录。
     *
     * @param unpacked 解压数据，不得为 {@code null}
     * @return 单元格列表，永不为 {@code null}
     * @throws NullPointerException 若 {@code unpacked} 为 {@code null}
     * @throws AssetFormatException 若尾部残留非零字节
     */
    public static List<IsoMapCell> parseRecords(byte[] unpacked) {
        Objects.requireNonNull(unpacked, "unpacked");
        int complete = unpacked.length / RECORD_SIZE;
        int leftover = unpacked.length - complete * RECORD_SIZE;
        if (leftover != 0) {
            for (int i = complete * RECORD_SIZE; i < unpacked.length; i++) {
                if (unpacked[i] != 0) {
                    throw new AssetFormatException(
                            "IsoMapPack5 解压长度 " + unpacked.length + " 不能按 11 字节对齐，且尾部有非零字节");
                }
            }
        }
        List<IsoMapCell> cells = new ArrayList<>(complete);
        for (int i = 0; i < complete; i++) {
            int offset = i * RECORD_SIZE;
            int isoX = unsignedShort(unpacked, offset);
            int isoY = unsignedShort(unpacked, offset + 2);
            int tile =
                    (unpacked[offset + 4] & 0xFF)
                            | ((unpacked[offset + 5] & 0xFF) << 8)
                            | ((unpacked[offset + 6] & 0xFF) << 16)
                            | ((unpacked[offset + 7] & 0xFF) << 24);
            int subTile = unpacked[offset + 8] & 0xFF;
            int height = unpacked[offset + 9] & 0xFF;
            int ice = unpacked[offset + 10] & 0xFF;
            cells.add(new IsoMapCell(isoX, isoY, tile, subTile, height, ice));
        }
        return List.copyOf(cells);
    }

    /**
     * 读取小端无符号 16 位数。
     *
     * @param bytes 字节
     * @param offset 偏移
     * @return 0..65535
     */
    private static int unsignedShort(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | ((bytes[offset + 1] & 0xFF) << 8);
    }
}
