/**
 * 桌面客户端：窗口与主循环、输入映射、界面和音频。
 *
 * <p>本模块依赖 core、mod、simulation 与 renderer，但不得把 Vulkan 调用写在 app、ui 或 audio 包中。GLFW 与 OpenAL
 * 的具体初始化在能够完整写完之前不会放置空壳实现。
 */
package org.openra2.client;
