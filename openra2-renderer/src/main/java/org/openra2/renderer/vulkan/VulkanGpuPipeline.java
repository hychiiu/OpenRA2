package org.openra2.renderer.vulkan;

import static org.lwjgl.vulkan.VK10.vkDestroyPipeline;

import org.openra2.renderer.api.GpuPipeline;

/** 已创建的图形管线句柄。 */
final class VulkanGpuPipeline implements GpuPipeline {

    private final VulkanDevice device;
    private final long handle;
    private final String name;
    private boolean closed;

    /**
     * 保存管线句柄。
     *
     * @param device 设备，不得为 {@code null}
     * @param handle 管线句柄
     * @param name 逻辑名，不得为 {@code null}
     */
    VulkanGpuPipeline(VulkanDevice device, long handle, String name) {
        this.device = device;
        this.handle = handle;
        this.name = name;
    }

    /**
     * 返回管线句柄。
     *
     * @return 句柄
     */
    long handle() {
        ensureOpen();
        return handle;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        vkDestroyPipeline(device.logicalDevice(), handle, null);
        closed = true;
    }

    /**
     * 判断是否已关闭。
     *
     * @return 若已关闭返回 {@code true}
     */
    boolean isClosed() {
        return closed;
    }

    /** 关闭后拒绝再使用。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("GPU 管线已经关闭");
        }
    }
}
