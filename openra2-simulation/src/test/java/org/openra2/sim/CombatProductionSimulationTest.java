package org.openra2.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldView;
import org.openra2.core.math.Fixed16;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class CombatProductionSimulationTest {

    @Test
    void moveFollowsADetourAndOccupancyChangesAlongThePath() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.walled(), SyntheticRules.standard());
        int entityId = simulation.view().entityIds()[0];
        assertEquals(entityId, simulation.view().map().occupantId(1, 3));
        simulation.step(CommandBatch.of(0, List.of(ScenarioCommands.move(0, 0, entityId, 5, 3))));
        boolean occupiedSouthOpening = false;
        while (simulation.view().tick() < 400) {
            WorldView view = simulation.view();
            EntityView entity = view.entity(entityId);
            for (int cellY = 0; cellY <= 5; cellY++) {
                int occupant = view.map().occupantId(3, cellY);
                assertFalse(
                        occupant == entityId, "单位走进了墙壁 " + 3 + "," + cellY + " 在帧 " + view.tick());
            }
            if (view.map().occupantId(3, 6) == entityId
                    || view.map().occupantId(3, 7) == entityId) {
                occupiedSouthOpening = true;
            }
            if (entity.x().equals(Fixed16.fromInt(5)) && entity.y().equals(Fixed16.fromInt(3))) {
                break;
            }
            int tick = Math.toIntExact(view.tick());
            simulation.step(CommandBatch.empty(tick));
        }
        WorldView view = simulation.view();
        EntityView entity = view.entity(entityId);
        assertEquals(Fixed16.fromInt(5), entity.x());
        assertEquals(Fixed16.fromInt(3), entity.y());
        assertEquals(entityId, view.map().occupantId(5, 3));
        assertFalse(view.map().isOccupied(1, 3));
        assertTrue(occupiedSouthOpening);
    }

    @Test
    void instantAttackDamagesThenKillsAndReleasesOccupancy() {
        Simulation simulation = combatSimulation(true);
        WorldView start = simulation.view();
        int attackerId = start.entityIds()[0];
        int targetId = start.entityIds()[1];
        assertEquals(0, start.entity(attackerId).ownerId());
        assertEquals(1, start.entity(targetId).ownerId());
        assertEquals(SyntheticRules.SOLDIER_MAX_HEALTH, start.entity(targetId).health());
        simulation.step(
                CommandBatch.of(0, List.of(ScenarioCommands.attack(0, 0, attackerId, targetId))));
        WorldView afterFirst = simulation.view();
        assertEquals(
                SyntheticRules.SOLDIER_MAX_HEALTH - SyntheticRules.RIFLE_DAMAGE,
                afterFirst.entity(targetId).health());
        assertTrue(afterFirst.entity(targetId).isAlive());
        assertEquals(0, afterFirst.projectileIds().length);
        stepEmptyUntil(simulation, 12);
        WorldView afterDeath = simulation.view();
        EntityView target = afterDeath.entity(targetId);
        assertEquals(0, target.health());
        assertFalse(target.isAlive());
        assertFalse(afterDeath.map().isOccupied(3, 1));
        assertEquals(attackerId, afterDeath.map().occupantId(1, 1));
        assertEquals(2, afterDeath.entityIds().length);
    }

    @Test
    void flyingProjectileAppearsInTheSnapshotBeforeItHits() {
        Simulation simulation = combatSimulation(false);
        WorldView start = simulation.view();
        int attackerId = start.entityIds()[0];
        int targetId = start.entityIds()[1];
        int startHealth = start.entity(targetId).health();
        simulation.step(
                CommandBatch.of(0, List.of(ScenarioCommands.attack(0, 0, attackerId, targetId))));
        WorldView mid = simulation.view();
        assertEquals(1, mid.projectileIds().length);
        ProjectileView projectile = mid.projectile(mid.projectileIds()[0]);
        assertEquals(0, projectile.ownerId());
        assertEquals(SyntheticRules.RIFLE_WEAPON_TYPE_ID, projectile.weaponTypeId());
        assertEquals(targetId, projectile.targetId());
        assertEquals(startHealth, mid.entity(targetId).health());
        assertTrue(projectile.x().compareTo(mid.entity(attackerId).x()) >= 0);
        assertTrue(projectile.x().compareTo(mid.entity(targetId).x()) < 0);
        int firstProjectileId = projectile.id();
        // 只等到第一发命中。攻击订单会持续开火，固定等到 60 帧会让第二发也打出。
        WorldView afterHit = mid;
        while (afterHit.tick() < 40) {
            if (!containsId(afterHit.projectileIds(), firstProjectileId)
                    && afterHit.entity(targetId).health() < startHealth) {
                break;
            }
            simulation.step(CommandBatch.empty(Math.toIntExact(afterHit.tick())));
            afterHit = simulation.view();
        }
        assertFalse(containsId(afterHit.projectileIds(), firstProjectileId));
        assertEquals(startHealth - SyntheticRules.RIFLE_DAMAGE, afterHit.entity(targetId).health());
        assertTrue(afterHit.entity(targetId).isAlive());
    }

    @Test
    void attackMoveStopsToFireWhenAHostileIsInRange() {
        Simulation simulation = combatSimulation(true);
        WorldView start = simulation.view();
        int attackerId = start.entityIds()[0];
        int targetId = start.entityIds()[1];
        simulation.step(
                CommandBatch.of(0, List.of(ScenarioCommands.attackMove(0, 0, attackerId, 4, 1))));
        WorldView after = simulation.view();
        assertEquals(Fixed16.fromInt(1), after.entity(attackerId).x());
        assertEquals(Fixed16.fromInt(1), after.entity(attackerId).y());
        assertEquals(
                SyntheticRules.SOLDIER_MAX_HEALTH - SyntheticRules.RIFLE_DAMAGE,
                after.entity(targetId).health());
    }

    @Test
    void produceSpendsCreditsCompletesAndCancelRefunds() {
        Simulation production = new DeterministicSimulation();
        production.load(
                SyntheticWorldSpec.withResources(SyntheticRules.SOLDIER_COST * 2),
                SyntheticRules.combat());
        WorldView start = production.view();
        assertEquals(SyntheticRules.SOLDIER_COST * 2, start.economy(0).resources());
        assertEquals(1, start.entityIds().length);
        int existingId = start.entityIds()[0];
        production.step(
                CommandBatch.of(
                        0,
                        List.of(ScenarioCommands.produce(0, 0, SyntheticRules.UNIT_TYPE_ID, 1))));
        WorldView queued = production.view();
        assertEquals(SyntheticRules.SOLDIER_COST, queued.economy(0).resources());
        assertEquals(1, queued.entityIds().length);
        stepEmptyUntil(production, SyntheticRules.SOLDIER_PRODUCTION_TICKS + 1);
        WorldView completed = production.view();
        assertEquals(2, completed.entityIds().length);
        int spawnedId =
                completed.entityIds()[0] == existingId
                        ? completed.entityIds()[1]
                        : completed.entityIds()[0];
        EntityView spawned = completed.entity(spawnedId);
        assertTrue(spawned.isAlive());
        assertEquals(0, spawned.ownerId());
        assertEquals(SyntheticRules.UNIT_TYPE_ID, spawned.typeId());
        assertEquals(SyntheticRules.SOLDIER_MAX_HEALTH, spawned.health());
        assertEquals(SyntheticRules.SOLDIER_COST, completed.economy(0).resources());
        assertTrue(completed.map().isOccupied(spawned.x().toInt(), spawned.y().toInt()));

        Simulation cancelled = new DeterministicSimulation();
        cancelled.load(
                SyntheticWorldSpec.withResources(SyntheticRules.SOLDIER_COST),
                SyntheticRules.combat());
        cancelled.step(
                CommandBatch.of(
                        0,
                        List.of(ScenarioCommands.produce(0, 0, SyntheticRules.UNIT_TYPE_ID, 1))));
        assertEquals(0, cancelled.view().economy(0).resources());
        cancelled.step(
                CommandBatch.of(
                        1, List.of(ScenarioCommands.cancelProduction(1, 0, Command.NO_TYPE))));
        WorldView refunded = cancelled.view();
        assertEquals(SyntheticRules.SOLDIER_COST, refunded.economy(0).resources());
        stepEmptyUntil(cancelled, SyntheticRules.SOLDIER_PRODUCTION_TICKS + 5);
        assertEquals(1, cancelled.view().entityIds().length);
        assertEquals(SyntheticRules.SOLDIER_COST, cancelled.view().economy(0).resources());
    }

    @Test
    void produceDoesNothingWhenFundsAreInsufficient() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.withResources(1), SyntheticRules.combat());
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(ScenarioCommands.produce(0, 0, SyntheticRules.UNIT_TYPE_ID, 1))));
        assertEquals(1, simulation.view().economy(0).resources());
        stepEmptyUntil(simulation, SyntheticRules.SOLDIER_PRODUCTION_TICKS + 2);
        assertEquals(1, simulation.view().entityIds().length);
    }

    @Test
    void identicalCombatAndProductionSequencesShareChecksums() {
        long first = runScenario();
        long second = runScenario();
        assertEquals(first, second);
    }

    private static long runScenario() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(
                new SyntheticWorldSpec(
                        SyntheticWorldSpec.standard().mapId(),
                        5,
                        5,
                        new int[] {0, 1},
                        new int[] {1, 3},
                        new int[] {1, 1},
                        SyntheticWorldSpec.standard().randomSeed(),
                        SyntheticRules.SOLDIER_COST,
                        new int[0],
                        new int[0]),
                SyntheticRules.instantCombat());
        int attackerId = simulation.view().entityIds()[0];
        int targetId = simulation.view().entityIds()[1];
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.attack(0, 0, attackerId, targetId),
                                ScenarioCommands.produce(0, 0, SyntheticRules.UNIT_TYPE_ID, 1))));
        stepEmptyUntil(simulation, 20);
        return simulation.checksum();
    }

    private static boolean containsId(int[] ids, int id) {
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == id) {
                return true;
            }
        }
        return false;
    }

    private static Simulation combatSimulation(boolean instant) {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(
                SyntheticWorldSpec.twoPlayers(),
                instant ? SyntheticRules.instantCombat() : SyntheticRules.combat());
        return simulation;
    }

    private static void stepEmptyUntil(Simulation simulation, int targetTick) {
        while (simulation.view().tick() < targetTick) {
            int tick = Math.toIntExact(simulation.view().tick());
            simulation.step(CommandBatch.empty(tick));
        }
    }
}
