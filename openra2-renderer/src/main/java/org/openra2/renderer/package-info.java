/**
 * 渲染模块：绘制计划、调色盘精灵批、软件离屏渲染，以及仅允许出现 Vulkan/LWJGL 的实现包。
 *
 * <p>本模块可以读取 {@link org.openra2.core.api.WorldView}，但不得依赖 {@code openra2-simulation}
 * 的实现或可变世界。浮点只用于视觉插值和屏幕坐标。
 */
package org.openra2.renderer;
