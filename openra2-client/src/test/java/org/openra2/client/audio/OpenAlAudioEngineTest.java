package org.openra2.client.audio;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.Simulation;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class OpenAlAudioEngineTest {

    @Test
    void tryCreateCanBeSkippedWhenNoDeviceIsPresent() {
        Optional<OpenAlAudioEngine> engine = OpenAlAudioEngine.tryCreate();
        assumeTrue(engine.isPresent(), "本机没有可用的 OpenAL 设备，跳过真实发声测试");
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        try (OpenAlAudioEngine audio = engine.get()) {
            audio.consume(simulation.view());
            audio.consume(simulation.view());
        }
    }
}
