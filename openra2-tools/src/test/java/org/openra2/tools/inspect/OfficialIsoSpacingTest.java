package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.openra2.assets.tmp.IsoDiamondLayout;
import org.openra2.mod.yr.map.IsoCoordinates;
import org.openra2.mod.yr.map.MapSize;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.ScreenPoint;

/** 锁住官方 IsoMapPack 间距：相邻有效格在现有 Camera 下的屏幕步长为 {@code (±30, ±15)}，钻石不透明重叠为 0。 */
final class OfficialIsoSpacingTest {

    @Test
    void adjacentPackCellsStepThirtyByFifteenThroughUnchangedCamera() {
        Camera camera = Camera.classicRa2(800, 600);
        ScreenPoint origin =
                camera.worldToScreen(
                        IsoCoordinates.worldXFromRaw(10, 10), IsoCoordinates.worldYFromRaw(10, 10));
        ScreenPoint downRight =
                camera.worldToScreen(
                        IsoCoordinates.worldXFromRaw(11, 11), IsoCoordinates.worldYFromRaw(11, 11));
        ScreenPoint downLeft =
                camera.worldToScreen(
                        IsoCoordinates.worldXFromRaw(9, 11), IsoCoordinates.worldYFromRaw(9, 11));
        assertEquals(30.0f, downRight.x() - origin.x());
        assertEquals(15.0f, downRight.y() - origin.y());
        assertEquals(-30.0f, downLeft.x() - origin.x());
        assertEquals(15.0f, downLeft.y() - origin.y());
        MapSize size = new MapSize(0, 0, 89, 88);
        IsoCoordinates.IsoPair first = IsoCoordinates.toIso(6, 17, size);
        float worldX = IsoCoordinates.worldX(first.isoX(), first.isoY(), size);
        float worldY = IsoCoordinates.worldY(first.isoX(), first.isoY(), size);
        ScreenPoint cell = camera.worldToScreen(worldX, worldY);
        // 官方 screenX = Dx * 30，screenY = Dy * 15；矩形 (6,17) 的 Dx=12、Dy=34。
        assertEquals(12 * 30.0f, cell.x() - camera.worldToScreen(0.0f, 0.0f).x());
        assertEquals(34 * 15.0f, cell.y() - camera.worldToScreen(0.0f, 0.0f).y());
    }

    @Test
    void officialNeighborDiamondsHaveNoOpaqueOverlap() {
        assertEquals(0, diamondOverlap(30, 15));
        assertEquals(0, diamondOverlap(-30, 15));
    }

    /**
     * 统计两个 60×30 钻石在给定屏幕位移下的重叠像素。绘制原点取钻石顶角，再向左平移半格宽度，与渲染器贴图方式一致。
     *
     * @param deltaX 屏幕 X 位移
     * @param deltaY 屏幕 Y 位移
     * @return 重叠像素数
     */
    private static int diamondOverlap(int deltaX, int deltaY) {
        int width = 60;
        int height = 30;
        int minX = Math.min(-width / 2, deltaX - width / 2);
        int minY = Math.min(0, deltaY);
        int maxX = Math.max(width / 2, deltaX + width / 2);
        int maxY = Math.max(height, deltaY + height);
        int canvasWidth = maxX - minX;
        int canvasHeight = maxY - minY;
        byte[] first = new byte[canvasWidth * canvasHeight];
        byte[] second = new byte[canvasWidth * canvasHeight];
        stampDiamond(first, canvasWidth, -minX, -minY, width, height);
        stampDiamond(second, canvasWidth, deltaX - minX, deltaY - minY, width, height);
        int overlap = 0;
        for (int i = 0; i < first.length; i++) {
            if (first[i] != 0 && second[i] != 0) {
                overlap++;
            }
        }
        return overlap;
    }

    /**
     * 把一枚钻石画到画布上，顶角位于 {@code (originX, originY)}，贴图再左移半宽。
     *
     * @param canvas 画布
     * @param canvasWidth 画布宽
     * @param originX 顶角 X
     * @param originY 顶角 Y
     * @param width 钻石宽
     * @param height 钻石高
     */
    private static void stampDiamond(
            byte[] canvas, int canvasWidth, int originX, int originY, int width, int height) {
        int left = originX - width / 2;
        for (int row = 0; row < height; row++) {
            int span = IsoDiamondLayout.rowWidth(row, width, height);
            int startX = IsoDiamondLayout.rowStartX(row, width, height);
            for (int i = 0; i < span; i++) {
                int x = left + startX + i;
                int y = originY + row;
                if (x >= 0 && y >= 0 && x < canvasWidth) {
                    int index = y * canvasWidth + x;
                    if (index >= 0 && index < canvas.length) {
                        canvas[index] = 1;
                    }
                }
            }
        }
    }
}
