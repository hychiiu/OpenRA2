package org.openra2.assets.pack;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;

final class Format80PackTest {

    @Test
    void concatenatesTwoLiteralChunksAndIgnoresTrailingZeros() {
        byte[] firstPayload = {(byte) 0x83, 1, 2, 3, (byte) 0x80};
        byte[] secondPayload = {(byte) 0x82, 4, 5, (byte) 0x80};
        byte[] stream = new byte[4 + firstPayload.length + 4 + secondPayload.length + 3];
        writeHeader(stream, 0, firstPayload.length, 3);
        System.arraycopy(firstPayload, 0, stream, 4, firstPayload.length);
        int secondAt = 4 + firstPayload.length;
        writeHeader(stream, secondAt, secondPayload.length, 2);
        System.arraycopy(secondPayload, 0, stream, secondAt + 4, secondPayload.length);
        assertArrayEquals(new byte[] {1, 2, 3, 4, 5}, Format80Pack.unpack(stream));
    }

    @Test
    void unpacksFillBlockUsedByEmptyOverlayChunks() {
        // 0x81 0xFF  0xFE 0x03 0x00 0xFF  0x81 0xFF  0x80  → 5 个 0xFF
        byte[] payload = {
            (byte) 0x81,
            (byte) 0xFF,
            (byte) 0xFE,
            0x03,
            0x00,
            (byte) 0xFF,
            (byte) 0x81,
            (byte) 0xFF,
            (byte) 0x80
        };
        byte[] stream = new byte[4 + payload.length];
        writeHeader(stream, 0, payload.length, 5);
        System.arraycopy(payload, 0, stream, 4, payload.length);
        assertArrayEquals(
                new byte[] {(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF},
                Format80Pack.unpack(stream));
    }

    @Test
    void rejectsTruncatedBlockHeaders() {
        byte[] payload = {(byte) 0x81, 1, (byte) 0x80};
        byte[] stream = new byte[4 + payload.length];
        writeHeader(stream, 0, payload.length + 4, 1);
        System.arraycopy(payload, 0, stream, 4, payload.length);
        assertThrows(AssetFormatException.class, () -> Format80Pack.unpack(stream));
    }

    private static void writeHeader(byte[] stream, int offset, int packedSize, int unpackedSize) {
        stream[offset] = (byte) packedSize;
        stream[offset + 1] = (byte) (packedSize >> 8);
        stream[offset + 2] = (byte) unpackedSize;
        stream[offset + 3] = (byte) (unpackedSize >> 8);
    }
}
