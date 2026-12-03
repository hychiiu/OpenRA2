package org.openra2.sim.campaign;

/**
 * 一组按顺序排列的合成任务。
 *
 * <p>本节点只提供清单与加载单条任务，不实现原版战役进度存档或过场。
 */
public interface Campaign {

    /**
     * 返回战役标识。
     *
     * @return 标识，永不为 {@code null}
     */
    String id();

    /**
     * 返回战役标题。
     *
     * @return 标题，永不为 {@code null}
     */
    String title();

    /**
     * 返回任务数量。
     *
     * @return 数量，必须为正
     */
    int missionCount();

    /**
     * 返回指定下标的任务。
     *
     * @param index 下标
     * @return 任务，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    Mission mission(int index);
}
