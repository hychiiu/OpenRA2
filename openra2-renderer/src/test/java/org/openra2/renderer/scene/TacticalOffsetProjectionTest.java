package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 校验战术坐标逆矩阵投影及整数除法对单元格位置的保真性。 */
final class TacticalOffsetProjectionTest {

    @Test
    void projectsArtOffsetsThroughTacticalInverseMatrix() {
        assertArrayEquals(
                new int[] {-29, 39}, TacticalOffsetProjection.screenOffset(0, 0, -29, 40));
        assertArrayEquals(new int[] {85, 47}, TacticalOffsetProjection.screenOffset(0, 0, 85, 48));
        assertArrayEquals(
                new int[] {-30, 39}, TacticalOffsetProjection.screenOffset(36, 24, -29, 40));
        assertArrayEquals(
                new int[] {86, 47}, TacticalOffsetProjection.screenOffset(10, 20, 85, 48));
        assertArrayEquals(
                new int[] {-29, 39}, TacticalOffsetProjection.placementOffset(0, 0, -29, 40));
        assertArrayEquals(
                new int[] {-30, 39}, TacticalOffsetProjection.placementOffset(36, 24, -29, 40));
        assertArrayEquals(new int[] {0, 0}, TacticalOffsetProjection.placementOffset(0, 0, 0, 0));
        assertArrayEquals(new int[] {0, 0}, TacticalOffsetProjection.screenOffset(0, 0, 0, 0));
        assertTrue(TacticalOffsetProjection.damageFireZAdjust(40, 2, 2) < 0);
    }
}
