package org.openra2.sim.systems;

import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.sim.state.WorldState;

/**
 * 在 {@link SystemPhase#SETTLEMENT} 阶段处理死亡并计算本帧确定性校验和。
 *
 * <p>生命值已经降到 0 的单位在这里被标记死亡并释放占格，随后冻结校验和供快照发布。
 */
public final class SettlementSystem implements SimulationSystem {

    private final WorldState world;

    /**
     * 绑定要结算的世界状态。
     *
     * @param world 世界状态，不得为 {@code null}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public SettlementSystem(WorldState world) {
        this.world = Objects.requireNonNull(world, "world");
    }

    @Override
    public SystemPhase phase() {
        return SystemPhase.SETTLEMENT;
    }

    @Override
    public void step(SimulationContext context, CommandBatch commands) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(commands, "commands");
        world.settleDeaths();
        world.refreshFogOfWar();
        world.settleChecksum();
    }
}
