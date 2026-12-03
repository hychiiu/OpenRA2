package org.openra2.core.api;

/** 单个玩家的生产队列在快照里的只读状态。 */
public interface ProductionQueueView {

    /**
     * 返回队列所属玩家。
     *
     * @return 玩家标识，恒为非负
     */
    int playerId();

    /**
     * 返回任务数量。
     *
     * @return 数量，恒为非负
     */
    int size();

    /**
     * 返回指定下标的任务，0 为队首。
     *
     * @param index 下标
     * @return 任务，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    ProductionJobView job(int index);
}
