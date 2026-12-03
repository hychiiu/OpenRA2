package org.openra2.renderer.api;

/**
 * GPU 缓冲的不透明句柄。
 *
 * <p>实现由 vulkan 包提供。调用方必须在不再使用时关闭句柄。
 */
public interface GpuBuffer extends AutoCloseable {

    /**
     * 返回缓冲字节数。
     *
     * @return 字节数，恒为正
     */
    long sizeInBytes();

    /**
     * 返回用途。
     *
     * @return 用途，永不为 {@code null}
     */
    BufferUsage usage();

    /** 释放该缓冲占用的 GPU 资源。重复关闭必须是安全的。 */
    @Override
    void close();
}
