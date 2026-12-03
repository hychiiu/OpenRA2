package org.openra2.assets.vxl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.math.Fixed16;

final class VoxelPlacementTest {

    @Test
    void appliesSectionTransformThenScaledHvaTranslation() {
        VxlSection body =
                VxlSection.of(
                        "body",
                        0,
                        2,
                        1,
                        1,
                        Fixed16.fromInt(2),
                        HvaTransform.translation(Fixed16.fromInt(4), Fixed16.ZERO, Fixed16.ZERO),
                        new Fixed16[] {Fixed16.ZERO, Fixed16.ZERO, Fixed16.ZERO},
                        new Fixed16[] {Fixed16.fromInt(2), Fixed16.ONE, Fixed16.ONE},
                        VxlFile.DEFAULT_NORMALS_MODE,
                        List.of(new VxlVoxel(1, 0, 0, 3, 0)));
        VxlFile model = VxlFile.of(AssetId.of(AssetKind.VXL, "unit.vxl"), palette(), List.of(body));
        VoxelPlacement.Point local =
                VoxelPlacement.worldPoint(model, Optional.empty(), 0, 0, 1, 0, 0);
        // 网格 (1,0,0) 经过部件平移 +4，得到 (5,0,0)。
        assertEquals(5, local.x().toIntExact());
        assertEquals(0, local.y().toIntExact());

        HvaFile animation =
                HvaFile.of(
                        AssetId.of(AssetKind.HVA, "unit.hva"),
                        "unit",
                        List.of("body"),
                        new HvaTransform[][] {
                            {
                                HvaTransform.translation(
                                        Fixed16.fromInt(3), Fixed16.fromInt(1), Fixed16.ZERO)
                            }
                        });
        VoxelPlacement.Point world =
                VoxelPlacement.worldPoint(model, Optional.of(animation), 0, 0, 1, 0, 0);
        // HVA 平移乘以第一部件尺度 2：世界 X = 5 + 3*2 = 11，Y = 1*2 = 2。
        assertEquals(11, world.x().toIntExact());
        assertEquals(2, world.y().toIntExact());
        assertEquals(0, world.z().toIntExact());
    }

    private static PalFile palette() {
        return PalFile.ofRgb(
                AssetId.of(AssetKind.PAL, "unit.pal"), new int[256], new int[256], new int[256]);
    }
}
