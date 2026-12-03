package org.openra2.sim.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
}
