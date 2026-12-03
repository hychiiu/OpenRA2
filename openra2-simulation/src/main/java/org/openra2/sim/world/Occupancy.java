package org.openra2.sim.world;

/**
 * 单元格占用表契约。
 *
 * <p>占用变化只允许发生在模拟线程，并且必须与单位占格规则保持一致。
 */
public interface Occupancy {

    /** 表示单元格当前没有占用者。 */
    int NO_ENTITY = -1;

    /**
     * 判断指定单元格是否被占用。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 若被占用返回 {@code true}
     * @throws IllegalArgumentException 若坐标越界
     */
    boolean isOccupied(int cellX, int cellY);

    /**
     * 返回占用指定单元格的实体标识。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 实体标识，或 {@link #NO_ENTITY}
     * @throws IllegalArgumentException 若坐标越界
     */
    int occupantId(int cellX, int cellY);

    /**
     * 将指定单元格标记为被 {@code entityId} 占用。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @param entityId 实体标识，必须非负
     * @throws IllegalArgumentException 若坐标越界、实体标识为负，或单元格已被其他实体占用
     */
    void occupy(int cellX, int cellY, int entityId);

    /**
     * 清除指定单元格上由 {@code entityId} 持有的占用。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @param entityId 实体标识，必须非负
     * @throws IllegalArgumentException 若坐标越界、实体标识为负，或该单元格并非由该实体占用
     */
    void release(int cellX, int cellY, int entityId);
}
