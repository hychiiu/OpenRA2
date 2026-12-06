package org.openra2.renderer.vulkan;

import static org.lwjgl.util.vma.Vma.vmaCreateAllocator;
import static org.lwjgl.util.vma.Vma.vmaDestroyAllocator;
import static org.lwjgl.vulkan.VK10.VK_API_VERSION_1_0;
import static org.lwjgl.vulkan.VK10.VK_COMMAND_BUFFER_LEVEL_PRIMARY;
import static org.lwjgl.vulkan.VK10.VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_FENCE_CREATE_SIGNALED_BIT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_D16_UNORM;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_D24_UNORM_S8_UINT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_D32_SFLOAT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_D32_SFLOAT_S8_UINT;
import static org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_MAKE_VERSION;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_APPLICATION_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_FENCE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.vkAllocateCommandBuffers;
import static org.lwjgl.vulkan.VK10.vkCreateCommandPool;
import static org.lwjgl.vulkan.VK10.vkCreateDevice;
import static org.lwjgl.vulkan.VK10.vkCreateFence;
import static org.lwjgl.vulkan.VK10.vkCreateInstance;
import static org.lwjgl.vulkan.VK10.vkCreateSemaphore;
import static org.lwjgl.vulkan.VK10.vkDestroyCommandPool;
import static org.lwjgl.vulkan.VK10.vkDestroyDevice;
import static org.lwjgl.vulkan.VK10.vkDestroyInstance;
import static org.lwjgl.vulkan.VK10.vkDestroySemaphore;
import static org.lwjgl.vulkan.VK10.vkEnumerateDeviceExtensionProperties;
import static org.lwjgl.vulkan.VK10.vkEnumeratePhysicalDevices;
import static org.lwjgl.vulkan.VK10.vkGetDeviceQueue;
import static org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceFormatProperties;
import static org.lwjgl.vulkan.VK10.vkQueueWaitIdle;
import static org.lwjgl.vulkan.VK10.vkResetFences;
import static org.lwjgl.vulkan.VK10.vkWaitForFences;
import static org.lwjgl.vulkan.VK11.VK_API_VERSION_1_1;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFWVulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.VmaAllocatorCreateInfo;
import org.lwjgl.util.vma.VmaVulkanFunctions;
import org.lwjgl.vulkan.KHRPortabilityEnumeration;
import org.lwjgl.vulkan.KHRPortabilitySubset;
import org.lwjgl.vulkan.KHRSurface;
import org.lwjgl.vulkan.KHRSwapchain;
import org.lwjgl.vulkan.VK;
import org.lwjgl.vulkan.VkApplicationInfo;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo;
import org.lwjgl.vulkan.VkCommandPoolCreateInfo;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkDeviceCreateInfo;
import org.lwjgl.vulkan.VkDeviceQueueCreateInfo;
import org.lwjgl.vulkan.VkExtensionProperties;
import org.lwjgl.vulkan.VkFenceCreateInfo;
import org.lwjgl.vulkan.VkFormatProperties;
import org.lwjgl.vulkan.VkInstance;
import org.lwjgl.vulkan.VkInstanceCreateInfo;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkQueue;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;
import org.openra2.renderer.api.RenderException;

/**
 * 一套已经初始化的 Vulkan 实例、逻辑设备、图形队列、命令池和 VMA 分配器。
 *
 * <p>本类型不是线程安全的。关闭时会等待队列空闲再销毁对象。
 */
final class VulkanDevice implements AutoCloseable {

    private final VkInstance instance;
    private final VkPhysicalDevice physicalDevice;
    private final VkDevice logicalDevice;
    private final VkQueue graphicsQueue;
    private final int graphicsQueueFamily;
    private final long commandPool;
    private final long allocator;
    private final String deviceName;
    private final long surface;
    private final int depthFormat;
    private boolean closed;

    /**
     * 创建仅用于离屏渲染的设备，不请求交换链扩展。
     *
     * @return 设备，永不为 {@code null}
     * @throws RenderException 若无法初始化
     */
    static VulkanDevice createOffscreen() {
        return finish(createInstance(List.of()), 0L);
    }

