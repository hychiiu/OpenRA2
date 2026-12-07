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
import org.openra2.renderer.scene.IsoScenePicker;
import org.openra2.renderer.scene.OverlayRenderPass;
import org.openra2.renderer.scene.WorldViewIsoScene;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;

final class TacticalHudOverlayTest {

    @Test
    void emitsClippedHealthBarsMarqueeOrderLinesAndCrosshairAndRendersOverBothScenarios(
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

    @Test
    void healthBarTracksUnitFootAnchorProportionallyToZoomAndNoSelectionBracketsAreDrawn() {
        PlayableScenario scenario = SyntheticScenarioLoader.defaultScenario();
        int width = 800;
        int height = 600;
        int worldWidth = width - scenario.sidebarSkin().width();
        int borderZ = TacticalHudOverlay.HUD_Z + 20;
        RecordingAudioEngine audio = new RecordingAudioEngine();
        try (RealtimeGameSession session = new RealtimeGameSession(scenario, audio, true)) {
            WorldView view = session.sampleRenderState(System.nanoTime()).current();
            int unitId = view.entityIds()[0];
            float[] raise = new float[2];
            float[] zooms = {1.0f, 2.0f};
            for (int i = 0; i < zooms.length; i++) {
                Camera camera = Camera.classicRa2(worldWidth, height);
                camera.setZoom(zooms[i]);
                camera.lookAt(
                        scenario.focusWorldX(), scenario.focusWorldY(), scenario.focusElevation());
                SelectionManager selection = new SelectionManager();
                selection.selectSingle(unitId, false);
                TacticalInputController input =
                        new TacticalInputController(
                                ControlScheme.CLASSIC,
                                scenario,
                                new CameraController(camera),
                                selection);
                DrawPlan.Builder builder = DrawPlan.builder();
                new TacticalHudOverlay()
                        .contribute(
                                builder,
                                null,
                                view,
                                1.0f,
                                camera,
                                scenario,
                                input,
                                worldWidth,
                                height,
                                0L,
                                -1.0f,
                                -1.0f,
                                false);
                DrawPlan plan = builder.build();
                float barTop = Float.POSITIVE_INFINITY;
                for (SpriteDraw draw : plan.sprites()) {
                    assertTrue(draw.z() != TacticalHudOverlay.HUD_Z, "原版无选择框，不得再绘制选择角标");
                    if (draw.z() == borderZ) {
                        barTop = Math.min(barTop, draw.screenY());
                    }
                }
                assertTrue(Float.isFinite(barTop), "选中单位必须绘制生命条");
                IsoScenePicker.EntityScreenBounds bounds =
                        IsoScenePicker.projectEntities(
                                        null,
                                        view,
                                        1.0f,
                                        camera,
                                        scenario.sceneBinding(),
                                        scenario.worldAssets(),
                                        scenario.terrainAppearance())
                                .stream()
                                .filter(b -> b.entityId() == unitId)
                                .findFirst()
                                .orElseThrow();
                raise[i] = bounds.box().centerY() - barTop;
                assertTrue(raise[i] > 0.0f, "生命条必须位于单位脚点上方");
            }
            // 抬升高度随缩放等比变化（容许取整与 1px 边框误差），而不是像旧实现那样被固定最小包围盒钳住。
            assertEquals(raise[0] * 2.0f, raise[1], 3.0f);
        }
    }

    @Test
    void orderLineRasterIsGapFreeAndMergesRuns() {
        DrawPlan.Builder builder = DrawPlan.builder();
        TacticalHudOverlay.drawPixelLine(builder, 10, 10, 110, 20, 1, 5, 200, 200);
        DrawPlan plan = builder.build();
        boolean[][] covered = new boolean[200][200];
        for (SpriteDraw draw : plan.sprites()) {
            int x = Math.round(draw.screenX());
            int y = Math.round(draw.screenY());
            int span =
                    draw.sprite().equals(HudOverlayAssets.HBAR64_ID)
                            ? 64
                            : draw.sprite().equals(HudOverlayAssets.HBAR8_ID) ? 8 : 1;
            for (int dx = 0; dx < span; dx++) {
                covered[y][x + dx] = true;
            }
        }
        // 每一列 x ∈ [10, 110] 都必须被覆盖（无断点），且同行像素合并成条带后精灵数远少于 101 个逐像素绘制。
        for (int x = 10; x <= 110; x++) {
            boolean any = false;
            for (int y = 0; y < 200; y++) {
                any |= covered[y][x];
            }
            assertTrue(any, "指令连线在 x=" + x + " 处断开");
        }
        assertTrue(covered[10][10] && covered[20][110], "连线必须包含两端端点");
        assertTrue(plan.spriteCount() < 60, "同行像素应合并为条带: " + plan.spriteCount());
    }
}
