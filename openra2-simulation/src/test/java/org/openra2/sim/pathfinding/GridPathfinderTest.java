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

    @Test
    void isStandingAtAcceptableGoalHandlesOpenAndOccupiedDestinations() {
        GridGameMap map = GridGameMap.checkerboard(MAP_ID, 6, 6);
        CellOccupancy occupancy = new CellOccupancy(6, 6);
        occupancy.occupy(4, 2, 99);
        GridPathfinder pathfinder =
                new GridPathfinder(
                        map, new GridPassability(map, occupancy, SyntheticRules.standard()));

        assertTrue(
                pathfinder.isStandingAtAcceptableGoal(
                        new CellRef(1, 1), new CellRef(1, 1), SyntheticRules.UNIT_TYPE_ID));
        assertFalse(
                pathfinder.isStandingAtAcceptableGoal(
                        new CellRef(1, 1), new CellRef(2, 1), SyntheticRules.UNIT_TYPE_ID));
        assertTrue(
                pathfinder.isStandingAtAcceptableGoal(
                        new CellRef(3, 2), new CellRef(4, 2), SyntheticRules.UNIT_TYPE_ID));
        assertTrue(
                pathfinder.isStandingAtAcceptableGoal(
                        new CellRef(3, 1), new CellRef(4, 2), SyntheticRules.UNIT_TYPE_ID));
        assertFalse(
                pathfinder.isStandingAtAcceptableGoal(
                        new CellRef(2, 2), new CellRef(4, 2), SyntheticRules.UNIT_TYPE_ID));
    }

    @Test
    void reusesWorkspaceCorrectlyAcrossRepeatedLargeMapQueries() {
        int size = 128;
        int wallLength = 100;
        int[] blockedXs = new int[wallLength];
        int[] blockedYs = new int[wallLength];
        for (int i = 0; i < wallLength; i++) {
            blockedXs[i] = 64;
            blockedYs[i] = i;
        }
        GridGameMap map =
                GridGameMap.checkerboardWithBlocked(MAP_ID, size, size, blockedXs, blockedYs);
        CellOccupancy occupancy = new CellOccupancy(size, size);
        occupancy.occupy(120, 10, 42);
        GridPathfinder pathfinder =
                new GridPathfinder(
                        map, new GridPassability(map, occupancy, SyntheticRules.standard()));

        Path first =
                pathfinder
                        .findPath(
                                new PathQuery(
                                        new CellRef(4, 10),
                                        new CellRef(120, 10),
                                        SyntheticRules.UNIT_TYPE_ID))
                        .orElseThrow();
        assertFalse(first.isEmpty());
        for (CellRef cell : first.cells()) {
            assertFalse(cell.x() == 64 && cell.y() < wallLength, "大地图路径穿过了墙体: " + cell);
        }
        CellRef end = first.cells().get(first.length() - 1);
        assertTrue(
                pathfinder.isStandingAtAcceptableGoal(
                        end, new CellRef(120, 10), SyntheticRules.UNIT_TYPE_ID));

        // 连续多次复用同一寻路器工作区，验证无脏状态且结果与首次完全一致。
        for (int run = 0; run < 20; run++) {
            Path repeated =
                    pathfinder
                            .findPath(
                                    new PathQuery(
                                            new CellRef(4, 10),
                                            new CellRef(120, 10),
                                            SyntheticRules.UNIT_TYPE_ID))
                            .orElseThrow();
            assertEquals(first, repeated);
        }
        Path reverse =
                pathfinder
                        .findPath(
                                new PathQuery(
                                        new CellRef(120, 120),
                                        new CellRef(4, 4),
                                        SyntheticRules.UNIT_TYPE_ID))
                        .orElseThrow();
        assertEquals(new CellRef(4, 4), reverse.cells().get(reverse.length() - 1));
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
