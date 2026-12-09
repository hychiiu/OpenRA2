package org.openra2.renderer.vulkan;

import static org.lwjgl.vulkan.KHRSurface.VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
import static org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_FIFO_KHR;
import static org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_MAILBOX_KHR;
import static org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR;
import static org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR;
import static org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_SUBOPTIMAL_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkAcquireNextImageKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkCreateSwapchainKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkDestroySwapchainKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkGetSwapchainImagesKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkQueuePresentKHR;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_LOAD_OP_CLEAR;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_STORE_OP_STORE;
import static org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_DST_COLOR;
import static org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE;
import static org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_SRC_ALPHA;
import static org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ZERO;
import static org.lwjgl.vulkan.VK10.VK_BLEND_OP_ADD;
import static org.lwjgl.vulkan.VK10.VK_BORDER_COLOR_INT_TRANSPARENT_BLACK;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_A_BIT;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_B_BIT;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_G_BIT;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_R_BIT;
import static org.lwjgl.vulkan.VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
import static org.lwjgl.vulkan.VK10.VK_COMPARE_OP_ALWAYS;
import static org.lwjgl.vulkan.VK10.VK_COMPARE_OP_LESS_OR_EQUAL;
import static org.lwjgl.vulkan.VK10.VK_COMPONENT_SWIZZLE_IDENTITY;
import static org.lwjgl.vulkan.VK10.VK_CULL_MODE_NONE;
import static org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
import static org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_SCISSOR;
import static org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_VIEWPORT;
import static org.lwjgl.vulkan.VK10.VK_FILTER_NEAREST;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_B8G8R8A8_UNORM;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32B32A32_SFLOAT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32_SFLOAT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_R32_UINT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_UNORM;
import static org.lwjgl.vulkan.VK10.VK_FRONT_FACE_COUNTER_CLOCKWISE;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_COLOR_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_UNDEFINED;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_VIEW_TYPE_2D;
import static org.lwjgl.vulkan.VK10.VK_INDEX_TYPE_UINT16;
import static org.lwjgl.vulkan.VK10.VK_LOGIC_OP_COPY;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_BIND_POINT_GRAPHICS;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_TRANSFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_FILL;
import static org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
import static org.lwjgl.vulkan.VK10.VK_QUEUE_FAMILY_IGNORED;
import static org.lwjgl.vulkan.VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
import static org.lwjgl.vulkan.VK10.VK_SAMPLER_MIPMAP_MODE_NEAREST;
import static org.lwjgl.vulkan.VK10.VK_SAMPLE_COUNT_1_BIT;
import static org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_FRAGMENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_VERTEX_BIT;
import static org.lwjgl.vulkan.VK10.VK_SHARING_MODE_EXCLUSIVE;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_SUBMIT_INFO;
import static org.lwjgl.vulkan.VK10.VK_SUBPASS_CONTENTS_INLINE;
import static org.lwjgl.vulkan.VK10.VK_SUBPASS_EXTERNAL;
import static org.lwjgl.vulkan.VK10.VK_VERTEX_INPUT_RATE_INSTANCE;
import static org.lwjgl.vulkan.VK10.VK_VERTEX_INPUT_RATE_VERTEX;
import static org.lwjgl.vulkan.VK10.vkBeginCommandBuffer;
import static org.lwjgl.vulkan.VK10.vkCmdBeginRenderPass;
import static org.lwjgl.vulkan.VK10.vkCmdBindDescriptorSets;
import static org.lwjgl.vulkan.VK10.vkCmdBindIndexBuffer;
import static org.lwjgl.vulkan.VK10.vkCmdBindPipeline;
import static org.lwjgl.vulkan.VK10.vkCmdBindVertexBuffers;
import static org.lwjgl.vulkan.VK10.vkCmdBlitImage;
import static org.lwjgl.vulkan.VK10.vkCmdCopyBufferToImage;
import static org.lwjgl.vulkan.VK10.vkCmdCopyImageToBuffer;
import static org.lwjgl.vulkan.VK10.vkCmdDrawIndexed;
import static org.lwjgl.vulkan.VK10.vkCmdEndRenderPass;
import static org.lwjgl.vulkan.VK10.vkCmdPipelineBarrier;
import static org.lwjgl.vulkan.VK10.vkCmdPushConstants;
import static org.lwjgl.vulkan.VK10.vkCmdSetScissor;
import static org.lwjgl.vulkan.VK10.vkCmdSetViewport;
import static org.lwjgl.vulkan.VK10.vkCreateDescriptorSetLayout;
import static org.lwjgl.vulkan.VK10.vkCreateGraphicsPipelines;
import static org.lwjgl.vulkan.VK10.vkCreateImageView;
import static org.lwjgl.vulkan.VK10.vkCreatePipelineLayout;
import static org.lwjgl.vulkan.VK10.vkCreateRenderPass;
import static org.lwjgl.vulkan.VK10.vkCreateSampler;
import static org.lwjgl.vulkan.VK10.vkCreateShaderModule;
import static org.lwjgl.vulkan.VK10.vkDestroyDescriptorSetLayout;
import static org.lwjgl.vulkan.VK10.vkDestroyFence;
import static org.lwjgl.vulkan.VK10.vkDestroyImageView;
import static org.lwjgl.vulkan.VK10.vkDestroyPipelineLayout;
import static org.lwjgl.vulkan.VK10.vkDestroyRenderPass;
import static org.lwjgl.vulkan.VK10.vkDestroySampler;
import static org.lwjgl.vulkan.VK10.vkDestroyShaderModule;
import static org.lwjgl.vulkan.VK10.vkEndCommandBuffer;
import static org.lwjgl.vulkan.VK10.vkFreeCommandBuffers;
import static org.lwjgl.vulkan.VK10.vkQueueSubmit;
import static org.lwjgl.vulkan.VK10.vkResetCommandBuffer;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkAttachmentDescription;
import org.lwjgl.vulkan.VkAttachmentReference;
import org.lwjgl.vulkan.VkBufferImageCopy;
import org.lwjgl.vulkan.VkClearValue;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkCommandBufferBeginInfo;
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding;
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo;
import org.lwjgl.vulkan.VkExtent2D;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkImageBlit;
import org.lwjgl.vulkan.VkImageMemoryBarrier;
import org.lwjgl.vulkan.VkImageViewCreateInfo;
import org.lwjgl.vulkan.VkOffset3D;
import org.lwjgl.vulkan.VkPipelineColorBlendAttachmentState;
import org.lwjgl.vulkan.VkPipelineColorBlendStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDepthStencilStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineInputAssemblyStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPipelineMultisampleStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineRasterizationStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo;
import org.lwjgl.vulkan.VkPipelineVertexInputStateCreateInfo;
import org.lwjgl.vulkan.VkPipelineViewportStateCreateInfo;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkPushConstantRange;
import org.lwjgl.vulkan.VkRect2D;
import org.lwjgl.vulkan.VkRenderPassBeginInfo;
import org.lwjgl.vulkan.VkRenderPassCreateInfo;
import org.lwjgl.vulkan.VkSamplerCreateInfo;
import org.lwjgl.vulkan.VkShaderModuleCreateInfo;
import org.lwjgl.vulkan.VkSubmitInfo;
import org.lwjgl.vulkan.VkSubpassDependency;
import org.lwjgl.vulkan.VkSubpassDescription;
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR;
import org.lwjgl.vulkan.VkSurfaceFormatKHR;
import org.lwjgl.vulkan.VkSwapchainCreateInfoKHR;
import org.lwjgl.vulkan.VkVertexInputAttributeDescription;
import org.lwjgl.vulkan.VkVertexInputBindingDescription;
import org.lwjgl.vulkan.VkViewport;
import org.openra2.core.api.AssetBytes;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.BufferDescriptor;
import org.openra2.renderer.api.BufferUsage;
import org.openra2.renderer.api.DrawIndexedCommand;
import org.openra2.renderer.api.FrameToken;
import org.openra2.renderer.api.GpuBuffer;
import org.openra2.renderer.api.GpuImage;
import org.openra2.renderer.api.GpuPipeline;
import org.openra2.renderer.api.ImageDescriptor;
import org.openra2.renderer.api.PipelineDescriptor;
import org.openra2.renderer.api.RenderBackend;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.scene.SpriteInstance;

