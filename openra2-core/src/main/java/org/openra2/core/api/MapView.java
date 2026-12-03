package org.openra2.core.api;

/**
 * 地图的只读视图。
 *
 * <p>单元格坐标系以左上（或内容包约定的原点）为起点，X 向右，Y 向下。实现必须拒绝越界访问，而不是静默返回默认地形。
 */
public interface MapView {

    /**
     * 返回地图宽度（单元格数）。
     *
     * @return 宽度，必须为正
     */
    int width();

    /**
     * 返回地图高度（单元格数）。
     *
     * @return 高度，必须为正
     */
    int height();

    /**
     * 判断坐标是否位于地图之内。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 若在界内返回 {@code true}
     */
    boolean inBounds(int cellX, int cellY);

    /**
     * 返回指定单元格的地形类型标识。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 地形类型标识
     * @throws IllegalArgumentException 若坐标越界
     */
    int terrainId(int cellX, int cellY);

    /**
     * 判断指定单元格当前是否被占用。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 若被占用返回 {@code true}
     * @throws IllegalArgumentException 若坐标越界
     */
    boolean isOccupied(int cellX, int cellY);

    /**
     * 返回占用指定单元格的实体标识；未被占用时为 {@link #NO_ENTITY}。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 实体标识，或 {@link #NO_ENTITY}
     * @throws IllegalArgumentException 若坐标越界
     */
    int occupantId(int cellX, int cellY);

    /** 表示单元格当前没有占用者。 */
    int NO_ENTITY = -1;
}
