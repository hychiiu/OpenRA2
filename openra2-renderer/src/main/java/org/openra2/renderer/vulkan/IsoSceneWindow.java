package org.openra2.renderer.vulkan;

import static org.lwjgl.glfw.GLFW.GLFW_CLIENT_API;
import static org.lwjgl.glfw.GLFW.GLFW_FALSE;
import static org.lwjgl.glfw.GLFW.GLFW_NO_API;
import static org.lwjgl.glfw.GLFW.GLFW_RESIZABLE;
import static org.lwjgl.glfw.GLFW.glfwCreateWindow;
import static org.lwjgl.glfw.GLFW.glfwDefaultWindowHints;
import static org.lwjgl.glfw.GLFW.glfwDestroyWindow;
import static org.lwjgl.glfw.GLFW.glfwInit;
import static org.lwjgl.glfw.GLFW.glfwPollEvents;
import static org.lwjgl.glfw.GLFW.glfwSetErrorCallback;
import static org.lwjgl.glfw.GLFW.glfwTerminate;
import static org.lwjgl.glfw.GLFW.glfwWindowHint;
import static org.lwjgl.glfw.GLFW.glfwWindowShouldClose;
import static org.lwjgl.system.MemoryUtil.NULL;

import java.util.Objects;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.system.MemoryUtil;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 用 GLFW 窗口预览一块已经装配好的等距场景。
 *
 * <p>窗口关闭后会释放 Vulkan 后端，并调用 {@code glfwTerminate()}。本类型只应作为独立预览工具使用，而不是游戏主循环的最终形态。
 */
public final class IsoSceneWindow {

    private static final Logger LOGGER = LoggerFactory.getLogger(IsoSceneWindow.class);

    /** 禁止实例化。 */
    private IsoSceneWindow() {}

    /**
     * 打开窗口并循环绘制，直到使用者关闭窗口。
     *
     * @param title 窗口标题，不得为 {@code null} 或空白
     * @param request 渲染请求，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若标题为空白
     * @throws RenderException 若无法初始化窗口或 Vulkan
     */
    public static void show(String title, IsoRenderRequest request) {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(request, "request");
        if (title.isBlank()) {
            throw new IllegalArgumentException("窗口标题不能为空白");
        }
        VulkanProbe probe = VulkanAvailability.probe();
        if (!probe.canRender()) {
            throw new RenderException("无法打开 Vulkan 窗口预览: " + probe.summary());
        }
        GLFWErrorCallback callback = GLFWErrorCallback.create(IsoSceneWindow::logGlfwError);
        GLFWErrorCallback previous = glfwSetErrorCallback(callback);
        boolean initialized = false;
        long window = NULL;
        try {
            if (!glfwInit()) {
                throw new RenderException("无法初始化 GLFW。当前环境可能没有可用的显示服务器。");
            }
            initialized = true;
            glfwDefaultWindowHints();
            glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API);
            glfwWindowHint(GLFW_RESIZABLE, GLFW_FALSE);
            window = glfwCreateWindow(request.width(), request.height(), title, NULL, NULL);
            if (window == NULL) {
                throw new RenderException("无法创建 GLFW 窗口。当前环境可能没有可用的显示服务器。");
            }
            try (VulkanIsoSceneRenderer renderer =
                    new VulkanIsoSceneRenderer(
                            VulkanRenderBackend.createForGlfwWindow(
                                    window, request.width(), request.height()))) {
                while (!glfwWindowShouldClose(window)) {
                    renderer.present(request);
                    glfwPollEvents();
                }
            }
        } finally {
            if (window != NULL) {
                glfwDestroyWindow(window);
            }
            if (initialized) {
                glfwTerminate();
            }
            glfwSetErrorCallback(previous);
            callback.free();
        }
    }

    /**
     * 把 GLFW 错误写到日志，避免使用 {@code System.err}。
     *
     * @param error 错误码
     * @param description 描述指针
     */
    private static void logGlfwError(int error, long description) {
        String message = description == NULL ? "无说明" : MemoryUtil.memUTF8(description);
        LOGGER.error("GLFW 错误 {}: {}", error, message);
    }
}
