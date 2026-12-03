package org.openra2.tools.replay;

/**
 * 输入回放播放器契约。
 *
 * <p>实现把记录中的指令批次依次交给模拟，并在约定帧上比对校验和。黄金帧数据必须是本仓库自有记录。
 */
public interface ReplayPlayer {

    /**
     * 播放整份记录，并在失败时抛出异常。
     *
     * @param record 回放记录，不得为 {@code null}
     * @throws NullPointerException 若 {@code record} 为 {@code null}
     * @throws IllegalStateException 若回放过程中校验和与记录不一致，或模拟无法加载
     */
    void play(ReplayRecord record);
}
