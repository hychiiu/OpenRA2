package org.openra2.renderer.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.scene.CellPlacement;

/** 校验悬崖立面补全会正确落到较低整数格或半格且不重复叠画。 */
final class TerrainCliffFaceBuilderTest {

    @Test
    void completesMissingCliffFaceSubTileOnLowerNeighborAndSkipsDuplicates() {
        AssetId cliffId = AssetId.of(AssetKind.TMP, "cliff01.tem");
        AssetId clearId = AssetId.of(AssetKind.TMP, "clear01.tem");
        AssetId paletteId = AssetId.of(AssetKind.PAL, "isotem.pal");
        int w = Camera.CLASSIC_TILE_WIDTH;
        int h = Camera.CLASSIC_TILE_HEIGHT;
        byte[] basePixels = new byte[w * h];
        basePixels[15 * w + 30] = 1;
        byte[] extraPixels = new byte[12 * 10];
        extraPixels[0] = 2;

        TmpTile upperTile =
                new TmpTile(
                        cliffId,
                        0,
                        0,
                        w,
                        h,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        4,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        basePixels,
                        null,
                        null);
        TmpTile lowerFaceTile =
                new TmpTile(
                        cliffId,
                        1,
                        0,
                        w,
                        h,
                        w / 2,
                        h / 2,
                        0,
                        -12,
                        12,
                        10,
                        TmpFile.FLAG_HAS_EXTRA,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        basePixels,
                        extraPixels,
                        null);
        TmpTile clearTile =
                new TmpTile(
                        clearId,
                        0,
                        0,
                        w,
                        h,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        basePixels,
                        null,
                        null);

        TmpFile cliffTmp = TmpFile.ofTiles(cliffId, 2, 1, w, h, List.of(upperTile, lowerFaceTile));
        TmpFile clearTmp = TmpFile.ofTiles(clearId, 1, 1, w, h, List.of(clearTile));
        Map<String, TmpFile> templates = Map.of("cliff01.tem", cliffTmp, "clear01.tem", clearTmp);

        IsoGridBounds bounds = new IsoGridBounds(0, 0, 2, 2);
        CellPlacement[][] placements = new CellPlacement[2][2];
        String[][] entryName = new String[2][2];
        int[][] subTile = new int[2][2];
        int[][] heightLevel = new int[2][2];

        placements[0][0] = new CellPlacement(0, 0, cliffId, 0, 0, 0, paletteId, 4);
        entryName[0][0] = "cliff01.tem";
        subTile[0][0] = 0;
        heightLevel[0][0] = 4;

        placements[0][1] = new CellPlacement(1, 0, clearId, 0, 0, 0, paletteId, 0);
        entryName[0][1] = "clear01.tem";
        heightLevel[0][1] = 0;

        placements[1][0] = new CellPlacement(0, 1, clearId, 0, 0, 0, paletteId, 0);
        entryName[1][0] = "clear01.tem";
        heightLevel[1][0] = 0;

        placements[1][1] = new CellPlacement(1, 1, clearId, 0, 0, 0, paletteId, 0);
        entryName[1][1] = "clear01.tem";
        heightLevel[1][1] = 0;

        // raw (0,0) + dCol=1, dRow=0 => raw (1,1), world = (1, 0) => half-cell!
        CellPlacement halfAtLower = new CellPlacement(1.0f, 0.0f, clearId, 0, 0, 0, paletteId, 0);
        List<CellPlacement> faces =
                TerrainCliffFaceBuilder.buildCliffFaces(
                        placements,
                        List.of(halfAtLower),
                        entryName,
                        subTile,
                        heightLevel,
                        templates,
                        bounds,
                        paletteId);
        assertEquals(1, faces.size());
        CellPlacement face = faces.get(0);
        assertEquals(TerrainCliffFaceBuilder.FACE_Z, face.z());
        assertEquals(1, face.tileColumn());
        assertEquals(0, face.tileRow());
        assertEquals(0, face.elevation());
        assertTrue(face.extraOnly());

        // 若该半格已带有立面，不得重复补画。
        List<CellPlacement> noDuplicates =
                TerrainCliffFaceBuilder.buildCliffFaces(
                        placements,
                        List.of(new CellPlacement(1.0f, 0.0f, cliffId, 1, 0, 0, paletteId, 0)),
                        entryName,
                        subTile,
                        heightLevel,
                        templates,
                        bounds,
                        paletteId);
        assertFalse(noDuplicates.stream().anyMatch(p -> p.cellX() == 1.0f && p.cellY() == 0.0f));
    }
}
