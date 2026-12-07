package org.openra2.sim.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class BuildingPlacementTest {

    @Test
    void orthogonallyAdjacentSharesAnEdgeButNotACornerOrOverlap() {
        assertTrue(BuildingPlacement.orthogonallyAdjacent(2, 1, 2, 2, 4, 1, 2, 3));
        assertTrue(BuildingPlacement.orthogonallyAdjacent(1, 1, 1, 1, 2, 1, 2, 2));
        assertFalse(BuildingPlacement.orthogonallyAdjacent(1, 1, 1, 1, 2, 2, 2, 2));
        assertFalse(BuildingPlacement.orthogonallyAdjacent(2, 1, 2, 2, 2, 1, 2, 2));
        assertFalse(BuildingPlacement.orthogonallyAdjacent(0, 0, 2, 2, 8, 8, 2, 3));
    }

    @Test
    void withinBuildGapAllowsThreeCellsAndRejectsOverlapOrFartherGap() {
        // 建筑 (0,0)-(2x2) 右缘 X=2，允许间距 0..3 格，拒绝 4 格与重叠
        assertTrue(BuildingPlacement.withinBuildGap(2, 0, 2, 2, 0, 0, 2, 2, 3));
        assertTrue(BuildingPlacement.withinBuildGap(3, 0, 2, 2, 0, 0, 2, 2, 3));
        assertTrue(BuildingPlacement.withinBuildGap(5, 5, 2, 2, 0, 0, 2, 2, 3));
        assertFalse(BuildingPlacement.withinBuildGap(6, 0, 2, 2, 0, 0, 2, 2, 3));
        assertFalse(BuildingPlacement.withinBuildGap(1, 1, 2, 2, 0, 0, 2, 2, 3));
        assertThrows(
                IllegalArgumentException.class,
                () -> BuildingPlacement.withinBuildGap(2, 0, 2, 2, 0, 0, 2, 2, -1));
    }
}
