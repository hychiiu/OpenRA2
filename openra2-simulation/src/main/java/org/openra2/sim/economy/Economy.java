package org.openra2.sim.economy;

/**
 * 玩家经济账本契约。
 *
 * <p>资源与电力的增减必须在模拟线程上完成，并在帧结束时写入快照。
 */
public interface Economy {

    /**
     * 返回指定玩家当前可用资源。
     *
     * @param playerId 玩家标识，必须非负且属于本局
     * @return 资源数量，恒为非负
     * @throws IllegalArgumentException 若玩家越界
     */
    int resources(int playerId);

    /**
     * 在资源足够时扣除指定数量。
     *
     * @param playerId 玩家标识，必须非负且属于本局
     * @param amount 扣除数量，必须为非负
     * @return 若扣除成功返回 {@code true}；资源不足时不修改账本并返回 {@code false}
     * @throws IllegalArgumentException 若玩家越界或数量为负
     */
    boolean trySpend(int playerId, int amount);

    /**
     * 增加指定玩家的资源。
     *
     * @param playerId 玩家标识，必须非负且属于本局
     * @param amount 增加数量，必须为非负
     * @throws IllegalArgumentException 若玩家越界或数量为负
     * @throws ArithmeticException 若增加后溢出
     */
    void credit(int playerId, int amount);
}
