package org.openra2.sim.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class CellOccupancyTest {

    @Test
    void occupyAndReleaseUpdateTheSameCell() {
        CellOccupancy occupancy = new CellOccupancy(3, 2);
        assertFalse(occupancy.isOccupied(1, 1));
        assertEquals(Occupancy.NO_ENTITY, occupancy.occupantId(1, 1));
        occupancy.occupy(1, 1, 7);
        assertTrue(occupancy.isOccupied(1, 1));
        assertEquals(7, occupancy.occupantId(1, 1));
        occupancy.release(1, 1, 7);
        assertFalse(occupancy.isOccupied(1, 1));
    }

    @Test
    void rejectsConflictingOccupyAndMismatchedRelease() {
        CellOccupancy occupancy = new CellOccupancy(2, 2);
        occupancy.occupy(0, 0, 1);
        assertThrows(IllegalArgumentException.class, () -> occupancy.occupy(0, 0, 2));
        assertThrows(IllegalArgumentException.class, () -> occupancy.occupy(0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> occupancy.release(0, 0, 2));
        assertThrows(IllegalArgumentException.class, () -> occupancy.occupy(-1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> occupancy.release(0, 0, -1));
    }
}
