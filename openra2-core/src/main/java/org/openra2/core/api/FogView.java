package org.openra2.core.api;

/**
 * 战争迷雾的只读视图。
 *
 * <p>可见性按玩家分别记录。实现必须拒绝越界的玩家或单元格，而不是返回“不可见”来掩盖错误坐标。
 */
public interface FogView {

    /**
     * 判断指定玩家是否已经探索过该单元格。
     *
     * @param playerId 玩家标识，必须位于合法玩家范围内
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 若已探索返回 {@code true}
     * @throws IllegalArgumentException 若玩家或坐标越界
     */
    boolean isExplored(int playerId, int cellX, int cellY);

    /**
     * 判断指定玩家当前是否可见该单元格。
     *
     * @param playerId 玩家标识，必须位于合法玩家范围内
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 若当前可见返回 {@code true}
     * @throws IllegalArgumentException 若玩家或坐标越界
     */
    boolean isVisible(int playerId, int cellX, int cellY);
}
