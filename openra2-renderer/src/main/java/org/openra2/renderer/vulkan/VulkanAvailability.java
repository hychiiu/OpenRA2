package org.openra2.renderer.vulkan;

import static org.lwjgl.vulkan.VK10.VK_API_VERSION_1_0;
import static org.lwjgl.vulkan.VK10.VK_MAKE_VERSION;
import static org.lwjgl.vulkan.VK10.VK_QUEUE_GRAPHICS_BIT;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_APPLICATION_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_SUCCESS;
import static org.lwjgl.vulkan.VK10.vkCreateInstance;
import static org.lwjgl.vulkan.VK10.vkDestroyInstance;
import static org.lwjgl.vulkan.VK10.vkEnumerateInstanceExtensionProperties;
import static org.lwjgl.vulkan.VK10.vkEnumeratePhysicalDevices;
import static org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceProperties;
import static org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceQueueFamilyProperties;
import static org.lwjgl.vulkan.VK11.VK_API_VERSION_1_1;

import java.nio.IntBuffer;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.KHRPortabilityEnumeration;
import org.lwjgl.vulkan.KHRSurface;
import org.lwjgl.vulkan.VK;
import org.lwjgl.vulkan.VkApplicationInfo;
import org.lwjgl.vulkan.VkExtensionProperties;
import org.lwjgl.vulkan.VkInstance;
import org.lwjgl.vulkan.VkInstanceCreateInfo;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;
import org.lwjgl.vulkan.VkQueueFamilyProperties;
import org.openra2.renderer.api.RenderException;

/**
 * 探测本进程能否创建用于图形的 Vulkan 设备。
 *
 * <p>探测失败不会抛出异常，而是返回带有明确原因的 {@link VulkanProbe}，供测试决定跳过 GPU 用例。不要在没有设备时假装 GPU 路径已经通过。
 */
public final class VulkanAvailability {

    private VulkanAvailability() {}

