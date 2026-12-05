package org.openra2.renderer.vulkan;

import static org.lwjgl.vulkan.KHRSurface.VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
import static org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_FIFO_KHR;
import static org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR;
import static org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_STRUCTURE_TYPE_PRESENT_INFO_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkAcquireNextImageKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkCreateSwapchainKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkDestroySwapchainKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkGetSwapchainImagesKHR;
import static org.lwjgl.vulkan.KHRSwapchain.vkQueuePresentKHR;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_LOAD_OP_CLEAR;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_LOAD_OP_DONT_CARE;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_STORE_OP_DONT_CARE;
import static org.lwjgl.vulkan.VK10.VK_ATTACHMENT_STORE_OP_STORE;
import static org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE;
import static org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ZERO;
import static org.lwjgl.vulkan.VK10.VK_BLEND_OP_ADD;
import static org.lwjgl.vulkan.VK10.VK_BORDER_COLOR_INT_TRANSPARENT_BLACK;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_A_BIT;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_B_BIT;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_G_BIT;
import static org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_R_BIT;
import static org.lwjgl.vulkan.VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
import static org.lwjgl.vulkan.VK10.VK_COMPARE_OP_ALWAYS;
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
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_UNDEFINED;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_VIEW_TYPE_2D;
import static org.lwjgl.vulkan.VK10.VK_INDEX_TYPE_UINT16;
import static org.lwjgl.vulkan.VK10.VK_LOGIC_OP_COPY;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_BIND_POINT_GRAPHICS;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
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
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO;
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
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
import static org.lwjgl.vulkan.VK10.VK_SUBPASS_CONTENTS_INLINE;
import static org.lwjgl.vulkan.VK10.VK_SUBPASS_EXTERNAL;
import static org.lwjgl.vulkan.VK10.VK_VERTEX_INPUT_RATE_INSTANCE;
import static org.lwjgl.vulkan.VK10.VK_VERTEX_INPUT_RATE_VERTEX;
import static org.lwjgl.vulkan.VK10.vkAllocateDescriptorSets;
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
import static org.lwjgl.vulkan.VK10.vkCreateDescriptorPool;
import static org.lwjgl.vulkan.VK10.vkCreateDescriptorSetLayout;
import static org.lwjgl.vulkan.VK10.vkCreateFramebuffer;
import static org.lwjgl.vulkan.VK10.vkCreateGraphicsPipelines;
import static org.lwjgl.vulkan.VK10.vkCreateImageView;
import static org.lwjgl.vulkan.VK10.vkCreatePipelineLayout;
import static org.lwjgl.vulkan.VK10.vkCreateRenderPass;
import static org.lwjgl.vulkan.VK10.vkCreateSampler;
import static org.lwjgl.vulkan.VK10.vkCreateShaderModule;
import static org.lwjgl.vulkan.VK10.vkDestroyDescriptorPool;
import static org.lwjgl.vulkan.VK10.vkDestroyDescriptorSetLayout;
import static org.lwjgl.vulkan.VK10.vkDestroyFence;
import static org.lwjgl.vulkan.VK10.vkDestroyFramebuffer;
import static org.lwjgl.vulkan.VK10.vkDestroyImageView;
import static org.lwjgl.vulkan.VK10.vkDestroyPipelineLayout;
import static org.lwjgl.vulkan.VK10.vkDestroyRenderPass;
import static org.lwjgl.vulkan.VK10.vkDestroySampler;
import static org.lwjgl.vulkan.VK10.vkDestroyShaderModule;
import static org.lwjgl.vulkan.VK10.vkEndCommandBuffer;
import static org.lwjgl.vulkan.VK10.vkFreeCommandBuffers;
import static org.lwjgl.vulkan.VK10.vkQueueSubmit;
import static org.lwjgl.vulkan.VK10.vkResetCommandBuffer;
import static org.lwjgl.vulkan.VK10.vkResetDescriptorPool;
import static org.lwjgl.vulkan.VK10.vkUpdateDescriptorSets;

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
import org.lwjgl.vulkan.VkDescriptorImageInfo;
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo;
import org.lwjgl.vulkan.VkDescriptorPoolSize;
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo;
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding;
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo;
import org.lwjgl.vulkan.VkExtent2D;
import org.lwjgl.vulkan.VkFramebufferCreateInfo;
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo;
import org.lwjgl.vulkan.VkImageBlit;
import org.lwjgl.vulkan.VkImageMemoryBarrier;
import org.lwjgl.vulkan.VkImageViewCreateInfo;
import org.lwjgl.vulkan.VkOffset3D;
import org.lwjgl.vulkan.VkPipelineColorBlendAttachmentState;
import org.lwjgl.vulkan.VkPipelineColorBlendStateCreateInfo;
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
import org.lwjgl.vulkan.VkWriteDescriptorSet;
import org.openra2.core.api.AssetBytes;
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

