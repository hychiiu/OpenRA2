package org.openra2.sim.network;

import java.util.Objects;
import org.openra2.core.api.CommandBatch;

/**
 * 一帧已解码的锁步消息。
 *
 * @param kind 种类，必须是 {@link LockstepWireFormat#KIND_COMMANDS} 或 {@link
 *     LockstepWireFormat#KIND_CHECKSUM}
 * @param playerId 发送方玩家，必须非负
 * @param tick 逻辑帧号，必须非负
 * @param commands 指令批次；校验和帧时为 {@code null}
 * @param checksum 校验和；指令帧时无意义
 */
public record LockstepWireMessage(
        int kind, int playerId, int tick, CommandBatch commands, long checksum) {

    /**
     * 校验消息。
     *
     * @throws IllegalArgumentException 若种类、玩家或帧号不合法，或指令帧缺少批次
     */
    public LockstepWireMessage {
        if (playerId < 0 || tick < 0) {
            throw new IllegalArgumentException(
                    "玩家标识和帧号必须非负: player=" + playerId + ", tick=" + tick);
        }
        if (kind == LockstepWireFormat.KIND_COMMANDS) {
            Objects.requireNonNull(commands, "commands");
            if (commands.tick() != tick) {
                throw new IllegalArgumentException(
                        "批次帧号 " + commands.tick() + " 与消息帧号 " + tick + " 不一致");
            }
        } else if (kind != LockstepWireFormat.KIND_CHECKSUM) {
            throw new IllegalArgumentException("无法识别的锁步消息种类: " + kind);
        }
    }

    /**
     * 构造指令消息。
     *
     * @param playerId 玩家
     * @param tick 帧号
     * @param commands 批次
     * @return 消息
     */
    public static LockstepWireMessage commands(int playerId, int tick, CommandBatch commands) {
        return new LockstepWireMessage(
                LockstepWireFormat.KIND_COMMANDS, playerId, tick, commands, 0L);
    }

    /**
     * 构造校验和消息。
     *
     * @param playerId 玩家
     * @param tick 帧号
     * @param checksum 校验和
     * @return 消息
     */
    public static LockstepWireMessage checksum(int playerId, int tick, long checksum) {
        return new LockstepWireMessage(
                LockstepWireFormat.KIND_CHECKSUM, playerId, tick, null, checksum);
    }

    /**
     * 判断是否为指令帧。
     *
     * @return 若是指令帧返回 {@code true}
     */
    public boolean isCommands() {
        return kind == LockstepWireFormat.KIND_COMMANDS;
    }
}
