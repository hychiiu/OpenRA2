package org.openra2.renderer.vulkan;

import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.vkCreateFramebuffer;
import static org.lwjgl.vulkan.VK10.vkDestroyFence;
import static org.lwjgl.vulkan.VK10.vkDestroyFramebuffer;
import static org.lwjgl.vulkan.VK10.vkFreeCommandBuffers;

import java.nio.LongBuffer;
import java.util.Objects;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkFramebufferCreateInfo;

/** 单个并发飞行帧槽位所持有的命令缓冲、同步原语与独立颜色/深度目标。 */
final class VulkanFrameSlot implements AutoCloseable {

    private final VulkanDevice device;
    private final VkCommandBuffer commandBuffer;
    private final long inFlightFence;
    private final long imageAvailableSemaphore;
    private VulkanGpuImage colorTarget;
    private VulkanGpuImage depthTarget;
    private long framebuffer;

    /**
     * 分配一个帧槽位及其颜色、深度附件和帧缓冲。
     *
     * @param device Vulkan 设备
     * @param width 画布宽度
     * @param height 画布高度
     * @param renderPass 渲染通道
     * @param depthFormat 深度附件 Vulkan 格式
     * @param withSurface 是否启用窗口表面信号量
     */
    VulkanFrameSlot(
            VulkanDevice device,
            int width,
            int height,
            long renderPass,
            int depthFormat,
            boolean withSurface) {
        this.device = Objects.requireNonNull(device, "device");
        this.commandBuffer = device.allocatePrimaryCommandBuffer();
        long fence = 0L;
        long semaphore = 0L;
        try {
            fence = device.createFence(true);
            semaphore = withSurface ? device.createSemaphore() : 0L;
            this.inFlightFence = fence;
            this.imageAvailableSemaphore = semaphore;
            recreateTargets(width, height, renderPass, depthFormat);
        } catch (RuntimeException exception) {
            destroyTargets();
            if (semaphore != 0L) {
                device.destroySemaphore(semaphore);
            }
            if (fence != 0L) {
                vkDestroyFence(device.logicalDevice(), fence, null);
            }
            vkFreeCommandBuffers(device.logicalDevice(), device.commandPool(), commandBuffer);
            throw exception;
        }
    }

    /**
     * 返回本槽位专用的主命令缓冲。
     *
     * @return 命令缓冲
     */
    VkCommandBuffer commandBuffer() {
        return commandBuffer;
    }

    /**
     * 返回本槽位的 GPU 完成围栏句柄。
     *
     * @return 围栏句柄
     */
    long inFlightFence() {
        return inFlightFence;
    }

    /**
     * 返回交换链图像就绪信号量；无窗口表面时为 0。
     *
     * @return 信号量句柄
     */
    long imageAvailableSemaphore() {
        return imageAvailableSemaphore;
    }

    /**
     * 返回本槽位的离屏颜色附件。
     *
     * @return 颜色附件图像
     */
    VulkanGpuImage colorTarget() {
        return colorTarget;
    }

    /**
     * 返回绑定到当前颜色与深度附件的帧缓冲句柄。
     *
     * @return 帧缓冲句柄
     */
    long framebuffer() {
        return framebuffer;
    }

    /**
     * 释放旧颜色/深度目标并按新尺寸重新分配附件与帧缓冲。
     *
     * @param width 宽度
     * @param height 高度
     * @param renderPass 渲染通道
     * @param depthFormat 深度附件格式
     */
    void recreateTargets(int width, int height, long renderPass, int depthFormat) {
        destroyTargets();
        this.colorTarget = VulkanGpuImage.allocateColorTarget(device, width, height);
        this.depthTarget = VulkanGpuImage.allocateDepthTarget(device, width, height, depthFormat);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkFramebufferCreateInfo createInfo =
                    VkFramebufferCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                            .renderPass(renderPass)
                            .pAttachments(stack.longs(colorTarget.view(), depthTarget.view()))
                            .width(width)
                            .height(height)
                            .layers(1);
            LongBuffer pFramebuffer = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateFramebuffer(device.logicalDevice(), createInfo, null, pFramebuffer),
                    "vkCreateFramebuffer");
            this.framebuffer = pFramebuffer.get(0);
        }
    }

    /** 销毁当前颜色/深度附件和帧缓冲。 */
    void destroyTargets() {
        if (framebuffer != 0L) {
            vkDestroyFramebuffer(device.logicalDevice(), framebuffer, null);
            framebuffer = 0L;
        }
        if (depthTarget != null) {
            depthTarget.close();
            depthTarget = null;
        }
        if (colorTarget != null) {
            colorTarget.close();
            colorTarget = null;
        }
    }

    @Override
    public void close() {
        destroyTargets();
        device.destroySemaphore(imageAvailableSemaphore);
        if (inFlightFence != 0L) {
            vkDestroyFence(device.logicalDevice(), inFlightFence, null);
        }
        vkFreeCommandBuffers(device.logicalDevice(), device.commandPool(), commandBuffer);
    }
}