/**
 * Vulkan 图形后端：在离屏颜色附件上完成绘制，必要时再 blit 到交换链呈现。
 *
 * <p>上层只能通过 {@link RenderBackend} 使用本类。本类型不是线程安全的，由客户端主线程持有。
 */
public final class VulkanRenderBackend implements RenderBackend {

    private static final int SAMPLED_BINDING_COUNT = 2;
    private static final int DESCRIPTOR_SETS = 16;
    private static final long INSTANCE_STRIDE = 40L;

    private final VulkanDevice device;
    private final long renderPass;
    private final long sampler;
    private final long descriptorSetLayout;
    private final long pipelineLayout;
    private final long descriptorPool;
    private final VkCommandBuffer commandBuffer;
    private final long frameFence;
    private final List<AutoCloseable> owned = new ArrayList<>();
    private final Set<GpuBuffer> knownBuffers = new LinkedHashSet<>();
    private final Set<GpuImage> knownImages = new LinkedHashSet<>();
    private final Set<GpuPipeline> knownPipelines = new LinkedHashSet<>();

    private int width;
    private int height;
    private float clearRed;
    private float clearGreen;
    private float clearBlue;
    private float clearAlpha = 1.0f;
    private VulkanGpuImage colorTarget;
    private long framebuffer;
    private VulkanGpuBuffer readbackBuffer;
    private boolean colorReady;
    private FrameToken currentFrame;
    private long nextFrameSequence;
    private long boundDescriptorSet;
    private boolean closed;

    private long swapchain;
    private int swapchainFormat = VK_FORMAT_B8G8R8A8_UNORM;
    private long[] swapchainImages = new long[0];
    private long[] swapchainViews = new long[0];
    private int[] swapchainLayouts = new int[0];
    private int currentSwapchainImage;

    /**
     * 创建固定尺寸的离屏后端。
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
            return new VulkanRenderBackend(created, width, height);
        } catch (RuntimeException exception) {
            created.close();
            throw exception;
        }
    }

    /**
     * 为已经创建的、使用 {@code GLFW_NO_API} 的窗口创建可呈现的后端。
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
            return new VulkanRenderBackend(created, width, height);
        } catch (RuntimeException exception) {
            created.close();
            throw exception;
        }
    }

    /**
     * 完成渲染通道、离屏附件和描述符布局的创建。
     *
     * @param device 已初始化的设备
     * @param width 宽度
     * @param height 高度
     */
    private VulkanRenderBackend(VulkanDevice device, int width, int height) {
        this.device = device;
        this.width = width;
        this.height = height;
        this.renderPass = createRenderPass();
        this.sampler = createSampler();
        this.descriptorSetLayout = createDescriptorSetLayout();
        this.pipelineLayout = createPipelineLayout();
        this.descriptorPool = createDescriptorPool();
        this.commandBuffer = device.allocatePrimaryCommandBuffer();
        this.frameFence = device.createFence(true);
        createColorResources();
        if (device.hasSurface()) {
            createSwapchain();
        }
    }

    /**
     * 返回当前离屏画布宽度。
     *
     * @return 宽度
     * @throws IllegalStateException 若后端已经关闭
     */
    public int width() {
        ensureOpen();
        return width;
    }

