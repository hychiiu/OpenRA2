package org.openra2.client.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openra2.client.app.DesktopLaunchOptions;
import org.openra2.client.app.RealtimeGameSession;
import org.openra2.client.audio.RecordingAudioEngine;
import org.openra2.client.ui.RetailSidebarSkin;
import org.openra2.client.ui.RetailUiAssets;
import org.openra2.client.ui.SnapshotUserInterface;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoScene;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.OverlayRenderPass;
import org.openra2.renderer.scene.WorldViewIsoScene;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;
import org.openra2.sim.scenario.ScenarioCommands;

final class RetailScenarioLoaderTest {

    @Test
    void loadsSyntheticRetailFixtureAndStepsSimulationWithRetailSidebar(@TempDir Path retailRoot)
            throws IOException {
        SyntheticRetailFixture.writeTo(retailRoot);

        PlayableScenario scenario = RetailScenarioLoader.load(retailRoot, "TestMap");
        assertEquals("OpenRA2 - Synthetic Official Map", scenario.title());
        assertEquals("TestMap", scenario.mapName());
        assertEquals("TEMPERATE", scenario.theaterName());
        assertInstanceOf(RetailSidebarSkin.class, scenario.sidebarSkin());
        assertEquals(RetailUiAssets.SIDEBAR_WIDTH, scenario.sidebarSkin().width());
        assertNotNull(scenario.map());
        assertNotNull(scenario.terrainAppearance());
        assertTrue(scenario.cameosByType().size() >= 3);
        assertEquals(16, scenario.map().width());
        assertEquals(16, scenario.map().height());

        RecordingAudioEngine audio = new RecordingAudioEngine();
        try (RealtimeGameSession session = new RealtimeGameSession(scenario, audio, true)) {
            RealtimeGameSession.RenderFrameState initial =
                    session.sampleRenderState(System.nanoTime());
            int unitId = initial.current().entityIds()[0];
            session.submitCommand(
                    tick ->
                            ScenarioCommands.move(
                                    tick,
                                    0,
                                    unitId,
                                    initial.current().entity(unitId).occupiedCellX() + 1,
                                    initial.current().entity(unitId).occupiedCellY()));
            session.stepOnceForTesting();
            RealtimeGameSession.RenderFrameState next =
                    session.sampleRenderState(System.nanoTime());
            assertEquals(1L, next.current().tick());

            int width = 640;
            int height = 480;
            int worldWidth = width - scenario.sidebarSkin().width();
            Camera camera = Camera.classicRa2(worldWidth, height);
            camera.lookAt(
                    scenario.focusWorldX(), scenario.focusWorldY(), scenario.focusElevation());
            IsoScene worldScene =
                    WorldViewIsoScene.fromVisible(
                            next.current(),
                            camera,
                            scenario.sceneBinding(),
                            scenario.terrainAppearance());
            DrawPlan worldPlan = IsoSceneBuilder.build(camera, worldScene, scenario.worldAssets());
            SnapshotUserInterface ui =
                    new SnapshotUserInterface(
                            width,
                            height,
                            scenario.localPlayerId(),
                            unitId,
                            scenario.sidebarSkin(),
                            scenario.cameosByType());
            DrawPlan.Builder uiBuilder = DrawPlan.builder();
            ui.contribute(next.current(), uiBuilder);
            OverlayRenderPass overlay =
                    OverlayRenderPass.unscaled(uiBuilder.build(), scenario.uiAssets());

            try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
                ArgbImage frame =
                        renderer.renderWithOverlay(
                                new IsoRenderRequest(
                                        worldPlan,
                                        scenario.worldAssets(),
                                        width,
                                        height,
                                        scenario.backgroundArgb(),
                                        camera.zoom()),
                                overlay,
                                worldWidth);
                assertEquals(width, frame.width());
                assertEquals(height, frame.height());
                assertTrue(frame.pixel(width - 20, 8) != scenario.backgroundArgb());
                assertTrue(frame.pixel(width - 20, 20) != scenario.backgroundArgb());
                assertTrue(frame.pixel(width - 20, 170) != scenario.backgroundArgb());
            }
        }
    }

    @Test
    void rejectsMissingRetailDirectoryOrMap(@TempDir Path emptyDir) {
        DesktopLaunchOptions badOptions =
                new DesktopLaunchOptions(800, 600, 1.0f, null, emptyDir, false, true, false);
        assertThrows(
                IllegalStateException.class,
                () -> RetailScenarioLoader.load(badOptions.retailDirectory(), null));
    }
}
