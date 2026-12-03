package org.openra2.sim.network;

import java.util.Objects;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;

/**
 * 进程内锁步会话端点，落实 {@link LockstepSession}。
 *
 * <p>各方必须先为同一逻辑帧调用 {@link #submitLocal(CommandBatch)}，只有 {@link #isTickReady(int)} 为真时才能取出 {@link
 * #commandsFor(int)} 并让各自的模拟 {@code step}。然后用 {@link #reportChecksum(int, long)}
 * 报告步进后快照的校验和；全部到齐后若不一致会抛出 {@link LockstepDesyncException}，会话进入 {@link LockstepEndReason#DESYNC}。
 *
 * <p>超时政策：本实现不会因为墙钟超时而跳帧或追帧。指令未到齐时 {@link #isTickReady(int)} 保持 {@code false}，整局只能等待。若调用方决定不再等待，应通过
 * {@link InProcessLockstepHub#end(LockstepEndReason)} 以 {@link LockstepEndReason#TIMED_OUT}
 * 结束会话；结束之后仍然不得推进该不完整帧。
 */
public final class InProcessLockstepSession implements LockstepSession {

    private final InProcessLockstepHub hub;
    private final int localPlayerId;

    /**
     * 由总线构造端点。
     *
     * @param hub 总线
     * @param localPlayerId 本机玩家
     */
    InProcessLockstepSession(InProcessLockstepHub hub, int localPlayerId) {
        this.hub = Objects.requireNonNull(hub, "hub");
        this.localPlayerId = localPlayerId;
    }

    /**
     * 返回本机玩家标识。
     *
     * @return 玩家标识
     */
    public int localPlayerId() {
        return localPlayerId;
    }

    /**
     * 返回所属总线。
     *
     * @return 总线，永不为 {@code null}
     */
    public InProcessLockstepHub hub() {
        return hub;
    }

    @Override
    public void submitLocal(CommandBatch commands) {
        Objects.requireNonNull(commands, "commands");
        for (int i = 0; i < commands.size(); i++) {
            Command command = commands.commands().get(i);
            if (command.playerId() != localPlayerId) {
                throw new IllegalArgumentException(
                        "本机只能提交属于玩家 " + localPlayerId + " 的指令，收到玩家 " + command.playerId());
            }
        }
        hub.submit(localPlayerId, commands);
    }

    @Override
    public boolean isTickReady(int tick) {
        if (tick < 0) {
            throw new IllegalArgumentException("逻辑帧号必须非负: " + tick);
        }
        return hub.ready(tick);
    }

    @Override
    public CommandBatch commandsFor(int tick) {
        if (tick < 0) {
            throw new IllegalArgumentException("逻辑帧号必须非负: " + tick);
        }
        return hub.commandsFor(tick);
    }

    /**
     * 报告本机在指定快照帧上的校验和。帧号应等于步进后 {@code WorldView#tick()}。
     *
     * @param tick 快照帧号，必须非负
     * @param checksum 校验和
     * @throws IllegalArgumentException 若帧号为负，或本机已经报告过该帧
     * @throws IllegalStateException 若会话已经结束
     * @throws LockstepDesyncException 若全部校验和到齐但不一致
     */
    public void reportChecksum(int tick, long checksum) {
        if (tick < 0) {
            throw new IllegalArgumentException("逻辑帧号必须非负: " + tick);
        }
        hub.reportChecksum(localPlayerId, tick, checksum);
    }

    @Override
    public long remoteChecksum(int tick, int playerId) {
        if (tick < 0 || playerId < 0) {
            throw new IllegalArgumentException(
                    "帧号和玩家标识必须非负: tick=" + tick + ", player=" + playerId);
        }
        if (playerId == localPlayerId) {
            throw new IllegalArgumentException("remoteChecksum 不能查询本机玩家: " + playerId);
        }
        return hub.checksum(tick, playerId);
    }
}
