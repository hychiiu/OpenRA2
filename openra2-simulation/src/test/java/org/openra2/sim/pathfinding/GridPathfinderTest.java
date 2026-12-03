package org.openra2.sim.pathfinding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.world.CellOccupancy;
import org.openra2.sim.world.GridGameMap;
import org.openra2.sim.world.GridPassability;

final class GridPathfinderTest {

    private static final AssetId MAP_ID = AssetId.of(AssetKind.TMP, "path-test");

    @Test
    void routesAroundAWallInsteadOfCrossingBlockedTerrain() {
        GridPathfinder pathfinder = walledPathfinder();
        Path path =
                pathfinder
                        .findPath(
                                new PathQuery(
                                        new CellRef(1, 3),
                                        new CellRef(5, 3),
                                        SyntheticRules.UNIT_TYPE_ID))
                        .orElseThrow();
        assertFalse(path.isEmpty());
        CellRef last = path.cells().get(path.length() - 1);
        assertEquals(new CellRef(5, 3), last);
        for (CellRef cell : path.cells()) {
            assertFalse(cell.x() == 3 && cell.y() <= 5, "路径穿过了墙壁: " + cell);
        }
        // 必须绕到墙南侧的开口，至少经过 y=6 的某一格。
        boolean wentSouth = false;
        for (CellRef cell : path.cells()) {
            if (cell.y() >= 6) {
                wentSouth = true;
                break;
            }
        }
        assertTrue(wentSouth);
    }

    @Test
    void identicalQueriesProduceTheSamePath() {
        GridPathfinder first = walledPathfinder();
        GridPathfinder second = walledPathfinder();
        PathQuery query =
                new PathQuery(new CellRef(1, 3), new CellRef(5, 3), SyntheticRules.UNIT_TYPE_ID);
        assertEquals(first.findPath(query).orElseThrow(), second.findPath(query).orElseThrow());
    }

    @Test
    void returnsEmptyWhenTheUnitIsAlreadyAtTheDestination() {
        GridPathfinder pathfinder = openPathfinder(5, 5);
        Path path =
                pathfinder
                        .findPath(
                                new PathQuery(
                                        new CellRef(1, 1),
                                        new CellRef(1, 1),
                                        SyntheticRules.UNIT_TYPE_ID))
                        .orElseThrow();
        assertTrue(path.isEmpty());
    }

    @Test
    void failsWhenTheDestinationIsCompletelyEnclosed() {
        int[] blockedXs = {2, 3, 4, 2, 4, 2, 3, 4};
        int[] blockedYs = {2, 2, 2, 3, 3, 4, 4, 4};
        GridGameMap map = GridGameMap.checkerboardWithBlocked(MAP_ID, 8, 8, blockedXs, blockedYs);
        CellOccupancy occupancy = new CellOccupancy(8, 8);
        GridPathfinder pathfinder =
                new GridPathfinder(
                        map, new GridPassability(map, occupancy, SyntheticRules.standard()));
        Optional<Path> path =
                pathfinder.findPath(
                        new PathQuery(
                                new CellRef(0, 0), new CellRef(3, 3), SyntheticRules.UNIT_TYPE_ID));
        assertTrue(path.isEmpty());
    }

    @Test
    void walksToANeighborWhenTheDestinationIsOccupied() {
        GridGameMap map = GridGameMap.checkerboard(MAP_ID, 5, 5);
        CellOccupancy occupancy = new CellOccupancy(5, 5);
        occupancy.occupy(3, 1, 99);
        GridPathfinder pathfinder =
                new GridPathfinder(
                        map, new GridPassability(map, occupancy, SyntheticRules.standard()));
        Path path =
                pathfinder
                        .findPath(
                                new PathQuery(
                                        new CellRef(1, 1),
                                        new CellRef(3, 1),
                                        SyntheticRules.UNIT_TYPE_ID))
                        .orElseThrow();
        assertFalse(path.isEmpty());
        CellRef last = path.cells().get(path.length() - 1);
        assertFalse(last.x() == 3 && last.y() == 1);
        int dx = last.x() - 3;
        int dy = last.y() - 1;
        int absX = dx < 0 ? -dx : dx;
        int absY = dy < 0 ? -dy : dy;
        int chebyshev = absX > absY ? absX : absY;
        assertEquals(1, chebyshev);
    }

    @Test
    void alreadyAdjacentToAnOccupiedDestinationYieldsAnEmptyPath() {
        GridGameMap map = GridGameMap.checkerboard(MAP_ID, 5, 5);
        CellOccupancy occupancy = new CellOccupancy(5, 5);
        occupancy.occupy(3, 1, 99);
        GridPathfinder pathfinder =
                new GridPathfinder(
                        map, new GridPassability(map, occupancy, SyntheticRules.standard()));
        Path path =
                pathfinder
                        .findPath(
                                new PathQuery(
                                        new CellRef(2, 1),
                                        new CellRef(3, 1),
                                        SyntheticRules.UNIT_TYPE_ID))
                        .orElseThrow();
        assertTrue(path.isEmpty());
    }

    private static GridPathfinder walledPathfinder() {
        int[] blockedXs = new int[6];
        int[] blockedYs = new int[6];
        for (int i = 0; i < 6; i++) {
            blockedXs[i] = 3;
            blockedYs[i] = i;
        }
        GridGameMap map = GridGameMap.checkerboardWithBlocked(MAP_ID, 8, 8, blockedXs, blockedYs);
        CellOccupancy occupancy = new CellOccupancy(8, 8);
        return new GridPathfinder(
                map, new GridPassability(map, occupancy, SyntheticRules.standard()));
    }

    private static GridPathfinder openPathfinder(int width, int height) {
        GridGameMap map = GridGameMap.checkerboard(MAP_ID, width, height);
        CellOccupancy occupancy = new CellOccupancy(width, height);
        return new GridPathfinder(
                map, new GridPassability(map, occupancy, SyntheticRules.standard()));
    }
}
