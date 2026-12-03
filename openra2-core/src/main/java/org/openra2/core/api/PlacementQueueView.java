package org.openra2.core.api;

/**
 * 单个玩家已完成生产、等待 {@link CommandType#PLACE} 落成的建筑队列在快照里的只读状态。
 *
 * <p>队列按完成顺序排列，下标 0 为最早完成的一项。步兵和载具不会进入本队列。
 */
public interface PlacementQueueView {

    /**
     * 返回队列所属玩家。
     *
     * @return 玩家标识，恒为非负
     */
    int playerId();

    /**
     * 返回待放置建筑的数量。
     *
     * @return 数量，恒为非负
     */
    int size();

    /**
     * 返回指定下标的建筑类型标识，0 为最早完成的一项。
     *
     * @param index 下标
     * @return 类型标识
     * @throws IllegalArgumentException 若下标越界
     */
    int typeId(int index);
}
