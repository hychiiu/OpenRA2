package org.openra2.assets.vxl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.assets.pal.PalFile;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.math.Fixed16;

final class VxlFileTest {

    @Test
    void roundTripsMultipleSectionsAndEmptyColumns() {
        VxlSection body =
                section(
                        "body",
                        0,
                        3,
                        2,
                        4,
                        List.of(
                                new VxlVoxel(0, 0, 0, 10, 1),
                                new VxlVoxel(0, 0, 3, 11, 2),
                                new VxlVoxel(2, 1, 1, 12, 3)));
        VxlSection turret =
                section(
                        "turret",
                        1,
                        1,
                        1,
                        1,
                        List.of(new VxlVoxel(0, 0, 0, 40, 7)),
                        HvaTransform.translation(Fixed16.fromInt(5), Fixed16.ZERO, Fixed16.ZERO));
        VxlFile source =
                VxlFile.of(AssetId.of(AssetKind.VXL, "tank.vxl"), palette(), List.of(body, turret));
        VxlFile parsed = VxlFile.parse(source.id(), source.toAssetBytes());
        assertEquals(2, parsed.sectionCount());
        assertEquals(4, parsed.voxelCount());
        assertEquals("body", parsed.section(0).name());
        assertEquals("turret", parsed.section(1).name());
        assertEquals(3, parsed.section(0).voxelCount());
        assertEquals(10, parsed.colorIndex(0));
        assertEquals(3, parsed.localZ(1));
        assertEquals(0, parsed.sectionIndexOfVoxel(2));
        assertEquals(1, parsed.sectionIndexOfVoxel(3));
        assertEquals(40, parsed.section(1).voxel(0).colorIndex());
        assertEquals(5, parsed.section(1).transform().translation(0).toIntExact());
        assertEquals(7, parsed.normalIndex(3));
    }

    @Test
    void decodesHandWrittenSpansWithGaps() {
        LittleEndianOutput file = new LittleEndianOutput();
        file.writeAsciiZ(VxlFile.SIGNATURE, 16);
        file.writeU32(1);
        file.writeU32(1);
        file.writeU32(1);
        byte[] body = columnWithGap();
        file.writeU32(body.length);
        file.writeU16(VxlFile.HEADER_MARKER);
        file.writeBytes(palette().toAssetBytes().toByteArray());
        file.writeAsciiZ("unit", VxlSection.NAME_LENGTH);
        file.writeI32(0);
        file.writeI32(1);
        file.writeI32(0);
        file.writeBytes(body);
        writeIdentityTailer(file, 0, 8, 16, 2, 1, 3);
        VxlFile model =
                VxlFile.parse(
                        AssetId.of(AssetKind.VXL, "gap.vxl"), new AssetBytes(file.toByteArray()));
        assertEquals(2, model.voxelCount());
        assertEquals(0, model.localX(0));
        assertEquals(0, model.localZ(0));
        assertEquals(10, model.colorIndex(0));
        assertEquals(2, model.localZ(1));
        assertEquals(20, model.colorIndex(1));
        assertTrue(model.section(0).voxels().stream().noneMatch(voxel -> voxel.x() == 1));
    }

    @Test
    void rejectsWrongSignatureAndTruncation() {
        byte[] tooShort = new byte[10];
        assertThrows(
                AssetFormatException.class,
                () ->
                        VxlFile.parse(
                                AssetId.of(AssetKind.VXL, "short.vxl"), new AssetBytes(tooShort)));
        LittleEndianOutput file = new LittleEndianOutput();
        file.writeAsciiZ("Not A VoxelFile", 16);
        file.writeBytes(new byte[VxlFile.HEADER_SIZE - 16]);
        assertThrows(
                AssetFormatException.class,
                () ->
                        VxlFile.parse(
                                AssetId.of(AssetKind.VXL, "bad.vxl"),
                                new AssetBytes(file.toByteArray())));
    }

    @Test
    void rejectsOutOfRangeVoxelAccess() {
        VxlFile model =
                VxlFile.of(
                        AssetId.of(AssetKind.VXL, "one.vxl"),
                        palette(),
                        List.of(section("a", 0, 1, 1, 1, List.of(new VxlVoxel(0, 0, 0, 1, 0)))));
        assertThrows(IllegalArgumentException.class, () -> model.colorIndex(1));
        assertThrows(IllegalArgumentException.class, () -> model.section(2));
    }

    private static VxlSection section(
            String name, int index, int sizeX, int sizeY, int sizeZ, List<VxlVoxel> voxels) {
        return section(name, index, sizeX, sizeY, sizeZ, voxels, HvaTransform.identity());
    }

    private static VxlSection section(
            String name,
            int index,
            int sizeX,
            int sizeY,
            int sizeZ,
            List<VxlVoxel> voxels,
            HvaTransform transform) {
        return VxlSection.of(
                name,
                index,
                sizeX,
                sizeY,
                sizeZ,
                Fixed16.ONE,
                transform,
                new Fixed16[] {Fixed16.ZERO, Fixed16.ZERO, Fixed16.ZERO},
                new Fixed16[] {
                    Fixed16.fromInt(sizeX), Fixed16.fromInt(sizeY), Fixed16.fromInt(sizeZ)
                },
                VxlFile.DEFAULT_NORMALS_MODE,
                voxels);
    }

    private static PalFile palette() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[10] = 255;
        greens[20] = 255;
        blues[40] = 255;
        return PalFile.ofRgb(AssetId.of(AssetKind.PAL, "unit.pal"), reds, greens, blues);
    }

    private static byte[] columnWithGap() {
        LittleEndianOutput body = new LittleEndianOutput();
        body.writeI32(0);
        body.writeI32(VxlFile.EMPTY_SPAN);
        body.writeI32(9);
        body.writeI32(VxlFile.EMPTY_SPAN);
        body.writeU8(0);
        body.writeU8(1);
        body.writeU8(10);
        body.writeU8(1);
        body.writeU8(1);
        body.writeU8(1);
        body.writeU8(1);
        body.writeU8(20);
        body.writeU8(2);
        body.writeU8(1);
        return body.toByteArray();
    }

    private static void writeIdentityTailer(
            LittleEndianOutput output,
            int startOffset,
            int endOffset,
            int dataOffset,
            int sizeX,
            int sizeY,
            int sizeZ) {
        output.writeI32(startOffset);
        output.writeI32(endOffset);
        output.writeI32(dataOffset);
        output.writeF32(1.0f);
        float[] matrix = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
        for (float value : matrix) {
            output.writeF32(value);
        }
        for (int i = 0; i < 3; i++) {
            output.writeF32(0.0f);
        }
        output.writeF32(sizeX);
        output.writeF32(sizeY);
        output.writeF32(sizeZ);
        output.writeU8(sizeX);
        output.writeU8(sizeY);
        output.writeU8(sizeZ);
        output.writeU8(VxlFile.DEFAULT_NORMALS_MODE);
    }
}
