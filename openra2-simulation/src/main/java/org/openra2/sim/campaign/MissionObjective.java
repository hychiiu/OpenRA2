package org.openra2.sim.campaign;

import org.openra2.sim.state.WorldState;

/**
 * 一条在触发器阶段求值的任务目标。
 *
 * <p>实现只能观察世界状态，不得改写单位、经济或随机数。
 */
public interface MissionObjective {

    /**
     * 返回目标标识。
     *
     * @return 标识，永不为 {@code null}
     */
    String id();

    /**
     * 返回目标标题。
     *
     * @return 标题，永不为 {@code null}
     */
    String title();

    /**
     * 判断目标在当前世界状态下是否已经达成。
     *
     * @param world 世界状态，不得为 {@code null}
     * @return 若已达成返回 {@code true}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    boolean isSatisfied(WorldState world);

    /**
     * 判断目标在当前世界状态下是否已经失败。
     *
     * @param world 世界状态，不得为 {@code null}
     * @return 若已失败返回 {@code true}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    boolean isFailed(WorldState world);
}
