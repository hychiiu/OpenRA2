package org.openra2.renderer.scene;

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
}
