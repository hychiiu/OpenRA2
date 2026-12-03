package org.openra2.sim.network;

import org.openra2.core.api.CommandBatch;

/**
 * 锁步联机会话契约。
 *
 * <p>各方在同一逻辑帧上交换已排序的指令批次，并以校验和对账。实现后置；本接口不规定传输层细节，但要求不得回滚，超时时让整局变慢而不是跳帧。
 */
public interface LockstepSession {

    /**
     * 提交本机在指定帧将要发出的指令批次。
     *
     * @param commands 本机指令批次，不得为 {@code null}
     * @throws NullPointerException 若 {@code commands} 为 {@code null}
     * @throws IllegalArgumentException 若该帧已经提交过，或帧号不合法
     */
    void submitLocal(CommandBatch commands);

    /**
     * 判断指定逻辑帧的全部参与者指令是否已经到齐。
     *
     * @param tick 逻辑帧号，必须非负
     * @return 若已到齐返回 {@code true}
     * @throws IllegalArgumentException 若帧号为负
     */
    boolean isTickReady(int tick);

    /**
     * 返回指定逻辑帧已经到齐的完整指令批次。
     *
     * @param tick 逻辑帧号，必须非负
     * @return 完整批次，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号为负
     * @throws IllegalStateException 若该帧尚未到齐
     */
    CommandBatch commandsFor(int tick);

    /**
     * 返回指定逻辑帧上某远程参与者报告的校验和。
     *
     * @param tick 逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @return 远程校验和
     * @throws IllegalArgumentException 若帧号或玩家标识为负
     * @throws IllegalStateException 若该校验和尚未收到
     */
    long remoteChecksum(int tick, int playerId);
}
