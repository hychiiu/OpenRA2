package org.openra2.sim.campaign;

import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldSpec;

/**
 * 一条可加载到模拟中的合成任务。
 *
 * <p>任务携带自己的世界规格、规则和目标。胜负只在触发器阶段根据这些目标判定。
 */
public interface Mission {

    /**
     * 返回任务标识。
     *
     * @return 标识，永不为 {@code null}
     */
    String id();

    /**
     * 返回任务标题。
     *
     * @return 标题，永不为 {@code null}
     */
    String title();

    /**
     * 返回本任务使用的世界规格。
     *
     * @return 规格，永不为 {@code null}
     */
    WorldSpec worldSpec();

    /**
     * 返回本任务使用的规则表。
     *
     * @return 规则表，永不为 {@code null}
     */
    Rules rules();

    /**
     * 返回以谁的视角判定胜负的玩家标识。
     *
     * @return 玩家标识，恒为非负
     */
    int playerId();

    /**
     * 返回目标数量。
     *
     * @return 数量，必须为正
     */
    int objectiveCount();

    /**
     * 返回指定下标的目标。
     *
     * @param index 下标
     * @return 目标，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    MissionObjective objective(int index);
}
