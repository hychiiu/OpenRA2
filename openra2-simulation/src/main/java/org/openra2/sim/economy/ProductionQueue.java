package org.openra2.sim.economy;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 单个玩家的先进先出生产队列。
 *
 * <p>同一时刻只有队首任务会推进。取消时从队尾向前查找，以便撤销刚刚入队的任务。
 */
public final class ProductionQueue {

    private final List<ProductionJob> jobs = new ArrayList<>();

    /**
     * 把一项任务追加到队尾。
     *
     * @param job 任务，不得为 {@code null}
     * @throws NullPointerException 若 {@code job} 为 {@code null}
     */
    public void enqueue(ProductionJob job) {
        jobs.add(Objects.requireNonNull(job, "job"));
    }

    /**
     * 判断队列是否为空。
     *
     * @return 若没有任务返回 {@code true}
     */
    public boolean isEmpty() {
        return jobs.isEmpty();
    }

    /**
     * 返回任务数量。
     *
     * @return 数量，恒为非负
     */
    public int size() {
        return jobs.size();
    }

    /**
     * 返回指定下标的任务。
     *
     * @param index 下标，从 0 开始
     * @return 任务，永不为 {@code null}
     * @throws IndexOutOfBoundsException 若下标越界
     */
    public ProductionJob job(int index) {
        return jobs.get(index);
    }

    /**
     * 返回队首任务。
     *
     * @return 队首任务，永不为 {@code null}
     * @throws IllegalStateException 若队列为空
     */
    public ProductionJob front() {
        if (jobs.isEmpty()) {
            throw new IllegalStateException("生产队列为空");
        }
        return jobs.get(0);
    }

    /**
     * 移除队首任务。
     *
     * @throws IllegalStateException 若队列为空
     */
    public void removeFront() {
        if (jobs.isEmpty()) {
            throw new IllegalStateException("生产队列为空");
        }
        jobs.remove(0);
    }

    /**
     * 取消队列中的最后一项并返回它。
     *
     * @return 被取消的任务；队列为空时为 {@code null}
     */
    public ProductionJob cancelLast() {
        if (jobs.isEmpty()) {
            return null;
        }
        return jobs.remove(jobs.size() - 1);
    }

    /**
     * 取消指定类型最近入队的一项并返回它。
     *
     * @param typeId 单位类型标识
     * @return 被取消的任务；没有匹配项时为 {@code null}
     */
    public ProductionJob cancelLastOfType(int typeId) {
        for (int i = jobs.size() - 1; i >= 0; i--) {
            if (jobs.get(i).typeId() == typeId) {
                return jobs.remove(i);
            }
        }
        return null;
    }
}
