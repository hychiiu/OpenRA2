package org.openra2.core.api;

/**
 * 一局对战在加载时所需要的世界规格。
 *
 * <p>本接口只描述“加载什么”，不包含已被推进的模拟状态。实现由内容包或对局设置提供。
 */
public interface WorldSpec {

    /**
     * 返回地图资源的逻辑标识。
     *
     * @return 地图标识，永不为 {@code null}
     */
    AssetId mapId();

    /**
     * 返回本局玩家数量。
     *
     * @return 玩家数量，至少为 1
     */
    int playerCount();

    /**
     * 返回指定玩家的阵营或派系标识。
     *
     * @param playerId 玩家标识，必须位于 {@code [0, playerCount())}
     * @return 阵营标识
     * @throws IllegalArgumentException 若玩家标识越界
     */
    int factionId(int playerId);

    /**
     * 返回指定玩家的起始单元格 X 坐标。
     *
     * @param playerId 玩家标识，必须位于 {@code [0, playerCount())}
     * @return 起始单元格 X 坐标
     * @throws IllegalArgumentException 若玩家标识越界
     */
    int startingCellX(int playerId);

    /**
     * 返回指定玩家的起始单元格 Y 坐标。
     *
     * @param playerId 玩家标识，必须位于 {@code [0, playerCount())}
     * @return 起始单元格 Y 坐标
     * @throws IllegalArgumentException 若玩家标识越界
     */
    int startingCellY(int playerId);

    /**
     * 返回本局确定性随机数种子。
     *
     * @return 64 位种子
     */
    long randomSeed();
}
