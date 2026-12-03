package org.openra2.sim.systems;

import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.sim.state.WorldState;

/**
 * 在 {@link SystemPhase#MOVEMENT} 阶段推进单位移动。
 *
 * <p>单位沿 {@link org.openra2.sim.pathfinding.Pathfinder} 给出的路径做切比雪夫定点跟随，并在越过单元格时更新占格。
 */
public final class MovementSystem implements SimulationSystem {

    private final WorldState world;

    /**
     * 绑定要改写的世界状态。
     *
     * @param world 世界状态，不得为 {@code null}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public MovementSystem(WorldState world) {
        this.world = Objects.requireNonNull(world, "world");
    }

    @Override
    public SystemPhase phase() {
        return SystemPhase.MOVEMENT;
    }

    @Override
    public void step(SimulationContext context, CommandBatch commands) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(commands, "commands");
        world.moveUnits();
    }
}
