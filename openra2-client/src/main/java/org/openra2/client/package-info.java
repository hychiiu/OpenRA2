/**
 * 桌面客户端：无窗口软件主循环、输入映射、侧边栏界面和音频。
 *
 * <p>本模块依赖 core、mod、simulation 与 renderer。Vulkan 与 GLFW 调用不得出现在 app、ui 或 audio 包中；OpenAL 只能出现在
 * {@code org.openra2.client.audio} 的实现里。没有显示服务器或声卡时，使用 {@code SoftwareGameApplication} 与 {@code
 * RecordingAudioEngine} 验收。
 */
package org.openra2.client;
