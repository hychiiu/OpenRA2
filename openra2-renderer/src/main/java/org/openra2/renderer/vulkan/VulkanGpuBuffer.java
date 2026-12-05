package org.openra2.renderer.vulkan;

import static org.lwjgl.util.vma.Vma.VMA_ALLOCATION_CREATE_HOST_ACCESS_SEQUENTIAL_WRITE_BIT;
import static org.lwjgl.util.vma.Vma.VMA_ALLOCATION_CREATE_MAPPED_BIT;
import static org.lwjgl.util.vma.Vma.VMA_MEMORY_USAGE_AUTO;
import static org.lwjgl.util.vma.Vma.vmaCreateBuffer;
import static org.lwjgl.util.vma.Vma.vmaDestroyBuffer;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_SHARING_MODE_EXCLUSIVE;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.Objects;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.util.vma.VmaAllocationInfo;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.openra2.renderer.api.BufferUsage;
import org.openra2.renderer.api.GpuBuffer;

/** 由 VMA 分配的、可映射的 GPU 缓冲。 */
final class VulkanGpuBuffer implements GpuBuffer {

    private final VulkanDevice device;
    private final long handle;
    private final long allocation;
    private final long sizeInBytes;
    private final BufferUsage usage;
    private final ByteBuffer mapped;
    private boolean closed;

    /**
     * 分配一个主机可见的缓冲。
     *
     * @param device 设备，不得为 {@code null}
     * @param sizeInBytes 字节数，必须为正
     * @param usage 用途，不得为 {@code null}
     * @param transferSource 是否还要作为传输源（例如读回或图像上传中转）
     * @return 缓冲，永不为 {@code null}
     * @throws NullPointerException 若设备或用途为 {@code null}
     * @throws IllegalArgumentException 若大小不是正数
     */
    static VulkanGpuBuffer allocate(
            VulkanDevice device, long sizeInBytes, BufferUsage usage, boolean transferSource) {
        Objects.requireNonNull(device, "device");
        Objects.requireNonNull(usage, "usage");
        if (sizeInBytes <= 0L || sizeInBytes > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("缓冲大小必须位于 (0, Integer.MAX_VALUE]: " + sizeInBytes);
        }
        int vkUsage = usageBits(usage);
        if (transferSource) {
            vkUsage |= VK_BUFFER_USAGE_TRANSFER_SRC_BIT;
        }
        vkUsage |= VK_BUFFER_USAGE_TRANSFER_DST_BIT;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkBufferCreateInfo bufferInfo =
                    VkBufferCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                            .size(sizeInBytes)
                            .usage(vkUsage)
                            .sharingMode(VK_SHARING_MODE_EXCLUSIVE);
            VmaAllocationCreateInfo allocationInfo =
                    VmaAllocationCreateInfo.calloc(stack)
                            .usage(VMA_MEMORY_USAGE_AUTO)
                            .flags(
                                    VMA_ALLOCATION_CREATE_HOST_ACCESS_SEQUENTIAL_WRITE_BIT
                                            | VMA_ALLOCATION_CREATE_MAPPED_BIT);
            LongBuffer pBuffer = stack.mallocLong(1);
            PointerBuffer pAllocation = stack.mallocPointer(1);
            VmaAllocationInfo created = VmaAllocationInfo.calloc(stack);
            VulkanAvailability.check(
                    vmaCreateBuffer(
                            device.allocator(),
                            bufferInfo,
                            allocationInfo,
                            pBuffer,
                            pAllocation,
                            created),
                    "vmaCreateBuffer");
            long mappedAddress = created.pMappedData();
            if (mappedAddress == 0L) {
                vmaDestroyBuffer(device.allocator(), pBuffer.get(0), pAllocation.get(0));
                throw new org.openra2.renderer.api.RenderException("VMA 未能映射主机可见缓冲");
            }
            ByteBuffer mapped = MemoryUtil.memByteBuffer(mappedAddress, (int) sizeInBytes);
            return new VulkanGpuBuffer(
                    device, pBuffer.get(0), pAllocation.get(0), sizeInBytes, usage, mapped);
        }
    }

    /**
     * 保存句柄。
     *
     * @param device 设备
     * @param handle 缓冲
     * @param allocation 分配
     * @param sizeInBytes 大小
     * @param usage 用途
     * @param mapped 映射视图
     */
    private VulkanGpuBuffer(
            VulkanDevice device,
            long handle,
            long allocation,
            long sizeInBytes,
            BufferUsage usage,
            ByteBuffer mapped) {
        this.device = device;
        this.handle = handle;
        this.allocation = allocation;
        this.sizeInBytes = sizeInBytes;
        this.usage = usage;
        this.mapped = mapped;
    }

    /**
     * 返回 Vulkan 缓冲句柄。
     *
     * @return 句柄
     */
    long handle() {
        ensureOpen();
        return handle;
    }

    /**
     * 把字节写入已映射的内存。
     *
     * @param offset 偏移
     * @param data 数据
     */
    void write(long offset, byte[] data) {
        ensureOpen();
        mapped.clear();
        mapped.position((int) offset);
        mapped.put(data);
        mapped.clear();
    }

    /**
     * 把 {@link ByteBuffer} 的当前可读区间写入已映射的内存，不改动源缓冲游标。
     *
     * @param offset 偏移
     * @param data 源字节缓冲
     */
    void write(long offset, ByteBuffer data) {
        Objects.requireNonNull(data, "data");
        ensureOpen();
        int remaining = data.remaining();
        if (offset < 0L || offset > sizeInBytes - remaining) {
            throw new IllegalArgumentException(
                    "写入区间超出缓冲: offset="
                            + offset
                            + ", size="
                            + remaining
                            + ", buffer="
                            + sizeInBytes);
        }
        if (remaining == 0) {
            return;
        }
        ByteBuffer view = data.slice();
        mapped.clear();
        mapped.position((int) offset);
        mapped.put(view);
        mapped.clear();
    }

    /**
     * 从已映射的内存读出字节。
     *
     * @param offset 偏移
     * @param destination 目标数组，不得为 {@code null}
     * @throws NullPointerException 若 {@code destination} 为 {@code null}
     * @throws IllegalArgumentException 若区间超出缓冲
     * @throws IllegalStateException 若缓冲已经关闭
     */
    void read(long offset, byte[] destination) {
        java.util.Objects.requireNonNull(destination, "destination");
        ensureOpen();
        if (offset < 0L || offset > sizeInBytes - destination.length) {
            throw new IllegalArgumentException(
                    "读取区间超出缓冲: offset=" + offset + ", size=" + destination.length);
        }
        mapped.clear();
        mapped.position((int) offset);
        mapped.get(destination);
        mapped.clear();
    }

    @Override
    public long sizeInBytes() {
        return sizeInBytes;
    }

    @Override
    public BufferUsage usage() {
        return usage;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        vmaDestroyBuffer(device.allocator(), handle, allocation);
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
            throw new IllegalStateException("GPU 缓冲已经关闭");
        }
    }

    /**
     * 把用途映射为 Vulkan 标志。
     *
     * @param usage 用途
     * @return 标志
     */
    private static int usageBits(BufferUsage usage) {
        return switch (usage) {
            case VERTEX -> VK_BUFFER_USAGE_VERTEX_BUFFER_BIT;
            case INDEX -> VK_BUFFER_USAGE_INDEX_BUFFER_BIT;
            case UNIFORM -> VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;
        };
    }
}
