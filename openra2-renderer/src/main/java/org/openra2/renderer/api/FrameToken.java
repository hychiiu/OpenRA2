package org.openra2.renderer.api;

/**
 * 一帧正在进行中的标记，由 {@link RenderBackend#beginFrame()} 发放，并必须交给对应的 {@link
 * RenderBackend#endFrame(FrameToken)}。
 *
 * @param sequence 单调递增的帧序号，必须非负
 * @param frameSlot 当前并发帧槽位下标，必须非负
 */
public record FrameToken(long sequence, int frameSlot) {

    /**
     * 校验帧序号与并发槽位下标。
     *
     * @throws IllegalArgumentException 若序号或槽位下标为负
     */
    public FrameToken {
        if (sequence < 0L) {
            throw new IllegalArgumentException("帧序号必须非负: " + sequence);
        }
        if (frameSlot < 0) {
            throw new IllegalArgumentException("帧槽位下标必须非负: " + frameSlot);
        }
    }

    /**
     * 构造默认使用 0 号帧槽位的帧标记。
     *
     * @param sequence 单调递增的帧序号，必须非负
     * @throws IllegalArgumentException 若序号为负
     */
    public FrameToken(long sequence) {
        this(sequence, 0);
    }
}
