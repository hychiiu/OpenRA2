package org.openra2.sim.network;

/**
 * 锁步对账发现校验和不一致。
 *
 * <p>本异常表示明确失败，调用方不得忽略后继续推进。
 */
public final class LockstepDesyncException extends IllegalStateException {

    private final int tick;

    /**
     * 构造异常。
     *
     * @param tick 对账帧号
     * @param message 说明，不得为 {@code null}
     */
    public LockstepDesyncException(int tick, String message) {
        super(message);
        this.tick = tick;
    }

    /**
     * 返回发生不一致的逻辑帧号。
     *
     * @return 帧号
     */
    public int tick() {
        return tick;
    }
}
