package org.openra2.renderer.api;

/**
 * GPU 图形管线的不透明句柄。
 *
 * <p>实现由 vulkan 包提供。调用方必须在不再使用时关闭句柄。
 */
public interface GpuPipeline extends AutoCloseable {

    /**
     * 返回管线逻辑名。
     *
     * @return 逻辑名，永不为 {@code null}
     */
    String name();

    /** 释放该管线占用的 GPU 资源。重复关闭必须是安全的。 */
    @Override
    void close();
}
