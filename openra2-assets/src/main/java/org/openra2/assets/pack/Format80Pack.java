package org.openra2.assets.pack;

import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.compress.LcwDecoder;

/**
 * 原版地图 OverlayPack / OverlayDataPack 使用的分块压缩包。
 *
 * <p>分块头与 {@link Format5Pack} 相同：每块先写小端 {@code uint16} 压缩长度和 {@code uint16} 解压长度，但载荷是
 * LCW（Format80），不是 LZO1X。解压后的各块按出现顺序拼接，尾部全零填充会被忽略。本解析器是独立实现，不把任何原版压缩包写入仓库。
 */
public final class Format80Pack {

    /** 禁止实例化。 */
    private Format80Pack() {}

    /**
     * 解压一整段 Format80 分块流。
     *
     * @param packed 压缩字节，不得为 {@code null}
     * @return 拼接后的解压字节，永不为 {@code null}
     * @throws NullPointerException 若 {@code packed} 为 {@code null}
     * @throws AssetFormatException 若块头被截断、长度自相矛盾或 LCW 解码失败
     */
    public static byte[] unpack(byte[] packed) {
        Objects.requireNonNull(packed, "packed");
        return unpack(packed, 0, packed.length);
    }

    /**
     * 解压位于数组某一区间内的 Format80 分块流。
     *
     * @param packed 压缩字节，不得为 {@code null}
     * @param offset 起始偏移，必须落在数组范围内
     * @param length 区间长度，必须为非负且不超过剩余字节
     * @return 拼接后的解压字节，永不为 {@code null}
     * @throws NullPointerException 若 {@code packed} 为 {@code null}
     * @throws IllegalArgumentException 若偏移或长度不合法
     * @throws AssetFormatException 若块头被截断、长度自相矛盾或 LCW 解码失败
     */
    public static byte[] unpack(byte[] packed, int offset, int length) {
        Objects.requireNonNull(packed, "packed");
        if (offset < 0 || length < 0 || offset > packed.length - length) {
            throw new IllegalArgumentException(
                    "压缩区间越界: offset="
                            + offset
                            + ", length="
                            + length
                            + ", source="
                            + packed.length);
        }
        int end = offset + length;
        int cursor = offset;
        int total = 0;
        byte[][] chunks = new byte[16][];
        int chunkCount = 0;
        while (cursor + 4 <= end) {
            int packedSize = unsignedShort(packed, cursor);
            int unpackedSize = unsignedShort(packed, cursor + 2);
            cursor += 4;
            if (packedSize == 0 && unpackedSize == 0) {
                break;
            }
            if (unpackedSize <= 0) {
                throw new AssetFormatException("Format80 块的解压长度必须为正: " + unpackedSize);
            }
            if (packedSize < 0 || cursor > end - packedSize) {
                throw new AssetFormatException(
                        "Format80 块在偏移 "
                                + (cursor - 4)
                                + " 声明压缩长度 "
                                + packedSize
                                + "，但只剩 "
                                + (end - cursor)
                                + " 字节");
            }
            byte[] chunk = LcwDecoder.decompress(packed, cursor, packedSize, unpackedSize);
            if (chunkCount == chunks.length) {
                byte[][] grown = new byte[chunks.length * 2][];
                System.arraycopy(chunks, 0, grown, 0, chunks.length);
                chunks = grown;
            }
            chunks[chunkCount++] = chunk;
            total += chunk.length;
            cursor += packedSize;
        }
        if (cursor < end) {
            for (int i = cursor; i < end; i++) {
                if (packed[i] != 0) {
                    throw new AssetFormatException("Format80 流在偏移 " + i + " 仍有未消费的非零字节");
                }
            }
        }
        byte[] out = new byte[total];
        int written = 0;
        for (int i = 0; i < chunkCount; i++) {
            System.arraycopy(chunks[i], 0, out, written, chunks[i].length);
            written += chunks[i].length;
        }
        return out;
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
