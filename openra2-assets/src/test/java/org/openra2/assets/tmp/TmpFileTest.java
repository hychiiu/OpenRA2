package org.openra2.assets.tmp;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class TmpFileTest {

    @Test
    void roundTripsGridWithEmptySlotAndExtraGraphics() {
        byte[] pixels = diamondCanvas(60, 30, (byte) 7);
        byte[] extra = new byte[4 * 3];
        extra[0] = 20;
        extra[5] = 21;
        byte[] zData = new byte[IsoDiamondLayout.packedLength(60, 30)];
        zData[0] = 3;
        TmpTile tile =
                new TmpTile(
                        AssetId.of(AssetKind.TMP, "clear00.tmp#0,0"),
                        0,
                        0,
                        60,
                        30,
                        0,
                        0,
                        -2,
                        -4,
                        4,
                        3,
                        0,
                        2,
                        10,
                        1,
                        11,
                        22,
                        33,
                        44,
                        55,
                        66,
                        pixels,
                        extra,
                        zData);
        TmpFile file =
                TmpFile.ofTiles(
                        AssetId.of(AssetKind.TMP, "clear00.tmp"), 2, 1, 60, 30, List.of(tile));
        assertTrue(file.tileAt(1, 0).isEmpty());
        TmpFile parsed = TmpFile.parse(file.id(), file.toAssetBytes());
        assertEquals(2, parsed.tilesX());
        assertEquals(1, parsed.tilesY());
        TmpTile restored = parsed.tileAt(0, 0).orElseThrow();
        assertEquals(7, restored.colorIndex(30, 14));
        assertEquals(0, restored.colorIndex(0, 0));
        assertTrue(restored.hasExtraGraphics());
        assertTrue(restored.hasZData());
        assertEquals(20, restored.extraColorIndex(0, 0));
        assertEquals(21, restored.extraColorIndex(1, 1));
        assertEquals(-2, restored.extraX());
        assertEquals(2, restored.heightLevel());
        assertEquals(10, restored.landType());
        assertArrayEquals(zData, restored.zData().orElseThrow());
        assertTrue(parsed.tileAt(1, 0).isEmpty());
        assertEquals(1, parsed.tiles().size());
    }

    @Test
    void rejectsTruncatedAndUnknownDimensions() {
        assertThrows(
                AssetFormatException.class,
                () ->
                        TmpFile.parse(
                                AssetId.of(AssetKind.TMP, "short.tmp"),
                                new AssetBytes(new byte[8])));
        byte[] badSize = new byte[16];
        writeU32(badSize, 0, 1);
        writeU32(badSize, 4, 1);
        writeU32(badSize, 8, 10);
        writeU32(badSize, 12, 10);
        assertThrows(
                AssetFormatException.class,
                () ->
                        TmpFile.parse(
                                AssetId.of(AssetKind.TMP, "square.tmp"), new AssetBytes(badSize)));
        TmpFile emptyGrid =
                TmpFile.ofTiles(AssetId.of(AssetKind.TMP, "empty.tmp"), 1, 1, 48, 24, List.of());
        assertFalse(emptyGrid.tileAt(0, 0).isPresent());
        assertThrows(IllegalArgumentException.class, () -> emptyGrid.tileAt(1, 0));
    }

    @Test
    void roundTripsExtraZDataAndPackedIndexLookup() {
        int diamondLength60 = IsoDiamondLayout.packedLength(60, 30);
        int diamondLength48 = IsoDiamondLayout.packedLength(48, 24);
        assertEquals(900, diamondLength60);
        assertEquals(576, diamondLength48);
        assertEquals(-1, IsoDiamondLayout.packedIndex(0, 0, 60, 30));
        assertEquals(-1, IsoDiamondLayout.packedIndex(0, 0, 48, 24));
        int center60 = IsoDiamondLayout.packedIndex(30, 14, 60, 30);
        int center48 = IsoDiamondLayout.packedIndex(24, 11, 48, 24);
        assertTrue(center60 > 0 && center60 < diamondLength60);
        assertTrue(center48 > 0 && center48 < diamondLength48);

        byte[] colorData = diamondCanvas(60, 30, (byte) 12);
        byte[] zData = new byte[diamondLength60];
        zData[center60] = 37;
        byte[] extraPixels = new byte[6 * 4];
        extraPixels[1 * 6 + 2] = 55;
        byte[] extraZData = new byte[6 * 4];
        extraZData[1 * 6 + 2] = 91;

        TmpTile withExtraZ =
                new TmpTile(
                        AssetId.of(AssetKind.TMP, "cliff.tmp#0,0"),
                        0,
                        0,
                        60,
                        30,
                        0,
                        0,
                        12,
                        -8,
                        6,
                        4,
                        TmpFile.FLAG_HAS_EXTRA | TmpFile.FLAG_HAS_Z_DATA,
                        3,
                        10,
                        0,
                        1,
                        2,
                        3,
                        4,
                        5,
                        6,
                        colorData,
                        extraPixels,
                        zData,
                        extraZData);
        TmpTile plainTile =
                new TmpTile(
                        AssetId.of(AssetKind.TMP, "cliff.tmp#1,0"),
                        1,
                        0,
                        60,
                        30,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        10,
                        0,
                        1,
                        2,
                        3,
                        4,
                        5,
                        6,
                        colorData,
                        null,
                        null);

        TmpFile file =
                TmpFile.ofTiles(
                        AssetId.of(AssetKind.TMP, "cliff.tmp"),
                        2,
                        1,
                        60,
                        30,
                        List.of(withExtraZ, plainTile));
        TmpFile parsed = TmpFile.parse(file.id(), file.toAssetBytes());

        TmpTile restoredExtra = parsed.tileAt(0, 0).orElseThrow();
        assertTrue(restoredExtra.hasExtraZData());
        assertArrayEquals(extraZData, restoredExtra.extraZData().orElseThrow());
        assertEquals(37, restoredExtra.zValue(30, 14));
        assertEquals(0, restoredExtra.zValue(0, 0));
        assertEquals(91, restoredExtra.extraZValue(2, 1));
        assertEquals(0, restoredExtra.extraZValue(0, 0));
        assertThrows(IllegalArgumentException.class, () -> restoredExtra.extraZValue(-1, 0));

        TmpTile restoredPlain = parsed.tileAt(1, 0).orElseThrow();
        assertFalse(restoredPlain.hasExtraZData());
        assertEquals(0, restoredPlain.zValue(30, 14));
        assertThrows(IllegalStateException.class, () -> restoredPlain.extraZValue(0, 0));
    }

    private static byte[] diamondCanvas(int width, int height, byte fill) {
        byte[] rectangle = new byte[width * height];
        int midY = height / 2 - 1;
        int midX = width / 2;
        rectangle[midY * width + midX] = fill;
        return rectangle;
    }

    private static void writeU32(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >>> 8);
        data[offset + 2] = (byte) (value >>> 16);
        data[offset + 3] = (byte) (value >>> 24);
    }
}
