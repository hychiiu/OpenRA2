package org.openra2.sim.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;

/**
 * 进程内锁步总线：把多个 {@link InProcessLockstepSession} 连到同一组邮箱。
 *
 * <p>这不是互联网传输栈。各方提交的指令和校验和立即对其他会话可见，用于用两个独立 {@code Simulation} 验收锁步对账。超时策略见 {@link
 * InProcessLockstepSession}：指令未到齐时绝不推进；调用 {@link #end(LockstepEndReason)} 可按文档化规则结束等待。
 */
public final class InProcessLockstepHub {

    private final int[] playerIds;
    private final List<FrameSlot> frames = new ArrayList<>();
    private LockstepEndReason endReason = LockstepEndReason.OPEN;

    /**
     * 为指定参与者构造总线。
     *
     * @param playerIds 参与者标识，至少两名，不得重复，必须非负
     * @throws NullPointerException 若数组为 {@code null}
     * @throws IllegalArgumentException 若人数不足、标识为负或存在重复
     */
    public InProcessLockstepHub(int[] playerIds) {
        Objects.requireNonNull(playerIds, "playerIds");
        if (playerIds.length < 2) {
            throw new IllegalArgumentException("锁步至少需要两名参与者");
        }
        this.playerIds = new int[playerIds.length];
        for (int i = 0; i < playerIds.length; i++) {
            int playerId = playerIds[i];
            if (playerId < 0) {
                throw new IllegalArgumentException("玩家标识必须非负: " + playerId);
            }
            for (int j = 0; j < i; j++) {
                if (this.playerIds[j] == playerId) {
                    throw new IllegalArgumentException("玩家标识重复: " + playerId);
                }
            }
            this.playerIds[i] = playerId;
        }
    }

    /**
     * 为指定玩家打开一个会话端点。
     *
     * @param playerId 玩家标识，必须是构造时声明的参与者
     * @return 会话，永不为 {@code null}
     * @throws IllegalArgumentException 若玩家不是本局参与者
     */
    public InProcessLockstepSession session(int playerId) {
        indexOf(playerId);
        return new InProcessLockstepSession(this, playerId);
    }

    /**
     * 返回参与者数量。
     *
     * @return 数量
     */
    public int participantCount() {
        return playerIds.length;
    }

    /**
     * 返回当前结束原因；进行中为 {@link LockstepEndReason#OPEN}。
     *
     * @return 原因，永不为 {@code null}
     */
    public LockstepEndReason endReason() {
        return endReason;
    }

    /**
     * 按文档化规则结束会话。进行中的帧如果尚未到齐，将保持未就绪，不会被推进。
     *
     * @param reason 结束原因，不得为 {@link LockstepEndReason#OPEN}
     * @throws NullPointerException 若 {@code reason} 为 {@code null}
     * @throws IllegalArgumentException 若原因为 {@link LockstepEndReason#OPEN}
     * @throws IllegalStateException 若会话已经结束
     */
    public void end(LockstepEndReason reason) {
        Objects.requireNonNull(reason, "reason");
        if (reason == LockstepEndReason.OPEN) {
            throw new IllegalArgumentException("不能用 OPEN 结束会话");
        }
        ensureOpen();
        this.endReason = reason;
    }

    /**
     * 提交一名玩家在指定帧的指令批次。
     *
     * @param playerId 玩家
     * @param commands 批次
     */
    void submit(int playerId, CommandBatch commands) {
        ensureOpen();
        int index = indexOf(playerId);
        int tick = commands.tick();
        FrameSlot slot = slot(tick);
        if (slot.batches[index] != null) {
            throw new IllegalArgumentException("玩家 " + playerId + " 已经提交过第 " + tick + " 帧");
        }
        slot.batches[index] = commands;
        if (allBatchesPresent(slot)) {
            slot.merged = merge(tick, slot.batches);
        }
    }

    /**
     * 判断指定帧的全部指令是否到齐。
     *
     * @param tick 帧号
     * @return 若到齐返回 {@code true}
     */
    boolean ready(int tick) {
        checkTick(tick);
        if (tick >= frames.size()) {
            return false;
        }
        FrameSlot slot = frames.get(tick);
        return slot != null && allBatchesPresent(slot);
    }

    /**
     * 返回已经合并的完整批次。
     *
     * @param tick 帧号
     * @return 批次
     */
    CommandBatch commandsFor(int tick) {
        if (!ready(tick)) {
            throw new IllegalStateException("第 " + tick + " 帧的指令尚未到齐");
        }
        return frames.get(tick).merged;
    }

