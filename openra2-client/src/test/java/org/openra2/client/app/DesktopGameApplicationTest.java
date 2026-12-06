package org.openra2.client.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.openra2.client.audio.RecordingAudioEngine;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.scenario.SyntheticScenarioLoader;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.scene.IsoScene;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.renderer.scene.SyntheticIsoScenes;

final class DesktopGameApplicationTest {

    @Test
    void assemblesVisibleInterpolatedSceneWithStaticMapObjectsAndMeasuresBounds() {
        PlayableScenario base = SyntheticScenarioLoader.defaultScenario();
        SpritePlacement visibleStatic =
                new SpritePlacement(
                        1.0f,
                        1.0f,
                        SyntheticIsoScenes.SPRITE_ID,
                        0,
                        2,
                        SyntheticIsoScenes.PALETTE_ID);
        SpritePlacement offscreenStatic =
                new SpritePlacement(
                        500.0f,
                        500.0f,
                        SyntheticIsoScenes.SPRITE_ID,
                        0,
                        2,
                        SyntheticIsoScenes.PALETTE_ID);
        PlayableScenario scenario =
                new PlayableScenario(
                        base.title(),
                        base.mapName(),
                        base.theaterName(),
                        base.worldSpec(),
                        base.rules(),
                        base.map(),
                        base.terrainAppearance(),
                        base.worldAssets(),
                        base.uiAssets(),
                        base.sceneBinding(),
                        List.of(visibleStatic, offscreenStatic),
                        base.sidebarSkin(),
                        Map.of(),
                        base.focusWorldX(),
                        base.focusWorldY(),
                        base.focusElevation(),
                        base.backgroundArgb(),
                        base.localPlayerId());

        AtomicLong clock = new AtomicLong(1_000L);
        try (RealtimeGameSession session =
                new RealtimeGameSession(
                        scenario, new RecordingAudioEngine(), true, 30, clock::get)) {
            RealtimeGameSession.RenderFrameState state = session.sampleRenderState(clock.get());
            IsoSceneBuilder.ScreenBounds bounds =
                    DesktopGameApplication.measureWorldBounds(state.current(), scenario);
            assertTrue(bounds.width() > 0.0f);
            assertTrue(bounds.height() > 0.0f);

            Camera camera = Camera.classicRa2(640, 480);
            camera.lookAt(1.0f, 1.0f, 0);
            IsoScene visibleScene =
                    DesktopGameApplication.assembleVisibleWorldScene(
                            state.previous(), state.current(), 0.5f, camera, scenario);
            assertTrue(visibleScene.sprites().contains(visibleStatic));
            assertEquals(false, visibleScene.sprites().contains(offscreenStatic));
            assertEquals(
                    "OpenRA2 - synthetic-placement | 60 FPS | Tick 12 | 1.50x",
                    DesktopGameApplication.formatWindowTitle(scenario.mapName(), 60, 12L, 1.5f));
        }
    }
}
