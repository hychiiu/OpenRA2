package org.openra2.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Simulation;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class RecordingAudioEngineTest {

    @Test
    void firstSnapshotProducesNoCues() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        try (RecordingAudioEngine engine = new RecordingAudioEngine()) {
            engine.consume(simulation.view());
            assertTrue(engine.cues().isEmpty());
        }
    }

    @Test
    void produceScenarioRecordsProducedCue() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(
                SyntheticWorldSpec.withResources(SyntheticRules.SOLDIER_COST),
                SyntheticRules.combat());
        try (RecordingAudioEngine engine = new RecordingAudioEngine()) {
            engine.consume(simulation.view());
            int owner = simulation.view().entity(simulation.view().entityIds()[0]).ownerId();
            simulation.step(
                    CommandBatch.of(
                            0,
                            List.of(
                                    ScenarioCommands.produce(
                                            0, owner, SyntheticRules.UNIT_TYPE_ID, 1))));
            engine.consume(simulation.view());
            for (int frame = 1; frame < SyntheticRules.SOLDIER_PRODUCTION_TICKS + 5; frame++) {
                simulation.step(CommandBatch.empty(frame));
                engine.consume(simulation.view());
            }
            assertEquals(1, engine.count(AudioCueKind.PRODUCED));
            assertEquals(0, engine.count(AudioCueKind.FIRE));
            assertEquals(0, engine.count(AudioCueKind.DEATH));
        }
    }

    @Test
    void attackScenarioRecordsFireAndDeath() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.twoPlayers(), SyntheticRules.combat());
        try (RecordingAudioEngine engine = new RecordingAudioEngine()) {
            engine.consume(simulation.view());
            int attacker = simulation.view().entityIds()[0];
            int target = simulation.view().entityIds()[1];
            int owner = simulation.view().entity(attacker).ownerId();
            simulation.step(
                    CommandBatch.of(
                            0, List.of(ScenarioCommands.attack(0, owner, attacker, target))));
            engine.consume(simulation.view());
            for (int frame = 1; frame < 120; frame++) {
                simulation.step(CommandBatch.empty(frame));
                engine.consume(simulation.view());
            }
            assertTrue(engine.count(AudioCueKind.FIRE) >= 1);
            assertTrue(engine.count(AudioCueKind.DEATH) >= 1);
        }
    }

    @Test
    void closedEngineRejectsConsume() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        RecordingAudioEngine engine = new RecordingAudioEngine();
        engine.close();
        assertTrue(engine.isClosed());
        assertThrows(IllegalStateException.class, () -> engine.consume(simulation.view()));
        engine.close();
    }
}
