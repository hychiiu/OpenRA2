package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class PaletteLookupTest {

    @Test
    void indexZeroIsTransparentAndOthersAreOpaque() {
        PaletteLookup lookup = PaletteLookup.of(SyntheticIsoScenes.palette());
        assertEquals(0, lookup.argb(0));
        assertEquals(SyntheticIsoScenes.LIGHT_GRASS_ARGB, lookup.argb(1));
        assertEquals(SyntheticIsoScenes.DARK_GRASS_ARGB, lookup.argb(2));
        assertEquals(SyntheticIsoScenes.MARKER_ARGB, lookup.argb(3));
        assertThrows(IllegalArgumentException.class, () -> lookup.argb(256));
    }

    @Test
    void copiesRgbaRowWithTransparentZero() {
        PaletteLookup lookup = PaletteLookup.of(SyntheticIsoScenes.palette());
        byte[] row = new byte[256 * 4];
        lookup.copyRgbaRow(row, 0);
        assertEquals(0, row[0]);
        assertEquals(0, row[1]);
        assertEquals(0, row[2]);
        assertEquals(0, row[3]);
        assertEquals((byte) 0x3C, row[1 * 4]);
        assertEquals((byte) 0xB4, row[1 * 4 + 1]);
        assertEquals((byte) 0x4B, row[1 * 4 + 2]);
        assertEquals((byte) 0xFF, row[1 * 4 + 3]);
    }
}
