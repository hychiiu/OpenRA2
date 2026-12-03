package org.openra2.tools.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Simulation;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class SimulationReplayPlayerTest {

    @Test
    void playReachesRecordedChecksums() {
        Simulation control = new DeterministicSimulation();
        control.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        long seed = SyntheticWorldSpec.DEFAULT_SEED;
        int entityId = control.view().entityIds()[0];
        CommandBatch opening =
                CommandBatch.of(0, List.of(ScenarioCommands.move(0, 0, entityId, 3, 3)));
        control.step(opening);
        for (int frame = 1; frame < 20; frame++) {
            control.step(CommandBatch.empty(frame));
        }
        ReplayRecord record =
                new ReplayRecord(
                        seed,
                        List.of(opening),
                        List.of(
                                new ReplayChecksum(0, initialChecksum()),
                                new ReplayChecksum(20, control.view().checksum())));
        Simulation replayed = new DeterministicSimulation();
        replayed.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        new SimulationReplayPlayer(replayed).play(record);
        assertEquals(20L, replayed.view().tick());
        assertEquals(control.view().checksum(), replayed.view().checksum());
    }

    @Test
    void playFailsWhenChecksumDoesNotMatch() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        ReplayRecord record =
                new ReplayRecord(
                        0L,
                        List.of(),
                        List.of(new ReplayChecksum(0, simulation.view().checksum() ^ 1L)));
        assertThrows(
                IllegalStateException.class,
                () -> new SimulationReplayPlayer(simulation).play(record));
    }

    /**
     * 返回刚加载的默认对局校验和。
     *
     * @return 校验和
     */
    private static long initialChecksum() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        return simulation.view().checksum();
    }
}
