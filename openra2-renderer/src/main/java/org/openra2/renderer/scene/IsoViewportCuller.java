package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.ScreenPoint;

/** 等距摄像机视口裁剪计算器，用于反算可见地图单元格区间、世界坐标粗筛与屏幕矩形精确相交测试。 */
public final class IsoViewportCuller {

    /** 地形图块默认的未缩放屏幕外边距（像素），用于覆盖 TMP 悬崖立面与桥梁等超出主格菱形的部分。 */
    public static final float DEFAULT_TERRAIN_MARGIN_PIXELS = 192.0f;

    /** 精灵对象默认的未缩放屏幕外边距（像素），用于覆盖大型建筑、树木与桥梁 SHP 画布及其屏幕偏移。 */
    public static final float DEFAULT_SPRITE_MARGIN_PIXELS = 256.0f;

    /** 禁止实例化。 */
    private IsoViewportCuller() {}

    /**
     * 判断屏幕矩形 {@code [left, left + width) × [top, top + height)} 是否与视口 {@code [0, viewportWidth) ×
     * [0, viewportHeight)} 相交。
     *
     * @param left 矩形左边缘（屏幕像素）
     * @param top 矩形上边缘（屏幕像素）
     * @param width 矩形宽度（像素）
     * @param height 矩形高度（像素）
     * @param viewportWidth 视口宽度（像素）
     * @param viewportHeight 视口高度（像素）
     * @return 若存在像素重叠返回 {@code true}
     */
    public static boolean intersectsViewport(
            float left,
            float top,
            float width,
            float height,
            int viewportWidth,
            int viewportHeight) {
        return left + width > 0.0f
                && left < viewportWidth
                && top + height > 0.0f
                && top < viewportHeight;
    }

    /**
     * 判断带高度的世界坐标锚点投影后是否落在扩展了 {@code unscaledMarginPixels * zoom} 的视口内。
     *
     * @param camera 摄像机，不得为 {@code null}
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param elevation 单元格高度等级
     * @param unscaledMarginPixels 未缩放的屏幕安全外边距（像素），必须为非负有限值
     * @return 若可能部分或完全落入视口返回 {@code true}
     * @throws NullPointerException 若 {@code camera} 为 {@code null}
     * @throws IllegalArgumentException 若外边距为负或不是有限值
     */
    public static boolean isWorldPointVisible(
            Camera camera, float worldX, float worldY, int elevation, float unscaledMarginPixels) {
        Objects.requireNonNull(camera, "camera");
        requireNonNegativeFinite(unscaledMarginPixels, "unscaledMarginPixels");
        ScreenPoint point = camera.worldToScreen(worldX, worldY, elevation);
        float margin = unscaledMarginPixels * camera.zoom();
        return point.x() >= -margin
                && point.x() <= camera.viewportWidth() + margin
                && point.y() >= -margin
                && point.y() <= camera.viewportHeight() + margin;
    }

    /**
     * 对直接映射等距坐标（{@code worldX = cellX, worldY = cellY}）的地图反算扩展视口覆盖的单元格范围，并按四条菱形对角线逐行收窄。
     *
     * @param camera 摄像机，不得为 {@code null}
     * @param mapWidth 地图宽度，必须非负
     * @param mapHeight 地图高度，必须非负
     * @param maxElevation 地图可能存在的最大高度等级，必须非负；用于防止高地立面从视口底部上方被错误剔除
     * @param unscaledMarginPixels 未缩放的屏幕安全外边距（像素），必须为非负有限值
     * @return 可见单元格范围，永不为 {@code null}
     * @throws NullPointerException 若 {@code camera} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸、高度或外边距不合法
     */
    public static VisibleCellRange diamondCellRange(
            Camera camera,
            int mapWidth,
            int mapHeight,
            int maxElevation,
            float unscaledMarginPixels) {
        validateRangeInputs(camera, mapWidth, mapHeight, maxElevation, unscaledMarginPixels);
        if (mapWidth == 0 || mapHeight == 0) {
            return VisibleCellRange.empty();
        }
        float margin = unscaledMarginPixels * camera.zoom();
        float left = -margin;
        float right = camera.viewportWidth() + margin;
        float top = -margin;
        float bottom = camera.viewportHeight() + margin + camera.elevationOffset(maxElevation);
        float halfW = (camera.tileWidth() / 2.0f) * camera.zoom();
        float halfH = (camera.tileHeight() / 2.0f) * camera.zoom();
        float minXMinusY = (left + camera.originX()) / halfW;
        float maxXMinusY = (right + camera.originX()) / halfW;
        float minXPlusY = (top + camera.originY()) / halfH;
        float maxXPlusY = (bottom + camera.originY()) / halfH;
        int minX = Math.max(0, (int) Math.floor((minXMinusY + minXPlusY) / 2.0f));
        int maxX = Math.min(mapWidth - 1, (int) Math.ceil((maxXMinusY + maxXPlusY) / 2.0f));
        int minY = Math.max(0, (int) Math.floor((minXPlusY - maxXMinusY) / 2.0f));
        int maxY = Math.min(mapHeight - 1, (int) Math.ceil((maxXPlusY - minXMinusY) / 2.0f));
        return VisibleCellRange.diamondClipped(
                minX, maxX, minY, maxY, minXMinusY, maxXMinusY, minXPlusY, maxXPlusY);
    }

