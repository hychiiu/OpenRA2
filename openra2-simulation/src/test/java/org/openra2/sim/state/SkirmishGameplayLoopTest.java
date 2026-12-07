package org.openra2.sim.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.MissionStatus;
import org.openra2.core.api.WorldView;
import org.openra2.core.save.GameSave;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.campaign.EliminatePlayerObjective;
import org.openra2.sim.campaign.SyntheticMission;
import org.openra2.sim.save.BinaryGameSave;
import org.openra2.sim.save.BinarySaveFormat;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.openra2.sim.world.GridGameMap;

final class SkirmishGameplayLoopTest {

    @Test
    void mcvDeploysToConyardAndSupportsPowerPlacementAndSellRefund() {
        SyntheticRules rules = SyntheticRules.skirmish();
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        SyntheticWorldSpec.MAP_ID,
                        18,
                        18,
                        new int[] {0, 1},
                        new int[] {2, 15},
                        new int[] {2, 15},
                        SyntheticWorldSpec.DEFAULT_SEED,
                        5_000,
                        new int[0],
                        new int[0]);
        DeterministicSimulation sim = new DeterministicSimulation();
        sim.load(spec, rules);
        int mcvId = findFirstOfType(sim.view(), 0, SyntheticRules.MCV_TYPE_ID);
        assertTrue(mcvId > 0);

        sim.step(CommandBatch.of(0, List.of(ScenarioCommands.deploy(0, 0, mcvId))));
        WorldView afterDeploy = sim.view();
        assertFalse(afterDeploy.entity(mcvId).isAlive());
        int conyardId = findFirstOfType(afterDeploy, 0, SyntheticRules.CONYARD_TYPE_ID);
        assertTrue(conyardId > 0);
        EntityView conyard = afterDeploy.entity(conyardId);
        assertEquals(4, conyard.footprintWidth());
        assertEquals(4, conyard.footprintHeight());
        assertEquals(20, afterDeploy.economy(0).powerSupplied());

