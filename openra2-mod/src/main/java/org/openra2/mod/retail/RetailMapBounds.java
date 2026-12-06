package org.openra2.mod.retail;

/**
 * 零售地图中的矩形边界区域（如全图 {@code Size} 或可玩区 {@code LocalSize}）。
 *
 * @param originX 原点 X 坐标（列），必须非负
 * @param originY 原点 Y 坐标（行），必须非负
 * @param width 区域宽度（单元格），必须为正
 * @param height 区域高度（单元格），必须为正
 */
public record RetailMapBounds(int originX, int originY, int width, int height) {

    /**
     * 校验矩形边界坐标与正尺寸约束。
     *
     * @throws IllegalArgumentException 若原点为负或尺寸不是正数
     */
    public RetailMapBounds {
        if (originX < 0 || originY < 0) {
            throw new IllegalArgumentException("地图边界原点不能为负: " + originX + "," + originY);
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图边界尺寸必须为正: " + width + "x" + height);
        }
    }

    /**
     * 判断给定矩形单元格坐标是否落在本边界内部。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 若落在边界内返回 {@code true}
     */
    public boolean contains(int cellX, int cellY) {
        return cellX >= originX
                && cellY >= originY
                && cellX < originX + width
                && cellY < originY + height;
    }
}
