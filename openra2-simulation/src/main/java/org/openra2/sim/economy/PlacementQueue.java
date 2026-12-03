package org.openra2.sim.economy;

import java.util.ArrayList;
import java.util.List;
import org.openra2.core.api.Command;

/**
 * 单个玩家已完成生产、等待放置的建筑队列。
 *
 * <p>建筑在生产完成时入队，{@code PLACE} 成功时按完成顺序消耗指定类型最早的一项。本队列不退款：费用已在入队生产时预扣。
 */
public final class PlacementQueue {

    private final List<Integer> typeIds = new ArrayList<>();

    /**
     * 把一项已完成的建筑类型追加到队尾。
     *
     * @param typeId 建筑类型标识
     */
    public void enqueue(int typeId) {
        typeIds.add(typeId);
    }

    /**
     * 判断队列是否为空。
     *
     * @return 若没有待放置项返回 {@code true}
     */
    public boolean isEmpty() {
        return typeIds.isEmpty();
    }

    /**
     * 返回待放置项数量。
     *
     * @return 数量，恒为非负
     */
    public int size() {
        return typeIds.size();
    }

    /**
     * 返回指定下标的类型标识。
     *
     * @param index 下标，从 0 开始
     * @return 类型标识
     * @throws IndexOutOfBoundsException 若下标越界
     */
    public int typeId(int index) {
        return typeIds.get(index);
    }

    /**
     * 判断队列中是否有指定类型。
     *
     * @param typeId 类型标识
     * @return 若存在返回 {@code true}
     */
    public boolean containsType(int typeId) {
        for (int i = 0; i < typeIds.size(); i++) {
            if (typeIds.get(i) == typeId) {
                return true;
            }
        }
        return false;
    }

    /**
     * 消耗指定类型最早入队的一项。
     *
     * @param typeId 类型标识
     * @return 被消耗的类型标识；没有匹配项时为 {@link Command#NO_TYPE}
     */
    public int consumeFirstOfType(int typeId) {
        for (int i = 0; i < typeIds.size(); i++) {
            if (typeIds.get(i) == typeId) {
                typeIds.remove(i);
                return typeId;
            }
        }
        return Command.NO_TYPE;
    }
}