    /**
     * 返回当前离屏画布高度。
     *
     * @return 高度
     * @throws IllegalStateException 若后端已经关闭
     */
    public int height() {
        ensureOpen();
        return height;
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
        ensureNoFrame("写入缓冲");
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
    public GpuImage createImage(ImageDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        ensureOpen();
        ensureNoFrame("创建图像");
        if (descriptor.mipLevels() != 1) {
            throw new RenderException("本阶段只支持单层 mip 图像，实际为 " + descriptor.mipLevels());
        }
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
        ensureOpen();
        ensureNoFrame("写入图像");
        VulkanGpuImage vulkanImage = requireImage(image);
        int expected = vulkanImage.format().packedSize(vulkanImage.width(), vulkanImage.height());
        if (pixels.size() != expected) {
            throw new IllegalArgumentException("图像字节数应为 " + expected + "，实际为 " + pixels.size());
        }
        VulkanGpuBuffer staging =
                VulkanGpuBuffer.allocate(device, pixels.size(), BufferUsage.UNIFORM, true);
        try {
            staging.write(0L, pixels.toByteArray());
            submitOneTime(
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
                            region.imageOffset().set(0, 0, 0);
                            region.imageExtent().set(vulkanImage.width(), vulkanImage.height(), 1);
                            vkCmdCopyBufferToImage(
                                    command,
                                    staging.handle(),
                                    vulkanImage.handle(),
                                    VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                                    region);
                        }
                        transition(command, vulkanImage, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
                    });
        } finally {
            staging.close();
        }
    }

