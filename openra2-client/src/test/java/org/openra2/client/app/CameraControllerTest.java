package org.openra2.client.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.WorldPoint;

final class CameraControllerTest {

    @Test
    void keyboardAndEdgeScrollRespectSpeedClampAndToggle() {
        Camera camera = Camera.classicRa2(800, 600);
        CameraController controller = new CameraController(camera, 0.5f, 3.0f, 500.0f, 16);

        // 右键按下 + 单帧超大耗时应钳制到 MAX_FRAME_DELTA_SECONDS = 0.1s -> 移动 50 像素。
        controller.updateScroll(
                1.0f, false, true, false, false, 400.0f, 300.0f, true, 960, 600, true);
        assertEquals(50.0f, camera.originX(), 0.001f);
        assertEquals(0.0f, camera.originY(), 0.001f);

        // 光标进入左上角触发边缘滚屏：20ms -> 各自左移/上移 10 像素。
        controller.updateScroll(
                0.02f, false, false, false, false, 4.0f, 5.0f, true, 960, 600, true);
        assertEquals(40.0f, camera.originX(), 0.001f);
        assertEquals(-10.0f, camera.originY(), 0.001f);

        // 关闭边缘滚屏或光标离开窗口后不应发生边缘滚动。
        controller.updateScroll(
                0.05f, false, false, false, false, 959.0f, 599.0f, true, 960, 600, false);
        controller.updateScroll(
                0.05f, false, false, false, false, 0.0f, 0.0f, false, 960, 600, true);
        assertEquals(40.0f, camera.originX(), 0.001f);
        assertEquals(-10.0f, camera.originY(), 0.001f);
    }

    @Test
    void dragPanAndBoundsClampKeepViewportInsideLargeMapAndCenterSmallMap() {
        Camera camera = Camera.classicRa2(400, 300);
        CameraController controller = new CameraController(camera);
        controller.setWorldScreenBounds(-500.0f, -200.0f, 1500.0f, 1000.0f);

        controller.panByPixels(2000.0f, 2000.0f);
        assertEquals(1100.0f, camera.originX(), 0.001f);
        assertEquals(700.0f, camera.originY(), 0.001f);

        controller.panByPixels(-5000.0f, -5000.0f);
        assertEquals(-500.0f, camera.originX(), 0.001f);
        assertEquals(-200.0f, camera.originY(), 0.001f);

        // 当视口宽于地图时，横向应自动居中。
        controller.setWorldScreenBounds(100.0f, 0.0f, 300.0f, 900.0f);
        assertEquals(0.0f, camera.originX(), 0.001f);
    }

    @Test
    void zoomAtScreenPointPreservesWorldPointUnderCursorAndClampsRange() {
        Camera camera = Camera.classicRa2(800, 600);
        camera.setOrigin(120.0f, 45.0f);
        CameraController controller = new CameraController(camera, 0.5f, 2.0f, 640.0f, 16);

        ScreenPoint anchor = new ScreenPoint(260.0f, 180.0f);
        WorldPoint before = camera.screenToWorld(anchor);

        controller.zoomAtScreenPoint(anchor.x(), anchor.y(), 1.5f);
        assertEquals(1.5f, camera.zoom(), 0.0001f);
        WorldPoint afterIn = camera.screenToWorld(anchor);
        assertEquals(before.x(), afterIn.x(), 0.001f);
        assertEquals(before.y(), afterIn.y(), 0.001f);

        // 超上限时应钳制在 2.0，且锚点下世界坐标继续不变。
        controller.zoomAtScreenPoint(anchor.x(), anchor.y(), 4.0f);
        assertEquals(2.0f, camera.zoom(), 0.0001f);
        WorldPoint afterMax = camera.screenToWorld(anchor);
        assertEquals(before.x(), afterMax.x(), 0.001f);
        assertEquals(before.y(), afterMax.y(), 0.001f);

        // 超下限时应钳制在 0.5。
        controller.zoomAtScreenPoint(anchor.x(), anchor.y(), 0.1f);
        assertEquals(0.5f, camera.zoom(), 0.0001f);
    }

    @Test
    void resizeViewportPreservesCenterWorldFocus() {
        Camera camera = Camera.classicRa2(800, 600);
        CameraController controller = new CameraController(camera);
        controller.lookAt(12.0f, 15.0f, 0);
        WorldPoint centerBefore = camera.screenToWorld(new ScreenPoint(400.0f, 300.0f));

        controller.resizeViewport(1024, 768);
        assertEquals(1024, camera.viewportWidth());
        assertEquals(768, camera.viewportHeight());
        WorldPoint centerAfter = camera.screenToWorld(new ScreenPoint(512.0f, 384.0f));
        assertEquals(centerBefore.x(), centerAfter.x(), 0.001f);
        assertEquals(centerBefore.y(), centerAfter.y(), 0.001f);
    }

    @Test
    void rejectsInvalidInputs() {
        Camera camera = Camera.classicRa2(640, 480);
        assertThrows(
                IllegalArgumentException.class,
                () -> new CameraController(camera, 2.0f, 1.0f, 100.0f, 8));
        CameraController controller = new CameraController(camera);
        assertTrue(controller.minZoom() > 0.0f);
        assertThrows(IllegalArgumentException.class, () -> controller.panByPixels(Float.NaN, 0.0f));
        assertThrows(
                IllegalArgumentException.class,
                () -> controller.zoomAtScreenPoint(10.0f, 10.0f, 0.0f));
        assertThrows(IllegalArgumentException.class, () -> controller.resizeViewport(0, 100));
    }
}