    /**
     * 对通过 {@code IsoGridBounds} 旋转映射的矩形网格（{@code worldX - worldY = 2 * (cellX - originX)}、{@code
     * worldX + worldY = 2 * (cellY - originY)}）反算扩展视口覆盖的矩阵单元格下标范围。
     *
     * @param camera 摄像机，不得为 {@code null}
     * @param originX 矩形网格原点 X
     * @param originY 矩形网格原点 Y
     * @param mapWidth 矩形地图宽度，必须非负
     * @param mapHeight 矩形地图高度，必须非负
     * @param maxElevation 地图可能存在的最大高度等级，必须非负
     * @param unscaledMarginPixels 未缩放的屏幕安全外边距（像素），必须为非负有限值
     * @return 可见矩阵单元格范围，永不为 {@code null}
     * @throws NullPointerException 若 {@code camera} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸、高度或外边距不合法
     */
    public static VisibleCellRange rectGridCellRange(
            Camera camera,
            int originX,
            int originY,
            int mapWidth,
            int mapHeight,
            int maxElevation,
            float unscaledMarginPixels) {
        validateRangeInputs(camera, mapWidth, mapHeight, maxElevation, unscaledMarginPixels);
        if (mapWidth == 0 || mapHeight == 0) {
            return VisibleCellRange.empty();
        }
        float margin = unscaledMarginPixels * camera.zoom();
        float left = -margin;
        float right = camera.viewportWidth() + margin;
        float top = -margin;
        float bottom = camera.viewportHeight() + margin + camera.elevationOffset(maxElevation);
        float halfW = (camera.tileWidth() / 2.0f) * camera.zoom();
        float halfH = (camera.tileHeight() / 2.0f) * camera.zoom();
        float minXMinusY = (left + camera.originX()) / halfW;
        float maxXMinusY = (right + camera.originX()) / halfW;
        float minXPlusY = (top + camera.originY()) / halfH;
        float maxXPlusY = (bottom + camera.originY()) / halfH;
        int minX = Math.max(0, (int) Math.floor(originX + minXMinusY / 2.0f));
        int maxX = Math.min(mapWidth - 1, (int) Math.ceil(originX + maxXMinusY / 2.0f));
        int minY = Math.max(0, (int) Math.floor(originY + minXPlusY / 2.0f));
        int maxY = Math.min(mapHeight - 1, (int) Math.ceil(originY + maxXPlusY / 2.0f));
        return VisibleCellRange.rectangle(minX, maxX, minY, maxY);
    }

    /**
     * 校验反算范围的公共入参。
     *
     * @param camera 摄像机
     * @param mapWidth 地图宽度
     * @param mapHeight 地图高度
     * @param maxElevation 最大高度等级
     * @param unscaledMarginPixels 未缩放外边距
     */
    private static void validateRangeInputs(
            Camera camera,
            int mapWidth,
            int mapHeight,
            int maxElevation,
            float unscaledMarginPixels) {
        Objects.requireNonNull(camera, "camera");
        if (mapWidth < 0 || mapHeight < 0) {
            throw new IllegalArgumentException("地图尺寸不能为负: " + mapWidth + "x" + mapHeight);
        }
        if (maxElevation < 0) {
            throw new IllegalArgumentException("最大高度等级不能为负: " + maxElevation);
        }
        requireNonNegativeFinite(unscaledMarginPixels, "unscaledMarginPixels");
    }

    /**
     * 校验外边距参数。
     *
     * @param value 值
     * @param name 参数名
     */
    private static void requireNonNegativeFinite(float value, String name) {
        if (!Float.isFinite(value) || value < 0.0f) {
            throw new IllegalArgumentException(name + " 必须为非负有限值: " + value);
        }
    }
}
