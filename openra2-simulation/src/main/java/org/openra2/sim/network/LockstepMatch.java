package org.openra2.sim.network;

import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Rules;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldSpec;
import org.openra2.sim.DeterministicSimulation;

/**
 * 用两个独立模拟和一个进程内锁步总线驱动一局对战。
 *
 * <p>只有当前帧指令到齐才会同时 {@code step}，随后交换并核验校验和。任何一方迟到时本方法返回 {@code false}，两侧都不推进。
 */
public final class LockstepMatch {

    private final InProcessLockstepHub hub;
    private final Simulation[] simulations;
    private final InProcessLockstepSession[] sessions;
    private final int[] playerIds;

    /**
     * 为两名玩家加载相同规格与规则的独立模拟。
     *
     * @param spec 世界规格，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @return 对局，永不为 {@code null}
     */
    public static LockstepMatch twoPlayers(WorldSpec spec, Rules rules) {
        return new LockstepMatch(spec, rules, new int[] {0, 1});
    }

    /**
     * 构造对局。
     *
     * @param spec 规格
     * @param rules 规则
     * @param playerIds 参与者
     */
    public LockstepMatch(WorldSpec spec, Rules rules, int[] playerIds) {
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(rules, "rules");
        this.playerIds = playerIds.clone();
        this.hub = new InProcessLockstepHub(this.playerIds);
        this.simulations = new Simulation[playerIds.length];
        this.sessions = new InProcessLockstepSession[playerIds.length];
        for (int i = 0; i < playerIds.length; i++) {
            DeterministicSimulation simulation = new DeterministicSimulation();
            simulation.load(spec, rules);
            this.simulations[i] = simulation;
            this.sessions[i] = hub.session(playerIds[i]);
            this.sessions[i].reportChecksum(tickOf(simulation), simulation.checksum());
        }
    }

    /**
     * 返回总线。
     *
     * @return 总线
     */
    public InProcessLockstepHub hub() {
        return hub;
    }

    /**
     * 返回指定下标的模拟。
     *
     * @param index 下标
     * @return 模拟
     */
    public Simulation simulation(int index) {
        return simulations[index];
    }

    /**
     * 返回指定下标的会话。
     *
     * @param index 下标
     * @return 会话
     */
    public InProcessLockstepSession session(int index) {
        return sessions[index];
    }

    /**
     * 由指定玩家提交本机指令。
     *
     * @param index 下标
     * @param commands 批次
     */
    public void submit(int index, CommandBatch commands) {
        sessions[index].submitLocal(commands);
    }

    /**
     * 若当前帧到齐则两侧同时步进并报告校验和。
     *
     * @return 若推进了一帧返回 {@code true}；指令未到齐时返回 {@code false}
     * @throws LockstepDesyncException 若步进后校验和不一致
     */
    public boolean tryAdvance() {
        int tick = tickOf(simulations[0]);
        if (!sessions[0].isTickReady(tick)) {
            return false;
        }
        CommandBatch merged = sessions[0].commandsFor(tick);
        for (int i = 0; i < simulations.length; i++) {
            simulations[i].step(merged);
            sessions[i].reportChecksum(tickOf(simulations[i]), simulations[i].checksum());
        }
        return true;
    }

    /**
     * 返回第一份模拟的当前校验和。
     *
     * @return 校验和
     */
    public long checksum() {
        return simulations[0].checksum();
    }

    /**
     * 把当前快照帧号转成指令批次可用的 int。
     *
     * @param simulation 模拟
     * @return 帧号
     */
    private static int tickOf(org.openra2.core.api.Simulation simulation) {
        long tick = simulation.view().tick();
        if (tick < 0L || tick > (long) Integer.MAX_VALUE) {
            throw new IllegalStateException("逻辑帧号无法作为批次帧号: " + tick);
        }
        return (int) tick;
    }
}