        int tick = (int) afterDeploy.tick();
        sim.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.produce(
                                        tick, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 1))));
        for (int i = 0; i < SyntheticRules.POWER_PLANT_PRODUCTION_TICKS; i++) {
            tick = (int) sim.view().tick();
            sim.step(CommandBatch.empty(tick));
        }
        assertEquals(1, sim.view().placement(0).size());

        int creditsBeforePlace = sim.view().economy(0).resources();
        tick = (int) sim.view().tick();
        sim.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick,
                                        0,
                                        SyntheticRules.POWER_PLANT_TYPE_ID,
                                        conyard.occupiedCellX() + 4,
                                        conyard.occupiedCellY()))));
        WorldView afterPlace = sim.view();
        int plantId = findFirstOfType(afterPlace, 0, SyntheticRules.POWER_PLANT_TYPE_ID);
        assertTrue(plantId > 0);
        assertEquals(120, afterPlace.economy(0).powerSupplied());
        assertTrue(
                afterPlace.map().isOccupied(conyard.occupiedCellX() + 4, conyard.occupiedCellY()));

        tick = (int) afterPlace.tick();
        sim.step(CommandBatch.of(tick, List.of(ScenarioCommands.sell(tick, 0, plantId))));
        WorldView afterSell = sim.view();
        assertFalse(afterSell.entity(plantId).isAlive());
        assertFalse(
                afterSell.map().isOccupied(conyard.occupiedCellX() + 4, conyard.occupiedCellY()));
        assertEquals(
                creditsBeforePlace + SyntheticRules.POWER_PLANT_COST / 2,
                afterSell.economy(0).resources());
        assertEquals(20, afterSell.economy(0).powerSupplied());
    }

    @Test
    void repairOrderHealsDamagedStructureForCredits() {
        SyntheticRules rules = SyntheticRules.skirmish();
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        SyntheticWorldSpec.MAP_ID,
                        16,
                        16,
                        new int[] {0, 1},
                        new int[] {2, 12},
                        new int[] {2, 12},
                        SyntheticWorldSpec.DEFAULT_SEED,
                        2_000,
                        new int[0],
                        new int[0]);
        WorldState world = new WorldState(spec, rules);
        world.spawnStructure(0, SyntheticRules.POWER_PLANT_TYPE_ID, 4, 2);
        MobileUnit plant = null;
        for (int i = 0; i < world.units().size(); i++) {
            MobileUnit candidate = world.units().get(i);
            if (candidate.ownerId() == 0
                    && candidate.typeId() == SyntheticRules.POWER_PLANT_TYPE_ID) {
                plant = candidate;
                break;
            }
        }
        assertTrue(plant != null);
        plant.applyDamage(120);
        int creditsBefore = world.economy().resources(0);
        int hpBefore = plant.health();

        world.applyCommands(CommandBatch.of(0, List.of(ScenarioCommands.repair(0, 0, plant.id()))));
        assertTrue(plant.health() > hpBefore);
        assertEquals(hpBefore + TacticalOrderCollaborator.REPAIR_STEP_HP, plant.health());
        assertEquals(
                creditsBefore - (TacticalOrderCollaborator.REPAIR_STEP_HP + 1) / 2,
                world.economy().resources(0));
    }

    @Test
    void harvesterCollectsOreDepositsCreditsAndSurvivesV3SaveRestore() throws IOException {
        SyntheticRules rules = SyntheticRules.skirmish();
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        SyntheticWorldSpec.MAP_ID,
                        14,
                        14,
                        new int[] {0, 1},
                        new int[] {1, 12},
                        new int[] {1, 12},
                        SyntheticWorldSpec.DEFAULT_SEED,
                        8_000,
                        new int[0],
                        new int[0]);
        GridGameMap mapWithOre =
                GridGameMap.checkerboard(SyntheticWorldSpec.MAP_ID, 14, 14)
                        .withOreCells(new int[] {9, 9}, new int[] {1, 2});
        DeterministicSimulation sim = new DeterministicSimulation();
        sim.load(spec, rules, mapWithOre);

        int mcvId = findFirstOfType(sim.view(), 0, SyntheticRules.MCV_TYPE_ID);
        sim.step(CommandBatch.of(0, List.of(ScenarioCommands.deploy(0, 0, mcvId))));
        int tick = (int) sim.view().tick();
        sim.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.produce(
                                        tick, 0, SyntheticRules.REFINERY_TYPE_ID, 1))));
        int refineryTicks = rules.unit(SyntheticRules.REFINERY_TYPE_ID).productionTicks();
        for (int i = 0; i < refineryTicks; i++) {
            tick = (int) sim.view().tick();
            sim.step(CommandBatch.empty(tick));
        }

        tick = (int) sim.view().tick();
        sim.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick, 0, SyntheticRules.REFINERY_TYPE_ID, 5, 1))));
        int creditsAfterPlace = sim.view().economy(0).resources();
        int harvesterId = findFirstOfType(sim.view(), 0, SyntheticRules.HARVESTER_TYPE_ID);
        assertTrue(harvesterId > 0);

        // 推进至矿车接近/采矿，然后验证第 3 版存档/读档确定性一致性。
        for (int i = 0; i < 40; i++) {
            tick = (int) sim.view().tick();
            sim.step(CommandBatch.empty(tick));
        }
        GameSave save = sim.save();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new BinarySaveFormat().write(out, save);
        GameSave readBack =
                new BinarySaveFormat().read(new ByteArrayInputStream(out.toByteArray()));
        assertEquals(BinaryGameSave.VERSION, readBack.formatVersion());

        DeterministicSimulation restored = new DeterministicSimulation();
        restored.loadSave(readBack, rules);
        assertEquals(sim.checksum(), restored.checksum());

        boolean deposited = false;
        for (int i = 0; i < 200; i++) {
            tick = (int) sim.view().tick();
            sim.step(CommandBatch.empty(tick));
            restored.step(CommandBatch.empty(tick));
            assertEquals(sim.checksum(), restored.checksum());
            if (sim.view().economy(0).resources()
                    >= creditsAfterPlace + HarvesterLoopCollaborator.HARVEST_CAPACITY) {
                deposited = true;
                break;
            }
        }
        assertTrue(deposited, "矿车应在有限逻辑帧内采满并卸矿入账");
    }

    @Test
    void guardEngagesHostileAndEliminateObjectiveDeclaresVictory() {
        SyntheticRules rules = SyntheticRules.skirmish();
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        SyntheticWorldSpec.MAP_ID,
                        10,
                        10,
                        new int[] {0, 1},
                        new int[] {2, 6},
                        new int[] {4, 4},
                        SyntheticWorldSpec.DEFAULT_SEED,
                        5_000,
                        new int[0],
                        new int[0]);
        DeterministicSimulation sim = new DeterministicSimulation();
        sim.load(spec, rules);
        sim.attachMission(
                new SyntheticMission(
                        "skirmish-test",
                        "Destroy enemy",
                        spec,
                        rules,
                        0,
                        List.of(new EliminatePlayerObjective("elim", "Eliminate P1", 0, 1))));
        assertEquals(MissionStatus.IN_PROGRESS, sim.view().mission().status());

        int tick = (int) sim.view().tick();
        sim.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.produce(
                                        tick, 0, SyntheticRules.PLACEMENT_SOLDIER_TYPE_ID, 1))));
        int soldierTicks = rules.unit(SyntheticRules.PLACEMENT_SOLDIER_TYPE_ID).productionTicks();
        for (int i = 0; i < soldierTicks; i++) {
            tick = (int) sim.view().tick();
            sim.step(CommandBatch.empty(tick));
        }

        int soldierId = findFirstOfType(sim.view(), 0, SyntheticRules.PLACEMENT_SOLDIER_TYPE_ID);
        assertTrue(soldierId > 0);
        tick = (int) sim.view().tick();
        sim.step(CommandBatch.of(tick, List.of(ScenarioCommands.move(tick, 0, soldierId, 5, 4))));
        for (int i = 0; i < 200; i++) {
            tick = (int) sim.view().tick();
            sim.step(CommandBatch.empty(tick));
            EntityView soldier = sim.view().entity(soldierId);
            if (soldier.occupiedCellX() >= 4 && soldier.occupiedCellY() == 4) {
                break;
            }
        }
        tick = (int) sim.view().tick();
        sim.step(CommandBatch.of(tick, List.of(ScenarioCommands.guard(tick, 0, soldierId))));

        for (int i = 0; i < 600; i++) {
            tick = (int) sim.view().tick();
            sim.step(CommandBatch.empty(tick));
            if (sim.view().mission().status() == MissionStatus.VICTORY) {
                break;
            }
        }
        assertEquals(MissionStatus.VICTORY, sim.view().mission().status());
    }

    private static int findFirstOfType(WorldView view, int ownerId, int typeId) {
        int[] ids = view.entityIds();
        for (int i = 0; i < ids.length; i++) {
            EntityView entity = view.entity(ids[i]);
            if (entity.isAlive() && entity.ownerId() == ownerId && entity.typeId() == typeId) {
                return entity.id();
            }
        }
        return -1;
    }
}
