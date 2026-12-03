package org.openra2.core.api;

/** 生产队列中一项任务在快照里的只读状态。 */
public interface ProductionJobView {

    /**
     * 返回要生产的单位类型标识。
     *
     * @return 类型标识
     */
    int typeId();

    /**
     * 返回剩余逻辑帧。
     *
     * @return 剩余帧数，恒为非负
     */
    int remainingTicks();

    /**
     * 返回该项已经预扣的费用。
     *
     * @return 费用，恒为非负
     */
    int cost();
}
