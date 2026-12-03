package org.openra2.sim.world;

/**
 * 单元格通过性查询契约。
 *
 * <p>通过性由地形规则与当前占用共同决定，查询结果必须对同一世界状态保持确定。
 */
public interface Passability {

    /**
     * 判断指定单位类型是否可以进入该单元格。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @param unitTypeId 单位类型标识
     * @return 若可进入返回 {@code true}
     * @throws IllegalArgumentException 若坐标越界或单位类型未知
     */
    boolean isPassable(int cellX, int cellY, int unitTypeId);
}
