package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 锁定 {@code VxlRenderer.PreCalculateVplLighting} 的光方向、页号公式和 253–255 强制页。 */
final class OfficialVoxelLightingTest {

    @Test
    void lightAtFacing32IsYrBaseLight() {
        float invSqrt2 = (float) Math.sqrt(0.5);
        float[] light = OfficialVoxelLighting.lightVector(32);
        assertEquals(-invSqrt2, light[0], 1.0e-6f);
        assertEquals(-invSqrt2, light[1], 1.0e-6f);
        assertEquals(0.0f, light[2], 1.0e-6f);
    }

    @Test
    void pageForLightAlignedNormalAtFacing32Is23() {
        float invSqrt2 = (float) Math.sqrt(0.5);
        assertEquals(23, OfficialVoxelLighting.pageFor(-invSqrt2, -invSqrt2, 0.0f, 32));
    }

    @Test
    void unusedPagesStayZeroAndHighIndicesAreForcedTo16() {
        int[] pages = OfficialVoxelLighting.pages(2, 32);
        assertEquals(256, pages.length);
        assertEquals(OfficialVoxelNormals.count(2), 36);
        for (int i = 36; i < 253; i++) {
            assertEquals(0, pages[i], "法线表填不满的页应保持 0: " + i);
        }
        assertEquals(16, pages[253]);
        assertEquals(16, pages[254]);
        assertEquals(16, pages[255]);
    }

    @Test
    void tablePagesMatchPageForOnTheSameNormals() {
        float[] normal = new float[3];
        int[] pages = OfficialVoxelLighting.pages(2, 0);
        for (int i = 0; i < OfficialVoxelNormals.count(2); i++) {
            OfficialVoxelNormals.vector(2, i, normal);
            assertEquals(
                    OfficialVoxelLighting.pageFor(normal[0], normal[1], normal[2], 0),
                    pages[i],
                    "模式 2 第 " + i + " 条法线的页号应与公式一致");
        }
    }

    @Test
    void unknownNormalsModeFallsBackToMode2TableSize() {
        assertEquals(OfficialVoxelNormals.count(2), OfficialVoxelNormals.count(0));
        int[] fallback = OfficialVoxelLighting.pages(0, 64);
        int[] mode2 = OfficialVoxelLighting.pages(2, 64);
        assertArrayEquals(mode2, fallback);
    }

    @Test
    void firstMode1NormalIsOfficialVector() {
        float[] normal = new float[3];
        OfficialVoxelNormals.vector(1, 0, normal);
        assertEquals(0.54946f, normal[0], 1.0e-5f);
        assertEquals(-0.000183f, normal[1], 1.0e-5f);
        assertEquals(-0.83552f, normal[2], 1.0e-5f);
        OfficialVoxelNormals.vector(1, 99, normal);
        float[] last = new float[3];
        OfficialVoxelNormals.vector(1, 15, last);
        assertArrayEquals(last, normal, "越界法线索引应取最后一条");
    }
}
