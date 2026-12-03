package org.openra2.mod.yr.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.mod.yr.ini.IniParser;

/** 校验 LAT 过渡会按四邻掩码选出过渡模板，邻居全是同类底图块时不改画。 */
final class LandAutoTilingTest {

    @Test
    void greenCellBesideShoreUsesTheMatchingGlatTile() throws IOException {
        TheaterTilesets tilesets = parse();
        Optional<LandAutoTiling.Choice> choice =
                LandAutoTiling.transition(
                        tilesets,
                        tilesets.greenTile(),
                        tilesets.shorePieces(),
                        tilesets.greenTile(),
                        tilesets.greenTile(),
                        tilesets.greenTile());
        assertTrue(choice.isPresent());
        assertEquals(tilesets.clearToGreenLat(), choice.get().setIndex());
        assertEquals(1, choice.get().fileIndex());
    }

    @Test
    void greenCellSurroundedByGreenKeepsTheBaseTile() throws IOException {
        TheaterTilesets tilesets = parse();
        Optional<LandAutoTiling.Choice> choice =
                LandAutoTiling.transition(
                        tilesets,
                        tilesets.greenTile(),
                        tilesets.greenTile(),
                        tilesets.greenTile(),
                        tilesets.greenTile(),
                        tilesets.greenTile());
        assertTrue(choice.isEmpty());
    }

    @Test
    void twoPartnersProduceACombinedMask() throws IOException {
        TheaterTilesets tilesets = parse();
        Optional<LandAutoTiling.Choice> choice =
                LandAutoTiling.transition(
                        tilesets,
                        tilesets.greenTile(),
                        tilesets.shorePieces(),
                        tilesets.clearToGreenLat(),
                        tilesets.greenTile(),
                        tilesets.greenTile());
        assertTrue(choice.isPresent());
        assertEquals(3, choice.get().fileIndex());
    }

    private static TheaterTilesets parse() throws IOException {
        String ini =
                """
                [General]
                ClearTile=0
                GreenTile=2
                ClearToGreenLat=3
                ShorePieces=4
                [TileSet0000]
                FileName=Clear
                TilesInSet=1
                [TileSet0001]
                FileName=blank
                TilesInSet=0
                [TileSet0002]
                FileName=Green
                TilesInSet=1
                [TileSet0003]
                FileName=glat
                TilesInSet=16
                [TileSet0004]
                FileName=Shore
                TilesInSet=1
                """;
        return TheaterTilesets.parse(
                TheaterProfile.TEMPERATE, IniParser.parse(new StringReader(ini)));
    }
}
