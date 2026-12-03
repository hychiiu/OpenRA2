/**
 * Vulkan 渲染后端的唯一合法存放位置。
 *
 * <p>{@code vk*} 符号以及 LWJGL 的 Vulkan、VMA、shaderc、GLFW 绑定只能出现在本包。上层通过 {@link
 * org.openra2.renderer.api.RenderBackend} 与 {@link org.openra2.renderer.scene.IsoSceneRenderer}
 * 使用本包，不得直接调用 {@code vk*}。
 */
package org.openra2.renderer.vulkan;