    @Override
    public GpuPipeline createPipeline(PipelineDescriptor descriptor) {
        Objects.requireNonNull(descriptor, "descriptor");
        ensureOpen();
        ensureNoFrame("创建管线");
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
                        VkVertexInputAttributeDescription.calloc(5, stack);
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
                attributes.get(3).location(3).binding(1).format(VK_FORMAT_R32_UINT).offset(32);
                attributes.get(4).location(4).binding(1).format(VK_FORMAT_R32_UINT).offset(36);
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
                // 混合公式：dstRGB * (1 - srcA) + srcRGB。不透明精灵输出 alpha=1 直接覆盖，
                // 官方阴影实例输出 (0,0,0,0.5) 使目标像素减半，与软件路径保持一致。
                VkPipelineColorBlendAttachmentState.Buffer blendAttachment =
                        VkPipelineColorBlendAttachmentState.calloc(1, stack)
                                .colorWriteMask(
                                        VK_COLOR_COMPONENT_R_BIT
                                                | VK_COLOR_COMPONENT_G_BIT
                                                | VK_COLOR_COMPONENT_B_BIT
                                                | VK_COLOR_COMPONENT_A_BIT)
                                .blendEnable(true)
                                .srcColorBlendFactor(VK_BLEND_FACTOR_ONE)
                                .dstColorBlendFactor(VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA)
                                .colorBlendOp(VK_BLEND_OP_ADD)
                                .srcAlphaBlendFactor(VK_BLEND_FACTOR_ZERO)
                                .dstAlphaBlendFactor(VK_BLEND_FACTOR_ONE)
                                .alphaBlendOp(VK_BLEND_OP_ADD);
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
        device.waitAndReset(frameFence);
        colorReady = false;
        boundDescriptorSet = 0L;
        VulkanAvailability.check(
                vkResetDescriptorPool(device.logicalDevice(), descriptorPool, 0),
                "vkResetDescriptorPool");
        vkResetCommandBuffer(commandBuffer, 0);
        if (device.hasSurface()) {
            acquireSwapchainImage();
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkCommandBufferBeginInfo beginInfo =
                    VkCommandBufferBeginInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO);
            VulkanAvailability.check(
                    vkBeginCommandBuffer(commandBuffer, beginInfo), "vkBeginCommandBuffer");
            transition(commandBuffer, colorTarget, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            VkClearValue.Buffer clear = VkClearValue.calloc(1, stack);
            clear.get(0)
                    .color()
                    .float32(0, clearRed)
                    .float32(1, clearGreen)
                    .float32(2, clearBlue)
                    .float32(3, clearAlpha);
            VkRenderPassBeginInfo passBegin =
                    VkRenderPassBeginInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO)
                            .renderPass(renderPass)
                            .framebuffer(framebuffer)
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
        currentFrame = new FrameToken(nextFrameSequence++);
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
        if (currentFrame == null) {
            throw new IllegalStateException("当前没有未结束的帧");
        }
        if (token.sequence() != currentFrame.sequence()) {
            throw new IllegalArgumentException(
                    "帧标记不匹配: " + token.sequence() + " != " + currentFrame.sequence());
        }
        vkCmdEndRenderPass(commandBuffer);
        colorTarget.setLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        copyColorToReadback();
        if (device.hasSurface()) {
            blitToSwapchain();
        }
        VulkanAvailability.check(vkEndCommandBuffer(commandBuffer), "vkEndCommandBuffer");
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer buffers = stack.pointers(commandBuffer);
            VkSubmitInfo submit =
                    VkSubmitInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_SUBMIT_INFO)
                            .pCommandBuffers(buffers);
            VulkanAvailability.check(
                    vkQueueSubmit(device.graphicsQueue(), submit, frameFence), "vkQueueSubmit");
        }
        device.waitFence(frameFence);
        colorReady = true;
        currentFrame = null;
        if (device.hasSurface()) {
            presentSwapchain();
        }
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
        List<VulkanGpuImage> vulkanImages = new ArrayList<>();
        for (GpuImage image : images) {
            Objects.requireNonNull(image, "images element");
            vulkanImages.add(requireImage(image));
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
            boundDescriptorSet = pSet.get(0);
            for (int i = 0; i < vulkanImages.size(); i++) {
                VulkanGpuImage image = vulkanImages.get(i);
                VkDescriptorImageInfo.Buffer info = VkDescriptorImageInfo.calloc(1, stack);
                info.sampler(sampler)
                        .imageView(image.view())
                        .imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
                VkWriteDescriptorSet.Buffer write = VkWriteDescriptorSet.calloc(1, stack);
                write.get(0)
                        .sType(VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET)
                        .dstSet(boundDescriptorSet)
                        .dstBinding(i)
                        .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                        .descriptorCount(1)
                        .pImageInfo(info);
                vkUpdateDescriptorSets(device.logicalDevice(), write, null);
            }
        }
    }

    @Override
    public AssetBytes readColorPixels() {
        ensureOpen();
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
        destroyColorResources();
        createColorResources();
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
        destroyColorResources();
        destroySwapchain();
        vkDestroyDescriptorPool(device.logicalDevice(), descriptorPool, null);
        vkDestroyPipelineLayout(device.logicalDevice(), pipelineLayout, null);
        vkDestroyDescriptorSetLayout(device.logicalDevice(), descriptorSetLayout, null);
        vkDestroySampler(device.logicalDevice(), sampler, null);
        vkDestroyRenderPass(device.logicalDevice(), renderPass, null);
        vkFreeCommandBuffers(device.logicalDevice(), device.commandPool(), commandBuffer);
        vkDestroyFence(device.logicalDevice(), frameFence, null);
        device.close();
        closed = true;
    }

    /** 创建离屏颜色附件、帧缓冲和读回缓冲。 */
    private void createColorResources() {
        colorTarget = VulkanGpuImage.allocateColorTarget(device, width, height);
        framebuffer = createFramebuffer(colorTarget.view());
        readbackBuffer =
                VulkanGpuBuffer.allocate(
                        device, (long) width * height * 4L, BufferUsage.UNIFORM, false);
    }

    /** 销毁离屏颜色资源。 */
    private void destroyColorResources() {
        device.waitIdle();
        if (framebuffer != 0L) {
            vkDestroyFramebuffer(device.logicalDevice(), framebuffer, null);
            framebuffer = 0L;
        }
        if (colorTarget != null) {
            colorTarget.close();
            colorTarget = null;
        }
        if (readbackBuffer != null) {
            readbackBuffer.close();
            readbackBuffer = null;
        }
    }

    /**
     * 创建针对单张颜色附件的帧缓冲。
     *
     * @param view 颜色视图
     * @return 帧缓冲
     */
    private long createFramebuffer(long view) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkFramebufferCreateInfo createInfo =
                    VkFramebufferCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO)
                            .renderPass(renderPass)
                            .pAttachments(stack.longs(view))
                            .width(width)
                            .height(height)
                            .layers(1);
            LongBuffer pFramebuffer = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateFramebuffer(device.logicalDevice(), createInfo, null, pFramebuffer),
                    "vkCreateFramebuffer");
            return pFramebuffer.get(0);
        }
    }

    /**
     * 创建渲染通道。
     *
     * @return 渲染通道
     */
    private long createRenderPass() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkAttachmentDescription.Buffer attachment = VkAttachmentDescription.calloc(1, stack);
            attachment
                    .get(0)
                    .format(VK_FORMAT_R8G8B8A8_UNORM)
                    .samples(VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                    .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_DONT_CARE)
                    .stencilStoreOp(VK_ATTACHMENT_STORE_OP_DONT_CARE)
                    .initialLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                    .finalLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            VkAttachmentReference.Buffer colorRef = VkAttachmentReference.calloc(1, stack);
            colorRef.get(0).attachment(0).layout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            VkSubpassDescription.Buffer subpass = VkSubpassDescription.calloc(1, stack);
            subpass.pipelineBindPoint(VK_PIPELINE_BIND_POINT_GRAPHICS).pColorAttachments(colorRef);
            VkSubpassDependency.Buffer dependency = VkSubpassDependency.calloc(1, stack);
            dependency
                    .srcSubpass(VK_SUBPASS_EXTERNAL)
                    .dstSubpass(0)
                    .srcStageMask(VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT)
                    .dstStageMask(VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT)
                    .srcAccessMask(0)
                    .dstAccessMask(VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT);
            VkRenderPassCreateInfo createInfo =
                    VkRenderPassCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO)
                            .pAttachments(attachment)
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
     * 创建描述符池。
     *
     * @return 描述符池
     */
    private long createDescriptorPool() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkDescriptorPoolSize.Buffer sizes = VkDescriptorPoolSize.calloc(1, stack);
            sizes.get(0)
                    .type(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                    .descriptorCount(DESCRIPTOR_SETS * SAMPLED_BINDING_COUNT);
            VkDescriptorPoolCreateInfo createInfo =
                    VkDescriptorPoolCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO)
                            .pPoolSizes(sizes)
                            .maxSets(DESCRIPTOR_SETS);
            LongBuffer pPool = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateDescriptorPool(device.logicalDevice(), createInfo, null, pPool),
                    "vkCreateDescriptorPool");
            return pPool.get(0);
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

    /** 把颜色附件复制到主机可见的读回缓冲。 */
    private void copyColorToReadback() {
        transition(commandBuffer, colorTarget, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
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
                    colorTarget.handle(),
                    VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                    readbackBuffer.handle(),
                    region);
        }
    }

    /** 把离屏颜色附件 blit 到当前交换链图像。 */
    private void blitToSwapchain() {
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
            blit.dstOffsets(1, VkOffset3D.calloc(stack).set(width, height, 1));
            vkCmdBlitImage(
                    commandBuffer,
                    colorTarget.handle(),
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

    /** 获取下一张交换链图像；过期时重建后再取。 */
    private void acquireSwapchainImage() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer pIndex = stack.mallocInt(1);
            int result =
                    vkAcquireNextImageKHR(
                            device.logicalDevice(),
                            swapchain,
                            10_000_000_000L,
                            0L,
                            frameFence,
                            pIndex);
            if (result == org.lwjgl.vulkan.KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR
                    || result == org.lwjgl.vulkan.KHRSwapchain.VK_SUBOPTIMAL_KHR) {
                device.waitIdle();
                vkResetFencesSafe();
                destroySwapchain();
                createSwapchain();
                result =
                        vkAcquireNextImageKHR(
                                device.logicalDevice(),
                                swapchain,
                                10_000_000_000L,
                                0L,
                                frameFence,
                                pIndex);
            }
            VulkanAvailability.check(result, "vkAcquireNextImageKHR");
            currentSwapchainImage = pIndex.get(0);
            // acquire 使用了 frameFence，beginFrame 开头已经 waitAndReset，这里再次把它变成已信号后由后续 submit 使用。
            device.waitAndReset(frameFence);
        }
    }

    /** 在 acquire 重建路径中复位可能已被使用的围栏。 */
    private void vkResetFencesSafe() {
        try {
            device.waitAndReset(frameFence);
        } catch (RuntimeException exception) {
            // 围栏尚未提交时等待会超时；此时它仍是未信号或已信号的已知状态，后面会重新等待。
            if (!exception.getMessage().contains("vkWaitForFences")) {
                throw exception;
            }
        }
    }

    /** 把当前交换链图像呈现到窗口。 */
    private void presentSwapchain() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPresentInfoKHR presentInfo =
                    VkPresentInfoKHR.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_PRESENT_INFO_KHR)
                            .pSwapchains(stack.longs(swapchain))
                            .swapchainCount(1)
                            .pImageIndices(stack.ints(currentSwapchainImage));
            int result = vkQueuePresentKHR(device.graphicsQueue(), presentInfo);
            if (result == org.lwjgl.vulkan.KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR
                    || result == org.lwjgl.vulkan.KHRSwapchain.VK_SUBOPTIMAL_KHR) {
                device.waitIdle();
                destroySwapchain();
                createSwapchain();
                return;
            }
            VulkanAvailability.check(result, "vkQueuePresentKHR");
        }
    }

    /** 创建或重建交换链及其视图。 */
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
                                    org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT
                                            | org.lwjgl
                                                    .vulkan
                                                    .VK10
                                                    .VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT)
                            .imageSharingMode(VK_SHARING_MODE_EXCLUSIVE)
                            .preTransform(capabilities.currentTransform())
                            .compositeAlpha(VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
                            .presentMode(VK_PRESENT_MODE_FIFO_KHR)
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
            swapchainImages = new long[swapCount.get(0)];
            swapchainViews = new long[swapCount.get(0)];
            swapchainLayouts = new int[swapCount.get(0)];
            for (int i = 0; i < swapchainImages.length; i++) {
                swapchainImages[i] = images.get(i);
                swapchainLayouts[i] = VK_IMAGE_LAYOUT_UNDEFINED;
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

    /** 销毁交换链及其视图。 */
    private void destroySwapchain() {
        if (swapchainViews != null) {
            for (long view : swapchainViews) {
                if (view != 0L) {
                    vkDestroyImageView(device.logicalDevice(), view, null);
                }
            }
        }
        if (swapchain != 0L) {
            vkDestroySwapchainKHR(device.logicalDevice(), swapchain, null);
            swapchain = 0L;
        }
        swapchainImages = new long[0];
        swapchainViews = new long[0];
        swapchainLayouts = new int[0];
    }

    /**
     * 记录并提交一次性命令。
     *
     * @param recorder 录制回调
     */
    private void submitOneTime(CommandRecorder recorder) {
        device.waitIdle();
        vkResetCommandBuffer(commandBuffer, 0);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkCommandBufferBeginInfo beginInfo =
                    VkCommandBufferBeginInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO)
                            .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT);
            VulkanAvailability.check(
                    vkBeginCommandBuffer(commandBuffer, beginInfo), "vkBeginCommandBuffer");
            recorder.record(commandBuffer);
            VulkanAvailability.check(vkEndCommandBuffer(commandBuffer), "vkEndCommandBuffer");
            PointerBuffer buffers = stack.pointers(commandBuffer);
            VkSubmitInfo submit =
                    VkSubmitInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_SUBMIT_INFO)
                            .pCommandBuffers(buffers);
            VulkanAvailability.check(
                    vkQueueSubmit(device.graphicsQueue(), submit, 0L), "vkQueueSubmit");
        }
        device.waitIdle();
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
        if (currentFrame == null) {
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

    /** 一次性命令录制回调。 */
    @FunctionalInterface
    private interface CommandRecorder {

        /**
         * 向命令缓冲写入命令。
         *
         * @param command 命令缓冲
         */
        void record(VkCommandBuffer command);
    }
}
