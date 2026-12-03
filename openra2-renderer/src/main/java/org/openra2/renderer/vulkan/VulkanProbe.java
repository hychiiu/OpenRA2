package org.openra2.renderer.vulkan;

import java.util.Objects;

/**
 * 一次 Vulkan 可用性探测的只读结果。
 *
 * @param nativesLoaded 本地库是否已经成功加载
 * @param instanceCreated 是否成功创建了 Vulkan 实例
 * @param deviceFound 是否枚举到至少一块可用于图形队列的物理设备
 * @param deviceName 找到设备时的名称；否则为空字符串
 * @param summary 供日志和测试使用的说明，不得为 {@code null} 或空白
 */
public record VulkanProbe(
        boolean nativesLoaded,
        boolean instanceCreated,
        boolean deviceFound,
        String deviceName,
        String summary) {

    /**
     * 校验探测结果。
     *
     * @throws NullPointerException 若名称或说明为 {@code null}
     * @throws IllegalArgumentException 若说明为空白
     */
    public VulkanProbe {
        Objects.requireNonNull(deviceName, "deviceName");
        Objects.requireNonNull(summary, "summary");
        if (summary.isBlank()) {
            throw new IllegalArgumentException("探测说明不能为空白");
        }
    }

    /**
     * 判断是否可以创建离屏或窗口渲染后端。
     *
     * @return 当且仅当已经找到图形设备时返回 {@code true}
     */
    public boolean canRender() {
        return deviceFound;
    }
}
