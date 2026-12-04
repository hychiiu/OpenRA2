package org.openra2.mod.yr.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 校验官方图块变体格网的下标、字母后缀和相邻格互异。 */
final class TileVariantLatticeTest {

    @Test
    void eightVariantsUseAdjacencyValidLattice() {
        assertEquals(0, TileVariantLattice.index(0, 0, 8));
        assertEquals((3 * 1 + 2 * 0) & 7, TileVariantLattice.index(1, 0, 8));
        assertEquals((3 * 0 + 2 * 1) & 7, TileVariantLattice.index(0, 1, 8));
        // 正交与对角相邻格不得取同一编号。
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int self = TileVariantLattice.index(x, y, 8);
                assertNotEquals(self, TileVariantLattice.index(x + 1, y, 8));
                assertNotEquals(self, TileVariantLattice.index(x, y + 1, 8));
                assertNotEquals(self, TileVariantLattice.index(x + 1, y + 1, 8));
            }
        }
    }

    @Test
    void fourOrFewerVariantsUseTheStaticLatinSquare() {
        assertEquals(0, TileVariantLattice.index(0, 0, 4));
        assertEquals(1, TileVariantLattice.index(1, 0, 4));
        assertEquals(3, TileVariantLattice.index(0, 1, 4));
        assertEquals(0, TileVariantLattice.index(0, 0, 2) % 2);
        assertEquals(0, TileVariantLattice.index(5, 7, 1));
    }

    @Test
    void letteredInsertsBeforeTheExtension() {
        assertEquals("clear01.tem", TileVariantLattice.lettered("clear01.tem", (char) 0));
        assertEquals("clear01a.tem", TileVariantLattice.lettered("clear01.tem", 'a'));
        assertEquals("glat15g.tem", TileVariantLattice.lettered("glat15.tem", 'g'));
    }

    @Test
    void unsuffixedStripsASingleLetterBeforeTheExtension() {
        assertEquals("clear01.tem", TileVariantLattice.unsuffixed("clear01.tem"));
        assertEquals("clear01.tem", TileVariantLattice.unsuffixed("clear01a.tem"));
        assertEquals("glat15.tem", TileVariantLattice.unsuffixed("glat15g.tem"));
    }

    @Test
    void chooseWalksAvailableLetterSuffixes() {
        Map<String, String> templates = new LinkedHashMap<>();
        templates.put("clear01.tem", "base");
        templates.put("clear01a.tem", "a");
        templates.put("clear01b.tem", "b");
        templates.put("clear01c.tem", "c");
        templates.put("clear01d.tem", "d");
        templates.put("clear01e.tem", "e");
        templates.put("clear01f.tem", "f");
        templates.put("clear01g.tem", "g");
        assertEquals(8, TileVariantLattice.available("clear01.tem", templates).size());
        String chosen = TileVariantLattice.choose("clear01.tem", 3, 2, templates);
        int index = TileVariantLattice.index(3, 2, 8);
        assertEquals(TileVariantLattice.available("clear01.tem", templates).get(index), chosen);
    }
}