/**
 * Vulkan 图形后端：严格隔离「离屏回读模式」与「零回读双帧并行窗口呈现模式」，并通过持久描述符缓存与可复用传输暂存区消除稳态帧中的每帧资源重建开销。
 *
 * <p>上层只能通过 {@link RenderBackend} 使用本类。本类型不是线程安全的，由客户端主线程持有。
 */
public final class VulkanRenderBackend implements RenderBackend {

    private static final int SAMPLED_BINDING_COUNT = 2;
    private static final int MAX_WINDOW_FRAMES_IN_FLIGHT = 2;
    private static final long INITIAL_UPLOAD_STAGING_BYTES = 64L * 1024L;
    private static final long INSTANCE_STRIDE = SpriteInstance.strideInBytes();

    private final VulkanDevice device;
    private final boolean readbackEnabled;
    private final long renderPass;
    private final long sampler;
    private final long descriptorSetLayout;
    private final long pipelineLayout;
    private final VulkanDescriptorCache descriptorCache;
    private final VulkanFrameSlot[] frameSlots;
    private final VkCommandBuffer transferCommandBuffer;
    private final long transferFence;
    private final List<AutoCloseable> owned = new ArrayList<>();
    private final Set<VulkanGpuBuffer> knownBuffers = new LinkedHashSet<>();
    private final Set<VulkanGpuImage> knownImages = new LinkedHashSet<>();
    private final Set<VulkanGpuPipeline> knownPipelines = new LinkedHashSet<>();

    private int width;
    private int height;
    private float clearRed;
    private float clearGreen;
    private float clearBlue;
    private float clearAlpha = 1.0f;
    private VulkanGpuBuffer readbackBuffer;
    private VulkanGpuBuffer uploadStagingBuffer;
    private boolean colorReady;
    private FrameToken currentFrame;
    private VulkanFrameSlot activeSlot;
    private long nextFrameSequence;
    private long boundDescriptorSet;
    private boolean closed;

    private long swapchain;
    private int swapchainFormat = VK_FORMAT_B8G8R8A8_UNORM;
    private int swapchainWidth;
    private int swapchainHeight;
    private long[] swapchainImages = new long[0];
    private long[] swapchainViews = new long[0];
    private int[] swapchainLayouts = new int[0];
    private long[] swapchainRenderFinishedSemaphores = new long[0];
    private long[] swapchainImagesInFlight = new long[0];
    private int currentSwapchainImage;

    /**
     * 创建固定尺寸的离屏回读后端（单槽位同步提交，支持 {@link #readColorPixels()}）。
     *
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @return 后端，永不为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数
     * @throws RenderException 若无法初始化设备或附件
     */
    public static VulkanRenderBackend createOffscreen(int width, int height) {
        requirePositiveSize(width, height);
        VulkanDevice created = VulkanDevice.createOffscreen();
        try {
            return new VulkanRenderBackend(created, width, height, true, 1);
        } catch (RuntimeException exception) {
            created.close();
            throw exception;
        }
    }

    /**
     * 为已经创建的、使用 {@code GLFW_NO_API} 的窗口创建零回读双帧并行可呈现后端。
     *
     * @param window GLFW 窗口句柄，必须非 0
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @return 后端，永不为 {@code null}
     * @throws IllegalArgumentException 若窗口句柄为空或尺寸不是正数
     * @throws RenderException 若无法创建表面、设备或交换链
     */
    public static VulkanRenderBackend createForGlfwWindow(long window, int width, int height) {
        if (window == 0L) {
            throw new IllegalArgumentException("GLFW 窗口句柄不能为空");
        }
        requirePositiveSize(width, height);
        VulkanDevice created = VulkanDevice.createForGlfwWindow(window);
        try {
            return new VulkanRenderBackend(
                    created, width, height, false, MAX_WINDOW_FRAMES_IN_FLIGHT);
        } catch (RuntimeException exception) {
            created.close();
            throw exception;
        }
    }

    /**
     * 完成渲染通道、并发帧槽位、描述符缓存和传输工具的初始化。
     *
     * @param device 已初始化的设备
     * @param width 宽度
     * @param height 高度
     * @param readbackEnabled 是否启用颜色回读
     * @param slotCount 并发帧槽位数
     */
    private VulkanRenderBackend(
            VulkanDevice device, int width, int height, boolean readbackEnabled, int slotCount) {
        this.device = device;
        this.width = width;
        this.height = height;
        this.readbackEnabled = readbackEnabled;
        this.renderPass = createRenderPass();
        this.sampler = createSampler();
        this.descriptorSetLayout = createDescriptorSetLayout();
        this.pipelineLayout = createPipelineLayout();
        this.descriptorCache = new VulkanDescriptorCache(device, descriptorSetLayout, sampler);
        this.transferCommandBuffer = device.allocatePrimaryCommandBuffer();
        this.transferFence = device.createFence(false);
        this.frameSlots = new VulkanFrameSlot[slotCount];
        boolean surface = device.hasSurface();
        for (int i = 0; i < slotCount; i++) {
            this.frameSlots[i] =
                    new VulkanFrameSlot(
                            device, width, height, renderPass, device.depthFormat(), surface);
        }
        if (readbackEnabled) {
            createReadbackBuffer();
        }
        if (surface) {
            createSwapchain();
        }
    }

    @Override
    public int width() {
        ensureOpen();
        return width;
    }

    @Override
    public int height() {
        ensureOpen();
        return height;
    }

    @Override
    public boolean supportsReadback() {
        ensureOpen();
        return readbackEnabled;
    }

    @Override
    public int maxFramesInFlight() {
        ensureOpen();
        return frameSlots.length;
    }

    @Override
    public void waitIdle() {
        ensureOpen();
        ensureNoFrame("等待设备空闲");
        device.waitIdle();
        pruneClosedResources();
    }

    /**
     * 返回正在使用的物理设备名称，便于诊断。
     *
     * @return 设备名，永不为 {@code null}
     * @throws IllegalStateException 若后端已经关闭
     */
    public String deviceName() {
        ensureOpen();
        return device.deviceName();
    }

    @Override
    public GpuBuffer createBuffer(BufferDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        ensureOpen();
        ensureNoFrame("创建缓冲");
        pruneIfStale();
        VulkanGpuBuffer buffer =
                VulkanGpuBuffer.allocate(
                        device, descriptor.sizeInBytes(), descriptor.usage(), false);
        owned.add(buffer);
        knownBuffers.add(buffer);
        return buffer;
    }

    @Override
    public void writeBuffer(GpuBuffer buffer, long offset, AssetBytes data) {
        Objects.requireNonNull(buffer, "buffer");
        Objects.requireNonNull(data, "data");
        ensureOpen();
        VulkanGpuBuffer vulkanBuffer = requireBuffer(buffer);
        if (offset < 0L || offset > vulkanBuffer.sizeInBytes() - data.size()) {
            throw new IllegalArgumentException(
                    "写入区间超出缓冲: offset="
                            + offset
                            + ", size="
                            + data.size()
                            + ", buffer="
                            + vulkanBuffer.sizeInBytes());
        }
        vulkanBuffer.write(offset, data.toByteArray());
    }

    @Override
    public void writeBuffer(GpuBuffer buffer, long offset, ByteBuffer data) {
        Objects.requireNonNull(buffer, "buffer");
        Objects.requireNonNull(data, "data");
        ensureOpen();
        VulkanGpuBuffer vulkanBuffer = requireBuffer(buffer);
        vulkanBuffer.write(offset, data);
    }

    @Override
    public GpuImage createImage(ImageDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        ensureOpen();
        ensureNoFrame("创建图像");
        if (descriptor.mipLevels() != 1) {
            throw new RenderException("本阶段只支持单层 mip 图像，实际为 " + descriptor.mipLevels());
        }
        pruneIfStale();
        VulkanGpuImage image =
                VulkanGpuImage.allocateSampled(
                        device, descriptor.width(), descriptor.height(), descriptor.format());
        owned.add(image);
        knownImages.add(image);
        return image;
    }

    @Override
    public void writeImage(GpuImage image, AssetBytes pixels) {
        Objects.requireNonNull(image, "image");
        Objects.requireNonNull(pixels, "pixels");
        writeImageRegion(image, 0, 0, image.width(), image.height(), pixels);
    }

