package org.openra2.client.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.openra2.client.audio.RecordingAudioEngine;
import org.openra2.client.scenario.PlayableAreaBounds;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.scenario.SyntheticScenarioLoader;
import org.openra2.client.ui.HudOverlayAssets;
import org.openra2.client.ui.PlayableAreaMask;
import org.openra2.mod.retail.RetailMapBounds;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.scene.IsoSceneBuilder;

/** 回归：地图外缘不得露出半菱形锯齿——可视区按 {@code LocalSize} 直边裁剪，摄像机钳制在可视区内，视口超出部分以纯黑条带遮罩。 */
final class PlayableAreaClippingTest {

    @Test
    void localSizeMapsToAStraightEdgedScreenRectangleInsideTheJaggedMapEdge() {
        RetailMapBounds size = new RetailMapBounds(0, 0, 100, 80);
        RetailMapBounds local = new RetailMapBounds(2, 4, 96, 70);
        IsoSceneBuilder.ScreenBounds bounds = PlayableAreaBounds.fromLocalSize(size, local);
        // 显示格 rawX 的菱形顶点在 rawX·30；原版像素 x=L·60 对应引擎 x=L·60-30。
        assertEquals(2 * 60 - 30, bounds.minX());
        assertEquals(98 * 60 - 30, bounds.maxX());
        assertEquals(4 * 30, bounds.minY());
        assertEquals(74 * 30, bounds.maxY());
        // 整张 Size 的锯齿外缘（左 -30、右 W·60-30、下 H·30+15）全部落在可视区之外。
        assertTrue(bounds.minX() > -30.0f);
        assertTrue(bounds.maxX() < 100 * 60 - 30);
        assertTrue(bounds.maxY() < 80 * 30 + 15);
    }

    @Test
    void localSizeIsClippedToTheMapSizeAndMustIntersectIt() {
        RetailMapBounds size = new RetailMapBounds(0, 0, 10, 10);
        IsoSceneBuilder.ScreenBounds clipped =
                PlayableAreaBounds.fromLocalSize(size, new RetailMapBounds(8, 0, 6, 20));
        assertEquals(8 * 60 - 30, clipped.minX());
        assertEquals(10 * 60 - 30, clipped.maxX());
        assertEquals(10 * 30, clipped.maxY());
        assertThrows(
                IllegalArgumentException.class,
                () -> PlayableAreaBounds.fromLocalSize(size, new RetailMapBounds(12, 0, 2, 2)));
    }

    @Test
    void cameraClampedToLocalSizeNeverShowsAnythingOutsideIt() {
        IsoSceneBuilder.ScreenBounds playable =
                PlayableAreaBounds.fromLocalSize(
                        new RetailMapBounds(0, 0, 60, 60), new RetailMapBounds(1, 3, 58, 52));
        Camera camera = Camera.classicRa2(800, 600);
        CameraController controller = new CameraController(camera);
        controller.setWorldBounds(playable);
        controller.panByPixels(-100_000.0f, -100_000.0f);
        assertEquals(playable.minX(), camera.originX());
        assertEquals(playable.minY(), camera.originY());
        DrawPlan.Builder builder = DrawPlan.builder();
        assertEquals(0, PlayableAreaMask.contribute(builder, camera, playable, 800, 600));
        controller.panByPixels(100_000.0f, 100_000.0f);
        assertEquals(playable.maxX() - 800, camera.originX());
        assertEquals(playable.maxY() - 600, camera.originY());
        assertEquals(0, PlayableAreaMask.contribute(builder, camera, playable, 800, 600));
        assertTrue(builder.build().sprites().isEmpty());
    }

