package org.openra2.sim.systems;

import java.util.List;

/**
 * 模拟系统的唯一合法更新顺序。
 *
 * <p>该顺序写死在本类型中，测试会锁定其内容与次序。增加或调整阶段必须同时修改本类型、{@link SystemPhase} 与对应测试。
 */
public final class SystemOrder {

    private static final List<SystemPhase> PHASES =
            List.of(
                    SystemPhase.APPLY_COMMANDS,
                    SystemPhase.MOVEMENT,
                    SystemPhase.ATTACK,
                    SystemPhase.PROJECTILES,
                    SystemPhase.PRODUCTION,
                    SystemPhase.TRIGGERS,
                    SystemPhase.SETTLEMENT);

    /** 禁止实例化。 */
    private SystemOrder() {}

    /**
     * 返回一个逻辑帧内必须遵循的阶段列表，顺序固定且不可变。
     *
     * @return 不可变阶段列表，永不为 {@code null}，且包含全部 {@link SystemPhase} 值恰好一次
     */
    public static List<SystemPhase> phases() {
        return PHASES;
    }
}
