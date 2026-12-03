package org.openra2.assets.compress;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;

final class LcwDecoderTest {

    @Test
    void expandsLiteralsFillAndEndMarker() {
        // 0x81 0xAA  0xFE 0x05 0x00 0xBB  0x81 0xCC  0x80
        byte[] packed = {
            (byte) 0x81,
            (byte) 0xAA,
            (byte) 0xFE,
            0x05,
            0x00,
            (byte) 0xBB,
            (byte) 0x81,
            (byte) 0xCC,
            (byte) 0x80
        };
        byte[] expected = {
            (byte) 0xAA,
            (byte) 0xBB,
            (byte) 0xBB,
            (byte) 0xBB,
            (byte) 0xBB,
            (byte) 0xBB,
            (byte) 0xCC
        };
        assertArrayEquals(
                expected, LcwDecoder.decompress(packed, 0, packed.length, expected.length));
    }

    @Test
    void copiesShortRelativeRunAndMediumAbsoluteRun() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x83);
        out.write(1);
        out.write(2);
        out.write(3);
        // short copy: count=3, distance=3 → 0x00, 0x03  (cmd = ((3-3)<<4) | 0 = 0x00?
        // count = ((cmd>>4)&7)+3 => cmd high nibble 0 => count 3, low 4 bits of cmd are high bits
        // of distance
        // distance=3 → cmd=0x00, next=0x03
        out.write(0x00);
        out.write(0x03);
        // medium absolute copy: count=5 (=0xC0 | (5-3)), pos=0 → 1,2,3,1,2
        out.write(0xC2);
        out.write(0x00);
        out.write(0x00);
        out.write(0x80);
        byte[] packed = out.toByteArray();
        byte[] expected = {1, 2, 3, 1, 2, 3, 1, 2, 3, 1, 2};
        assertArrayEquals(
                expected, LcwDecoder.decompress(packed, 0, packed.length, expected.length));
        assertEquals(
                expected.length,
                LcwDecoder.decompress(packed, 0, packed.length, expected.length).length);
    }

    @Test
    void copiesLongAbsoluteRun() {
        byte[] packed = {(byte) 0x82, 9, 8, (byte) 0xFF, 0x04, 0x00, 0x00, 0x00, (byte) 0x80};
        byte[] expected = {9, 8, 9, 8, 9, 8};
        assertArrayEquals(
                expected, LcwDecoder.decompress(packed, 0, packed.length, expected.length));
    }

    @Test
    void rejectsRelativeCopyThatStartsBeforeOutput() {
        byte[] packed = {(byte) 0x81, 1, 0x00, 0x02, (byte) 0x80};
        assertThrows(
                AssetFormatException.class,
                () -> LcwDecoder.decompress(packed, 0, packed.length, 4));
    }

    @Test
    void rejectsMismatchedOutputLength() {
        byte[] packed = {(byte) 0x81, 1, (byte) 0x80};
        assertThrows(
                AssetFormatException.class,
                () -> LcwDecoder.decompress(packed, 0, packed.length, 2));
    }
}
