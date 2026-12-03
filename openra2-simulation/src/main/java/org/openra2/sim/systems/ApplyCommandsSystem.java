package org.openra2.sim.systems;

import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.sim.state.WorldState;

/**
 * 在 {@link SystemPhase#APPLY_COMMANDS} 阶段按批次顺序应用指令。
 *
 * <p>本节点只处理 {@code MOVE} 与 {@code STOP}。其他种类会被世界状态忽略，而不是抛出未实现异常。
 */
public final class ApplyCommandsSystem implements SimulationSystem {

    private final WorldState world;

    /**
     * 绑定要改写的世界状态。
     *
     * @param world 世界状态，不得为 {@code null}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public ApplyCommandsSystem(WorldState world) {
        this.world = Objects.requireNonNull(world, "world");
    }

    @Override
    public SystemPhase phase() {
        return SystemPhase.APPLY_COMMANDS;
    }

    @Override
    public void step(SimulationContext context, CommandBatch commands) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(commands, "commands");
        world.applyCommands(commands);
    }
}
