package org.openra2.assets.compress;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;

final class Lzo1xDecoderTest {

    @Test
    void decompressesShortAndLongLiteralRuns() {
        byte[] shortText = "RA2".getBytes(StandardCharsets.US_ASCII);
        assertArrayEquals(
                shortText,
                Lzo1xDecoder.decompress(
                        encodeLiterals(shortText),
                        0,
                        encodeLiterals(shortText).length,
                        shortText.length));

        byte[] longText = new byte[400];
        for (int i = 0; i < longText.length; i++) {
            longText[i] = (byte) (i * 31 + 7);
        }
        byte[] packed = encodeLiterals(longText);
        assertArrayEquals(
                longText, Lzo1xDecoder.decompress(packed, 0, packed.length, longText.length));
    }

    @Test
    void decompressesRepeatedBytesViaMatches() {
        byte[] repeated = new byte[20];
        for (int i = 0; i < repeated.length; i++) {
            repeated[i] = 'A';
        }
        byte[] packed = encodeWithSelfMatch(repeated);
        assertArrayEquals(
                repeated, Lzo1xDecoder.decompress(packed, 0, packed.length, repeated.length));
    }

    @Test
    void rejectsTruncatedStreams() {
        assertThrows(
                AssetFormatException.class,
                () -> Lzo1xDecoder.decompress(new byte[] {0x15}, 0, 1, 8));
        assertThrows(
                IllegalArgumentException.class,
                () -> Lzo1xDecoder.decompress(new byte[2], 0, 2, 0));
    }

    /**
     * 仅用字面量和结束码构造一段合法 LZO1X 流，供清洁室自测。
     *
     * @param data 原始字节
     * @return 压缩字节
     */
    public static byte[] encodeLiterals(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int remaining = data.length;
        if (remaining == 0) {
            writeEof(out);
            return out.toByteArray();
        }
        if (remaining <= 238) {
            out.write(17 + remaining);
            out.write(data, 0, remaining);
            writeEof(out);
            return out.toByteArray();
        }
        // 主循环字面量：控制字节 0 表示延长，字面量个数为 t+3，其中 t=15+累加值。
        int t = remaining - 3;
        out.write(0);
        int extend = t - 15;
        while (extend > 255) {
            out.write(0);
            extend -= 255;
        }
        out.write(extend);
        out.write(data, 0, remaining);
        writeEof(out);
        return out.toByteArray();
    }

    /**
     * 用一小段字面量加一次中距自匹配构造重复字节流。
     *
     * @param data 原始字节，必须至少 4 个且全部相同
     * @return 压缩字节
     */
    public static byte[] encodeWithSelfMatch(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(17 + 4);
        out.write(data, 0, 4);
        int remaining = data.length - 4;
        // M2: t = 64 + ((len-2)<<5)?  wait: matchLen = (t>>5)-1+2 = (t>>5)+1, we want remaining
        // matchLen = (t >> 5) - 1 + 2 = (t >> 5) + 1
        // remaining = (t>>5)+1 => t>>5 = remaining-1. t also has offset in low bits.
        // t >= 64, (t >> 5) is 2..7 so matchLen is 3..8. For longer, use M3.
        // M3: t >= 32 && t < 64, extra = t & 31, matchLen = extra + 2
        int extra = remaining - 2;
        if (extra < 1 || extra >= 31) {
            throw new IllegalArgumentException("本测试编码器只覆盖 3..32 字节的中短匹配: " + remaining);
        }
        // distance = 1 (match from last output byte, overlapping)
        // mPos = op - 1 - ((low>>2)+(high<<6)); low and high written after control
        // We want mPos = op - 1, so low=0, high=0. trail bits are low & 3 = 0.
        out.write(32 + extra);
        out.write(0);
        out.write(0);
        writeEof(out);
        return out.toByteArray();
    }

    /**
     * 写入零位移远距结束码。
     *
     * @param out 输出流
     */
    private static void writeEof(ByteArrayOutputStream out) {
        out.write(0x11);
        out.write(0);
        out.write(0);
    }

    @Test
    void encoderRoundTripCounts() {
        byte[] text = "OpenRA2".getBytes(StandardCharsets.US_ASCII);
        byte[] packed = encodeLiterals(text);
        assertEquals(text.length, Lzo1xDecoder.decompress(packed, new byte[text.length]));
    }
}
