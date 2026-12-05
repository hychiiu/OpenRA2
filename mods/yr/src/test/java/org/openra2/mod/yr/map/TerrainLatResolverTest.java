package org.openra2.mod.yr.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniParser;

final class TerrainLatResolverTest {

    @Test
    void requiredTemplatesApplyLatVariantsAndHoleFillFollowRules() throws IOException {
        IniDocument doc =
                IniParser.parse(
                        new StringReader(
                                """
                                [General]
                                ClearTile=0
                                GreenTile=1
                                ClearToGreenLat=2
                                SandTile=3
                                ClearToSandLat=4
                                WaterSet=5
                                ShorePieces=6
                                [TileSet0000]
                                FileName=clear01
                                TilesInSet=1
                                [TileSet0001]
                                FileName=green
                                TilesInSet=1
                                [TileSet0002]
                                FileName=glat
                                TilesInSet=16
                                [TileSet0003]
                                FileName=sandy
                                TilesInSet=1
                                [TileSet0004]
                                FileName=dlat
                                TilesInSet=16
                                [TileSet0005]
                                FileName=water
                                TilesInSet=1
                                [TileSet0006]
                                FileName=shore
                                TilesInSet=1
                                """));
        TheaterTilesets tilesets = TheaterTilesets.parse(TheaterProfile.TEMPERATE, doc);
        Set<String> required = TerrainLatResolver.requiredTemplates(tilesets);
        assertTrue(required.contains("clear0101.tem"));
        assertTrue(required.contains("glat02.tem"));

        String fill =
                TerrainLatResolver.holeFillTemplate(
                                tilesets, new int[] {3, 0}, new String[] {"sandy01.tem", null})
                        .orElseThrow();
        assertEquals("sandy01.tem", fill);

        TerrainTemplateCatalog catalog =
                new TerrainTemplateCatalog() {
                    @Override
                    public boolean contains(String entryName) {
                        return Set.of("clear01.tem", "clear01a.tem", "green01.tem", "glat03.tem")
                                .contains(entryName);
                    }

                    @Override
                    public boolean hasTile(String entryName, int column, int row) {
                        return contains(entryName) && column == 0 && row == 0;
                    }

                    @Override
                    public int tilesX(String entryName) {
                        return 1;
                    }

                    @Override
                    public int tilesY(String entryName) {
                        return 1;
                    }
                };
        TerrainLatCell[][] fine = new TerrainLatCell[3][3];
        fine[1][1] = new TerrainLatCell(1.0f, 1.0f, 2, "glat01.tem", 0, 0, 0, 0);
        fine[2][2] = new TerrainLatCell(1.0f, 1.0f, 0, "clear01.tem", 0, 0, 0, 0);
        TerrainLatResolver.applyLat(fine, tilesets, catalog);
        assertEquals(1, fine[1][1].setIndex());
        assertEquals("glat03.tem", fine[1][1].entryName());

        TerrainLatResolver.applyTileVariants(fine, catalog, 2);
        assertEquals("glat03.tem", fine[1][1].entryName());
        assertEquals("clear01a.tem", fine[2][2].entryName());
    }
}