    @Override
    public void writeImageRegion(
            GpuImage image,
            int offsetX,
            int offsetY,
            int regionWidth,
            int regionHeight,
            AssetBytes pixels) {
        Objects.requireNonNull(image, "image");
        Objects.requireNonNull(pixels, "pixels");
        ensureOpen();
        ensureNoFrame("写入图像");
        VulkanGpuImage vulkanImage = requireImage(image);
        if (offsetX < 0
                || offsetY < 0
                || regionWidth <= 0
                || regionHeight <= 0
                || offsetX + regionWidth > vulkanImage.width()
                || offsetY + regionHeight > vulkanImage.height()) {
            throw new IllegalArgumentException(
                    "图像更新区域越界: offset="
                            + offsetX
                            + ","
                            + offsetY
                            + ", region="
                            + regionWidth
                            + "x"
                            + regionHeight
                            + ", image="
                            + vulkanImage.width()
                            + "x"
                            + vulkanImage.height());
        }
        int expected = vulkanImage.format().packedSize(regionWidth, regionHeight);
        if (pixels.size() != expected) {
            throw new IllegalArgumentException("图像区域字节数应为 " + expected + "，实际为 " + pixels.size());
        }
        VulkanGpuBuffer staging = ensureUploadStaging(pixels.size());
        staging.write(0L, pixels.toByteArray());
        submitTransfer(
                command -> {
                    transition(command, vulkanImage, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
                    try (MemoryStack stack = MemoryStack.stackPush()) {
                        VkBufferImageCopy.Buffer region = VkBufferImageCopy.calloc(1, stack);
                        region.bufferOffset(0);
                        region.bufferRowLength(0);
                        region.bufferImageHeight(0);
                        region.imageSubresource()
                                .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                                .mipLevel(0)
                                .baseArrayLayer(0)
                                .layerCount(1);
                        region.imageOffset().set(offsetX, offsetY, 0);
                        region.imageExtent().set(regionWidth, regionHeight, 1);
                        vkCmdCopyBufferToImage(
                                command,
                                staging.handle(),
                                vulkanImage.handle(),
                                VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                                region);
                    }
                    transition(command, vulkanImage, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
                });
    }

    @Override
    public GpuPipeline createPipeline(PipelineDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        ensureOpen();
        ensureNoFrame("创建管线");
        pruneIfStale();
        try (GlslShaderCompiler compiler = new GlslShaderCompiler()) {
            byte[] vertexSpirv =
                    compiler.compileResource(descriptor.vertexShader(), ShaderKind.VERTEX);
            byte[] fragmentSpirv =
                    compiler.compileResource(descriptor.fragmentShader(), ShaderKind.FRAGMENT);
            long vertexModule = createShaderModule(vertexSpirv);
            long fragmentModule = createShaderModule(fragmentSpirv);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                VkPipelineShaderStageCreateInfo.Buffer stages =
                        VkPipelineShaderStageCreateInfo.calloc(2, stack);
                stages.get(0)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                        .stage(VK_SHADER_STAGE_VERTEX_BIT)
                        .module(vertexModule)
                        .pName(stack.UTF8("main"));
                stages.get(1)
                        .sType(VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO)
                        .stage(VK_SHADER_STAGE_FRAGMENT_BIT)
                        .module(fragmentModule)
                        .pName(stack.UTF8("main"));
                VkVertexInputBindingDescription.Buffer bindings =
                        VkVertexInputBindingDescription.calloc(2, stack);
                bindings.get(0).binding(0).stride(8).inputRate(VK_VERTEX_INPUT_RATE_VERTEX);
                bindings.get(1)
                        .binding(1)
                        .stride((int) INSTANCE_STRIDE)
                        .inputRate(VK_VERTEX_INPUT_RATE_INSTANCE);
                VkVertexInputAttributeDescription.Buffer attributes =
                        VkVertexInputAttributeDescription.calloc(7, stack);
                attributes.get(0).location(0).binding(0).format(VK_FORMAT_R32G32_SFLOAT).offset(0);
                attributes
                        .get(1)
                        .location(1)
                        .binding(1)
                        .format(VK_FORMAT_R32G32B32A32_SFLOAT)
                        .offset(0);
                attributes
                        .get(2)
                        .location(2)
                        .binding(1)
                        .format(VK_FORMAT_R32G32B32A32_SFLOAT)
                        .offset(16);
                attributes
                        .get(3)
                        .location(3)
                        .binding(1)
                        .format(VK_FORMAT_R32G32B32A32_SFLOAT)
                        .offset(32);
                attributes.get(4).location(4).binding(1).format(VK_FORMAT_R32_UINT).offset(48);
                attributes.get(5).location(5).binding(1).format(VK_FORMAT_R32_UINT).offset(52);
                attributes
                        .get(6)
                        .location(6)
                        .binding(1)
                        .format(VK_FORMAT_R32G32B32A32_SFLOAT)
                        .offset(56);
                VkPipelineVertexInputStateCreateInfo vertexInput =
                        VkPipelineVertexInputStateCreateInfo.calloc(stack)
                                .sType(VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO)
                                .pVertexBindingDescriptions(bindings)
                                .pVertexAttributeDescriptions(attributes);
                VkPipelineInputAssemblyStateCreateInfo inputAssembly =
                        VkPipelineInputAssemblyStateCreateInfo.calloc(stack)
                                .sType(VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO)
                                .topology(VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST)
                                .primitiveRestartEnable(false);
                VkPipelineViewportStateCreateInfo viewportState =
                        VkPipelineViewportStateCreateInfo.calloc(stack)
                                .sType(VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO)
                                .viewportCount(1)
                                .scissorCount(1);
                VkPipelineRasterizationStateCreateInfo rasterization =
                        VkPipelineRasterizationStateCreateInfo.calloc(stack)
                                .sType(VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO)
                                .polygonMode(VK_POLYGON_MODE_FILL)
                                .cullMode(VK_CULL_MODE_NONE)
                                .frontFace(VK_FRONT_FACE_COUNTER_CLOCKWISE)
                                .lineWidth(1.0f);
                VkPipelineMultisampleStateCreateInfo multisample =
                        VkPipelineMultisampleStateCreateInfo.calloc(stack)
                                .sType(VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO)
                                .rasterizationSamples(VK_SAMPLE_COUNT_1_BIT);
                VkPipelineDepthStencilStateCreateInfo depthStencil =
                        VkPipelineDepthStencilStateCreateInfo.calloc(stack)
                                .sType(VK_STRUCTURE_TYPE_PIPELINE_DEPTH_STENCIL_STATE_CREATE_INFO)
                                .depthTestEnable(descriptor.depthTestEnabled())
                                .depthWriteEnable(descriptor.depthWriteEnabled())
                                .depthCompareOp(VK_COMPARE_OP_LESS_OR_EQUAL)
                                .depthBoundsTestEnable(false)
                                .stencilTestEnable(false);
                VkPipelineColorBlendAttachmentState.Buffer blendAttachment =
                        VkPipelineColorBlendAttachmentState.calloc(1, stack);
                configureColorBlend(blendAttachment.get(0), descriptor.blendMode());
                VkPipelineColorBlendStateCreateInfo colorBlend =
                        VkPipelineColorBlendStateCreateInfo.calloc(stack)
                                .sType(VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO)
                                .logicOpEnable(false)
                                .logicOp(VK_LOGIC_OP_COPY)
                                .pAttachments(blendAttachment);
                VkPipelineDynamicStateCreateInfo dynamicState =
                        VkPipelineDynamicStateCreateInfo.calloc(stack)
                                .sType(VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO)
                                .pDynamicStates(
                                        stack.ints(
                                                VK_DYNAMIC_STATE_VIEWPORT,
                                                VK_DYNAMIC_STATE_SCISSOR));
                VkGraphicsPipelineCreateInfo.Buffer pipelineInfo =
                        VkGraphicsPipelineCreateInfo.calloc(1, stack)
                                .sType(VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO)
                                .pStages(stages)
                                .pVertexInputState(vertexInput)
                                .pInputAssemblyState(inputAssembly)
                                .pViewportState(viewportState)
                                .pRasterizationState(rasterization)
                                .pMultisampleState(multisample)
                                .pDepthStencilState(depthStencil)
                                .pColorBlendState(colorBlend)
                                .pDynamicState(dynamicState)
                                .layout(pipelineLayout)
                                .renderPass(renderPass)
                                .subpass(0);
                LongBuffer pPipeline = stack.mallocLong(1);
                VulkanAvailability.check(
                        vkCreateGraphicsPipelines(
                                device.logicalDevice(), 0L, pipelineInfo, null, pPipeline),
                        "vkCreateGraphicsPipelines");
                VulkanGpuPipeline pipeline =
                        new VulkanGpuPipeline(device, pPipeline.get(0), descriptor.name());
                owned.add(pipeline);
                knownPipelines.add(pipeline);
                return pipeline;
            } finally {
                vkDestroyShaderModule(device.logicalDevice(), vertexModule, null);
                vkDestroyShaderModule(device.logicalDevice(), fragmentModule, null);
            }
        }
    }

    @Override
    public FrameToken beginFrame() {
        ensureOpen();
        if (currentFrame != null) {
            throw new IllegalStateException("上一帧尚未结束");
        }
        pruneIfStale();
        int slotIndex = (int) (nextFrameSequence % frameSlots.length);
        VulkanFrameSlot slot = frameSlots[slotIndex];
        device.waitFence(slot.inFlightFence());
        if (device.hasSurface()) {
            recreateSwapchainIfSurfaceResized();
            currentSwapchainImage = acquireSwapchainImage(slot.imageAvailableSemaphore());
            long inUseFence = swapchainImagesInFlight[currentSwapchainImage];
            if (inUseFence != 0L && inUseFence != slot.inFlightFence()) {
                device.waitFence(inUseFence);
            }
            swapchainImagesInFlight[currentSwapchainImage] = slot.inFlightFence();
        }
        device.resetFence(slot.inFlightFence());
        colorReady = false;
        boundDescriptorSet = 0L;
        VkCommandBuffer commandBuffer = slot.commandBuffer();
        vkResetCommandBuffer(commandBuffer, 0);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkCommandBufferBeginInfo beginInfo =
                    VkCommandBufferBeginInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO);
            VulkanAvailability.check(
                    vkBeginCommandBuffer(commandBuffer, beginInfo), "vkBeginCommandBuffer");
            transition(commandBuffer, slot.colorTarget(), VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            VkClearValue.Buffer clear = VkClearValue.calloc(2, stack);
            clear.get(0)
                    .color()
                    .float32(0, clearRed)
                    .float32(1, clearGreen)
                    .float32(2, clearBlue)
                    .float32(3, clearAlpha);
            clear.get(1).depthStencil().depth(1.0f).stencil(0);
            VkRenderPassBeginInfo passBegin =
                    VkRenderPassBeginInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                            .renderPass(renderPass)
                            .framebuffer(slot.framebuffer())
                            .pClearValues(clear);
            passBegin.renderArea().offset().set(0, 0);
            passBegin.renderArea().extent().set(width, height);
            vkCmdBeginRenderPass(commandBuffer, passBegin, VK_SUBPASS_CONTENTS_INLINE);
            VkViewport.Buffer viewport =
                    VkViewport.calloc(1, stack)
                            .x(0.0f)
                            .y(0.0f)
                            .width((float) width)
                            .height((float) height)
                            .minDepth(0.0f)
                            .maxDepth(1.0f);
            vkCmdSetViewport(commandBuffer, 0, viewport);
            VkRect2D.Buffer scissor = VkRect2D.calloc(1, stack);
            scissor.offset().set(0, 0);
            scissor.extent().set(width, height);
            vkCmdSetScissor(commandBuffer, 0, scissor);
        }
        activeSlot = slot;
        currentFrame = new FrameToken(nextFrameSequence++, slotIndex);
        return currentFrame;
    }

