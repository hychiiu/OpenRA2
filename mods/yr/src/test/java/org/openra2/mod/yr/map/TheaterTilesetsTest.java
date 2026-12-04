package org.openra2.mod.yr.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import org.junit.jupiter.api.Test;
import org.openra2.mod.yr.ini.IniParser;

final class TheaterTilesetsTest {

    @Test
    void resolvesLinearTileNumbersAndMarksWaterBlocked() throws IOException {
        String ini =
                """
                [General]
                WaterSet=2
                BlackTile=3

                [TileSet0000]
                FileName=Clear
                TilesInSet=1

                [TileSet0001]
                FileName=blank
                TilesInSet=0

                [TileSet0002]
                FileName=Water
                TilesInSet=2

                [TileSet0003]
                FileName=Black
                TilesInSet=1
                """;
        TheaterTilesets tilesets =
                TheaterTilesets.parse(
                        TheaterProfile.TEMPERATE, IniParser.parse(new StringReader(ini)));
        TheaterTilesets.ResolvedTile clear = tilesets.resolve(0).orElseThrow();
        assertEquals("clear01.tem", clear.entryName());
        assertFalse(clear.blocked());
        assertEquals(clear, tilesets.defaultClearTile().orElseThrow());
        TheaterTilesets.ResolvedTile water = tilesets.resolve(1).orElseThrow();
        assertEquals("water01.tem", water.entryName());
        assertTrue(water.blocked());
        TheaterTilesets.ResolvedTile water2 = tilesets.resolve(2).orElseThrow();
        assertEquals("water02.tem", water2.entryName());
        assertTrue(tilesets.resolve(4).isEmpty());
        assertTrue(tilesets.resolve(0xFFFF).isEmpty());
    }
}
