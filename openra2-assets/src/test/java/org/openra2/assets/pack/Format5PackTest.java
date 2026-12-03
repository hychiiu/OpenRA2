package org.openra2.assets.pack;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;

final class Format5PackTest {

    @Test
    void concatenatesTwoLiteralChunksAndIgnoresTrailingZeros() {
        byte[] first = {1, 2, 3, 4, 5, 6, 7, 8};
        byte[] second = {9, 10, 11, 12};
        byte[] packedFirst = encodeLiterals(first);
        byte[] packedSecond = encodeLiterals(second);
        byte[] stream = new byte[4 + packedFirst.length + 4 + packedSecond.length + 3];
        writeHeader(stream, 0, packedFirst.length, first.length);
        System.arraycopy(packedFirst, 0, stream, 4, packedFirst.length);
        int secondAt = 4 + packedFirst.length;
        writeHeader(stream, secondAt, packedSecond.length, second.length);
        System.arraycopy(packedSecond, 0, stream, secondAt + 4, packedSecond.length);
        byte[] expected = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12};
        assertArrayEquals(expected, Format5Pack.unpack(stream));
        assertEquals(12, Format5Pack.unpack(stream).length);
    }

    @Test
    void rejectsTruncatedBlockHeaders() {
        byte[] first = {1, 2, 3, 4};
        byte[] packed = encodeLiterals(first);
        byte[] stream = new byte[4 + packed.length];
        writeHeader(stream, 0, packed.length + 4, first.length);
        System.arraycopy(packed, 0, stream, 4, packed.length);
        assertThrows(AssetFormatException.class, () -> Format5Pack.unpack(stream));
    }

    /**
     * 写入 Format5 块头。
     *
     * @param stream 目标
     * @param offset 偏移
     * @param packedSize 压缩长度
     * @param unpackedSize 解压长度
     */

    /**
     * 用字面量流包装一段数据，便于自包含测试。
     *
     * @param data 原始字节
     * @return LZO1X 压缩字节
     */
    private static byte[] encodeLiterals(byte[] data) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int remaining = data.length;
        if (remaining == 0) {
            out.write(0x11);
            out.write(0);
            out.write(0);
            return out.toByteArray();
        }
        if (remaining > 238) {
            throw new IllegalArgumentException("本测试只编码不超过 238 字节的字面量");
        }
        out.write(17 + remaining);
        out.write(data, 0, remaining);
        out.write(0x11);
        out.write(0);
        out.write(0);
        return out.toByteArray();
    }

    private static void writeHeader(byte[] stream, int offset, int packedSize, int unpackedSize) {
        stream[offset] = (byte) packedSize;
        stream[offset + 1] = (byte) (packedSize >> 8);
        stream[offset + 2] = (byte) unpackedSize;
        stream[offset + 3] = (byte) (unpackedSize >> 8);
    }
}
