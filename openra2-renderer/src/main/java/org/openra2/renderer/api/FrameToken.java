package org.openra2.renderer.api;

/**
 * 一帧正在进行中的标记，由 {@link RenderBackend#beginFrame()} 发放，并必须交给对应的 {@link
 * RenderBackend#endFrame(FrameToken)}。
 *
 * @param sequence 单调递增的帧序号，必须非负
 */
public record FrameToken(long sequence) {

    /**
     * 校验帧序号。
     *
     * @throws IllegalArgumentException 若序号为负
     */
    public FrameToken {
        if (sequence < 0L) {
            throw new IllegalArgumentException("帧序号必须非负: " + sequence);
        }
    }
}
