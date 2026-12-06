package org.openra2.renderer.api;

import java.nio.ByteBuffer;
import java.util.List;
import org.openra2.core.api.AssetBytes;

/**
 * 图形后端契约。
 *
 * <p>本接口隔离具体的图形 API。Vulkan 实现只能放在 {@code org.openra2.renderer.vulkan}。调用方必须以 {@link #beginFrame()}
 * 与 {@link #endFrame(FrameToken)} 成对管理帧，并在不再使用时关闭后端。上层只通过本接口提交缓冲、图像、管线和绘制，不得直接调用 {@code vk*}。
 */
public interface RenderBackend extends AutoCloseable {

    /**
     * 返回当前画布宽度（像素）。
     *
     * @return 宽度，恒为正
     * @throws IllegalStateException 若后端已经关闭
     */
    int width();

    /**
     * 返回当前画布高度（像素）。
     *
     * @return 高度，恒为正
     * @throws IllegalStateException 若后端已经关闭
     */
    int height();

    /**
     * 判断本后端是否支持渲染后读回颜色附件像素。
     *
     * <p>离屏渲染模式返回 {@code true}；零回读窗口呈现模式返回 {@code false}。
     *
     * @return 若支持像素读回返回 {@code true}
     * @throws IllegalStateException 若后端已经关闭
     */
    boolean supportsReadback();

    /**
     * 返回后端支持的并发飞行帧槽位数量。
     *
     * @return 并发帧槽位数，恒为正（离屏为 1，窗口呈现通常为 2）
     * @throws IllegalStateException 若后端已经关闭
     */
    int maxFramesInFlight();

    /**
     * 等待后端队列中所有已提交的 GPU 工作完成。
     *
     * <p>在释放或重建常驻 GPU 资源之前调用；不得在已开始但未结束的帧内部调用。
     *
     * @throws IllegalStateException 若后端已经关闭，或当前有未结束的帧
     */
    void waitIdle();

    /**
     * 按描述创建一个 GPU 缓冲。
     *
     * @param descriptor 缓冲描述，不得为 {@code null}
     * @return 缓冲句柄，永不为 {@code null}
     * @throws NullPointerException 若 {@code descriptor} 为 {@code null}
     * @throws IllegalStateException 若后端已经关闭，或当前有未结束的帧
     */
    GpuBuffer createBuffer(BufferDescriptor descriptor);

    /**
     * 从 CPU 侧字节写入 GPU 缓冲的指定偏移处。
     *
     * <p>静态缓冲（如顶点、索引缓冲）通常在帧外写入；供当前活跃 {@link FrameToken#frameSlot()} 使用的动态实例环形缓冲可在 {@link
     * #beginFrame()} 之后、{@link #endFrame(FrameToken)} 之前写入。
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
     * 从 {@link ByteBuffer} 的当前可读区间 {@code [position, limit)} 写入 GPU 缓冲的指定偏移处。
     *
     * <p>本方法不会修改 {@code data} 的 position 与 limit；可在帧外写入静态缓冲，或在帧内写入属于当前活跃 {@link
     * FrameToken#frameSlot()} 的动态缓冲。
     *
     * @param buffer 目标缓冲，不得为 {@code null}，且必须由本后端创建
     * @param offset 起始偏移（字节），必须非负
     * @param data 源字节缓冲，不得为 {@code null}
     * @throws NullPointerException 若 {@code buffer} 或 {@code data} 为 {@code null}
     * @throws IllegalArgumentException 若偏移为负，或写入区间超出缓冲大小，或缓冲不属于本后端
     * @throws IllegalStateException 若后端或缓冲已经关闭
     */
    void writeBuffer(GpuBuffer buffer, long offset, ByteBuffer data);

    /**
     * 按描述创建一个 GPU 图像。
     *
     * @param descriptor 图像描述，不得为 {@code null}
     * @return 图像句柄，永不为 {@code null}
     * @throws NullPointerException 若 {@code descriptor} 为 {@code null}
     * @throws IllegalStateException 若后端已经关闭，或当前有未结束的帧
     */
    GpuImage createImage(ImageDescriptor descriptor);

