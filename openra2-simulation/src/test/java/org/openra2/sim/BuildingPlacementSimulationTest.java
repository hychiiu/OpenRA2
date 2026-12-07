package org.openra2.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldView;
import org.openra2.core.save.GameSave;
import org.openra2.sim.save.BinaryGameSave;
import org.openra2.sim.save.BinarySaveFormat;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class BuildingPlacementSimulationTest {

    @Test
    void producedBuildingWaitsForPlaceAndInfantryStillSpawns() {
        Simulation simulation = loaded();
        assertEquals(1, simulation.view().entityIds().length);
        assertEquals(0, simulation.view().placement(0).size());
        assertEquals(0, simulation.view().economy(0).powerSupplied());
        assertEquals(0, simulation.view().economy(0).powerConsumed());
        int startResources = simulation.view().economy(0).resources();
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.produce(
                                        0, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 1),
                                ScenarioCommands.produce(
                                        0, 0, SyntheticRules.PLACEMENT_SOLDIER_TYPE_ID, 1))));
        assertEquals(
                startResources - SyntheticRules.POWER_PLANT_COST - SyntheticRules.SOLDIER_COST,
                simulation.view().economy(0).resources());
        assertEquals(1, simulation.view().entityIds().length);
        stepEmptyUntil(simulation, SyntheticRules.POWER_PLANT_PLACE_TICK);
        WorldView ready = simulation.view();
        assertEquals(1, ready.placement(0).size());
        assertEquals(SyntheticRules.POWER_PLANT_TYPE_ID, ready.placement(0).typeId(0));
        assertEquals(1, ready.entityIds().length);
        stepEmptyUntil(
                simulation,
                SyntheticRules.POWER_PLANT_PLACE_TICK + SyntheticRules.SOLDIER_PRODUCTION_TICKS);
        WorldView afterSoldier = simulation.view();
        assertEquals(2, afterSoldier.entityIds().length);
        assertEquals(1, afterSoldier.placement(0).size());
        int foundSoldier = -1;
        int[] ids = afterSoldier.entityIds();
        for (int i = 0; i < ids.length; i++) {
            if (afterSoldier.entity(ids[i]).typeId() == SyntheticRules.PLACEMENT_SOLDIER_TYPE_ID) {
                foundSoldier = ids[i];
            }
        }
        assertNotEquals(-1, foundSoldier);
        EntityView soldier = afterSoldier.entity(foundSoldier);
        assertTrue(soldier.isAlive());
        assertEquals(1, soldier.footprintWidth());
        assertEquals(1, soldier.footprintHeight());
        assertTrue(afterSoldier.map().isOccupied(soldier.occupiedCellX(), soldier.occupiedCellY()));
    }

    @Test
    void legalPlaceCreatesBuildingOccupiesFootprintAndChangesPower() {
        Simulation simulation = producePlantUntilReady();
        WorldView before = simulation.view();
        assertEquals(1, before.entityIds().length);
        assertEquals(1, before.placement(0).size());
        assertEquals(0, before.economy(0).powerSupplied());
        int scoutId = before.entityIds()[0];
        int tick = (int) before.tick();
        simulation.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick,
                                        0,
                                        SyntheticRules.POWER_PLANT_TYPE_ID,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_X,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_Y))));
        WorldView after = simulation.view();
        assertEquals(0, after.placement(0).size());
        assertEquals(2, after.entityIds().length);
        int buildingId = otherId(after, scoutId);
        EntityView building = after.entity(buildingId);
        assertTrue(building.isAlive());
        assertEquals(SyntheticRules.POWER_PLANT_TYPE_ID, building.typeId());
        assertEquals(SyntheticRules.POWER_PLANT_MAX_HEALTH, building.health());
        assertEquals(SyntheticRules.POWER_PLANT_MAX_HEALTH, building.maxHealth());
        assertEquals(SyntheticWorldSpec.POWER_PLANT_ORIGIN_X, building.occupiedCellX());
        assertEquals(SyntheticWorldSpec.POWER_PLANT_ORIGIN_Y, building.occupiedCellY());
        assertEquals(SyntheticRules.POWER_PLANT_FOOTPRINT_WIDTH, building.footprintWidth());
        assertEquals(SyntheticRules.POWER_PLANT_FOOTPRINT_HEIGHT, building.footprintHeight());
        assertFootprintOccupied(
                after,
                buildingId,
                building.occupiedCellX(),
                building.occupiedCellY(),
                building.footprintWidth(),
                building.footprintHeight());
        assertEquals(SyntheticRules.POWER_PLANT_POWER_SUPPLIED, after.economy(0).powerSupplied());
        assertEquals(0, after.economy(0).powerConsumed());
    }

    @Test
    void illegalPlacesDoNotChangeTheWorld() {
        Simulation simulation = producePlantUntilReady();
        assertUnchanged(simulation, SyntheticRules.POWER_PLANT_TYPE_ID, 11, 11, "越界");
        assertUnchanged(simulation, SyntheticRules.POWER_PLANT_TYPE_ID, 1, 1, "与侦察单位重叠");
        assertUnchanged(simulation, SyntheticRules.POWER_PLANT_TYPE_ID, 8, 8, "不相邻");
        assertUnchanged(simulation, SyntheticRules.BARRACKS_TYPE_ID, 2, 1, "队列中没有该类型");
        Simulation empty = loaded();
        assertUnchanged(
                empty,
                SyntheticRules.POWER_PLANT_TYPE_ID,
                SyntheticWorldSpec.POWER_PLANT_ORIGIN_X,
                SyntheticWorldSpec.POWER_PLANT_ORIGIN_Y,
                "尚未生产完成");
    }

    @Test
    void blockedTerrainCannotBeUsedForAFootprint() {
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        SyntheticWorldSpec.MAP_ID,
                        12,
                        12,
                        new int[] {0},
                        new int[] {1},
                        new int[] {1},
                        SyntheticWorldSpec.DEFAULT_SEED,
                        SyntheticRules.POWER_PLANT_COST,
                        new int[] {3},
                        new int[] {2});
        Simulation simulation = new DeterministicSimulation();
        simulation.load(spec, SyntheticRules.placement());
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.produce(
                                        0, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 1))));
        stepEmptyUntil(simulation, SyntheticRules.POWER_PLANT_PLACE_TICK);
        // (2,1) covers (2,1)(3,1)(2,2)(3,2); (3,2) is blocked
        assertUnchanged(
                simulation,
                SyntheticRules.POWER_PLANT_TYPE_ID,
                SyntheticWorldSpec.POWER_PLANT_ORIGIN_X,
                SyntheticWorldSpec.POWER_PLANT_ORIGIN_Y,
                "地形不可放置");
        assertEquals(1, simulation.view().placement(0).size());
    }

    @Test
    void secondBuildingMustTouchAFriendlyStructureAndAddsConsumption() {
        Simulation simulation = producePlantUntilReady();
        int tick = (int) simulation.view().tick();
        simulation.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick,
                                        0,
                                        SyntheticRules.POWER_PLANT_TYPE_ID,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_X,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_Y),
                                ScenarioCommands.produce(
                                        tick, 0, SyntheticRules.BARRACKS_TYPE_ID, 1))));
        stepEmptyUntil(simulation, tick + SyntheticRules.BARRACKS_PRODUCTION_TICKS);
        assertEquals(1, simulation.view().placement(0).size());
        assertUnchanged(simulation, SyntheticRules.BARRACKS_TYPE_ID, 8, 8, "不与己方建筑相邻");
        int placeTick = (int) simulation.view().tick();
        simulation.step(
                CommandBatch.of(
                        placeTick,
                        List.of(
                                ScenarioCommands.place(
                                        placeTick,
                                        0,
                                        SyntheticRules.BARRACKS_TYPE_ID,
                                        SyntheticWorldSpec.BARRACKS_ORIGIN_X,
                                        SyntheticWorldSpec.BARRACKS_ORIGIN_Y))));
        WorldView after = simulation.view();
        assertEquals(0, after.placement(0).size());
        assertEquals(3, after.entityIds().length);
        int barracksId = -1;
        int[] ids = after.entityIds();
        for (int i = 0; i < ids.length; i++) {
            EntityView entity = after.entity(ids[i]);
            if (entity.typeId() == SyntheticRules.BARRACKS_TYPE_ID) {
                barracksId = ids[i];
                assertEquals(2, entity.footprintWidth());
                assertEquals(3, entity.footprintHeight());
                assertFootprintOccupied(
                        after,
                        barracksId,
                        entity.occupiedCellX(),
                        entity.occupiedCellY(),
                        entity.footprintWidth(),
                        entity.footprintHeight());
            }
        }
        assertNotEquals(-1, barracksId);
        assertEquals(SyntheticRules.POWER_PLANT_POWER_SUPPLIED, after.economy(0).powerSupplied());
        assertEquals(SyntheticRules.BARRACKS_POWER_CONSUMED, after.economy(0).powerConsumed());
    }

    @Test
    void saveRestorePreservesFootprintPowerAndChecksum() throws IOException {
        Simulation control = producePlantUntilReady();
        int tick = (int) control.view().tick();
        control.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick,
                                        0,
                                        SyntheticRules.POWER_PLANT_TYPE_ID,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_X,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_Y))));
        GameSave saved = control.save();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        new BinarySaveFormat().write(buffer, saved);
        GameSave loaded =
                new BinarySaveFormat().read(new ByteArrayInputStream(buffer.toByteArray()));
        assertEquals(BinaryGameSave.VERSION, loaded.formatVersion());
        Rules rules = SyntheticRules.placement();
        Simulation restored = new DeterministicSimulation();
        restored.loadSave(loaded, rules);
        WorldView original = control.view();
        WorldView copy = restored.view();
        assertEquals(original.tick(), copy.tick());
        assertEquals(original.checksum(), copy.checksum());
        assertEquals(original.economy(0).powerSupplied(), copy.economy(0).powerSupplied());
        assertEquals(original.economy(0).powerConsumed(), copy.economy(0).powerConsumed());
        int buildingId = buildingId(original, SyntheticRules.POWER_PLANT_TYPE_ID);
        EntityView building = copy.entity(buildingId);
        assertEquals(2, building.footprintWidth());
        assertEquals(2, building.footprintHeight());
        assertFootprintOccupied(
                copy,
                buildingId,
                building.occupiedCellX(),
                building.occupiedCellY(),
                building.footprintWidth(),
                building.footprintHeight());
        for (int frame = (int) copy.tick(); frame < copy.tick() + 10; frame++) {
            control.step(CommandBatch.empty(frame));
            restored.step(CommandBatch.empty(frame));
            assertEquals(control.view().checksum(), restored.view().checksum());
        }
    }

    @Test
    void identicalPlacementSequencesShareChecksums() {
        long first = runLegalPlacement().view().checksum();
        long second = runLegalPlacement().view().checksum();
        assertEquals(first, second);
        assertNotEquals(0L, first);
    }

    private static Simulation runLegalPlacement() {
        Simulation simulation = producePlantUntilReady();
        int tick = (int) simulation.view().tick();
        simulation.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick,
                                        0,
                                        SyntheticRules.POWER_PLANT_TYPE_ID,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_X,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_Y))));
        return simulation;
    }

    private static Simulation loaded() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.placement(), SyntheticRules.placement());
        return simulation;
    }

    private static Simulation producePlantUntilReady() {
        Simulation simulation = loaded();
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.produce(
                                        0, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 1))));
        stepEmptyUntil(simulation, SyntheticRules.POWER_PLANT_PLACE_TICK);
        return simulation;
    }

    private static void stepEmptyUntil(Simulation simulation, int targetTick) {
        while (simulation.view().tick() < targetTick) {
            int tick = (int) simulation.view().tick();
            simulation.step(CommandBatch.empty(tick));
        }
    }

    private static void assertUnchanged(
            Simulation simulation, int typeId, int cellX, int cellY, String reason) {
        WorldView before = simulation.view();
        int entities = before.entityIds().length;
        int ready = before.placement(0).size();
        int supplied = before.economy(0).powerSupplied();
        int consumed = before.economy(0).powerConsumed();
        int resources = before.economy(0).resources();
        int tick = (int) before.tick();
        simulation.step(
                CommandBatch.of(
                        tick, List.of(ScenarioCommands.place(tick, 0, typeId, cellX, cellY))));
        WorldView after = simulation.view();
        assertEquals(entities, after.entityIds().length, "非法放置生成了实体: " + reason);
        assertEquals(ready, after.placement(0).size(), "非法放置消耗了待放置项: " + reason);
        assertEquals(supplied, after.economy(0).powerSupplied(), "非法放置改变了供电: " + reason);
        assertEquals(consumed, after.economy(0).powerConsumed(), "非法放置改变了耗电: " + reason);
        assertEquals(resources, after.economy(0).resources(), "非法放置改变了资源: " + reason);
        int[] ids = before.entityIds();
        for (int i = 0; i < ids.length; i++) {
            assertEquals(ids[i], after.entityIds()[i], "非法放置改变了实体表: " + reason);
        }
    }

    private static void assertFootprintOccupied(
            WorldView view, int entityId, int originX, int originY, int width, int height) {
        for (int cellY = originY; cellY < originY + height; cellY++) {
            for (int cellX = originX; cellX < originX + width; cellX++) {
                assertEquals(
                        entityId,
                        view.map().occupantId(cellX, cellY),
                        "单元格 " + cellX + "," + cellY + " 未被建筑占用");
            }
        }
    }

    private static int otherId(WorldView view, int existingId) {
        int[] ids = view.entityIds();
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] != existingId) {
                return ids[i];
            }
        }
        throw new AssertionError("没有找到新实体");
    }

    private static int buildingId(WorldView view, int typeId) {
        int[] ids = view.entityIds();
        for (int i = 0; i < ids.length; i++) {
            if (view.entity(ids[i]).typeId() == typeId) {
                return ids[i];
            }
        }
        throw new AssertionError("没有找到类型 " + typeId);
    }
}
