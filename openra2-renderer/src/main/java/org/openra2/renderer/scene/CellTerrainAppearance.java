package org.openra2.renderer.scene;

import java.util.List;
import java.util.Optional;
import org.openra2.renderer.api.Camera;

/**
 * 为等距场景提供逐格的原版地形外观。
 *
 * <p>当某一格没有可绘制的模板时，实现应返回空，调用方将跳过该格。
 */
@FunctionalInterface
public interface CellTerrainAppearance {

    /**
     * 返回指定单元格的地形放置。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 放置；该格不绘制时为空
     */
    Optional<CellPlacement> placement(int cellX, int cellY);

    /**
     * 返回除逐格主放置以外的衔接图块（例如补在低处的悬崖立面）。
     *
     * <p>默认没有额外放置。
     *
     * @return 额外放置，永不为 {@code null}
     */
    default List<CellPlacement> extraPlacements() {
        return List.of();
    }

    /**
     * 把矩形网格坐标换成用于绘制的世界 X。默认与单元格坐标相同；原版地图可改成等距间距下的世界坐标。
     *
     * @param cellX 矩形 X，可含子格
     * @param cellY 矩形 Y，可含子格
     * @return 世界 X
     */
    default float displayX(float cellX, float cellY) {
        return cellX;
    }

    /**
     * 把矩形网格坐标换成用于绘制的世界 Y。默认与单元格坐标相同；原版地图可改成等距间距下的世界坐标。
     *
     * @param cellX 矩形 X，可含子格
     * @param cellY 矩形 Y，可含子格
     * @return 世界 Y
     */
    default float displayY(float cellX, float cellY) {
        return cellY;
    }

    /**
     * 把绘制使用的世界坐标逆映射回矩形网格 X。默认恒等；原版等距旋转地图实现应覆盖以配合地形拾取。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @return 矩形网格 X
     */
    default float cellXFromWorld(float worldX, float worldY) {
        return worldX;
    }

    /**
     * 把绘制使用的世界坐标逆映射回矩形网格 Y。默认恒等；原版等距旋转地图实现应覆盖以配合地形拾取。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @return 矩形网格 Y
     */
    default float cellYFromWorld(float worldX, float worldY) {
        return worldY;
    }

    /**
     * 返回地形中存在的最大高度等级，用于在视口裁剪时扩充屏幕下方的检索区间。默认平地返回 0。
     *
     * @return 最大高度等级，非负
     */
    default int maxElevation() {
        return 0;
    }

    /**
     * 按当前外观的世界坐标映射与最大高度，计算摄像机扩展视口覆盖的地图单元格区间。
     *
     * @param camera 摄像机，不得为 {@code null}
     * @param mapWidth 地图宽度（格），必须非负
     * @param mapHeight 地图高度（格），必须非负
     * @param unscaledMarginPixels 未缩放的屏幕外边距（像素），必须为非负有限值
     * @return 可见单元格范围，永不为 {@code null}
     * @throws NullPointerException 若 {@code camera} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸或外边距不合法
     */
    default VisibleCellRange visibleCellRange(
            Camera camera, int mapWidth, int mapHeight, float unscaledMarginPixels) {
        return IsoViewportCuller.diamondCellRange(
                camera, mapWidth, mapHeight, maxElevation(), unscaledMarginPixels);
    }
}
