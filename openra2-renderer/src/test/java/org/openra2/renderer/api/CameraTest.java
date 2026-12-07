package org.openra2.renderer.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.openra2.core.math.Fixed16;

final class CameraTest {

    @Test
    void worldToScreenMatchesDocumentedProjection() {
        Camera camera = new Camera(64, 32, 800, 600);
        camera.setOrigin(10.0f, 20.0f);
        camera.setZoom(2.0f);
        ScreenPoint point = camera.worldToScreen(1.0f, 0.0f);
        assertEquals((1.0f - 0.0f) * 32.0f * 2.0f - 10.0f, point.x());
        assertEquals((1.0f + 0.0f) * 16.0f * 2.0f - 20.0f, point.y());
    }

    @Test
    void screenToWorldInvertsWorldToScreen() {
        Camera camera = new Camera(48, 24, 1024, 768);
        camera.setOrigin(100.0f, 50.0f);
        camera.setZoom(1.5f);
        WorldPoint world = new WorldPoint(3.25f, -2.5f);
        WorldPoint recovered = camera.screenToWorld(camera.worldToScreen(world.x(), world.y()));
        assertEquals(world.x(), recovered.x(), 0.0001f);
        assertEquals(world.y(), recovered.y(), 0.0001f);
    }

    @Test
    void fixedPointOverloadMatchesFloatOverload() {
        Camera camera = new Camera(60, 30, 640, 480);
        ScreenPoint fromFixed = camera.worldToScreen(Fixed16.fromInt(2), Fixed16.fromRatio(1, 2));
        ScreenPoint fromFloat = camera.worldToScreen(2.0f, 0.5f);
        assertEquals(fromFloat.x(), fromFixed.x(), 0.0001f);
        assertEquals(fromFloat.y(), fromFixed.y(), 0.0001f);
    }

    @Test
    void classicRa2ProjectsDiamondAtSixtyByThirty() {
        Camera camera = Camera.classicRa2(640, 480);
        assertEquals(0.0f, camera.worldToScreen(0.0f, 0.0f).x());
        assertEquals(0.0f, camera.worldToScreen(0.0f, 0.0f).y());
        assertEquals(30.0f, camera.worldToScreen(1.0f, 0.0f).x());
        assertEquals(15.0f, camera.worldToScreen(1.0f, 0.0f).y());
        assertEquals(-30.0f, camera.worldToScreen(0.0f, 1.0f).x());
        assertEquals(15.0f, camera.worldToScreen(0.0f, 1.0f).y());
        camera.setZoom(2.0f);
        assertEquals(60.0f, camera.worldToScreen(1.0f, 0.0f).x());
        assertEquals(30.0f, camera.worldToScreen(1.0f, 0.0f).y());
    }

    @Test
    void centerScreenBoundsMovesOriginToViewportCenter() {
        Camera camera = Camera.classicRa2(200, 100);
        camera.centerScreenBounds(-50.0f, -20.0f, 50.0f, 20.0f);
        // 原点为零时包围盒中心在 (0, 0)，应落到视口中心 (100, 50)，因此 origin = 中心 - 视口/2。
        assertEquals(-100.0f, camera.originX());
        assertEquals(-50.0f, camera.originY());
        WorldPoint world = camera.screenToWorld(new ScreenPoint(100.0f, 50.0f));
        ScreenPoint untranslated = camera.projectUntranslated(world.x(), world.y());
        assertEquals(0.0f, untranslated.x(), 0.0001f);
        assertEquals(0.0f, untranslated.y(), 0.0001f);
    }

    @Test
    void lookAtPlacesTheDiamondCenterAtTheViewportCenterWithoutChangingZoom() {
        Camera camera = Camera.classicRa2(200, 100);
        camera.setZoom(1.0f);
        camera.lookAt(3.0f, 1.0f, 4);
        assertEquals(1.0f, camera.zoom());
        ScreenPoint top = camera.worldToScreen(3.0f, 1.0f, 4);
        assertEquals(100.0f, top.x(), 0.0001f);
        assertEquals(50.0f - camera.pixelsPerHeightLevel(), top.y(), 0.0001f);
    }

    @Test
    void worldToScreenSubtractsHalfTileHeightPerElevationLevel() {
        Camera camera = Camera.classicRa2(800, 600);
        camera.setZoom(1.0f);
        assertEquals(15, camera.pixelsPerHeightLevel());
        ScreenPoint flat = camera.worldToScreen(3.0f, 1.0f);
        ScreenPoint high = camera.worldToScreen(3.0f, 1.0f, 4);
        assertEquals(flat.x(), high.x());
        assertEquals(flat.y() - 4 * 15.0f, high.y());
        camera.setZoom(2.0f);
        assertEquals(4 * 15.0f * 2.0f, camera.elevationOffset(4));
        ScreenPoint zoomed = camera.worldToScreen(3.0f, 1.0f, 4);
        assertEquals(camera.worldToScreen(3.0f, 1.0f).y() - 4 * 15.0f * 2.0f, zoomed.y());
    }

    @Test
    void rejectsInvalidDimensionsAndZoom() {
        assertThrows(IllegalArgumentException.class, () -> new Camera(0, 32, 100, 100));
        assertThrows(IllegalArgumentException.class, () -> new Camera(32, 32, -1, 100));
        Camera camera = new Camera(32, 32, 100, 100);
        assertThrows(IllegalArgumentException.class, () -> camera.setZoom(0.0f));
        assertThrows(IllegalArgumentException.class, () -> camera.setZoom(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> camera.resizeViewport(0, 10));
    }

    @Test
    void pixelSnappedCopyRoundsOriginWithoutMutatingSourceSoTexelsLandOnWholePixels() {
        Camera camera = Camera.classicRa2(640, 480);
        camera.setZoom(1.0f);
        camera.setOrigin(100.4f, -37.6f);
        Camera snapped = camera.pixelSnapped();
        assertEquals(100.0f, snapped.originX());
        assertEquals(-38.0f, snapped.originY());
        assertEquals(camera.zoom(), snapped.zoom());
        assertEquals(640, snapped.viewportWidth());
        assertEquals(480, snapped.viewportHeight());
        // 原摄像机保留亚像素原点，保证平滑滚屏不丢失累积位移。
        assertEquals(100.4f, camera.originX());
        ScreenPoint tile = snapped.worldToScreen(3.0f, 2.0f, 1);
        assertEquals(Math.round(tile.x()), tile.x());
        assertEquals(Math.round(tile.y()), tile.y());
    }
}
