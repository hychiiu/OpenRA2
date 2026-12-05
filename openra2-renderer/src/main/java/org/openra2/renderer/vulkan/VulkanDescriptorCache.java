package org.openra2.renderer.vulkan;

import static org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
import static org.lwjgl.vulkan.VK10.vkAllocateDescriptorSets;
import static org.lwjgl.vulkan.VK10.vkCreateDescriptorPool;
import static org.lwjgl.vulkan.VK10.vkDestroyDescriptorPool;
import static org.lwjgl.vulkan.VK10.vkResetDescriptorPool;
import static org.lwjgl.vulkan.VK10.vkUpdateDescriptorSets;

import java.nio.LongBuffer;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkDescriptorImageInfo;
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo;
import org.lwjgl.vulkan.VkDescriptorPoolSize;
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo;
import org.lwjgl.vulkan.VkWriteDescriptorSet;
import org.openra2.renderer.api.RenderException;

/** 持久化描述符集缓存，按 {@code (atlasView, paletteView)} 图像视图对缓存已更新的描述符集，消除稳态帧中的每帧描述符分配与写入。 */
final class VulkanDescriptorCache implements AutoCloseable {

    private static final int BINDINGS_PER_SET = 2;
    private static final int MAX_SETS = 512;

    private final VulkanDevice device;
    private final long descriptorSetLayout;
    private final long sampler;
    private final long descriptorPool;
    private final Map<DescriptorPair, Long> sets = new LinkedHashMap<>();
    private final Set<VulkanGpuImage> referencedImages = new LinkedHashSet<>();

    /**
     * 创建持久化描述符池与缓存表。
     *
     * @param device Vulkan 设备
     * @param descriptorSetLayout 描述符集布局
     * @param sampler 采样器
     */
    VulkanDescriptorCache(VulkanDevice device, long descriptorSetLayout, long sampler) {
        this.device = Objects.requireNonNull(device, "device");
        this.descriptorSetLayout = descriptorSetLayout;
        this.sampler = sampler;
        this.descriptorPool = createDescriptorPool(device);
    }

    /**
     * 返回绑定 {@code (first, second)} 的描述符集；首次遇到该组合时才向池分配并写入描述符。
     *
     * @param first binding 0 图像（索引图集页）
     * @param second binding 1 图像（常驻调色盘表）
     * @return Vulkan 描述符集句柄
     */
    long getOrAllocate(VulkanGpuImage first, VulkanGpuImage second) {
        DescriptorPair pair = new DescriptorPair(first.view(), second.view());
        Long existing = sets.get(pair);
        if (existing != null) {
            return existing;
        }
        if (sets.size() >= MAX_SETS) {
            throw new RenderException("Vulkan 描述符集缓存已达到上限 " + MAX_SETS + "，请先等待设备空闲并重置缓存");
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer pSet = stack.mallocLong(1);
            VkDescriptorSetAllocateInfo allocateInfo =
                    VkDescriptorSetAllocateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO)
                            .descriptorPool(descriptorPool)
                            .pSetLayouts(stack.longs(descriptorSetLayout));
            VulkanAvailability.check(
                    vkAllocateDescriptorSets(device.logicalDevice(), allocateInfo, pSet),
                    "vkAllocateDescriptorSets");
            long descriptorSet = pSet.get(0);
            VulkanGpuImage[] pairImages = {first, second};
            for (int binding = 0; binding < pairImages.length; binding++) {
                VkDescriptorImageInfo.Buffer info = VkDescriptorImageInfo.calloc(1, stack);
                info.sampler(sampler)
                        .imageView(pairImages[binding].view())
                        .imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
                VkWriteDescriptorSet.Buffer write = VkWriteDescriptorSet.calloc(1, stack);
                write.get(0)
                        .sType(VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                        .dstSet(descriptorSet)
                        .dstBinding(binding)
                        .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                        .descriptorCount(1)
                        .pImageInfo(info);
                vkUpdateDescriptorSets(device.logicalDevice(), write, null);
            }
            sets.put(pair, descriptorSet);
            referencedImages.add(first);
            referencedImages.add(second);
            return descriptorSet;
        }
    }

    /**
     * 检查当前缓存条目中是否引用了已被调用方关闭的图像。
     *
     * @return 若存在已关闭图像返回 {@code true}
     */
    boolean hasClosedImages() {
        for (VulkanGpuImage image : referencedImages) {
            if (image.isClosed()) {
                return true;
            }
        }
        return false;
    }

    /** 重置整个描述符池及缓存索引；调用前必须先确保 GPU 处于空闲状态。 */
    void reset() {
        VulkanAvailability.check(
                vkResetDescriptorPool(device.logicalDevice(), descriptorPool, 0),
                "vkResetDescriptorPool");
        sets.clear();
        referencedImages.clear();
    }

    @Override
    public void close() {
        sets.clear();
        referencedImages.clear();
        vkDestroyDescriptorPool(device.logicalDevice(), descriptorPool, null);
    }

    /**
     * 分配固定容量的持久描述符池。
     *
     * @param device Vulkan 设备
     * @return 描述符池句柄
     */
    private static long createDescriptorPool(VulkanDevice device) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDescriptorPoolSize.Buffer sizes = VkDescriptorPoolSize.calloc(1, stack);
            sizes.get(0)
                    .type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                    .descriptorCount(MAX_SETS * BINDINGS_PER_SET);
            VkDescriptorPoolCreateInfo createInfo =
                    VkDescriptorPoolCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO)
                            .pPoolSizes(sizes)
                            .maxSets(MAX_SETS);
            LongBuffer pPool = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateDescriptorPool(device.logicalDevice(), createInfo, null, pPool),
                    "vkCreateDescriptorPool");
            return pPool.get(0);
        }
    }

    /**
     * 描述符缓存查找键，对应 binding 0 与 binding 1 的图像视图句柄。
     *
     * @param firstView 第一张图像视图句柄
     * @param secondView 第二张图像视图句柄
     */
    private record DescriptorPair(long firstView, long secondView) {}
}
