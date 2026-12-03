package org.openra2.sim.world;

/**
 * 模拟侧战争迷雾契约。
 *
 * <p>探索与可见性只由模拟系统更新，对外通过 {@link org.openra2.core.api.FogView} 发布。
 */
public interface FogOfWar {

    /**
     * 判断指定玩家是否已经探索过该单元格。
     *
     * @param playerId 玩家标识，必须非负且属于本局
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 若已探索返回 {@code true}
     * @throws IllegalArgumentException 若玩家或坐标越界
     */
    boolean isExplored(int playerId, int cellX, int cellY);

    /**
     * 判断指定玩家当前是否可见该单元格。
     *
     * @param playerId 玩家标识，必须非负且属于本局
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 若当前可见返回 {@code true}
     * @throws IllegalArgumentException 若玩家或坐标越界
     */
    boolean isVisible(int playerId, int cellX, int cellY);

    /**
     * 将指定单元格标记为被该玩家探索且当前可见。
     *
     * @param playerId 玩家标识，必须非负且属于本局
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @throws IllegalArgumentException 若玩家或坐标越界
     */
    void reveal(int playerId, int cellX, int cellY);

    /**
     * 开始新的可见性扫描前，清除该玩家的“当前可见”状态，但保留已探索记录。
     *
     * @param playerId 玩家标识，必须非负且属于本局
     * @throws IllegalArgumentException 若玩家越界
     */
    void clearCurrentVisibility(int playerId);
}
