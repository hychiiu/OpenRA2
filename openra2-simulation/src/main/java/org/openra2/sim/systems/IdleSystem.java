package org.openra2.sim.systems;

import java.util.Objects;
import org.openra2.core.api.CommandBatch;

/**
 * 明确的空阶段：校验参数后不改写世界。
 *
 * <p>本节点不实现攻击、弹道、生产或触发器。这些阶段仍必须按 {@link SystemOrder} 出现在帧循环中，因此用本类型占位。它不会返回半成品状态，也不会抛出 {@code
 * UnsupportedOperationException}。
 */
public final class IdleSystem implements SimulationSystem {

    private final SystemPhase phase;

    /**
     * 为指定阶段构造空系统。
     *
     * @param phase 阶段，不得为 {@code null}，且必须是本节点有意留空的阶段
     * @throws NullPointerException 若 {@code phase} 为 {@code null}
     * @throws IllegalArgumentException 若阶段不是攻击、弹道、生产或触发器
     */
    public IdleSystem(SystemPhase phase) {
        this.phase = Objects.requireNonNull(phase, "phase");
        if (phase != SystemPhase.ATTACK
                && phase != SystemPhase.PROJECTILES
                && phase != SystemPhase.PRODUCTION
                && phase != SystemPhase.TRIGGERS) {
            throw new IllegalArgumentException("IdleSystem 只能用于尚未实现的阶段: " + phase);
        }
    }

    @Override
    public SystemPhase phase() {
        return phase;
    }

    @Override
    public void step(SimulationContext context, CommandBatch commands) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(commands, "commands");
    }
}
