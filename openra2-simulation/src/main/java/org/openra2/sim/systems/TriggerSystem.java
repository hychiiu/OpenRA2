package org.openra2.sim.systems;

import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.sim.state.WorldState;

/**
 * 在 {@link SystemPhase#TRIGGERS} 阶段根据绑定的合成任务目标判定胜负。
 *
 * <p>本系统只实现任务所需的最小触发器切面，不是原版触发器引擎。没有绑定任务时，本阶段不改写世界。
 */
public final class TriggerSystem implements SimulationSystem {

    private final WorldState world;

    /**
     * 构造触发器系统。
     *
     * @param world 世界状态，不得为 {@code null}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public TriggerSystem(WorldState world) {
        this.world = Objects.requireNonNull(world, "world");
    }

    @Override
    public SystemPhase phase() {
        return SystemPhase.TRIGGERS;
    }

    @Override
    public void step(SimulationContext context, CommandBatch commands) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(commands, "commands");
        world.evaluateMission();
    }
}
