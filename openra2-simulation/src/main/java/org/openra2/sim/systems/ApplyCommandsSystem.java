package org.openra2.sim.systems;

import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.sim.state.WorldState;

/**
 * 在 {@link SystemPhase#APPLY_COMMANDS} 阶段按批次顺序应用指令。
 *
 * <p>本节点处理 {@code MOVE}、{@code STOP}、{@code ATTACK}、{@code ATTACK_MOVE}、{@code PRODUCE}、{@code
 * CANCEL_PRODUCTION} 与 {@code PLACE}。尚未实现的种类会被忽略，而不是抛出未实现异常。非法 {@code PLACE} 不会改变世界。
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
