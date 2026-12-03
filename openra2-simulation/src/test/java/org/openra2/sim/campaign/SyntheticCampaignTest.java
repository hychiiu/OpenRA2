package org.openra2.sim.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.MissionStatus;
import org.openra2.core.api.WorldView;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;

final class SyntheticCampaignTest {

    @Test
    void trainingCampaignListsTwoSyntheticMissions() {
        Campaign campaign = SyntheticCampaigns.training();
        assertEquals(SyntheticCampaigns.TRAINING_ID, campaign.id());
        assertEquals(2, campaign.missionCount());
        assertEquals(SyntheticCampaigns.FIRST_STRIKE_ID, campaign.mission(0).id());
        assertEquals(SyntheticCampaigns.RECON_ID, campaign.mission(1).id());
    }

    @Test
    void firstStrikeDeclaresVictoryFromTheTriggerPhaseAfterTheEnemyDies() {
        DeterministicSimulation simulation = new DeterministicSimulation();
        Mission mission = SyntheticCampaigns.firstStrike();
        simulation.loadMission(mission);
        WorldView start = simulation.view();
        assertTrue(start.mission().present());
        assertEquals(MissionStatus.IN_PROGRESS, start.mission().status());
        int attackerId = start.entityIds()[0];
        int targetId = start.entityIds()[1];
        simulation.step(
                CommandBatch.of(0, List.of(ScenarioCommands.attack(0, 0, attackerId, targetId))));
        boolean sawDeath = false;
        for (int frame = 1; frame < 20; frame++) {
            simulation.step(CommandBatch.empty(frame));
            WorldView view = simulation.view();
            if (!view.entity(targetId).isAlive()) {
                sawDeath = true;
            }
            if (view.mission().status() == MissionStatus.VICTORY) {
                assertTrue(sawDeath);
                assertTrue(view.mission().objective(0).satisfied());
                assertFalse(view.mission().objective(0).failed());
                return;
            }
        }
        throw new AssertionError("歼灭任务未在触发器阶段宣布胜利");
    }

    @Test
    void reconDeclaresVictoryWhenTheUnitOccupiesTheWaypoint() {
        DeterministicSimulation simulation = new DeterministicSimulation();
        simulation.loadMission(SyntheticCampaigns.recon());
        int entityId = simulation.view().entityIds()[0];
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.move(
                                        0,
                                        0,
                                        entityId,
                                        SyntheticCampaigns.RECON_CELL_X,
                                        SyntheticCampaigns.RECON_CELL_Y))));
        for (int frame = 1; frame < 80; frame++) {
            simulation.step(CommandBatch.empty(frame));
            WorldView view = simulation.view();
            if (view.mission().status() == MissionStatus.VICTORY) {
                assertEquals(
                        entityId,
                        view.map()
                                .occupantId(
                                        SyntheticCampaigns.RECON_CELL_X,
                                        SyntheticCampaigns.RECON_CELL_Y));
                return;
            }
        }
        throw new AssertionError("到达任务未在触发器阶段宣布胜利");
    }

    @Test
    void firstStrikeDeclaresDefeatWhenTheLocalForceIsEliminated() {
        DeterministicSimulation simulation = new DeterministicSimulation();
        simulation.loadMission(SyntheticCampaigns.firstStrike());
        WorldView start = simulation.view();
        int defenderId = start.entityIds()[0];
        int attackerId = start.entityIds()[1];
        simulation.step(
                CommandBatch.of(0, List.of(ScenarioCommands.attack(0, 1, attackerId, defenderId))));
        for (int frame = 1; frame < 20; frame++) {
            simulation.step(CommandBatch.empty(frame));
            if (simulation.view().mission().status() == MissionStatus.DEFEAT) {
                assertFalse(simulation.view().entity(defenderId).isAlive());
                return;
            }
        }
        throw new AssertionError("歼灭任务未在触发器阶段宣布失败");
    }
}
