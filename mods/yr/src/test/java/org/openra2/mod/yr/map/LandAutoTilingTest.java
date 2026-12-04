package org.openra2.mod.yr.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.mod.yr.ini.IniParser;

/** 校验 LAT 会先识别底图块与连接块，并按四个对角邻格的掩码选过渡模板。 */
final class LandAutoTilingTest {

    @Test
    void greenCellBesideShoreDoesNotConnect() throws IOException {
        TheaterTilesets tilesets = parse();
        Optional<LandAutoTiling.Choice> choice =
                LandAutoTiling.transition(
                        tilesets,
                        tilesets.greenTile(),
                        tilesets.shorePieces(),
                        tilesets.greenTile(),
                        tilesets.greenTile(),
                        tilesets.greenTile());
        assertTrue(choice.isEmpty());
        assertFalse(
                LandAutoTiling.connects(tilesets, tilesets.greenTile(), tilesets.shorePieces()));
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
    void greenCellBesideSandUsesTheMatchingGlatTile() throws IOException {
        TheaterTilesets tilesets = parse();
        Optional<LandAutoTiling.Choice> choice =
                LandAutoTiling.transition(
                        tilesets,
                        tilesets.greenTile(),
                        tilesets.sandTile(),
                        tilesets.greenTile(),
                        tilesets.greenTile(),
                        tilesets.greenTile());
        assertTrue(choice.isPresent());
        assertEquals(tilesets.clearToGreenLat(), choice.get().setIndex());
        // 掩码位 1（右上）=> GetTileNumFromSet(..., 1) => 文件序号 2（glat02）
        assertEquals(2, choice.get().fileIndex());
    }

    @Test
    void twoConnectingNeighboursProduceACombinedMask() throws IOException {
        TheaterTilesets tilesets = parse();
        Optional<LandAutoTiling.Choice> choice =
                LandAutoTiling.transition(
                        tilesets,
                        tilesets.greenTile(),
                        tilesets.sandTile(),
                        tilesets.clearTile(),
                        tilesets.greenTile(),
                        tilesets.greenTile());
        assertTrue(choice.isPresent());
        // 掩码 1|2=3 => 文件序号 4
        assertEquals(4, choice.get().fileIndex());
    }

    @Test
    void connectingLatRestoresToTheMatchingBaseSet() throws IOException {
        TheaterTilesets tilesets = parse();
        assertEquals(
                tilesets.sandTile(), LandAutoTiling.latSet(tilesets, tilesets.clearToSandLat()));
        assertEquals(
                tilesets.greenTile(), LandAutoTiling.latSet(tilesets, tilesets.clearToGreenLat()));
        assertTrue(LandAutoTiling.isClat(tilesets, tilesets.clearToSandLat()));
        assertTrue(LandAutoTiling.isBase(tilesets, tilesets.sandTile()));
        assertFalse(LandAutoTiling.isBase(tilesets, tilesets.clearTile()));
    }

    private static TheaterTilesets parse() throws IOException {
        String ini =
                """
                [General]
                ClearTile=0
                SandTile=1
                GreenTile=2
                ClearToSandLat=3
                ClearToGreenLat=4
                ShorePieces=5
                [TileSet0000]
                FileName=Clear
                TilesInSet=1
                [TileSet0001]
                FileName=Sand
                TilesInSet=1
                [TileSet0002]
                FileName=Green
                TilesInSet=1
                [TileSet0003]
                FileName=dlat
                TilesInSet=16
                [TileSet0004]
                FileName=glat
                TilesInSet=16
                [TileSet0005]
                FileName=Shore
                TilesInSet=1
                """;
        return TheaterTilesets.parse(
                TheaterProfile.TEMPERATE, IniParser.parse(new StringReader(ini)));
    }
}
