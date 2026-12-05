package org.openra2.core.math;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

final class ChecksumsTest {

    @Test
    void emptyInputMatchesStandardFnv1aOffset() {
        assertEquals(0xCBF29CE484222325L, Checksums.empty());
        assertEquals(Checksums.empty(), Checksums.ofBytes(new byte[0]));
    }

    @Test
    void standardFnv1a64Vectors() {
        assertEquals(
                0xAF63DC4C8601EC8CL, Checksums.ofBytes("a".getBytes(StandardCharsets.US_ASCII)));
        assertEquals(
                0x85944171F73967E8L,
                Checksums.ofBytes("foobar".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void integerUpdateUsesLittleEndian() {
        long expected =
                Checksums.updateBytes(Checksums.empty(), new byte[] {0x78, 0x56, 0x34, 0x12}, 0, 4);
        assertEquals(expected, Checksums.ofInt(0x12345678));
    }

    @Test
    void orderMattersAndAccumulatorMatchesFunctions() {
        long direct = Checksums.updateInt(Checksums.ofInt(1), 2);
        long reversed = Checksums.updateInt(Checksums.ofInt(2), 1);
        assertNotEquals(direct, reversed);
        Checksum accumulator = new Checksum();
        accumulator.updateInt(1).updateInt(2);
        assertEquals(direct, accumulator.value());
    }

    @Test
    void updateFixed16UsesRawBits() {
        Fixed16 value = Fixed16.fromRatio(3, 2);
        assertEquals(Checksums.ofInt(value.raw()), Checksums.ofFixed16(value));
        assertThrows(NullPointerException.class, () -> Checksums.ofFixed16(null));
    }

    @Test
    void updateBytesRejectsInvalidRange() {
        byte[] data = {1, 2, 3};
        assertThrows(
                IndexOutOfBoundsException.class,
                () -> Checksums.updateBytes(Checksums.empty(), data, 2, 2));
        assertThrows(NullPointerException.class, () -> Checksums.ofBytes(null));
    }
}
