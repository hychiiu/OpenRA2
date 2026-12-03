package org.openra2.assets.pal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class PalFileTest {

    @Test
    void expandsSixBitChannelsAndRoundTripsAsEightBit() {
        byte[] raw = new byte[PalFile.FILE_SIZE];
        raw[0] = 63;
        raw[1] = 0;
        raw[2] = 16;
        PalFile palette =
                PalFile.parse(AssetId.of(AssetKind.PAL, "unittem.pal"), new AssetBytes(raw));
        assertTrue(palette.sixBitSource());
        assertEquals(255, palette.red(0));
        assertEquals(0, palette.green(0));
        assertEquals((16 << 2) | (16 >> 4), palette.blue(0));
        PalFile written = PalFile.parse(palette.id(), palette.toAssetBytes());
        assertFalse(written.sixBitSource());
        assertEquals(255, written.red(0));
        assertEquals(palette.blue(0), written.blue(0));
    }

    @Test
    void keepsEightBitChannelsWhenAnyComponentExceeds63() {
        int[] reds = new int[Palette.SIZE];
        int[] greens = new int[Palette.SIZE];
        int[] blues = new int[Palette.SIZE];
        reds[5] = 200;
        PalFile palette =
                PalFile.ofRgb(AssetId.of(AssetKind.PAL, "custom.pal"), reds, greens, blues);
        PalFile parsed = PalFile.parse(palette.id(), palette.toAssetBytes());
        assertFalse(parsed.sixBitSource());
        assertEquals(200, parsed.red(5));
        assertEquals(0, parsed.green(5));
    }

    @Test
    void rejectsWrongSizeAndOutOfRangeAccess() {
        assertThrows(
                AssetFormatException.class,
                () ->
                        PalFile.parse(
                                AssetId.of(AssetKind.PAL, "bad.pal"),
                                new AssetBytes(new byte[10])));
        PalFile palette =
                PalFile.ofRgb(
                        AssetId.of(AssetKind.PAL, "ok.pal"),
                        new int[Palette.SIZE],
                        new int[Palette.SIZE],
                        new int[Palette.SIZE]);
        assertThrows(IllegalArgumentException.class, () -> palette.red(-1));
        assertThrows(IllegalArgumentException.class, () -> palette.green(256));
    }
}
