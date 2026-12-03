package org.openra2.assets.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;

final class OverlayPackTest {

    private static final int CHUNK = 8192;
    private static final int CLASSIC_CHUNKS =
            (OverlayPack.CLASSIC_STRIDE * OverlayPack.CLASSIC_STRIDE) / CHUNK;

    @Test
    void choosesClassicOrExtendedStrideFromMapSize() {
        assertEquals(512, OverlayPack.strideForMap(89, 88));
        assertEquals(512, OverlayPack.strideForMap(1, 511));
        assertEquals(1024, OverlayPack.strideForMap(300, 300));
        assertThrows(IllegalArgumentException.class, () -> OverlayPack.strideForMap(600, 600));
    }

    @Test
    void decodesASingleFilledClassicGrid() {
        byte[] chunk = new byte[] {(byte) 0xFE, 0x00, 0x20, (byte) 0xFF, (byte) 0x80};
        byte[] packed = new byte[CLASSIC_CHUNKS * (4 + chunk.length)];
        for (int i = 0; i < CLASSIC_CHUNKS; i++) {
            int at = i * (4 + chunk.length);
            packed[at] = (byte) chunk.length;
            packed[at + 2] = 0x00;
            packed[at + 3] = 0x20;
            System.arraycopy(chunk, 0, packed, at + 4, chunk.length);
        }
        String b64 = Base64.getEncoder().encodeToString(packed);
        byte[] cells =
                OverlayPack.decode(
                        new int[] {1},
                        new String[] {b64},
                        "OverlayPack",
                        OverlayPack.CLASSIC_STRIDE);
        assertEquals(OverlayPack.CLASSIC_STRIDE * OverlayPack.CLASSIC_STRIDE, cells.length);
        assertEquals(
                OverlayPack.EMPTY, OverlayPack.valueAt(cells, OverlayPack.CLASSIC_STRIDE, 0, 0));
        assertEquals(
                OverlayPack.EMPTY,
                OverlayPack.valueAt(cells, OverlayPack.CLASSIC_STRIDE, 511, 511));
        assertEquals(
                OverlayPack.EMPTY, OverlayPack.valueAt(cells, OverlayPack.CLASSIC_STRIDE, -1, 0));
    }

    @Test
    void rejectsWrongUnpackedLength() {
        byte[] payload = {(byte) 0x81, 1, (byte) 0x80};
        byte[] packed = new byte[4 + payload.length];
        packed[0] = (byte) payload.length;
        packed[2] = 1;
        System.arraycopy(payload, 0, packed, 4, payload.length);
        String b64 = Base64.getEncoder().encodeToString(packed);
        assertThrows(
                AssetFormatException.class,
                () ->
                        OverlayPack.decode(
                                new int[] {1},
                                new String[] {b64},
                                "OverlayPack",
                                OverlayPack.CLASSIC_STRIDE));
    }
}
