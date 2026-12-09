package org.openra2.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldView;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class DeterministicSimulationTest {

    @Test
    void loadPublishesTickZeroSnapshotWithOccupiedStartCell() {
        Simulation simulation = loadedSimulation();
        WorldView view = simulation.view();
        assertEquals(0L, view.tick());
        assertEquals(simulation.checksum(), view.checksum());
        assertEquals(1, view.playerCount());
        assertEquals(1, view.entityIds().length);
        int entityId = view.entityIds()[0];
        EntityView entity = view.entity(entityId);
        assertEquals(0, entity.ownerId());
        assertEquals(SyntheticRules.UNIT_TYPE_ID, entity.typeId());
        assertEquals(Fixed16.fromInt(1), entity.x());
        assertEquals(Fixed16.fromInt(1), entity.y());
        assertEquals(Angle.ZERO, entity.heading());
        assertEquals(SyntheticRules.DEFAULT_MAX_HEALTH, entity.health());
        assertTrue(entity.isAlive());
        assertEquals(entityId, view.map().occupantId(1, 1));
        assertFalse(view.map().isOccupied(2, 1));
        assertTrue(view.fog().isExplored(0, 0, 0));
        assertTrue(view.fog().isVisible(0, 4, 4));
        assertEquals(0, view.economy(0).resources());
        assertEquals(0, view.economy(0).powerSupplied());
        assertEquals(0, view.economy(0).powerConsumed());
        assertEquals(0, view.projectileIds().length);
        assertThrows(IllegalArgumentException.class, () -> view.projectile(0));
        assertThrows(IllegalArgumentException.class, () -> view.entity(entityId + 99));
        assertThrows(IllegalArgumentException.class, () -> view.fog().isVisible(1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> view.map().terrainId(-1, 0));
    }

    @Test
    void moveReservesNextCellAndUpdatesPositionAndHeading() {
        Simulation simulation = loadedSimulation();
        int entityId = simulation.view().entityIds()[0];
        simulation.step(moveBatch(0, entityId, 3, 1));
        WorldView view = simulation.view();
        assertEquals(1L, view.tick());
        assertEquals(entityId, view.map().occupantId(1, 1));
        assertEquals(entityId, view.map().occupantId(2, 1));
        assertFalse(view.map().isOccupied(3, 1));
        EntityView entity = view.entity(entityId);
        assertTrue(entity.x().compareTo(Fixed16.fromInt(1)) > 0);
        assertTrue(entity.x().compareTo(Fixed16.fromInt(2)) < 0);
        assertEquals(Fixed16.fromInt(1), entity.y());
        assertEquals(Angle.ZERO, entity.heading());
    }

    @Test
    void unitArrivesAtDestinationAndReleasesTheStartCell() {
        Simulation simulation = loadedSimulation();
        int entityId = simulation.view().entityIds()[0];
        simulation.step(moveBatch(0, entityId, 3, 1));
        stepEmptyUntil(simulation, 60);
        WorldView view = simulation.view();
        assertEquals(60L, view.tick());
        EntityView entity = view.entity(entityId);
        assertEquals(Fixed16.fromInt(3), entity.x());
        assertEquals(Fixed16.fromInt(1), entity.y());
        assertEquals(entityId, view.map().occupantId(3, 1));
        assertFalse(view.map().isOccupied(1, 1));
        assertFalse(view.map().isOccupied(2, 1));
    }

    @Test
    void stopCancelsReservationAndKeepsTheCurrentCell() {
        Simulation simulation = loadedSimulation();
        int entityId = simulation.view().entityIds()[0];
        simulation.step(moveBatch(0, entityId, 3, 1));
        assertEquals(entityId, simulation.view().map().occupantId(2, 1));
        simulation.step(CommandBatch.of(1, List.of(ScenarioCommands.stop(1, 0, entityId))));
        WorldView view = simulation.view();
        assertEquals(2L, view.tick());
        assertEquals(entityId, view.map().occupantId(1, 1));
        assertFalse(view.map().isOccupied(2, 1));
        Fixed16 stoppedX = view.entity(entityId).x();
        assertTrue(stoppedX.compareTo(Fixed16.fromInt(1)) > 0);
        simulation.step(CommandBatch.empty(2));
        assertEquals(stoppedX, simulation.view().entity(entityId).x());
        assertEquals(entityId, simulation.view().map().occupantId(1, 1));
        assertFalse(simulation.view().map().isOccupied(2, 1));
    }

    @Test
    void rejectsBatchWithTheWrongTickAndDoesNotAdvance() {
        Simulation simulation = loadedSimulation();
        long checksum = simulation.checksum();
        assertThrows(IllegalArgumentException.class, () -> simulation.step(CommandBatch.empty(1)));
        assertEquals(0L, simulation.view().tick());
        assertEquals(checksum, simulation.checksum());
        simulation.step(CommandBatch.empty(0));
        assertEquals(1L, simulation.view().tick());
        assertThrows(IllegalArgumentException.class, () -> simulation.step(CommandBatch.empty(0)));
        assertEquals(1L, simulation.view().tick());
    }

    @Test
    void identicalCommandSequencesProduceTheSameChecksum() {
        Simulation first = loadedSimulation();
        Simulation second = loadedSimulation();
        assertEquals(first.checksum(), second.checksum());
        int firstId = first.view().entityIds()[0];
        int secondId = second.view().entityIds()[0];
        first.step(moveBatch(0, firstId, 3, 3));
        second.step(moveBatch(0, secondId, 3, 3));
        stepEmptyUntil(first, 45);
        stepEmptyUntil(second, 45);
        assertEquals(first.checksum(), second.checksum());
        assertEquals(first.view().entity(firstId).x(), second.view().entity(secondId).x());
        assertEquals(first.view().entity(firstId).y(), second.view().entity(secondId).y());
        assertEquals(
                first.view().entity(firstId).heading(), second.view().entity(secondId).heading());
    }

    @Test
    void differentOrdersProduceDifferentChecksums() {
        Simulation moving = loadedSimulation();
        Simulation idle = loadedSimulation();
        int movingId = moving.view().entityIds()[0];
        moving.step(moveBatch(0, movingId, 3, 1));
        idle.step(CommandBatch.empty(0));
        assertNotEquals(moving.checksum(), idle.checksum());
    }

    @Test
    void publishedSnapshotStaysStableAfterLaterSteps() {
        Simulation simulation = loadedSimulation();
        WorldView initial = simulation.view();
        int entityId = initial.entityIds()[0];
        Fixed16 startX = initial.entity(entityId).x();
        int[] copiedIds = initial.entityIds();
        copiedIds[0] = 99;
        simulation.step(moveBatch(0, entityId, 3, 1));
        stepEmptyUntil(simulation, 10);
        assertEquals(0L, initial.tick());
        assertEquals(startX, initial.entity(entityId).x());
        assertEquals(entityId, initial.entityIds()[0]);
        assertEquals(entityId, initial.map().occupantId(1, 1));
        assertFalse(initial.map().isOccupied(2, 1));
        assertNotEquals(initial.checksum(), simulation.checksum());
        assertNotSame(initial, simulation.view());
        assertTrue(simulation.view().map().isOccupied(2, 1));
    }

    @Test
    void methodsRequireALoadedWorld() {
        Simulation simulation = new DeterministicSimulation();
        assertThrows(IllegalStateException.class, simulation::view);
        assertThrows(IllegalStateException.class, simulation::checksum);
        assertThrows(IllegalStateException.class, () -> simulation.step(CommandBatch.empty(0)));
        assertThrows(
                NullPointerException.class, () -> simulation.load(null, SyntheticRules.standard()));
        assertThrows(
                NullPointerException.class,
                () -> simulation.load(SyntheticWorldSpec.standard(), null));
    }

    @Test
    void repathsAroundNewlyBlockedCachedWaypoint() {
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        SyntheticWorldSpec.MAP_ID,
                        6,
                        6,
                        new int[] {0, 1},
                        new int[] {1, 3},
                        new int[] {2, 1},
                        SyntheticWorldSpec.DEFAULT_SEED);
        Simulation simulation = new DeterministicSimulation();
        simulation.load(spec, SyntheticRules.standard());
        int[] ids = simulation.view().entityIds();
        int unitA = ids[0];
        int unitB = ids[1];

        // tick 0: A 走向 (4,2) 缓存直线路径 (2,2)->(3,2)->(4,2)；同时 B 移动到 (3,2) 阻挡 A 的后续缓存格。
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.move(0, 0, unitA, 4, 2),
                                ScenarioCommands.move(0, 1, unitB, 3, 2))));
        stepEmptyUntil(simulation, 120);

        WorldView end = simulation.view();
        EntityView finalA = end.entity(unitA);
        EntityView finalB = end.entity(unitB);
        assertEquals(Fixed16.fromInt(3), finalB.x());
        assertEquals(Fixed16.fromInt(2), finalB.y());
        assertEquals(Fixed16.fromInt(4), finalA.x());
        assertEquals(Fixed16.fromInt(2), finalA.y());
        assertEquals(unitA, end.map().occupantId(4, 2));
        assertEquals(unitB, end.map().occupantId(3, 2));
    }

    @Test
    void reusesImmutableMapAndFogViewsWhenUnchangedAcrossIdleTicks() {
        Simulation simulation = loadedSimulation();
        WorldView tick0 = simulation.view();
        simulation.step(CommandBatch.empty(0));
        WorldView tick1 = simulation.view();
        assertNotSame(tick0, tick1);
        assertSame(tick0.map(), tick1.map());
        assertSame(tick0.fog(), tick1.fog());

        int entityId = tick1.entityIds()[0];
        simulation.step(moveBatch(1, entityId, 3, 1));
        WorldView tick2 = simulation.view();
        assertNotSame(tick1.map(), tick2.map());
        assertFalse(tick1.map().isOccupied(2, 1));
        assertTrue(tick2.map().isOccupied(2, 1));
    }

    @Test
    void carriesLeftoverSpeedPastCellCenterInsteadOfStoppingForATick() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(
                SyntheticWorldSpec.standard(), SyntheticRules.withSpeed(Fixed16.fromRatio(45, 4)));
        int entityId = simulation.view().entityIds()[0];
        simulation.step(moveBatch(0, entityId, 4, 1));
        stepEmptyUntil(simulation, 3);
        Fixed16 crossed = simulation.view().entity(entityId).x();
        assertTrue(crossed.compareTo(Fixed16.fromInt(2)) > 0, "跨格剩余步长应走进下一格，实际停在 " + crossed);
        assertEquals(Fixed16.fromInt(1), simulation.view().entity(entityId).y());

        Simulation stop = new DeterministicSimulation();
        stop.load(
                SyntheticWorldSpec.standard(), SyntheticRules.withSpeed(Fixed16.fromRatio(45, 4)));
        int stopId = stop.view().entityIds()[0];
        stop.step(moveBatch(0, stopId, 2, 1));
        stepEmptyUntil(stop, 6);
        assertEquals(Fixed16.fromInt(2), stop.view().entity(stopId).x());
        assertEquals(Fixed16.fromInt(1), stop.view().entity(stopId).y());
    }

    private static Simulation loadedSimulation() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        return simulation;
    }

    private static CommandBatch moveBatch(int tick, int entityId, int cellX, int cellY) {
        return CommandBatch.of(
                tick, List.of(ScenarioCommands.move(tick, 0, entityId, cellX, cellY)));
    }

    private static void stepEmptyUntil(Simulation simulation, int targetTick) {
        while (simulation.view().tick() < targetTick) {
            int tick = Math.toIntExact(simulation.view().tick());
            simulation.step(CommandBatch.empty(tick));
        }
    }
}