    @Test
    void viewportLargerThanTheVisibleAreaIsMaskedWithBlackBandsOnly() {
        IsoSceneBuilder.ScreenBounds playable = new IsoSceneBuilder.ScreenBounds(0, 0, 300, 200);
        Camera camera = Camera.classicRa2(1000, 700);
        CameraController controller = new CameraController(camera);
        controller.setWorldBounds(playable);
        // 地图小于视口时居中：可视区落在 [350, 650) × [250, 450)。
        DrawPlan.Builder builder = DrawPlan.builder();
        int count = PlayableAreaMask.contribute(builder, camera, playable, 1000, 700);
        assertTrue(count > 0);
        boolean[] covered = new boolean[1000 * 700];
        for (SpriteDraw draw : builder.build().sprites()) {
            assertEquals(HudOverlayAssets.FRAME_BLACK, draw.frame());
            assertEquals(PlayableAreaMask.MASK_Z, draw.z());
            int length =
                    draw.sprite().equals(HudOverlayAssets.PIXEL_ID)
                            ? 1
                            : draw.sprite().equals(HudOverlayAssets.HBAR8_ID)
                                            || draw.sprite().equals(HudOverlayAssets.VBAR8_ID)
                                    ? 8
                                    : 64;
            boolean horizontal =
                    draw.sprite().equals(HudOverlayAssets.HBAR8_ID)
                            || draw.sprite().equals(HudOverlayAssets.HBAR64_ID);
            int w = Math.round((horizontal ? length : 1) * draw.scale());
            int h = Math.round((horizontal ? 1 : length) * draw.scale());
            if (draw.sprite().equals(HudOverlayAssets.PIXEL_ID)) {
                w = Math.round(draw.scale());
                h = w;
            }
            int x0 = Math.round(draw.screenX());
            int y0 = Math.round(draw.screenY());
            assertTrue(x0 >= 0 && y0 >= 0 && x0 + w <= 1000 && y0 + h <= 700, "条带不得溢出世界视口");
            for (int y = y0; y < y0 + h; y++) {
                for (int x = x0; x < x0 + w; x++) {
                    boolean inside = x >= 350 && x < 650 && y >= 250 && y < 450;
                    assertTrue(!inside, "条带不得遮住可视区: " + x + "," + y);
                    covered[y * 1000 + x] = true;
                }
            }
        }
        for (int y = 0; y < 700; y++) {
            for (int x = 0; x < 1000; x++) {
                boolean inside = x >= 350 && x < 650 && y >= 250 && y < 450;
                assertEquals(!inside, covered[y * 1000 + x], "像素遮罩状态错误: " + x + "," + y);
            }
        }
    }

    @Test
    void declaredLocalSizeOverridesTheMeasuredMapBoundsForCameraClamping() {
        PlayableScenario base = SyntheticScenarioLoader.defaultScenario();
        IsoSceneBuilder.ScreenBounds declared = new IsoSceneBuilder.ScreenBounds(-60, 30, 120, 150);
        PlayableScenario withLocalSize =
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
                        base.staticMapObjects(),
                        base.sidebarSkin(),
                        base.cameosByType(),
                        base.focusWorldX(),
                        base.focusWorldY(),
                        base.focusElevation(),
                        base.backgroundArgb(),
                        base.localPlayerId(),
                        base.mission(),
                        base.lightingMap(),
                        base.soundBank(),
                        declared);
        AtomicLong clock = new AtomicLong(1_000L);
        try (RealtimeGameSession session =
                new RealtimeGameSession(
                        withLocalSize, new RecordingAudioEngine(), true, 30, clock::get)) {
            RealtimeGameSession.RenderFrameState state = session.sampleRenderState(clock.get());
            assertSame(
                    declared,
                    DesktopGameApplication.measurePlayableBounds(state.current(), withLocalSize));
            IsoSceneBuilder.ScreenBounds fallback =
                    DesktopGameApplication.measurePlayableBounds(state.current(), base);
            assertEquals(
                    DesktopGameApplication.measureWorldBounds(state.current(), base), fallback);
        }
        assertThrows(
                IllegalArgumentException.class,
                () ->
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
                                base.staticMapObjects(),
                                base.sidebarSkin(),
                                base.cameosByType(),
                                base.focusWorldX(),
                                base.focusWorldY(),
                                base.focusElevation(),
                                base.backgroundArgb(),
                                base.localPlayerId(),
                                base.mission(),
                                base.lightingMap(),
                                base.soundBank(),
                                new IsoSceneBuilder.ScreenBounds(10, 10, 10, 20)));
    }
}
