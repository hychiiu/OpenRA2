package org.openra2.sim.systems;

import org.openra2.core.api.Rules;
import org.openra2.core.clock.GameClock;
import org.openra2.core.math.DeterministicRng;

/**
 * 单个逻辑帧内系统可访问的模拟上下文。
 *
 * <p>具体的可变世界状态由实现提供，并仅在模拟线程上使用。渲染不得持有本接口的引用。
 */
public interface SimulationContext {

    /**
     * 返回本局逻辑时钟。
     *
     * @return 逻辑时钟，永不为 {@code null}
     */
    GameClock clock();

    /**
     * 返回本局确定性随机数生成器。
     *
     * @return 生成器，永不为 {@code null}
     */
    DeterministicRng rng();

    /**
     * 返回本局规则表。
     *
     * @return 规则表，永不为 {@code null}
     */
    Rules rules();
}