    /**
     * 按描述创建一个图形管线。
     *
     * @param descriptor 管线描述，不得为 {@code null}
     * @return 管线句柄，永不为 {@code null}
     * @throws NullPointerException 若 {@code descriptor} 为 {@code null}
     * @throws IllegalArgumentException 若着色器无法解析
     * @throws IllegalStateException 若后端已经关闭，或当前有未结束的帧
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
     * 把紧密排列的像素写入图像的整幅区域。
     *
     * <p>字节布局由 {@link GpuImage#format()} 决定：{@link ImageFormat#R8_UINT} 为每像素 1 字节；{@link
     * ImageFormat#R8G8_UINT} 为每像素 2 字节（R、G 通道顺序）；{@link ImageFormat#R8G8B8A8_UNORM} 为每像素 4 字节，按
     * R、G、B、A 排列。
     *
     * @param image 目标图像，不得为 {@code null}，且必须由本后端创建
     * @param pixels 像素字节，不得为 {@code null}，长度必须等于格式规定的紧密排列大小
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若长度不匹配，或图像不属于本后端
     * @throws IllegalStateException 若后端或图像已经关闭，或当前有未结束的帧
     */
    void writeImage(GpuImage image, AssetBytes pixels);

    /**
     * 把紧密排列的像素更新到图像的子矩形区域 {@code [offsetX, offsetX + width) × [offsetY, offsetY + height)}
     * 内，区域外像素保持不变。
     *
     * @param image 目标图像，不得为 {@code null}，且必须由本后端创建
     * @param offsetX 目标区域左上角 X 坐标（像素），必须非负
     * @param offsetY 目标区域左上角 Y 坐标（像素），必须非负
     * @param width 目标区域宽度（像素），必须为正
     * @param height 目标区域高度（像素），必须为正
     * @param pixels 像素字节，不得为 {@code null}，长度必须等于格式规定的子区域紧密排列大小
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若子区域越界、尺寸非正、字节长度不匹配或图像不属于本后端
     * @throws IllegalStateException 若后端或图像已经关闭，或当前有未结束的帧
     */
    void writeImageRegion(
            GpuImage image, int offsetX, int offsetY, int width, int height, AssetBytes pixels);

    /**
     * 设置随后 {@link #beginFrame()} 使用的清除色，分量位于 {@code [0, 1]}。
     *
     * @param red 红色
     * @param green 绿色
     * @param blue 蓝色
     * @param alpha 透明度
     * @throws IllegalArgumentException 若任一分量不是位于闭区间内的有限值
     * @throws IllegalStateException 若后端已经关闭
     */
    void setClearColor(float red, float green, float blue, float alpha);

    /**
     * 在当前活动帧内设置像素裁剪矩形 {@code [x, x + width) × [y, y + height)}，对随后的绘制生效。
     *
     * @param x 裁剪矩形左上角 X 坐标（像素），必须非负
     * @param y 裁剪矩形左上角 Y 坐标（像素），必须非负
     * @param width 裁剪宽度（像素），必须为正且不超出当前画布右缘
     * @param height 裁剪高度（像素），必须为正且不超出当前画布下缘
     * @throws IllegalArgumentException 若坐标或尺寸超出画布范围
     * @throws IllegalStateException 若当前没有未结束的帧，或后端已经关闭
     */
    void setScissor(int x, int y, int width, int height);

    /**
     * 把采样图像按列表顺序绑定到描述符集 0 的 binding 0、1、…，对随后的 {@link #drawIndexedInstanced(DrawIndexedCommand)}
     * 生效。
     *
     * @param images 图像列表，不得为 {@code null} 或空，元素不得为 {@code null}，且必须由本后端创建
     * @throws NullPointerException 若列表或其元素为 {@code null}
     * @throws IllegalArgumentException 若列表为空，或图像不属于本后端
     * @throws IllegalStateException 若当前没有未结束的帧，或后端已经关闭
     */
    void bindSampledImages(List<GpuImage> images);

    /**
     * 在成功的 {@link #endFrame(FrameToken)} 之后，读回颜色附件中紧密排列的 {@link ImageFormat#R8G8B8A8_UNORM} 像素。
     *
     * @return 像素字节，永不为 {@code null}，长度为 {@code 宽 × 高 × 4}
     * @throws IllegalStateException 若后端已经关闭、未启用像素读回（见 {@link #supportsReadback()}），或尚未成功结束过一帧
     */
    AssetBytes readColorPixels();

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
