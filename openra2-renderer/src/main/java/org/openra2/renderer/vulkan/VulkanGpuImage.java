package org.openra2.renderer.vulkan;

import static org.lwjgl.util.vma.Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE;
import static org.lwjgl.util.vma.Vma.vmaCreateImage;
import static org.lwjgl.util.vma.Vma.vmaDestroyImage;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_SHADER_READ_BIT;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_TRANSFER_READ_BIT;
import static org.lwjgl.vulkan.VK10.VK_ACCESS_TRANSFER_WRITE_BIT;
import static org.lwjgl.vulkan.VK10.VK_COMPONENT_SWIZZLE_IDENTITY;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_UNORM;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8_UNORM;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_R8_UNORM;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_COLOR_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_DEPTH_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_UNDEFINED;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_TILING_OPTIMAL;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_TYPE_2D;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_SAMPLED_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_VIEW_TYPE_2D;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT;
import static org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_TRANSFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_SAMPLE_COUNT_1_BIT;
import static org.lwjgl.vulkan.VK10.VK_SHARING_MODE_EXCLUSIVE;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.vkCreateImageView;
import static org.lwjgl.vulkan.VK10.vkDestroyImageView;

import java.nio.LongBuffer;
import java.util.Objects;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.KHRSwapchain;
import org.lwjgl.vulkan.VkImageCreateInfo;
import org.lwjgl.vulkan.VkImageViewCreateInfo;
import org.openra2.renderer.api.GpuImage;
import org.openra2.renderer.api.ImageFormat;

/** 由 VMA 分配的二维 GPU 图像及其视图。 */
final class VulkanGpuImage implements GpuImage {

    private final VulkanDevice device;
    private final long handle;
    private final long allocation;
    private final long view;
    private final int width;
    private final int height;
    private final ImageFormat format;
    private final int vkFormat;
    private int layout;
    private boolean closed;

    /**
     * 分配一块采样纹理，用途包含采样和传输目标。
     *
     * @param device 设备，不得为 {@code null}
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param format 格式，不得为 {@code null}
     * @return 图像，永不为 {@code null}
     * @throws NullPointerException 若设备或格式为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数
     */
    static VulkanGpuImage allocateSampled(
            VulkanDevice device, int width, int height, ImageFormat format) {
        Objects.requireNonNull(format, "format");
        int usage = VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT;
        return allocate(
                device,
                width,
                height,
                format,
                toVkFormat(format),
                usage,
                VK_IMAGE_ASPECT_COLOR_BIT);
    }

    /**
     * 分配一块离屏颜色附件，用途包含颜色、传输源和传输目标。
     *
     * @param device 设备，不得为 {@code null}
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @return 图像，永不为 {@code null}
     * @throws NullPointerException 若设备为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数
     */
    static VulkanGpuImage allocateColorTarget(VulkanDevice device, int width, int height) {
        int usage =
                VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT
                        | VK_IMAGE_USAGE_TRANSFER_SRC_BIT
                        | VK_IMAGE_USAGE_TRANSFER_DST_BIT;
        return allocate(
                device,
                width,
                height,
                ImageFormat.R8G8B8A8_UNORM,
                VK_FORMAT_R8G8B8A8_UNORM,
                usage,
                VK_IMAGE_ASPECT_COLOR_BIT);
    }

    /**
     * 分配一块离屏深度附件，仅供当前渲染通道内部进行像素级深度测试与写入。
     *
     * @param device 设备，不得为 {@code null}
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param vkDepthFormat 物理设备支持的 Vulkan 深度格式
     * @return 深度附件图像，永不为 {@code null}
     */
    static VulkanGpuImage allocateDepthTarget(
            VulkanDevice device, int width, int height, int vkDepthFormat) {
        return allocate(
                device,
                width,
                height,
                ImageFormat.R8G8B8A8_UNORM,
                vkDepthFormat,
                VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT,
                VK_IMAGE_ASPECT_DEPTH_BIT);
    }

