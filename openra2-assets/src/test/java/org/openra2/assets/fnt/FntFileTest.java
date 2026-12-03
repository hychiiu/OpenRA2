package org.openra2.assets.fnt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.shp.ShpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class FntFileTest {

    @Test
    void roundTripsSyntheticGlyphsAndMapsCoverageInShp() {
        byte[] letterA =
                new byte[] {
                    0, 2, 0,
                    2, 0, 2,
                    3, 3, 3,
                    2, 0, 2,
                    2, 0, 2
                };
        FntGlyph glyph = new FntGlyph('A', 3, 5, 1, letterA);
        FntFile font = FntFile.of(AssetId.of(AssetKind.FNT, "demo.fnt"), 4, 8, List.of(glyph));
        assertEquals(4, font.maxWidth());
        assertEquals(8, font.maxHeight());
        assertEquals('A' + 1, font.characterCount());
        assertTrue(font.hasGlyph('A'));
        assertFalse(font.hasGlyph('B'));
        assertEquals(3, font.colorIndex('A', 1, 1 + 2));
        assertEquals(0, font.colorIndex('A', 1, 0));

        FntFile parsed = FntFile.parse(font.id(), font.toAssetBytes());
        assertEquals(font.maxWidth(), parsed.maxWidth());
        assertEquals(font.maxHeight(), parsed.maxHeight());
        assertEquals(3, parsed.glyph('A').orElseThrow().colorIndex(1, 2));
        assertEquals(5, parsed.glyph('A').orElseThrow().height());
        assertEquals(1, parsed.glyph('A').orElseThrow().yOffset());

        int[] remap = new int[] {0, 0, 10, 20};
        ShpFile sprite = parsed.toShp(AssetId.of(AssetKind.SHP, "demo-font.shp"), remap);
        assertEquals(font.characterCount(), sprite.frameCount());
        assertEquals(4, sprite.canvasWidth());
        assertEquals(8, sprite.canvasHeight());
        assertEquals(20, sprite.colorIndex('A', 1, 3));
        assertEquals(10, sprite.colorIndex('A', 1, 1));
        assertEquals(0, sprite.colorIndex('A', 1, 0));
    }
}