    /**
     * 为已经创建的 GLFW 窗口创建可呈现的设备。窗口必须使用 {@code GLFW_NO_API}。
     *
     * @param window GLFW 窗口句柄，必须非 0
     * @return 设备，永不为 {@code null}
     * @throws IllegalArgumentException 若窗口句柄为空
     * @throws RenderException 若无法取得扩展、创建表面或初始化设备
     */
    static VulkanDevice createForGlfwWindow(long window) {
        if (window == 0L) {
            throw new IllegalArgumentException("GLFW 窗口句柄不能为空");
        }
        PointerBuffer required = GLFWVulkan.glfwGetRequiredInstanceExtensions();
        if (required == null) {
            throw new RenderException("GLFW 无法提供 Vulkan 实例扩展。当前环境可能没有可用的窗口系统。");
        }
        List<String> extensions = new ArrayList<>();
        for (int i = 0; i < required.limit(); i++) {
            extensions.add(required.getStringUTF8(i));
        }
        VkInstance instance = createInstance(extensions);
        long surface = 0L;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            LongBuffer pSurface = stack.mallocLong(1);
            VulkanAvailability.check(
                    GLFWVulkan.glfwCreateWindowSurface(instance, window, null, pSurface),
                    "glfwCreateWindowSurface");
            surface = pSurface.get(0);
            return finish(instance, surface);
        } catch (RuntimeException exception) {
            if (surface != 0L) {
                KHRSurface.vkDestroySurfaceKHR(instance, surface, null);
            }
            vkDestroyInstance(instance, null);
            throw exception;
        }
    }

    /**
     * 在已经创建的实例上选择物理设备并创建逻辑设备。
     *
     * @param instance 实例
     * @param surface 表面，离屏为 0
     * @return 设备
     */
    private static VulkanDevice finish(VkInstance instance, long surface) {
        try {
            SelectedDevice selected = selectPhysicalDevice(instance, surface);
            int depthFormat = selectDepthFormat(selected.device);
            VkDevice logical = createLogicalDevice(selected, surface != 0L);
            try {
                VkQueue queue;
                try (MemoryStack stack = MemoryStack.stackPush()) {
                    PointerBuffer pQueue = stack.mallocPointer(1);
                    vkGetDeviceQueue(logical, selected.queueFamily, 0, pQueue);
                    queue = new VkQueue(pQueue.get(0), logical);
                }
                long commandPool = createCommandPool(logical, selected.queueFamily);
                long allocator = createAllocator(instance, selected.device, logical);
                return new VulkanDevice(
                        instance,
                        selected.device,
                        logical,
                        queue,
                        selected.queueFamily,
                        commandPool,
                        allocator,
                        selected.name,
                        surface,
                        depthFormat);
            } catch (RuntimeException exception) {
                vkDestroyDevice(logical, null);
                throw exception;
            }
        } catch (RuntimeException exception) {
            if (surface != 0L) {
                KHRSurface.vkDestroySurfaceKHR(instance, surface, null);
            }
            vkDestroyInstance(instance, null);
            throw exception;
        }
    }

    /**
     * 选择物理设备支持的最优深度附件格式。
     *
     * @param physical 物理设备
     * @return Vulkan 深度格式
     */
    private static int selectDepthFormat(VkPhysicalDevice physical) {
        int[] candidates = {
            VK_FORMAT_D32_SFLOAT,
            VK_FORMAT_D24_UNORM_S8_UINT,
            VK_FORMAT_D32_SFLOAT_S8_UINT,
            VK_FORMAT_D16_UNORM
        };
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkFormatProperties properties = VkFormatProperties.calloc(stack);
            for (int candidate : candidates) {
                vkGetPhysicalDeviceFormatProperties(physical, candidate, properties);
                if ((properties.optimalTilingFeatures()
                                & VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT)
                        != 0) {
                    return candidate;
                }
            }
        }
        throw new RenderException("物理设备不支持任何可用深度附件格式");
    }

    /**
     * 保存已经创建的句柄。
     *
     * @param instance 实例
     * @param physicalDevice 物理设备
     * @param logicalDevice 逻辑设备
     * @param graphicsQueue 图形队列
     * @param graphicsQueueFamily 队列族
     * @param commandPool 命令池
     * @param allocator VMA 分配器
     * @param deviceName 设备名
     * @param surface 表面
     * @param depthFormat 深度格式
     */
    private VulkanDevice(
            VkInstance instance,
            VkPhysicalDevice physicalDevice,
            VkDevice logicalDevice,
            VkQueue graphicsQueue,
            int graphicsQueueFamily,
            long commandPool,
            long allocator,
            String deviceName,
            long surface,
            int depthFormat) {
        this.instance = instance;
        this.physicalDevice = physicalDevice;
        this.logicalDevice = logicalDevice;
        this.graphicsQueue = graphicsQueue;
        this.graphicsQueueFamily = graphicsQueueFamily;
        this.commandPool = commandPool;
        this.allocator = allocator;
        this.deviceName = deviceName;
        this.surface = surface;
        this.depthFormat = depthFormat;
    }

    /**
     * 返回 Vulkan 实例。
     *
     * @return 实例
     */
    VkInstance instance() {
        ensureOpen();
        return instance;
    }

    /**
     * 返回物理设备。
     *
     * @return 物理设备
     */
    VkPhysicalDevice physicalDevice() {
        ensureOpen();
        return physicalDevice;
    }

    /**
     * 返回逻辑设备。
     *
     * @return 逻辑设备
     */
    VkDevice logicalDevice() {
        ensureOpen();
        return logicalDevice;
    }

    /**
     * 返回图形队列。
     *
     * @return 队列
     */
    VkQueue graphicsQueue() {
        ensureOpen();
        return graphicsQueue;
    }

    /**
     * 返回图形队列族下标。
     *
     * @return 下标
     */
    int graphicsQueueFamily() {
        return graphicsQueueFamily;
    }

    /**
     * 返回命令池。
     *
     * @return 命令池
     */
    long commandPool() {
        ensureOpen();
        return commandPool;
    }

    /**
     * 返回 VMA 分配器。
     *
     * @return 分配器
     */
    long allocator() {
        ensureOpen();
        return allocator;
    }

    /**
     * 返回设备名称。
     *
     * @return 名称
     */
    String deviceName() {
        return deviceName;
    }

    /**
     * 返回窗口表面；离屏时为 0。
     *
     * @return 表面
     */
    long surface() {
        return surface;
    }

    /**
     * 返回选定的深度附件 Vulkan 格式。
     *
     * @return 深度格式
     */
    int depthFormat() {
        return depthFormat;
    }

    /**
     * 判断本设备是否绑定了呈现表面。
     *
     * @return 若有表面返回 {@code true}
     */
    boolean hasSurface() {
        return surface != 0L;
    }

    /**
     * 分配一个主命令缓冲。
     *
     * @return 命令缓冲
     */
    VkCommandBuffer allocatePrimaryCommandBuffer() {
        ensureOpen();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkCommandBufferAllocateInfo allocateInfo =
                    VkCommandBufferAllocateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO)
                            .commandPool(commandPool)
                            .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                            .commandBufferCount(1);
            PointerBuffer pBuffer = stack.mallocPointer(1);
            VulkanAvailability.check(
                    vkAllocateCommandBuffers(logicalDevice, allocateInfo, pBuffer),
                    "vkAllocateCommandBuffers");
            return new VkCommandBuffer(pBuffer.get(0), logicalDevice);
        }
    }

    /**
     * 创建一个围栏。
     *
     * @param signaled 是否以已信号状态创建
     * @return 围栏句柄
     */
    long createFence(boolean signaled) {
        ensureOpen();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkFenceCreateInfo createInfo =
                    VkFenceCreateInfo.calloc(stack).sType(VK_STRUCTURE_TYPE_FENCE_CREATE_INFO);
            if (signaled) {
                createInfo.flags(VK_FENCE_CREATE_SIGNALED_BIT);
            }
            LongBuffer pFence = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateFence(logicalDevice, createInfo, null, pFence), "vkCreateFence");
            return pFence.get(0);
        }
    }

    /**
     * 等待围栏并重置。
     *
     * @param fence 围栏
     */
    void waitAndReset(long fence) {
        waitFence(fence);
        resetFence(fence);
    }

    /**
     * 把已等待完成的围栏复位为未信号状态。
     *
     * @param fence 围栏
     */
    void resetFence(long fence) {
        ensureOpen();
        VulkanAvailability.check(vkResetFences(logicalDevice, fence), "vkResetFences");
    }

    /**
     * 等待围栏成为已信号状态，但不复位。
     *
     * @param fence 围栏
     */
    void waitFence(long fence) {
        ensureOpen();
        VulkanAvailability.check(
                vkWaitForFences(logicalDevice, fence, true, 10_000_000_000L), "vkWaitForFences");
    }

    /**
     * 创建一个用于队列内部与呈现同步的信号量。
     *
     * @return 信号量句柄
     */
    long createSemaphore() {
        ensureOpen();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkSemaphoreCreateInfo createInfo =
                    VkSemaphoreCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO);
            LongBuffer pSemaphore = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateSemaphore(logicalDevice, createInfo, null, pSemaphore),
                    "vkCreateSemaphore");
            return pSemaphore.get(0);
        }
    }

    /**
     * 销毁非零信号量句柄。
     *
     * @param semaphore 信号量句柄，为 0 时忽略
     */
    void destroySemaphore(long semaphore) {
        if (semaphore != 0L && !closed) {
            vkDestroySemaphore(logicalDevice, semaphore, null);
        }
    }

    /** 等待图形队列空闲。 */
    void waitIdle() {
        if (!closed) {
            vkQueueWaitIdle(graphicsQueue);
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        waitIdle();
        if (allocator != 0L) {
            vmaDestroyAllocator(allocator);
        }
        vkDestroyCommandPool(logicalDevice, commandPool, null);
        vkDestroyDevice(logicalDevice, null);
        if (surface != 0L) {
            KHRSurface.vkDestroySurfaceKHR(instance, surface, null);
        }
        vkDestroyInstance(instance, null);
        closed = true;
    }

    /** 关闭后拒绝再使用。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("Vulkan 设备已经关闭");
        }
    }

    /**
     * 创建实例，并在支持便携性枚举扩展（如 macOS MoltenVK）时自动启用。
     *
     * @param extensions 扩展名
     * @return 实例
     */
    private static VkInstance createInstance(List<String> extensions) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int apiVersion =
                    VK.getInstanceVersionSupported() >= VK_API_VERSION_1_1
                            ? VK_API_VERSION_1_1
                            : VK_API_VERSION_1_0;
            VkApplicationInfo applicationInfo =
                    VkApplicationInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_APPLICATION_INFO)
                            .pApplicationName(stack.UTF8("OpenRA2"))
                            .applicationVersion(VK_MAKE_VERSION(0, 1, 0))
                            .pEngineName(stack.UTF8("OpenRA2"))
                            .engineVersion(VK_MAKE_VERSION(0, 1, 0))
                            .apiVersion(apiVersion);
            Set<String> uniqueExtensions = new LinkedHashSet<>(extensions);
            boolean portabilityEnumeration =
                    VulkanAvailability.supportsInstanceExtension(
                            KHRPortabilityEnumeration
                                    .VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME);
            if (portabilityEnumeration) {
                uniqueExtensions.add(
                        KHRPortabilityEnumeration.VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME);
            }
            PointerBuffer extensionNames = null;
            if (!uniqueExtensions.isEmpty()) {
                extensionNames = stack.mallocPointer(uniqueExtensions.size());
                for (String extension : uniqueExtensions) {
                    extensionNames.put(stack.UTF8(extension));
                }
                extensionNames.flip();
            }
            VkInstanceCreateInfo createInfo =
                    VkInstanceCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO)
                            .pApplicationInfo(applicationInfo)
                            .ppEnabledExtensionNames(extensionNames);
            if (portabilityEnumeration) {
                createInfo.flags(
                        KHRPortabilityEnumeration.VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR);
            }
            PointerBuffer pInstance = stack.mallocPointer(1);
            VulkanAvailability.check(
                    vkCreateInstance(createInfo, null, pInstance), "vkCreateInstance");
            return new VkInstance(pInstance.get(0), createInfo);
        }
    }

    /**
     * 选择一块支持图形（以及可选呈现）的物理设备。
     *
     * @param instance 实例
     * @param surface 表面
     * @return 选择结果
     */
    private static SelectedDevice selectPhysicalDevice(VkInstance instance, long surface) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer count = stack.ints(0);
            VulkanAvailability.check(
                    vkEnumeratePhysicalDevices(instance, count, null),
                    "vkEnumeratePhysicalDevices");
            if (count.get(0) == 0) {
                throw new RenderException("没有可用的 Vulkan 物理设备");
            }
            PointerBuffer devices = stack.mallocPointer(count.get(0));
            VulkanAvailability.check(
                    vkEnumeratePhysicalDevices(instance, count, devices),
                    "vkEnumeratePhysicalDevices");
            for (int i = 0; i < devices.capacity(); i++) {
                VkPhysicalDevice device = new VkPhysicalDevice(devices.get(i), instance);
                int family = VulkanAvailability.findGraphicsQueueFamily(device, surface);
                if (family < 0) {
                    continue;
                }
                if (surface != 0L
                        && !supportsExtension(
                                device, KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME)) {
                    continue;
                }
                return new SelectedDevice(device, family, VulkanAvailability.deviceName(device));
            }
            throw new RenderException(
                    surface == 0L ? "没有支持图形队列的 Vulkan 物理设备" : "没有同时支持图形队列和交换链呈现的 Vulkan 物理设备");
        }
    }

    /**
     * 判断物理设备是否支持某个扩展。
     *
     * @param device 物理设备
     * @param extensionName 扩展名
     * @return 是否支持
     */
    private static boolean supportsExtension(VkPhysicalDevice device, String extensionName) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer count = stack.ints(0);
            VulkanAvailability.check(
                    vkEnumerateDeviceExtensionProperties(device, (CharSequence) null, count, null),
                    "vkEnumerateDeviceExtensionProperties");
            if (count.get(0) == 0) {
                return false;
            }
            try (VkExtensionProperties.Buffer properties =
                    VkExtensionProperties.malloc(count.get(0))) {
                VulkanAvailability.check(
                        vkEnumerateDeviceExtensionProperties(
                                device, (CharSequence) null, count, properties),
                        "vkEnumerateDeviceExtensionProperties");
                for (int i = 0; i < properties.capacity(); i++) {
                    if (extensionName.equals(properties.get(i).extensionNameString())) {
                        return true;
                    }
                }
                return false;
            }
        }
    }

    /**
     * 创建逻辑设备，按需启用交换链与便携性子集扩展（如 macOS MoltenVK）。
     *
     * @param selected 已选物理设备
     * @param swapchain 是否启用交换链扩展
     * @return 逻辑设备
     */
    private static VkDevice createLogicalDevice(SelectedDevice selected, boolean swapchain) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer priority = stack.floats(1.0f);
            VkDeviceQueueCreateInfo.Buffer queueInfo =
                    VkDeviceQueueCreateInfo.calloc(1, stack)
                            .sType(VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO)
                            .queueFamilyIndex(selected.queueFamily)
                            .pQueuePriorities(priority);
            List<String> deviceExtensions = new ArrayList<>();
            if (swapchain) {
                deviceExtensions.add(KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME);
            }
            if (supportsExtension(
                    selected.device,
                    KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME)) {
                deviceExtensions.add(KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME);
            }
            PointerBuffer extensions = null;
            if (!deviceExtensions.isEmpty()) {
                extensions = stack.mallocPointer(deviceExtensions.size());
                for (String extension : deviceExtensions) {
                    extensions.put(stack.UTF8(extension));
                }
                extensions.flip();
            }
            VkDeviceCreateInfo createInfo =
                    VkDeviceCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO)
                            .pQueueCreateInfos(queueInfo)
                            .ppEnabledExtensionNames(extensions);
            PointerBuffer pDevice = stack.mallocPointer(1);
            VulkanAvailability.check(
                    vkCreateDevice(selected.device, createInfo, null, pDevice), "vkCreateDevice");
            return new VkDevice(pDevice.get(0), selected.device, createInfo);
        }
    }

    /**
     * 创建命令池。
     *
     * @param device 逻辑设备
     * @param queueFamily 队列族
     * @return 命令池
     */
    private static long createCommandPool(VkDevice device, int queueFamily) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkCommandPoolCreateInfo createInfo =
                    VkCommandPoolCreateInfo.calloc(stack)
                            .sType(VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO)
                            .queueFamilyIndex(queueFamily)
                            .flags(VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT);
            LongBuffer pPool = stack.mallocLong(1);
            VulkanAvailability.check(
                    vkCreateCommandPool(device, createInfo, null, pPool), "vkCreateCommandPool");
            return pPool.get(0);
        }
    }

    /**
     * 创建 VMA 分配器。
     *
     * @param instance 实例
     * @param physical 物理设备
     * @param logical 逻辑设备
     * @return 分配器
     */
    private static long createAllocator(
            VkInstance instance, VkPhysicalDevice physical, VkDevice logical) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VmaVulkanFunctions functions = VmaVulkanFunctions.calloc(stack);
            functions.set(instance, logical);
            VmaAllocatorCreateInfo createInfo =
                    VmaAllocatorCreateInfo.calloc(stack)
                            .instance(instance)
                            .physicalDevice(physical)
                            .device(logical)
                            .pVulkanFunctions(functions);
            PointerBuffer pAllocator = stack.mallocPointer(1);
            VulkanAvailability.check(
                    vmaCreateAllocator(createInfo, pAllocator), "vmaCreateAllocator");
            return pAllocator.get(0);
        }
    }

    /**
     * 已选择的物理设备。
     *
     * @param device 设备
     * @param queueFamily 队列族
     * @param name 名称
     */
    private record SelectedDevice(VkPhysicalDevice device, int queueFamily, String name) {}
}
