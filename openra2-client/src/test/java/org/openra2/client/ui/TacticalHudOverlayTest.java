package org.openra2.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openra2.client.app.CameraController;
import org.openra2.client.app.ControlScheme;
import org.openra2.client.app.KeyCodes;
import org.openra2.client.app.RealtimeGameSession;
import org.openra2.client.app.SelectionManager;
import org.openra2.client.app.TacticalInputController;
import org.openra2.client.app.WindowInputEvent;
import org.openra2.client.audio.RecordingAudioEngine;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.scenario.RetailScenarioLoader;
import org.openra2.client.scenario.SyntheticRetailFixture;
import org.openra2.client.scenario.SyntheticScenarioLoader;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoScene;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.OverlayRenderPass;
import org.openra2.renderer.scene.WorldViewIsoScene;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;

final class TacticalHudOverlayTest {

    @Test
    void emitsClippedBracketsHealthBarsMarqueeMarkersAndCrosshairAndRendersOverBothScenarios(
            @TempDir Path retailRoot) throws IOException {
        PlayableScenario synthetic = SyntheticScenarioLoader.defaultScenario();
        assertHudRendersCleanly(synthetic);

        SyntheticRetailFixture.writeTo(retailRoot);
        PlayableScenario retail = RetailScenarioLoader.load(retailRoot, "TestMap");
        assertHudRendersCleanly(retail);
    }

    private static void assertHudRendersCleanly(PlayableScenario scenario) {
        int width = 800;
        int height = 600;
        int worldWidth = width - scenario.sidebarSkin().width();

        RecordingAudioEngine audio = new RecordingAudioEngine();
        try (RealtimeGameSession session = new RealtimeGameSession(scenario, audio, true)) {
            WorldView view = session.sampleRenderState(System.nanoTime()).current();
            int unitId = view.entityIds()[0];

            Camera camera = Camera.classicRa2(worldWidth, height);
            camera.lookAt(
                    scenario.focusWorldX(), scenario.focusWorldY(), scenario.focusElevation());
            CameraController camCtrl = new CameraController(camera);
            SelectionManager selection = new SelectionManager();
            selection.selectSingle(unitId, false);

            TacticalInputController input =
                    new TacticalInputController(ControlScheme.MODERN, scenario, camCtrl, selection);
            // Issue right-click ground MOVE marker & drag marquee box overlapping sidebar right
            // edge to verify clipping
            ScreenPoint gTop =
                    camera.worldToScreen(scenario.focusWorldX() + 1.0f, scenario.focusWorldY(), 0);
            input.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_RIGHT, true, gTop.x(), gTop.y() + 10.0f, 0),
                    null,
                    view,
                    1.0f,
                    worldWidth,
                    height,
                    1_000_000_000L,
                    session::submitCommand);
            input.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_RIGHT, false, gTop.x(), gTop.y() + 10.0f, 0),
                    null,
                    view,
                    1.0f,
                    worldWidth,
                    height,
                    1_010_000_000L,
                    session::submitCommand);

            input.handle(
                    new WindowInputEvent.MouseButton(KeyCodes.MOUSE_LEFT, true, 120.0f, 120.0f, 0),
                    null,
                    view,
                    1.0f,
                    worldWidth,
                    height,
                    1_020_000_000L,
                    session::submitCommand);
            input.handle(
                    new WindowInputEvent.MouseMove(worldWidth + 50.0f, 240.0f),
                    null,
                    view,
                    1.0f,
                    worldWidth,
                    height,
                    1_030_000_000L,
                    session::submitCommand);
            assertTrue(input.activeMarquee().isPresent());

            // Also arm ATTACK_MOVE cursor crosshair on world viewport
            input.handle(
                    new WindowInputEvent.Key(KeyCodes.A, true, 0),
                    null,
                    view,
                    1.0f,
                    worldWidth,
                    height,
                    1_040_000_000L,
                    session::submitCommand);

            DrawPlan.Builder hudOnly = DrawPlan.builder();
            TacticalHudOverlay hud = new TacticalHudOverlay();
            hud.contribute(
                    hudOnly,
                    null,
                    view,
                    1.0f,
                    camera,
                    scenario,
                    input,
                    worldWidth,
                    height,
                    1_100_000_000L,
                    220.0f,
                    200.0f,
                    true);
            DrawPlan hudPlan = hudOnly.build();
            assertTrue(hudPlan.spriteCount() > 0);
            for (SpriteDraw draw : hudPlan.sprites()) {
                assertTrue(
                        draw.z() < RetailSidebarSkin.UI_Z,
                        "HUD Z must stay strictly below sidebar UI_Z");
                assertTrue(
                        draw.screenX() < worldWidth,
                        "HUD sprite X spilled into sidebar: " + draw.screenX());
            }

            // Combined render with SoftwareIsoSceneRenderer (no skipped assumptions)
            IsoScene worldScene =
                    WorldViewIsoScene.fromVisible(
                            view, camera, scenario.sceneBinding(), scenario.terrainAppearance());
            DrawPlan worldPlan = IsoSceneBuilder.build(camera, worldScene, scenario.worldAssets());
            DrawPlan.Builder uiBuilder = DrawPlan.builder();
            hud.contribute(
                    uiBuilder,
                    null,
                    view,
                    1.0f,
                    camera,
                    scenario,
                    input,
                    worldWidth,
                    height,
                    1_100_000_000L,
                    220.0f,
                    200.0f,
                    true);
            SnapshotUserInterface ui =
                    new SnapshotUserInterface(
                            width,
                            height,
                            scenario.localPlayerId(),
                            selection.primarySelectedId(),
                            scenario.sidebarSkin(),
                            scenario.cameosByType());
            ui.contribute(view, uiBuilder);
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
                // Crosshair center red pixel at (220, 200) inside world viewport
                assertEquals(0xFFE03030, frame.pixel(220, 200));
            }
        }
    }
}
