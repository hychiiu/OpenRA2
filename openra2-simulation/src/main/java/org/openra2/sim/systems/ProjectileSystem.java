package org.openra2.sim.systems;

import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.sim.state.WorldState;

/** 在 {@link SystemPhase#PROJECTILES} 阶段推进弹道并在命中时结算伤害。 */
public final class ProjectileSystem implements SimulationSystem {

    private final WorldState world;

    /**
     * 绑定要改写的世界状态。
     *
     * @param world 世界状态，不得为 {@code null}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public ProjectileSystem(WorldState world) {
        this.world = Objects.requireNonNull(world, "world");
    }

    @Override
    public SystemPhase phase() {
        return SystemPhase.PROJECTILES;
    }

    @Override
    public void step(SimulationContext context, CommandBatch commands) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(commands, "commands");
        world.advanceProjectiles();
    }
}