    /**
     * 执行一次完整探测：加载本地库、创建实例、枚举带图形队列的物理设备，然后销毁临时实例。
     *
     * @return 探测结果，永不为 {@code null}
     */
    public static VulkanProbe probe() {
        try {
            VK.getInstanceVersionSupported();
        } catch (UnsatisfiedLinkError | NoClassDefFoundError | RuntimeException exception) {
            return new VulkanProbe(
                    false,
                    false,
                    false,
                    "",
                    "无法加载 Vulkan 本地库: " + GlslShaderCompiler.describe(exception));
        }
        int apiVersion = VK.getInstanceVersionSupported();
        if (apiVersion == 0) {
            return new VulkanProbe(true, false, false, "", "已加载 Vulkan 本地库，但系统未提供可用的 Vulkan 加载器");
        }
        VkInstance instance = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            instance = createProbeInstance(stack);
            return inspectDevices(stack, instance);
        } catch (UnsatisfiedLinkError | NoClassDefFoundError | RuntimeException exception) {
            return new VulkanProbe(
                    true,
                    false,
                    false,
                    "",
                    "无法创建 Vulkan 实例: " + GlslShaderCompiler.describe(exception));
        } finally {
            if (instance != null) {
                vkDestroyInstance(instance, null);
            }
        }
    }

    /**
     * 在物理设备上查找图形队列族。
     *
     * @param device 物理设备，不得为 {@code null}
     * @return 队列族下标；找不到时返回 -1
     * @throws NullPointerException 若 {@code device} 为 {@code null}
     */
    public static int findGraphicsQueueFamily(VkPhysicalDevice device) {
        return findGraphicsQueueFamily(device, 0L);
    }

    /**
     * 在物理设备上查找同时支持图形，并在给定表面存在时还支持呈现的队列族。
     *
     * @param device 物理设备，不得为 {@code null}
     * @param surface 窗口表面句柄；离屏时为 0
     * @return 队列族下标；找不到时返回 -1
     * @throws NullPointerException 若 {@code device} 为 {@code null}
     */
    public static int findGraphicsQueueFamily(VkPhysicalDevice device, long surface) {
        if (device == null) {
            throw new NullPointerException("device");
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer count = stack.ints(0);
            vkGetPhysicalDeviceQueueFamilyProperties(device, count, null);
            if (count.get(0) == 0) {
                return -1;
            }
            VkQueueFamilyProperties.Buffer families =
                    VkQueueFamilyProperties.malloc(count.get(0), stack);
            vkGetPhysicalDeviceQueueFamilyProperties(device, count, families);
            int fallback = -1;
            for (int index = 0; index < families.capacity(); index++) {
                boolean graphics = (families.get(index).queueFlags() & VK_QUEUE_GRAPHICS_BIT) != 0;
                if (!graphics) {
                    continue;
                }
                if (surface == 0L) {
                    return index;
                }
                IntBuffer supported = stack.ints(0);
                KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR(device, index, surface, supported);
                if (supported.get(0) != 0) {
                    return index;
                }
                if (fallback < 0) {
                    fallback = index;
                }
            }
            return -1;
        }
    }

    /**
     * 读取物理设备名称。
     *
     * @param device 物理设备，不得为 {@code null}
     * @return 名称，永不为 {@code null}
     * @throws NullPointerException 若 {@code device} 为 {@code null}
     */
    public static String deviceName(VkPhysicalDevice device) {
        if (device == null) {
            throw new NullPointerException("device");
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkPhysicalDeviceProperties properties = VkPhysicalDeviceProperties.calloc(stack);
            vkGetPhysicalDeviceProperties(device, properties);
            String name = properties.deviceNameString();
            return name == null || name.isBlank() ? "unknown-device" : name;
        }
    }

    /**
     * 若返回码不是成功则抛出异常。
     *
     * @param result Vulkan 返回码
     * @param action 正在执行的操作说明
     * @throws RenderException 若失败
     */
    public static void check(int result, String action) {
        if (result != VK_SUCCESS) {
            throw new RenderException(action + " 失败，Vulkan 返回码 " + result);
        }
    }

    /**
     * 检查当前 Vulkan 加载器是否支持指定实例扩展。
     *
     * @param extensionName 扩展名称，不得为 {@code null}
     * @return 支持返回 {@code true}；加载器不支持或枚举失败返回 {@code false}
     */
    static boolean supportsInstanceExtension(String extensionName) {
        if (extensionName == null) {
            throw new NullPointerException("extensionName");
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer count = stack.ints(0);
            if (vkEnumerateInstanceExtensionProperties((CharSequence) null, count, null)
                            != VK_SUCCESS
                    || count.get(0) == 0) {
                return false;
            }
            try (VkExtensionProperties.Buffer properties =
                    VkExtensionProperties.malloc(count.get(0))) {
                if (vkEnumerateInstanceExtensionProperties((CharSequence) null, count, properties)
                        != VK_SUCCESS) {
                    return false;
                }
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
     * 创建仅用于探测的临时实例。
     *
     * @param stack 栈
     * @return 实例
     */
    private static VkInstance createProbeInstance(MemoryStack stack) {
        VkApplicationInfo applicationInfo =
                VkApplicationInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_APPLICATION_INFO)
                        .pApplicationName(stack.UTF8("OpenRA2-probe"))
                        .applicationVersion(VK_MAKE_VERSION(0, 1, 0))
                        .pEngineName(stack.UTF8("OpenRA2"))
                        .engineVersion(VK_MAKE_VERSION(0, 1, 0))
                        .apiVersion(
                                Math.max(VK.getInstanceVersionSupported(), VK_API_VERSION_1_0)
                                                >= VK_API_VERSION_1_1
                                        ? VK_API_VERSION_1_1
                                        : VK_API_VERSION_1_0);
        VkInstanceCreateInfo createInfo =
                VkInstanceCreateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO)
                        .pApplicationInfo(applicationInfo);
        if (supportsInstanceExtension(
                KHRPortabilityEnumeration.VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME)) {
            PointerBuffer extensionNames = stack.mallocPointer(1);
            extensionNames
                    .put(
                            stack.UTF8(
                                    KHRPortabilityEnumeration
                                            .VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME))
                    .flip();
            createInfo
                    .flags(
                            KHRPortabilityEnumeration
                                    .VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR)
                    .ppEnabledExtensionNames(extensionNames);
        }
        PointerBuffer pInstance = stack.mallocPointer(1);
        check(vkCreateInstance(createInfo, null, pInstance), "vkCreateInstance");
        return new VkInstance(pInstance.get(0), createInfo);
    }

    /**
     * 枚举图形设备。
     *
     * @param stack 栈
     * @param instance 实例
     * @return 探测结果
     */
    private static VulkanProbe inspectDevices(MemoryStack stack, VkInstance instance) {
        IntBuffer count = stack.ints(0);
        int enumerate = vkEnumeratePhysicalDevices(instance, count, null);
        if (enumerate != VK_SUCCESS) {
            return new VulkanProbe(
                    true, true, false, "", "Vulkan 实例已创建，但枚举物理设备失败，返回码 " + enumerate);
        }
        if (count.get(0) == 0) {
            return new VulkanProbe(
                    true, true, false, "", "Vulkan 实例已创建，但没有可用的物理设备。本环境未安装可用的 Vulkan ICD，或没有 GPU。");
        }
        PointerBuffer devices = stack.mallocPointer(count.get(0));
        check(vkEnumeratePhysicalDevices(instance, count, devices), "vkEnumeratePhysicalDevices");
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < devices.capacity(); i++) {
            VkPhysicalDevice device = new VkPhysicalDevice(devices.get(i), instance);
            if (findGraphicsQueueFamily(device) < 0) {
                continue;
            }
            String name = deviceName(device);
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(name);
        }
        if (names.length() == 0) {
            return new VulkanProbe(true, true, false, "", "找到了 Vulkan 物理设备，但没有支持图形队列的设备");
        }
        return new VulkanProbe(true, true, true, names.toString(), "找到可用的 Vulkan 图形设备: " + names);
    }
}