    @Override
    public void drawIndexedInstanced(DrawIndexedCommand command) {
        Objects.requireNonNull(command, "command");
        ensureOpen();
        ensureFrame("提交绘制");
        VulkanGpuPipeline pipeline = requirePipeline(command.pipeline());
        VulkanGpuBuffer vertices = requireBuffer(command.vertexBuffer());
        VulkanGpuBuffer instances = requireBuffer(command.instanceBuffer());
        VulkanGpuBuffer indices = requireBuffer(command.indexBuffer());
        if (boundDescriptorSet == 0L) {
            throw new IllegalStateException("绘制前必须先绑定采样图像");
        }
        VkCommandBuffer commandBuffer = activeSlot.commandBuffer();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            vkCmdBindPipeline(commandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.handle());
            LongBuffer buffers = stack.mallocLong(2);
            buffers.put(0, vertices.handle());
            buffers.put(1, instances.handle());
            LongBuffer offsets = stack.mallocLong(2);
            offsets.put(0, 0L);
            offsets.put(1, 0L);
            vkCmdBindVertexBuffers(commandBuffer, 0, buffers, offsets);
            vkCmdBindIndexBuffer(commandBuffer, indices.handle(), 0L, VK_INDEX_TYPE_UINT16);
            vkCmdBindDescriptorSets(
                    commandBuffer,
                    VK_PIPELINE_BIND_POINT_GRAPHICS,
                    pipelineLayout,
                    0,
                    stack.longs(boundDescriptorSet),
                    null);
            ByteBuffer push = stack.malloc(8);
            push.asFloatBuffer().put(0, (float) width).put(1, (float) height);
            vkCmdPushConstants(commandBuffer, pipelineLayout, VK_SHADER_STAGE_VERTEX_BIT, 0, push);
            vkCmdDrawIndexed(
                    commandBuffer,
                    command.indexCount(),
                    command.instanceCount(),
                    command.firstIndex(),
                    command.vertexOffset(),
                    command.firstInstance());
        }
    }

    @Override
    public void endFrame(FrameToken token) {
        Objects.requireNonNull(token, "token");
        ensureOpen();
        if (currentFrame == null || activeSlot == null) {
            throw new IllegalStateException("当前没有未结束的帧");
        }
        if (!token.equals(currentFrame)) {
            throw new IllegalArgumentException("帧标记不匹配: " + token + " != " + currentFrame);
        }
        VulkanFrameSlot slot = activeSlot;
        VkCommandBuffer commandBuffer = slot.commandBuffer();
        vkCmdEndRenderPass(commandBuffer);
        slot.colorTarget().setLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        if (readbackEnabled) {
            copyColorToReadback(slot);
        }
        if (device.hasSurface()) {
            blitToSwapchain(slot);
        }
        VulkanAvailability.check(vkEndCommandBuffer(commandBuffer), "vkEndCommandBuffer");
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer buffers = stack.pointers(commandBuffer);
            VkSubmitInfo submit =
                    VkSubmitInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_SUBMIT_INFO)
                            .pCommandBuffers(buffers);
            if (device.hasSurface()) {
                long renderFinishedSemaphore =
                        swapchainRenderFinishedSemaphores[currentSwapchainImage];
                submit.waitSemaphoreCount(1)
                        .pWaitSemaphores(stack.longs(slot.imageAvailableSemaphore()))
                        .pWaitDstStageMask(stack.ints(VK_PIPELINE_STAGE_TRANSFER_BIT))
                        .pSignalSemaphores(stack.longs(renderFinishedSemaphore));
                VulkanAvailability.check(
                        vkQueueSubmit(device.graphicsQueue(), submit, slot.inFlightFence()),
                        "vkQueueSubmit");
                currentFrame = null;
                activeSlot = null;
                presentSwapchain(renderFinishedSemaphore);
                return;
            }
            VulkanAvailability.check(
                    vkQueueSubmit(device.graphicsQueue(), submit, slot.inFlightFence()),
                    "vkQueueSubmit");
        }
        device.waitFence(slot.inFlightFence());
        colorReady = true;
        currentFrame = null;
        activeSlot = null;
    }

    @Override
    public void setClearColor(float red, float green, float blue, float alpha) {
        ensureOpen();
        if (!validChannel(red)
                || !validChannel(green)
                || !validChannel(blue)
                || !validChannel(alpha)) {
            throw new IllegalArgumentException(
                    "清除色分量必须位于 [0, 1]: " + red + "," + green + "," + blue + "," + alpha);
        }
        this.clearRed = red;
        this.clearGreen = green;
        this.clearBlue = blue;
        this.clearAlpha = alpha;
    }

    @Override
    public void setScissor(int x, int y, int scissorWidth, int scissorHeight) {
        ensureOpen();
        ensureFrame("设置裁剪矩形");
        if (x < 0
                || y < 0
                || scissorWidth <= 0
                || scissorHeight <= 0
                || (long) x + scissorWidth > width
                || (long) y + scissorHeight > height) {
            throw new IllegalArgumentException(
                    "裁剪矩形超出画布 "
                            + width
                            + "x"
                            + height
                            + ": ("
                            + x
                            + ","
                            + y
                            + ") "
                            + scissorWidth
                            + "x"
                            + scissorHeight);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkRect2D.Buffer scissor = VkRect2D.calloc(1, stack);
            scissor.offset().set(x, y);
            scissor.extent().set(scissorWidth, scissorHeight);
            vkCmdSetScissor(activeSlot.commandBuffer(), 0, scissor);
        }
    }

    @Override
    public void bindSampledImages(List<GpuImage> images) {
        Objects.requireNonNull(images, "images");
        ensureOpen();
        ensureFrame("绑定采样图像");
        if (images.size() != SAMPLED_BINDING_COUNT) {
            throw new IllegalArgumentException(
                    "本管线约定必须绑定恰好 "
                            + SAMPLED_BINDING_COUNT
                            + " 张采样图像（索引图集与调色盘表），实际为 "
                            + images.size());
        }
        VulkanGpuImage first = requireImage(Objects.requireNonNull(images.get(0), "images[0]"));
        VulkanGpuImage second = requireImage(Objects.requireNonNull(images.get(1), "images[1]"));
        boundDescriptorSet = descriptorCache.getOrAllocate(first, second);
    }

    @Override
    public AssetBytes readColorPixels() {
        ensureOpen();
        if (!readbackEnabled) {
            throw new IllegalStateException("当前处于零回读窗口呈现模式，未启用颜色像素读回");
        }
        if (!colorReady) {
            throw new IllegalStateException("尚未成功结束过一帧，无法读回颜色附件");
        }
        byte[] rgba = new byte[width * height * 4];
        readbackBuffer.read(0L, rgba);
        return new AssetBytes(rgba);
    }

    @Override
    public void resize(int newWidth, int newHeight) {
        requirePositiveSize(newWidth, newHeight);
        ensureOpen();
        ensureNoFrame("调整尺寸");
        device.waitIdle();
        this.width = newWidth;
        this.height = newHeight;
        for (VulkanFrameSlot slot : frameSlots) {
            slot.recreateTargets(width, height, renderPass, device.depthFormat());
        }
        if (readbackEnabled) {
            destroyReadbackBuffer();
            createReadbackBuffer();
        }
        if (device.hasSurface()) {
            destroySwapchain();
            createSwapchain();
        }
        colorReady = false;
    }

    @Override
    public boolean isClosed() {
        return closed;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        if (currentFrame != null) {
            throw new IllegalStateException("不能在帧尚未结束时关闭渲染后端");
        }
        device.waitIdle();
        for (int i = owned.size() - 1; i >= 0; i--) {
            closeQuietly(owned.get(i));
        }
        owned.clear();
        knownBuffers.clear();
        knownImages.clear();
        knownPipelines.clear();
        if (uploadStagingBuffer != null) {
            uploadStagingBuffer.close();
            uploadStagingBuffer = null;
        }
        destroyReadbackBuffer();
        for (VulkanFrameSlot slot : frameSlots) {
            slot.close();
        }
        destroySwapchain();
        descriptorCache.close();
        vkDestroyPipelineLayout(device.logicalDevice(), pipelineLayout, null);
        vkDestroyDescriptorSetLayout(device.logicalDevice(), descriptorSetLayout, null);
        vkDestroySampler(device.logicalDevice(), sampler, null);
        vkDestroyRenderPass(device.logicalDevice(), renderPass, null);
        vkFreeCommandBuffers(device.logicalDevice(), device.commandPool(), transferCommandBuffer);
        vkDestroyFence(device.logicalDevice(), transferFence, null);
        device.close();
        closed = true;
    }

    /** 分配用于离屏读回的主机可见缓冲。 */
    private void createReadbackBuffer() {
        readbackBuffer =
                VulkanGpuBuffer.allocate(
                        device, (long) width * height * 4L, BufferUsage.UNIFORM, false);
    }

    /** 释放读回缓冲。 */
    private void destroyReadbackBuffer() {
        if (readbackBuffer != null) {
            readbackBuffer.close();
            readbackBuffer = null;
        }
    }

    /**
     * 获取或按 2 的幂扩充可复用的图像传输中转缓冲。
     *
     * @param requiredBytes 所需字节数
     * @return 中转缓冲
     */
    private VulkanGpuBuffer ensureUploadStaging(int requiredBytes) {
        if (uploadStagingBuffer != null && uploadStagingBuffer.sizeInBytes() >= requiredBytes) {
            return uploadStagingBuffer;
        }
        if (uploadStagingBuffer != null) {
            uploadStagingBuffer.close();
            uploadStagingBuffer = null;
        }
        long target = INITIAL_UPLOAD_STAGING_BYTES;
        while (target < requiredBytes) {
            target <<= 1;
        }
        uploadStagingBuffer = VulkanGpuBuffer.allocate(device, target, BufferUsage.UNIFORM, true);
        return uploadStagingBuffer;
    }

    /** 仅在存在已关闭图像时才同步空闲并重置描述符缓存，平时只轻量化清理已销毁引用。 */
    private void pruneIfStale() {
        if (descriptorCache.hasClosedImages()) {
            device.waitIdle();
            descriptorCache.reset();
        }
        owned.removeIf(VulkanRenderBackend::isClosedResource);
        knownBuffers.removeIf(VulkanGpuBuffer::isClosed);
        knownImages.removeIf(VulkanGpuImage::isClosed);
        knownPipelines.removeIf(VulkanGpuPipeline::isClosed);
    }

    /** 清理已关闭的资源引用与绑定过已关闭图像的描述符缓存。 */
    private void pruneClosedResources() {
        if (descriptorCache.hasClosedImages()) {
            descriptorCache.reset();
        }
        owned.removeIf(VulkanRenderBackend::isClosedResource);
        knownBuffers.removeIf(VulkanGpuBuffer::isClosed);
        knownImages.removeIf(VulkanGpuImage::isClosed);
        knownPipelines.removeIf(VulkanGpuPipeline::isClosed);
    }

    /**
     * 判断被跟踪的资源是否已被调用方显式关闭。
     *
     * @param resource 资源
     * @return 若已关闭返回 {@code true}
     */
    private static boolean isClosedResource(AutoCloseable resource) {
        if (resource instanceof VulkanGpuBuffer buffer) {
            return buffer.isClosed();
        }
        if (resource instanceof VulkanGpuImage image) {
            return image.isClosed();
        }
        if (resource instanceof VulkanGpuPipeline pipeline) {
            return pipeline.isClosed();
        }
        return false;
    }

    /**
     * 创建含颜色附件与硬件深度缓冲附件的渲染通道。
     *
     * @return 渲染通道
     */
    private long createRenderPass() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkAttachmentDescription.Buffer attachments = VkAttachmentDescription.calloc(2, stack);
            attachments
                    .get(0)
                    .format(VK_FORMAT_R8G8B8A8_UNORM)
                    .samples(VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                    .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                    .finalLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            attachments
                    .get(1)
                    .format(device.depthFormat())
                    .samples(VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                    .finalLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
            VkAttachmentReference.Buffer colorRef = VkAttachmentReference.calloc(1, stack);
            colorRef.get(0).attachment(0).layout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            VkAttachmentReference depthRef =
                    VkAttachmentReference.calloc(stack)
                            .attachment(1)
                            .layout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
            VkSubpassDescription.Buffer subpass = VkSubpassDescription.calloc(1, stack);
            subpass.pipelineBindPoint(VK_PIPELINE_BIND_POINT_GRAPHICS)
                    .colorAttachmentCount(colorRef.remaining())
                    .pColorAttachments(colorRef)
                    .pDepthStencilAttachment(depthRef);
            VkSubpassDependency.Buffer dependency = VkSubpassDependency.calloc(1, stack);
            dependency
                    .srcSubpass(VK_SUBPASS_EXTERNAL)
                    .dstSubpass(0)
                    .srcStageMask(
                            VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
                                    | VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT)
                    .dstStageMask(
                            VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT
                                    | VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT)
                    .srcAccessMask(0)
                    .dstAccessMask(
                            VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT
                                    | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT);
            VkRenderPassCreateInfo createInfo =
                    VkRenderPassCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO)
                            .pAttachments(attachments)
                            .pSubpasses(subpass)
                            .pDependencies(dependency);
            LongBuffer pPass = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateRenderPass(device.logicalDevice(), createInfo, null, pPass),
                    "vkCreateRenderPass");
            return pPass.get(0);
        }
    }

    /**
     * 按精灵混合模式配置颜色附件混合方程与因子。
     *
     * @param attachment Vulkan 颜色混合附件状态
     * @param mode 混合模式
     */
    private static void configureColorBlend(
            VkPipelineColorBlendAttachmentState attachment, BlendMode mode) {
        attachment.colorWriteMask(
                VK_COLOR_COMPONENT_R_BIT
                        | VK_COLOR_COMPONENT_G_BIT
                        | VK_COLOR_COMPONENT_B_BIT
                        | VK_COLOR_COMPONENT_A_BIT);
        switch (mode) {
            case OPAQUE -> attachment.blendEnable(false);
            case SHADOW, ALPHA ->
                    attachment
                            .blendEnable(true)
                            .srcColorBlendFactor(VK_BLEND_FACTOR_SRC_ALPHA)
                            .dstColorBlendFactor(VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
                            .colorBlendOp(VK_BLEND_OP_ADD)
                            .srcAlphaBlendFactor(VK_BLEND_FACTOR_ZERO)
                            .dstAlphaBlendFactor(VK_BLEND_FACTOR_ONE)
                            .alphaBlendOp(VK_BLEND_OP_ADD);
            case ADDITIVE ->
                    attachment
                            .blendEnable(true)
                            .srcColorBlendFactor(VK_BLEND_FACTOR_ONE)
                            .dstColorBlendFactor(VK_BLEND_FACTOR_ONE)
                            .colorBlendOp(VK_BLEND_OP_ADD)
                            .srcAlphaBlendFactor(VK_BLEND_FACTOR_ZERO)
                            .dstAlphaBlendFactor(VK_BLEND_FACTOR_ONE)
                            .alphaBlendOp(VK_BLEND_OP_ADD);
            case ALPHA_IMAGE ->
                    attachment
                            .blendEnable(true)
                            .srcColorBlendFactor(VK_BLEND_FACTOR_DST_COLOR)
                            .dstColorBlendFactor(VK_BLEND_FACTOR_SRC_ALPHA)
                            .colorBlendOp(VK_BLEND_OP_ADD)
                            .srcAlphaBlendFactor(VK_BLEND_FACTOR_ZERO)
                            .dstAlphaBlendFactor(VK_BLEND_FACTOR_ONE)
                            .alphaBlendOp(VK_BLEND_OP_ADD);
        }
    }

    /**
     * 创建近邻采样器。
     *
     * @return 采样器
     */
    private long createSampler() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkSamplerCreateInfo createInfo =
                    VkSamplerCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO)
                            .magFilter(VK_FILTER_NEAREST)
                            .minFilter(VK_FILTER_NEAREST)
                            .mipmapMode(VK_SAMPLER_MIPMAP_MODE_NEAREST)
                            .addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                            .addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                            .addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                            .borderColor(VK_BORDER_COLOR_INT_TRANSPARENT_BLACK)
                            .compareOp(VK_COMPARE_OP_ALWAYS)
                            .maxLod(0.0f);
            LongBuffer pSampler = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateSampler(device.logicalDevice(), createInfo, null, pSampler),
                    "vkCreateSampler");
            return pSampler.get(0);
        }
    }

    /**
     * 创建包含两个 combined-image-sampler 绑定的描述符布局。
     *
     * @return 布局
     */
    private long createDescriptorSetLayout() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDescriptorSetLayoutBinding.Buffer bindings =
                    VkDescriptorSetLayoutBinding.calloc(SAMPLED_BINDING_COUNT, stack);
            for (int i = 0; i < SAMPLED_BINDING_COUNT; i++) {
                bindings.get(i)
                        .binding(i)
                        .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                        .descriptorCount(1)
                        .stageFlags(VK_SHADER_STAGE_FRAGMENT_BIT);
            }
            VkDescriptorSetLayoutCreateInfo createInfo =
                    VkDescriptorSetLayoutCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO)
                            .pBindings(bindings);
            LongBuffer pLayout = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateDescriptorSetLayout(device.logicalDevice(), createInfo, null, pLayout),
                    "vkCreateDescriptorSetLayout");
            return pLayout.get(0);
        }
    }

    /**
     * 创建带视口 push constant 的管线布局。
     *
     * @return 布局
     */
    private long createPipelineLayout() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPushConstantRange.Buffer ranges = VkPushConstantRange.calloc(1, stack);
            ranges.get(0).stageFlags(VK_SHADER_STAGE_VERTEX_BIT).offset(0).size(8);
            VkPipelineLayoutCreateInfo createInfo =
                    VkPipelineLayoutCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO)
                            .pSetLayouts(stack.longs(descriptorSetLayout))
                            .pPushConstantRanges(ranges);
            LongBuffer pLayout = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreatePipelineLayout(device.logicalDevice(), createInfo, null, pLayout),
                    "vkCreatePipelineLayout");
            return pLayout.get(0);
        }
    }

    /**
     * 把字节编译为着色器模块。
     *
     * @param spirv SPIR-V
     * @return 模块
     */
    private long createShaderModule(byte[] spirv) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer code = stack.malloc(spirv.length);
            code.put(spirv).flip();
            VkShaderModuleCreateInfo createInfo =
                    VkShaderModuleCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO)
                            .pCode(code);
            LongBuffer pModule = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateShaderModule(device.logicalDevice(), createInfo, null, pModule),
                    "vkCreateShaderModule");
            return pModule.get(0);
        }
    }

    /**
     * 把当前槽位的颜色附件复制到主机可见的读回缓冲。
     *
     * @param slot 帧槽位
     */
    private void copyColorToReadback(VulkanFrameSlot slot) {
        VkCommandBuffer commandBuffer = slot.commandBuffer();
        transition(commandBuffer, slot.colorTarget(), VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkBufferImageCopy.Buffer region = VkBufferImageCopy.calloc(1, stack);
            region.bufferOffset(0);
            region.bufferRowLength(0);
            region.bufferImageHeight(0);
            region.imageSubresource()
                    .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                    .mipLevel(0)
                    .baseArrayLayer(0)
                    .layerCount(1);
            region.imageOffset().set(0, 0, 0);
            region.imageExtent().set(width, height, 1);
            vkCmdCopyImageToBuffer(
                    commandBuffer,
                    slot.colorTarget().handle(),
                    VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                    readbackBuffer.handle(),
                    region);
        }
    }

    /**
     * 把当前槽位的离屏颜色附件 blit 到已获取的交换链图像。
     *
     * @param slot 帧槽位
     */
    private void blitToSwapchain(VulkanFrameSlot slot) {
        VkCommandBuffer commandBuffer = slot.commandBuffer();
        transition(commandBuffer, slot.colorTarget(), VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
        long dest = swapchainImages[currentSwapchainImage];
        transitionRaw(
                commandBuffer,
                dest,
                swapchainLayouts[currentSwapchainImage],
                VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
        swapchainLayouts[currentSwapchainImage] = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageBlit.Buffer blit = VkImageBlit.calloc(1, stack);
            blit.srcSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
            blit.dstSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
            blit.srcOffsets(0, VkOffset3D.calloc(stack).set(0, 0, 0));
            blit.srcOffsets(1, VkOffset3D.calloc(stack).set(width, height, 1));
            blit.dstOffsets(0, VkOffset3D.calloc(stack).set(0, 0, 0));
            blit.dstOffsets(1, VkOffset3D.calloc(stack).set(swapchainWidth, swapchainHeight, 1));
            vkCmdBlitImage(
                    commandBuffer,
                    slot.colorTarget().handle(),
                    VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                    dest,
                    VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                    blit,
                    VK_FILTER_NEAREST);
        }
        transitionRaw(
                commandBuffer,
                dest,
                VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
        swapchainLayouts[currentSwapchainImage] = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
    }

    /**
     * 通过信号量异步获取下一张交换链图像；仅在彻底过期时重建交换链，亚最优结果推迟到呈现后重建。
     *
     * @param signalSemaphore 图像就绪信号量
     * @return 交换链图像下标
     */
    private int acquireSwapchainImage(long signalSemaphore) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer pIndex = stack.mallocInt(1);
            int result =
                    vkAcquireNextImageKHR(
                            device.logicalDevice(),
                            swapchain,
                            10_000_000_000L,
                            signalSemaphore,
                            0L,
                            pIndex);
            if (result == VK_ERROR_OUT_OF_DATE_KHR) {
                device.waitIdle();
                destroySwapchain();
                createSwapchain();
                result =
                        vkAcquireNextImageKHR(
                                device.logicalDevice(),
                                swapchain,
                                10_000_000_000L,
                                signalSemaphore,
                                0L,
                                pIndex);
            }
            if (result != VK_SUBOPTIMAL_KHR) {
                VulkanAvailability.check(result, "vkAcquireNextImageKHR");
            }
            return pIndex.get(0);
        }
    }

    /**
     * 提交交换链呈现并等待渲染完成信号量，期间不在 CPU 侧阻塞等待围栏。
     *
     * @param waitSemaphore 渲染完成信号量
     */
    private void presentSwapchain(long waitSemaphore) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPresentInfoKHR presentInfo =
                    VkPresentInfoKHR.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_PRESENT_INFO_KHR)
                            .pWaitSemaphores(stack.longs(waitSemaphore))
                            .pSwapchains(stack.longs(swapchain))
                            .swapchainCount(1)
                            .pImageIndices(stack.ints(currentSwapchainImage));
            int result = vkQueuePresentKHR(device.graphicsQueue(), presentInfo);
            if (result == VK_ERROR_OUT_OF_DATE_KHR || result == VK_SUBOPTIMAL_KHR) {
                device.waitIdle();
                destroySwapchain();
                createSwapchain();
                return;
            }
            VulkanAvailability.check(result, "vkQueuePresentKHR");
        }
    }

    /**
     * 若窗口表面当前物理像素尺寸已与交换链不一致（例如在 Retina 与普通显示器之间拖动窗口、或 macOS 实时缩放时驱动未报告过期），立即重建交换链。
     *
     * <p>否则合成器会把旧尺寸交换链图像以线性滤波拉伸到窗口，导致整帧模糊、锯齿以及光标与画面错位。
     */
    private void recreateSwapchainIfSurfaceResized() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkSurfaceCapabilitiesKHR capabilities = VkSurfaceCapabilitiesKHR.calloc(stack);
            VulkanAvailability.check(
                    vkGetPhysicalDeviceSurfaceCapabilitiesKHR(
                            device.physicalDevice(), device.surface(), capabilities),
                    "vkGetPhysicalDeviceSurfaceCapabilitiesKHR");
            int extentWidth = capabilities.currentExtent().width();
            int extentHeight = capabilities.currentExtent().height();
            if (extentWidth == 0xFFFFFFFF || extentWidth <= 0 || extentHeight <= 0) {
                return;
            }
            if (extentWidth == swapchainWidth && extentHeight == swapchainHeight) {
                return;
            }
        }
        device.waitIdle();
        destroySwapchain();
        createSwapchain();
    }

    /** 创建或重建交换链、图像视图及每图像呈现信号量。 */
    private void createSwapchain() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkSurfaceCapabilitiesKHR capabilities = VkSurfaceCapabilitiesKHR.calloc(stack);
            VulkanAvailability.check(
                    vkGetPhysicalDeviceSurfaceCapabilitiesKHR(
                            device.physicalDevice(), device.surface(), capabilities),
                    "vkGetPhysicalDeviceSurfaceCapabilitiesKHR");
            IntBuffer formatCount = stack.ints(0);
            VulkanAvailability.check(
                    vkGetPhysicalDeviceSurfaceFormatsKHR(
                            device.physicalDevice(), device.surface(), formatCount, null),
                    "vkGetPhysicalDeviceSurfaceFormatsKHR");
            if (formatCount.get(0) == 0) {
                throw new RenderException("表面没有可用的颜色格式");
            }
            VkSurfaceFormatKHR.Buffer formats =
                    VkSurfaceFormatKHR.malloc(formatCount.get(0), stack);
            VulkanAvailability.check(
                    vkGetPhysicalDeviceSurfaceFormatsKHR(
                            device.physicalDevice(), device.surface(), formatCount, formats),
                    "vkGetPhysicalDeviceSurfaceFormatsKHR");
            swapchainFormat = formats.get(0).format();
            for (int i = 0; i < formats.capacity(); i++) {
                if (formats.get(i).format() == VK_FORMAT_R8G8B8A8_UNORM
                        || formats.get(i).format() == VK_FORMAT_B8G8R8A8_UNORM) {
                    swapchainFormat = formats.get(i).format();
                    break;
                }
            }
            VkExtent2D extent = capabilities.currentExtent();
            int extentWidth = extent.width();
            int extentHeight = extent.height();
            if (extentWidth == 0xFFFFFFFF) {
                extentWidth =
                        Math.max(
                                capabilities.minImageExtent().width(),
                                Math.min(width, capabilities.maxImageExtent().width()));
                extentHeight =
                        Math.max(
                                capabilities.minImageExtent().height(),
                                Math.min(height, capabilities.maxImageExtent().height()));
            }
            this.swapchainWidth = extentWidth;
            this.swapchainHeight = extentHeight;
            int imageCount = capabilities.minImageCount() + 1;
            if (capabilities.maxImageCount() > 0 && imageCount > capabilities.maxImageCount()) {
                imageCount = capabilities.maxImageCount();
            }
            VkSwapchainCreateInfoKHR createInfo =
                    VkSwapchainCreateInfoKHR.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR)
                            .surface(device.surface())
                            .minImageCount(imageCount)
                            .imageFormat(swapchainFormat)
                            .imageColorSpace(formats.get(0).colorSpace())
                            .imageArrayLayers(1)
                            .imageUsage(
                                    VK_IMAGE_USAGE_TRANSFER_DST_BIT
                                            | VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT)
                            .imageSharingMode(VK_SHARING_MODE_EXCLUSIVE)
                            .preTransform(capabilities.currentTransform())
                            .compositeAlpha(VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
                            .presentMode(selectPresentMode(stack))
                            .clipped(true)
                            .oldSwapchain(0L);
            createInfo.imageExtent().set(extentWidth, extentHeight);
            LongBuffer pSwapchain = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateSwapchainKHR(device.logicalDevice(), createInfo, null, pSwapchain),
                    "vkCreateSwapchainKHR");
            swapchain = pSwapchain.get(0);
            IntBuffer swapCount = stack.ints(0);
            VulkanAvailability.check(
                    vkGetSwapchainImagesKHR(device.logicalDevice(), swapchain, swapCount, null),
                    "vkGetSwapchainImagesKHR");
            LongBuffer images = stack.mallocLong(swapCount.get(0));
            VulkanAvailability.check(
                    vkGetSwapchainImagesKHR(device.logicalDevice(), swapchain, swapCount, images),
                    "vkGetSwapchainImagesKHR");
            int length = swapCount.get(0);
            swapchainImages = new long[length];
            swapchainViews = new long[length];
            swapchainLayouts = new int[length];
            swapchainRenderFinishedSemaphores = new long[length];
            swapchainImagesInFlight = new long[length];
            for (int i = 0; i < length; i++) {
                swapchainImages[i] = images.get(i);
                swapchainLayouts[i] = VK_IMAGE_LAYOUT_UNDEFINED;
                swapchainRenderFinishedSemaphores[i] = device.createSemaphore();
                VkImageViewCreateInfo viewInfo =
                        VkImageViewCreateInfo.calloc(stack)
                                .sType(VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                                .image(swapchainImages[i])
                                .viewType(VK_IMAGE_VIEW_TYPE_2D)
                                .format(swapchainFormat);
                viewInfo.components()
                        .r(VK_COMPONENT_SWIZZLE_IDENTITY)
                        .g(VK_COMPONENT_SWIZZLE_IDENTITY)
                        .b(VK_COMPONENT_SWIZZLE_IDENTITY)
                        .a(VK_COMPONENT_SWIZZLE_IDENTITY);
                viewInfo.subresourceRange()
                        .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                        .baseMipLevel(0)
                        .levelCount(1)
                        .baseArrayLayer(0)
                        .layerCount(1);
                LongBuffer pView = stack.mallocLong(1);
                VulkanAvailability.check(
                        vkCreateImageView(device.logicalDevice(), viewInfo, null, pView),
                        "vkCreateImageView");
                swapchainViews[i] = pView.get(0);
            }
        }
    }

    /**
     * 选择交换链呈现模式：有 {@code MAILBOX} 时优先使用，错过垂直同步不必再空等一整帧。
     *
     * @param stack 调用方栈分配器，不得为 {@code null}
     * @return 呈现模式常量；无可用模式时回退到 {@code FIFO}
     */
    private int selectPresentMode(MemoryStack stack) {
        IntBuffer count = stack.ints(0);
        VulkanAvailability.check(
                vkGetPhysicalDeviceSurfacePresentModesKHR(
                        device.physicalDevice(), device.surface(), count, null),
                "vkGetPhysicalDeviceSurfacePresentModesKHR");
        int modeCount = count.get(0);
        if (modeCount <= 0) {
            return VK_PRESENT_MODE_FIFO_KHR;
        }
        count.rewind();
        IntBuffer modes = stack.mallocInt(modeCount);
        VulkanAvailability.check(
                vkGetPhysicalDeviceSurfacePresentModesKHR(
                        device.physicalDevice(), device.surface(), count, modes),
                "vkGetPhysicalDeviceSurfacePresentModesKHR");
        for (int i = 0; i < modeCount; i++) {
            if (modes.get(i) == VK_PRESENT_MODE_MAILBOX_KHR) {
                return VK_PRESENT_MODE_MAILBOX_KHR;
            }
        }
        return VK_PRESENT_MODE_FIFO_KHR;
    }

    /** 销毁交换链、图像视图及呈现信号量。 */
    private void destroySwapchain() {
        for (long semaphore : swapchainRenderFinishedSemaphores) {
            device.destroySemaphore(semaphore);
        }
        for (long view : swapchainViews) {
            if (view != 0L) {
                vkDestroyImageView(device.logicalDevice(), view, null);
            }
        }
        if (swapchain != 0L) {
            vkDestroySwapchainKHR(device.logicalDevice(), swapchain, null);
            swapchain = 0L;
        }
        swapchainImages = new long[0];
        swapchainViews = new long[0];
        swapchainLayouts = new int[0];
        swapchainRenderFinishedSemaphores = new long[0];
        swapchainImagesInFlight = new long[0];
        swapchainWidth = 0;
        swapchainHeight = 0;
    }

    /**
     * 在专用传输命令缓冲上提交纹理更新并仅等待 {@link #transferFence} 完成，避免全局 {@code waitIdle}。
     *
     * @param recorder 录制回调
     */
    private void submitTransfer(CommandRecorder recorder) {
        vkResetCommandBuffer(transferCommandBuffer, 0);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkCommandBufferBeginInfo beginInfo =
                    VkCommandBufferBeginInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                            .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT);
            VulkanAvailability.check(
                    vkBeginCommandBuffer(transferCommandBuffer, beginInfo), "vkBeginCommandBuffer");
            recorder.record(transferCommandBuffer);
            VulkanAvailability.check(
                    vkEndCommandBuffer(transferCommandBuffer), "vkEndCommandBuffer");
            PointerBuffer buffers = stack.pointers(transferCommandBuffer);
            VkSubmitInfo submit =
                    VkSubmitInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_SUBMIT_INFO)
                            .pCommandBuffers(buffers);
            VulkanAvailability.check(
                    vkQueueSubmit(device.graphicsQueue(), submit, transferFence), "vkQueueSubmit");
        }
        device.waitAndReset(transferFence);
    }

    /**
     * 转换已跟踪布局的图像。
     *
     * @param command 命令缓冲
     * @param image 图像
     * @param newLayout 新布局
     */
    private static void transition(VkCommandBuffer command, VulkanGpuImage image, int newLayout) {
        if (image.layout() == newLayout) {
            return;
        }
        transitionRaw(command, image.handle(), image.layout(), newLayout);
        image.setLayout(newLayout);
    }

    /**
     * 对任意图像句柄插入布局屏障。
     *
     * @param command 命令缓冲
     * @param image 图像句柄
     * @param oldLayout 旧布局
     * @param newLayout 新布局
     */
    private static void transitionRaw(
            VkCommandBuffer command, long image, int oldLayout, int newLayout) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageMemoryBarrier.Buffer barrier = VkImageMemoryBarrier.calloc(1, stack);
            barrier.get(0)
                    .sType(VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER)
                    .oldLayout(oldLayout)
                    .newLayout(newLayout)
                    .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    .image(image)
                    .srcAccessMask(VulkanGpuImage.accessForLayout(oldLayout))
                    .dstAccessMask(VulkanGpuImage.accessForLayout(newLayout));
            barrier.get(0)
                    .subresourceRange()
                    .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                    .baseMipLevel(0)
                    .levelCount(1)
                    .baseArrayLayer(0)
                    .layerCount(1);
            vkCmdPipelineBarrier(
                    command,
                    VulkanGpuImage.stageForLayout(oldLayout),
                    VulkanGpuImage.stageForLayout(newLayout),
                    0,
                    null,
                    null,
                    barrier);
        }
    }

    /**
     * 校验缓冲属于本后端且尚未关闭。
     *
     * @param buffer 缓冲
     * @return Vulkan 缓冲
     */
    private VulkanGpuBuffer requireBuffer(GpuBuffer buffer) {
        if (!(buffer instanceof VulkanGpuBuffer vulkanBuffer)
                || !knownBuffers.contains(vulkanBuffer)
                || vulkanBuffer.isClosed()) {
            throw new IllegalArgumentException("缓冲不属于本后端，或已经关闭");
        }
        return vulkanBuffer;
    }

    /**
     * 校验图像属于本后端且尚未关闭。
     *
     * @param image 图像
     * @return Vulkan 图像
     */
    private VulkanGpuImage requireImage(GpuImage image) {
        if (!(image instanceof VulkanGpuImage vulkanImage)
                || !knownImages.contains(vulkanImage)
                || vulkanImage.isClosed()) {
            throw new IllegalArgumentException("图像不属于本后端，或已经关闭");
        }
        return vulkanImage;
    }

    /**
     * 校验管线属于本后端且尚未关闭。
     *
     * @param pipeline 管线
     * @return Vulkan 管线
     */
    private VulkanGpuPipeline requirePipeline(GpuPipeline pipeline) {
        if (!(pipeline instanceof VulkanGpuPipeline vulkanPipeline)
                || !knownPipelines.contains(vulkanPipeline)
                || vulkanPipeline.isClosed()) {
            throw new IllegalArgumentException("管线不属于本后端，或已经关闭");
        }
        return vulkanPipeline;
    }

    /**
     * 要求当前没有未结束的帧。
     *
     * @param action 操作说明
     */
    private void ensureNoFrame(String action) {
        if (currentFrame != null) {
            throw new IllegalStateException("不能在未结束的帧中" + action);
        }
    }

    /**
     * 要求当前有未结束的帧。
     *
     * @param action 操作说明
     */
    private void ensureFrame(String action) {
        if (currentFrame == null || activeSlot == null) {
            throw new IllegalStateException("必须先开始一帧才能" + action);
        }
    }

    /** 关闭后拒绝再使用。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("Vulkan 渲染后端已经关闭");
        }
    }

    /**
     * 关闭一项资源；关闭失败时包装为渲染异常。
     *
     * @param resource 资源
     */
    private static void closeQuietly(AutoCloseable resource) {
        try {
            resource.close();
        } catch (Exception exception) {
            throw new RenderException("关闭 GPU 资源失败", exception);
        }
    }

    /**
     * 校验清除色分量。
     *
     * @param value 分量
     * @return 是否合法
     */
    private static boolean validChannel(float value) {
        return Float.isFinite(value) && value >= 0.0f && value <= 1.0f;
    }

    /**
     * 校验画布尺寸。
     *
     * @param width 宽
     * @param height 高
     */
    private static void requirePositiveSize(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("画布尺寸必须为正: " + width + "x" + height);
        }
    }

    /** 传输命令录制回调。 */
    @FunctionalInterface
    private interface CommandRecorder {

        /**
         * 向命令缓冲写入传输命令。
         *
         * @param command 命令缓冲
         */
        void record(VkCommandBuffer command);
    }
}