    /**
     * 分配图像并创建视图。
     *
     * @param device 设备
     * @param width 宽度
     * @param height 高度
     * @param format 引擎格式
     * @param vkFormat Vulkan 格式
     * @param usage 用途标志
     * @param aspectMask 图像视图 aspect 掩码
     * @return 图像
     */
    private static VulkanGpuImage allocate(
            VulkanDevice device,
            int width,
            int height,
            ImageFormat format,
            int vkFormat,
            int usage,
            int aspectMask) {
        Objects.requireNonNull(device, "device");
        Objects.requireNonNull(format, "format");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("图像尺寸必须为正: " + width + "x" + height);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkImageCreateInfo imageInfo =
                    VkImageCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO)
                            .imageType(VK_IMAGE_TYPE_2D)
                            .mipLevels(1)
                            .arrayLayers(1)
                            .format(vkFormat)
                            .tiling(VK_IMAGE_TILING_OPTIMAL)
                            .initialLayout(VK_IMAGE_LAYOUT_UNDEFINED)
                            .usage(usage)
                            .samples(VK_SAMPLE_COUNT_1_BIT)
                            .sharingMode(VK_SHARING_MODE_EXCLUSIVE);
            imageInfo.extent().set(width, height, 1);
            VmaAllocationCreateInfo allocationInfo =
                    VmaAllocationCreateInfo.calloc(stack)
                            .usage(VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            LongBuffer pImage = stack.mallocLong(1);
            PointerBuffer pAllocation = stack.mallocPointer(1);
            VulkanAvailability.check(
                    vmaCreateImage(
                            device.allocator(),
                            imageInfo,
                            allocationInfo,
                            pImage,
                            pAllocation,
                            null),
                    "vmaCreateImage");
            long image = pImage.get(0);
            long allocation = pAllocation.get(0);
            VkImageViewCreateInfo viewInfo =
                    VkImageViewCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO)
                            .image(image)
                            .viewType(VK_IMAGE_VIEW_TYPE_2D)
                            .format(vkFormat);
            viewInfo.subresourceRange()
                    .aspectMask(aspectMask)
                    .baseMipLevel(0)
                    .levelCount(1)
                    .baseArrayLayer(0)
                    .layerCount(1);
            viewInfo.components()
                    .r(VK_COMPONENT_SWIZZLE_IDENTITY)
                    .g(VK_COMPONENT_SWIZZLE_IDENTITY)
                    .b(VK_COMPONENT_SWIZZLE_IDENTITY)
                    .a(VK_COMPONENT_SWIZZLE_IDENTITY);
            LongBuffer pView = stack.mallocLong(1);
            int viewResult = vkCreateImageView(device.logicalDevice(), viewInfo, null, pView);
            if (viewResult != 0) {
                vmaDestroyImage(device.allocator(), image, allocation);
                VulkanAvailability.check(viewResult, "vkCreateImageView");
            }
            return new VulkanGpuImage(
                    device,
                    image,
                    allocation,
                    pView.get(0),
                    width,
                    height,
                    format,
                    vkFormat,
                    VK_IMAGE_LAYOUT_UNDEFINED);
        }
    }

    /**
     * 保存句柄。
     *
     * @param device 设备
     * @param handle 图像
     * @param allocation 分配
     * @param view 视图
     * @param width 宽度
     * @param height 高度
     * @param format 格式
     * @param vkFormat Vulkan 格式
     * @param layout 当前布局
     */
    private VulkanGpuImage(
            VulkanDevice device,
            long handle,
            long allocation,
            long view,
            int width,
            int height,
            ImageFormat format,
            int vkFormat,
            int layout) {
        this.device = device;
        this.handle = handle;
        this.allocation = allocation;
        this.view = view;
        this.width = width;
        this.height = height;
        this.format = format;
        this.vkFormat = vkFormat;
        this.layout = layout;
    }

    /**
     * 返回图像句柄。
     *
     * @return 句柄
     */
    long handle() {
        ensureOpen();
        return handle;
    }

    /**
     * 返回图像视图。
     *
     * @return 视图
     */
    long view() {
        ensureOpen();
        return view;
    }

    /**
     * 返回当前布局。
     *
     * @return 布局
     */
    int layout() {
        return layout;
    }

    /**
     * 记录一次布局转换已经完成。
     *
     * @param newLayout 新布局
     */
    void setLayout(int newLayout) {
        this.layout = newLayout;
    }

    /**
     * 返回 Vulkan 格式。
     *
     * @return 格式
     */
    int vkFormat() {
        return vkFormat;
    }

    /**
     * 返回布局转换时建议的源访问掩码。
     *
     * @param imageLayout 布局
     * @return 访问掩码
     */
    static int accessForLayout(int imageLayout) {
        return switch (imageLayout) {
            case VK_IMAGE_LAYOUT_UNDEFINED -> 0;
            case VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL -> VK_ACCESS_TRANSFER_WRITE_BIT;
            case VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL -> VK_ACCESS_TRANSFER_READ_BIT;
            case VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL -> VK_ACCESS_SHADER_READ_BIT;
            case VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL -> VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
            case VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL ->
                    VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT;
            case KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR -> 0;
            default -> 0;
        };
    }

    /**
     * 返回布局转换时建议的源管线阶段。
     *
     * @param imageLayout 布局
     * @return 阶段
     */
    static int stageForLayout(int imageLayout) {
        return switch (imageLayout) {
            case VK_IMAGE_LAYOUT_UNDEFINED -> VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT;
            case VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL ->
                    VK_PIPELINE_STAGE_TRANSFER_BIT;
            case VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL -> VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT;
            case VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL ->
                    VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
            case VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL ->
                    VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT;
            case KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR ->
                    VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT;
            default -> VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT;
        };
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public ImageFormat format() {
        return format;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        vkDestroyImageView(device.logicalDevice(), view, null);
        vmaDestroyImage(device.allocator(), handle, allocation);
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
            throw new IllegalStateException("GPU 图像已经关闭");
        }
    }

    /**
     * 把引擎格式映射为 Vulkan 格式。
     *
     * <p>索引与深度图集使用 {@code R8_UNORM} / {@code R8G8_UNORM}，以便片段着色器用 {@code sampler2D} 读取后再还原为 0–255
     * 值。
     *
     * @param format 引擎格式
     * @return Vulkan 格式
     */
    private static int toVkFormat(ImageFormat format) {
        return switch (format) {
            case R8_UINT -> VK_FORMAT_R8_UNORM;
            case R8G8_UINT -> VK_FORMAT_R8G8_UNORM;
            case R8G8B8A8_UNORM -> VK_FORMAT_R8G8B8A8_UNORM;
        };
    }
}
