package org.openra2.renderer.api;

import org.openra2.core.api.AssetBytes;

/**
 * 图形后端契约。
 *
 * <p>本接口隔离具体的图形 API。Vulkan 实现只能放在 {@code org.openra2.renderer.vulkan}。调用方必须以 {@link #beginFrame()}
 * 与 {@link #endFrame(FrameToken)} 成对管理帧，并在不再使用时关闭后端。本骨架不提供会谎称已经可以呈现的实现。
 */
public interface RenderBackend extends AutoCloseable {

    /**
     * 按描述创建一个 GPU 缓冲。
     *
     * @param descriptor 缓冲描述，不得为 {@code null}
     * @return 缓冲句柄，永不为 {@code null}
     * @throws NullPointerException 若 {@code descriptor} 为 {@code null}
     * @throws IllegalStateException 若后端已经关闭
     */
    GpuBuffer createBuffer(BufferDescriptor descriptor);

    /**
     * 从 CPU 侧字节写入 GPU 缓冲的指定偏移处。
     *
     * @param buffer 目标缓冲，不得为 {@code null}，且必须由本后端创建
     * @param offset 起始偏移（字节），必须非负
     * @param data 源数据，不得为 {@code null}
     * @throws NullPointerException 若 {@code buffer} 或 {@code data} 为 {@code null}
     * @throws IllegalArgumentException 若偏移为负，或写入区间超出缓冲大小，或缓冲不属于本后端
     * @throws IllegalStateException 若后端或缓冲已经关闭
     */
    void writeBuffer(GpuBuffer buffer, long offset, AssetBytes data);

    /**
     * 按描述创建一个 GPU 图像。
     *
     * @param descriptor 图像描述，不得为 {@code null}
     * @return 图像句柄，永不为 {@code null}
     * @throws NullPointerException 若 {@code descriptor} 为 {@code null}
     * @throws IllegalStateException 若后端已经关闭
     */
    GpuImage createImage(ImageDescriptor descriptor);

    /**
     * 按描述创建一个图形管线。
     *
     * @param descriptor 管线描述，不得为 {@code null}
     * @return 管线句柄，永不为 {@code null}
     * @throws NullPointerException 若 {@code descriptor} 为 {@code null}
     * @throws IllegalArgumentException 若着色器无法解析
     * @throws IllegalStateException 若后端已经关闭
     */
    GpuPipeline createPipeline(PipelineDescriptor descriptor);

    /**
     * 开始一帧，并返回必须交给 {@link #endFrame(FrameToken)} 的标记。
     *
     * @return 帧标记，永不为 {@code null}
     * @throws IllegalStateException 若后端已经关闭，或上一帧尚未结束
     */
    FrameToken beginFrame();

    /**
     * 在当前帧中提交一次索引化实例绘制。
     *
     * @param command 绘制命令，不得为 {@code null}
     * @throws NullPointerException 若 {@code command} 为 {@code null}
     * @throws IllegalStateException 若当前没有未结束的帧，或后端已经关闭
     * @throws IllegalArgumentException 若命令中的句柄不属于本后端
     */
    void drawIndexedInstanced(DrawIndexedCommand command);

    /**
     * 结束由 {@code token} 标识的帧并提交呈现。
     *
     * @param token 由本次 {@link #beginFrame()} 返回的标记，不得为 {@code null}
     * @throws NullPointerException 若 {@code token} 为 {@code null}
     * @throws IllegalArgumentException 若标记与当前帧不匹配
     * @throws IllegalStateException 若当前没有未结束的帧，或后端已经关闭
     */
    void endFrame(FrameToken token);

    /**
     * 在可调整大小的表面上更新交换链尺寸。
     *
     * @param width 新的宽度，必须为正
     * @param height 新的高度，必须为正
     * @throws IllegalArgumentException 若任一尺寸不是正数
     * @throws IllegalStateException 若后端已经关闭，或当前有未结束的帧
     */
    void resize(int width, int height);

    /**
     * 判断本后端是否已经关闭。
     *
     * @return 若已关闭返回 {@code true}
     */
    boolean isClosed();

    /**
     * 释放后端及其仍持有的 GPU 资源。重复关闭必须是安全的。
     *
     * @throws IllegalStateException 若当前有未结束的帧
     */
    @Override
    void close();
}
