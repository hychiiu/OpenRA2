package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.api.PlacementQueueView;
import org.openra2.sim.economy.PlacementQueue;

/** 一份发布后不再改变的待放置建筑队列快照。 */
public final class PublishedPlacementQueueView implements PlacementQueueView {

    private final int playerId;
    private final int[] typeIds;

    /**
     * 从可变队列复制一份快照。
     *
     * @param playerId 玩家标识，必须非负
     * @param queue 队列，不得为 {@code null}
     * @throws NullPointerException 若 {@code queue} 为 {@code null}
     * @throws IllegalArgumentException 若玩家标识为负
     */
    public PublishedPlacementQueueView(int playerId, PlacementQueue queue) {
        Objects.requireNonNull(queue, "queue");
        if (playerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + playerId);
        }
        this.playerId = playerId;
        this.typeIds = new int[queue.size()];
        for (int i = 0; i < queue.size(); i++) {
            this.typeIds[i] = queue.typeId(i);
        }
    }

    @Override
    public int playerId() {
        return playerId;
    }

    @Override
    public int size() {
        return typeIds.length;
    }

    @Override
    public int typeId(int index) {
        if (index < 0 || index >= typeIds.length) {
            throw new IllegalArgumentException("待放置项下标越界: " + index);
        }
        return typeIds[index];
    }
}
