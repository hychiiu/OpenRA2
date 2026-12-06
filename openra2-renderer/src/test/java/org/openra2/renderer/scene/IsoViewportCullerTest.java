package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.terrain.IsoGridBounds;

final class IsoViewportCullerTest {

    @Test
    void diamondCellRangeClampsTightlyAroundFocusAndExcludesDistantCorners() {
        Camera camera = Camera.classicRa2(320, 240);
        camera.setZoom(1.0f);
        camera.lookAt(64.0f, 64.0f);
        VisibleCellRange range = IsoViewportCuller.diamondCellRange(camera, 128, 128, 0, 60.0f);
        assertFalse(range.isEmpty());
        assertTrue(range.contains(64, 64));
        assertFalse(range.contains(0, 0));
        assertFalse(range.contains(127, 127));
        assertFalse(range.contains(0, 127));
        assertFalse(range.contains(127, 0));
        // 斜边收窄后，可见单元格总数应远小于整张 128×128 地图。
        int visited = 0;
        for (int y = range.minCellY(); y <= range.maxCellY(); y++) {
            int startX = range.rowMinX(y);
            int endX = range.rowMaxX(y);
            if (startX <= endX) {
                visited += endX - startX + 1;
            }
        }
        assertTrue(visited > 0 && visited < 600, "visited=" + visited);
    }

    @Test
    void rectGridCellRangeMapsScreenBoundsThroughNonZeroOrigin() {
        IsoGridBounds bounds = new IsoGridBounds(10, 12, 80, 80);
        int focusCellX = 35;
        int focusCellY = 42;
        Camera camera = Camera.classicRa2(240, 180);
        camera.setZoom(1.0f);
        camera.lookAt(
                bounds.worldXFromRect(focusCellX, focusCellY),
                bounds.worldYFromRect(focusCellX, focusCellY));
        VisibleCellRange range =
                IsoViewportCuller.rectGridCellRange(
                        camera, bounds.originX(), bounds.originY(), 80, 80, 0, 60.0f);
        assertFalse(range.isEmpty());
        assertTrue(range.contains(focusCellX, focusCellY));
        assertFalse(range.contains(0, 0));
        assertFalse(range.contains(79, 79));
        assertEquals(range.minCellX(), range.rowMinX(focusCellY));
        assertEquals(range.maxCellX(), range.rowMaxX(focusCellY));
    }

    @Test
    void maxElevationExpandsBottomRangeForElevatedCellsBelowFlatViewportBottom() {
        Camera camera = Camera.classicRa2(240, 120);
        camera.setZoom(1.0f);
        camera.lookAt(20.0f, 20.0f, 0);
        // 平面下格 (26, 26) 位于视口底缘之下，但升高 12 级（180 像素）后抬入视口内。
        VisibleCellRange flatRange = IsoViewportCuller.diamondCellRange(camera, 40, 40, 0, 30.0f);
        VisibleCellRange elevatedRange =
                IsoViewportCuller.diamondCellRange(camera, 40, 40, 12, 30.0f);
        assertFalse(flatRange.contains(26, 26));
        assertTrue(elevatedRange.contains(26, 26));
    }

    @Test
    void panningOffMapReturnsEmptyRange() {
        Camera camera = Camera.classicRa2(320, 240);
        camera.setZoom(1.0f);
        camera.lookAt(-500.0f, -500.0f);
        VisibleCellRange diamond = IsoViewportCuller.diamondCellRange(camera, 64, 64, 0, 192.0f);
        assertTrue(diamond.isEmpty());
        assertEquals(0, diamond.minCellY());
        assertEquals(-1, diamond.maxCellY());

        VisibleCellRange rect =
                IsoViewportCuller.rectGridCellRange(camera, 0, 0, 64, 64, 0, 192.0f);
        assertTrue(rect.isEmpty());
    }
}
