package org.openra2.assets.io;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;
import org.openra2.core.api.AssetBytes;

final class LittleEndianInputTest {

    @Test
    void readsLittleEndianIntegersAndBytes() {
        LittleEndianOutput output = new LittleEndianOutput();
        output.writeU8(0x80);
        output.writeU16(0xBEEF);
        output.writeI32(-2);
        output.writeFourCc(" FSC");
        output.writeBytes(new byte[] {9, 10});
        LittleEndianInput input = new LittleEndianInput(output.toByteArray());
        assertEquals(0x80, input.readU8());
        assertEquals(0xBEEF, input.readU16());
        assertEquals(-2, input.readI32());
        assertEquals(" FSC", input.readFourCc());
        assertArrayEquals(new byte[] {9, 10}, input.readBytes(2));
        assertEquals(0, input.remaining());
    }

    @Test
    void rejectsTruncatedReadsWithOffset() {
        LittleEndianInput input = new LittleEndianInput(new AssetBytes(new byte[] {1, 2, 3}));
        input.readU16();
        AssetFormatException exception = assertThrows(AssetFormatException.class, input::readI32);
        assertEquals(true, exception.getMessage().contains("偏移 2"));
    }

    @Test
    void readsAndWritesFloatingPointAndAsciiFields() {
        LittleEndianOutput output = new LittleEndianOutput();
        output.writeF32(1.0f);
        output.writeF32(-2.5f);
        output.writeAsciiZ("turret", 16);
        LittleEndianInput input = new LittleEndianInput(output.toByteArray());
        assertEquals(1.0f, input.readF32());
        assertEquals(-2.5f, input.readF32());
        assertEquals("turret", input.readAsciiZ(16));
        assertEquals(
                org.openra2.core.math.Fixed16.ONE,
                org.openra2.assets.io.Fixed16Floats.toFixed16(1.0f));
    }

    @Test
    void seekAndSkipStayWithinBounds() {
        LittleEndianInput input = new LittleEndianInput(new byte[] {1, 2, 3, 4});
        input.seek(3);
        assertEquals(4, input.readU8());
        input.seek(1);
        input.skip(2);
        assertEquals(4, input.readU8());
        assertThrows(AssetFormatException.class, () -> input.seek(5));
        assertThrows(AssetFormatException.class, () -> input.skip(1));
    }
}
