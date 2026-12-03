package org.openra2.sim.state;

import org.openra2.core.api.ProductionJobView;
import org.openra2.sim.economy.ProductionJob;

/**
 * 一份发布后不再改变的生产任务快照。
 *
 * @param typeId 单位类型标识
 * @param remainingTicks 剩余逻辑帧，必须非负
 * @param cost 已预扣费用，必须非负
 */
public record PublishedProductionJobView(int typeId, int remainingTicks, int cost)
        implements ProductionJobView {

    /**
     * 校验字段。
     *
     * @throws IllegalArgumentException 若剩余帧数或费用为负
     */
    public PublishedProductionJobView {
        if (remainingTicks < 0) {
            throw new IllegalArgumentException("剩余帧数必须非负: " + remainingTicks);
        }
        if (cost < 0) {
            throw new IllegalArgumentException("费用必须非负: " + cost);
        }
    }

    /**
     * 从可变任务复制一份快照。
     *
     * @param job 任务，不得为 {@code null}
     * @return 快照，永不为 {@code null}
     */
    public static PublishedProductionJobView from(ProductionJob job) {
        return new PublishedProductionJobView(job.typeId(), job.remainingTicks(), job.cost());
    }

    @Override
    public int typeId() {
        return typeId;
    }

    @Override
    public int remainingTicks() {
        return remainingTicks;
    }

    @Override
    public int cost() {
        return cost;
    }
}
