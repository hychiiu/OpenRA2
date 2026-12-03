package org.openra2.renderer.scene;

import java.util.List;
import java.util.Optional;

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
     * 把矩形网格坐标换成用于绘制的世界 X。默认与单元格坐标相同；官方地图可改成官方间距下的世界坐标。
     *
     * @param cellX 矩形 X，可含子格
     * @param cellY 矩形 Y，可含子格
     * @return 世界 X
     */
    default float displayX(float cellX, float cellY) {
        return cellX;
    }

    /**
     * 把矩形网格坐标换成用于绘制的世界 Y。默认与单元格坐标相同；官方地图可改成官方间距下的世界坐标。
     *
     * @param cellX 矩形 X，可含子格
     * @param cellY 矩形 Y，可含子格
     * @return 世界 Y
     */
    default float displayY(float cellX, float cellY) {
        return cellY;
    }
}