    /**
     * 记录一名玩家在指定快照帧上的校验和，并在全部到齐时对账。
     *
     * @param playerId 玩家
     * @param tick 快照帧号
     * @param checksum 校验和
     */
    void reportChecksum(int playerId, int tick, long checksum) {
        ensureOpen();
        int index = indexOf(playerId);
        checkTick(tick);
        FrameSlot slot = slot(tick);
        if (slot.hasChecksum[index]) {
            throw new IllegalArgumentException("玩家 " + playerId + " 已经报告过第 " + tick + " 帧的校验和");
        }
        slot.hasChecksum[index] = true;
        slot.checksums[index] = checksum;
        if (allChecksumsPresent(slot)) {
            long first = slot.checksums[0];
            for (int i = 1; i < slot.checksums.length; i++) {
                if (slot.checksums[i] != first) {
                    endReason = LockstepEndReason.DESYNC;
                    throw new LockstepDesyncException(
                            tick,
                            "锁步校验和不一致: tick="
                                    + tick
                                    + " first="
                                    + Long.toUnsignedString(first, 16)
                                    + " other="
                                    + Long.toUnsignedString(slot.checksums[i], 16));
                }
            }
        }
    }

    /**
     * 返回已经收到的远程校验和。
     *
     * @param tick 帧号
     * @param playerId 玩家
     * @return 校验和
     */
    long checksum(int tick, int playerId) {
        int index = indexOf(playerId);
        checkTick(tick);
        if (tick >= frames.size()) {
            throw new IllegalStateException("尚未收到玩家 " + playerId + " 在第 " + tick + " 帧的校验和");
        }
        FrameSlot slot = frames.get(tick);
        if (slot == null || !slot.hasChecksum[index]) {
            throw new IllegalStateException("尚未收到玩家 " + playerId + " 在第 " + tick + " 帧的校验和");
        }
        return slot.checksums[index];
    }

    /**
     * 会话仍在进行时才允许提交。
     *
     * @throws IllegalStateException 若已经结束
     */
    void ensureOpen() {
        if (endReason != LockstepEndReason.OPEN) {
            throw new IllegalStateException("锁步会话已经结束: " + endReason);
        }
    }

    /**
     * 查找参与者下标。
     *
     * @param playerId 玩家
     * @return 下标
     */
    private int indexOf(int playerId) {
        for (int i = 0; i < playerIds.length; i++) {
            if (playerIds[i] == playerId) {
                return i;
            }
        }
        throw new IllegalArgumentException("玩家不是本局参与者: " + playerId);
    }

    /**
     * 校验帧号。
     *
     * @param tick 帧号
     */
    private static void checkTick(int tick) {
        if (tick < 0) {
            throw new IllegalArgumentException("逻辑帧号必须非负: " + tick);
        }
    }

    /**
     * 取或创建指定帧的槽位。
     *
     * @param tick 帧号
     * @return 槽位
     */
    private FrameSlot slot(int tick) {
        checkTick(tick);
        while (frames.size() <= tick) {
            frames.add(null);
        }
        FrameSlot slot = frames.get(tick);
        if (slot == null) {
            slot = new FrameSlot(playerIds.length);
            frames.set(tick, slot);
        }
        return slot;
    }

    /**
     * 判断指令是否到齐。
     *
     * @param slot 槽位
     * @return 若到齐返回 {@code true}
     */
    private static boolean allBatchesPresent(FrameSlot slot) {
        for (int i = 0; i < slot.batches.length; i++) {
            if (slot.batches[i] == null) {
                return false;
            }
        }
        return true;
    }

    /**
     * 判断校验和是否到齐。
     *
     * @param slot 槽位
     * @return 若到齐返回 {@code true}
     */
    private static boolean allChecksumsPresent(FrameSlot slot) {
        for (int i = 0; i < slot.hasChecksum.length; i++) {
            if (!slot.hasChecksum[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 按确定性顺序合并各玩家批次。
     *
     * @param tick 帧号
     * @param batches 各玩家批次
     * @return 合并后的批次
     */
    private static CommandBatch merge(int tick, CommandBatch[] batches) {
        List<Command> commands = new ArrayList<>();
        for (int i = 0; i < batches.length; i++) {
            CommandBatch batch = batches[i];
            if (batch.tick() != tick) {
                throw new IllegalArgumentException(
                        "提交的批次帧号 " + batch.tick() + " 与目标帧 " + tick + " 不一致");
            }
            commands.addAll(batch.commands());
        }
        return new CommandBatch(tick, commands);
    }

    /** 一帧的指令与校验和槽位。 */
    private static final class FrameSlot {
        private final CommandBatch[] batches;
        private final long[] checksums;
        private final boolean[] hasChecksum;
        private CommandBatch merged;

        /**
         * 构造空槽位。
         *
         * @param participants 参与者数量
         */
        private FrameSlot(int participants) {
            this.batches = new CommandBatch[participants];
            this.checksums = new long[participants];
            this.hasChecksum = new boolean[participants];
        }
    }
}
