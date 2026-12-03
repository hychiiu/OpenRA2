package org.openra2.sim.economy;

/**
 * 生产队列中的一项预扣费用任务。
 *
 * <p>入队时已经扣费，{@link #remainingTicks()} 随生产阶段递减，到 0 后由世界状态尝试在合法位置生成单位。
 */
public final class ProductionJob {

    private final int typeId;
    private final int cost;
    private int remainingTicks;

    /**
     * 构造一项已经预扣费用的生产任务。
     *
     * @param typeId 单位类型标识
     * @param remainingTicks 剩余逻辑帧，必须非负
     * @param cost 已预扣的费用，必须非负
     * @throws IllegalArgumentException 若剩余帧数或费用为负
     */
    public ProductionJob(int typeId, int remainingTicks, int cost) {
        if (remainingTicks < 0) {
            throw new IllegalArgumentException("剩余帧数必须非负: " + remainingTicks);
        }
        if (cost < 0) {
            throw new IllegalArgumentException("费用必须非负: " + cost);
        }
        this.typeId = typeId;
        this.remainingTicks = remainingTicks;
        this.cost = cost;
    }

    /**
     * 返回要生产的单位类型。
     *
     * @return 类型标识
     */
    public int typeId() {
        return typeId;
    }

    /**
     * 返回已预扣的费用，供取消时退款。
     *
     * @return 费用
     */
    public int cost() {
        return cost;
    }

    /**
     * 返回剩余逻辑帧。
     *
     * @return 剩余帧数
     */
    public int remainingTicks() {
        return remainingTicks;
    }

    /** 若剩余帧数大于 0，则减少一帧。 */
    public void decrement() {
        if (remainingTicks > 0) {
            remainingTicks--;
        }
    }
}
