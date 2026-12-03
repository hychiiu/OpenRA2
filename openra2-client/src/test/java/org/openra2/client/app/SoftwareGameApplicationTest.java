package org.openra2.client.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openra2.client.audio.RecordingAudioEngine;
import org.openra2.client.ui.SyntheticUiAssets;
import org.openra2.core.api.CommandBatch;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class SoftwareGameApplicationTest {

    @TempDir Path tempDirectory;

    @Test
    void runAdvancesSimulationAndWritesSidebarPng() throws Exception {
        Path output = tempDirectory.resolve("app.png");
        org.openra2.sim.DeterministicSimulation probe =
                new org.openra2.sim.DeterministicSimulation();
        probe.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        int entityId = probe.view().entityIds()[0];
        List<CommandBatch> script =
                List.of(CommandBatch.of(0, List.of(ScenarioCommands.move(0, 0, entityId, 3, 3))));
        try (SoftwareGameApplication app =
                new SoftwareGameApplication(
                        SyntheticWorldSpec.standard(),
                        SyntheticRules.standard(),
                        script,
                        30,
                        320,
                        240,
                        1.0f,
                        output)) {
            app.run();
            assertNotNull(app.lastView());
            assertEquals(30L, app.lastView().tick());
            assertNotNull(app.lastUiPlan());
            assertTrue(app.lastUiPlan().spriteCount() > 0);
            assertTrue(Files.size(output) > 0);
            assertTrue(app.audio() instanceof RecordingAudioEngine);
        }
        assertTrue(Files.exists(output));
    }

    @Test
    void closeIsIdempotentAndRejectsRun() {
        SoftwareGameApplication app =
                new SoftwareGameApplication(
                        SyntheticWorldSpec.standard(),
                        SyntheticRules.standard(),
                        List.of(),
                        5,
                        160,
                        120,
                        1.0f,
                        null);
        app.close();
        app.close();
        assertTrue(app.isClosed());
        assertThrows(IllegalStateException.class, app::run);
    }

    @Test
    void requestStopPreventsFurtherStepsIfInvokedBeforeRun() {
        // 在 run 开始前请求停止时，循环立即结束，但仍会消费初始快照并生成界面计划。
        SoftwareGameApplication app =
                new SoftwareGameApplication(
                        SyntheticWorldSpec.standard(),
                        SyntheticRules.standard(),
                        List.of(),
                        20,
                        160,
                        120,
                        1.0f,
                        null);
        app.requestStop();
        app.run();
        assertEquals(0L, app.lastView().tick());
        assertNotNull(app.lastUiPlan());
        assertTrue(
                app.lastUiPlan().sprites().stream()
                        .anyMatch(draw -> draw.sprite().equals(SyntheticUiAssets.PANEL_ID)));
        app.close();
    }
}
