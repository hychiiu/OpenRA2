package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.api.ProductionJobView;
import org.openra2.core.api.ProductionQueueView;
import org.openra2.sim.economy.ProductionQueue;

/** 一份发布后不再改变的生产队列快照。 */
public final class PublishedProductionQueueView implements ProductionQueueView {

    private final int playerId;
    private final PublishedProductionJobView[] jobs;

    /**
     * 从可变队列复制一份快照。
     *
     * @param playerId 玩家标识，必须非负
     * @param queue 队列，不得为 {@code null}
     * @throws NullPointerException 若 {@code queue} 为 {@code null}
     * @throws IllegalArgumentException 若玩家标识为负
     */
    public PublishedProductionQueueView(int playerId, ProductionQueue queue) {
        Objects.requireNonNull(queue, "queue");
        if (playerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + playerId);
        }
        this.playerId = playerId;
        this.jobs = new PublishedProductionJobView[queue.size()];
        for (int i = 0; i < queue.size(); i++) {
            this.jobs[i] = PublishedProductionJobView.from(queue.job(i));
        }
    }

    @Override
    public int playerId() {
        return playerId;
    }

    @Override
    public int size() {
        return jobs.length;
    }

    @Override
    public ProductionJobView job(int index) {
        if (index < 0 || index >= jobs.length) {
            throw new IllegalArgumentException("生产任务下标越界: " + index);
        }
        return jobs[index];
    }
}
