package org.openra2.renderer.api;

/**
 * GPU 图像的不透明句柄。
 *
 * <p>实现由 vulkan 包提供。调用方必须在不再使用时关闭句柄。
 */
public interface GpuImage extends AutoCloseable {

    /**
     * 返回宽度（像素）。
     *
     * @return 宽度，恒为正
     */
    int width();

    /**
     * 返回高度（像素）。
     *
     * @return 高度，恒为正
     */
    int height();

    /**
     * 返回像素格式。
     *
     * @return 格式，永不为 {@code null}
     */
    ImageFormat format();

    /** 释放该图像占用的 GPU 资源。重复关闭必须是安全的。 */
    @Override
    void close();
}
