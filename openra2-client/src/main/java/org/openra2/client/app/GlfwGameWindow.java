package org.openra2.client.app;

import static org.lwjgl.glfw.GLFW.GLFW_CLIENT_API;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_D;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;
import static org.lwjgl.glfw.GLFW.GLFW_NO_API;
import static org.lwjgl.glfw.GLFW.GLFW_PRESS;
import static org.lwjgl.glfw.GLFW.GLFW_RELEASE;
import static org.lwjgl.glfw.GLFW.GLFW_RESIZABLE;
import static org.lwjgl.glfw.GLFW.GLFW_TRUE;
import static org.lwjgl.glfw.GLFW.glfwCreateWindow;
import static org.lwjgl.glfw.GLFW.glfwDefaultWindowHints;
import static org.lwjgl.glfw.GLFW.glfwDestroyWindow;
import static org.lwjgl.glfw.GLFW.glfwGetFramebufferSize;
import static org.lwjgl.glfw.GLFW.glfwGetWindowSize;
import static org.lwjgl.glfw.GLFW.glfwInit;
import static org.lwjgl.glfw.GLFW.glfwPollEvents;
import static org.lwjgl.glfw.GLFW.glfwSetCursorEnterCallback;
import static org.lwjgl.glfw.GLFW.glfwSetCursorPosCallback;
import static org.lwjgl.glfw.GLFW.glfwSetErrorCallback;
import static org.lwjgl.glfw.GLFW.glfwSetFramebufferSizeCallback;
import static org.lwjgl.glfw.GLFW.glfwSetKeyCallback;
import static org.lwjgl.glfw.GLFW.glfwSetMouseButtonCallback;
import static org.lwjgl.glfw.GLFW.glfwSetScrollCallback;
import static org.lwjgl.glfw.GLFW.glfwSetWindowShouldClose;
import static org.lwjgl.glfw.GLFW.glfwSetWindowSizeCallback;
import static org.lwjgl.glfw.GLFW.glfwSetWindowTitle;
import static org.lwjgl.glfw.GLFW.glfwTerminate;
import static org.lwjgl.glfw.GLFW.glfwWindowHint;
import static org.lwjgl.glfw.GLFW.glfwWindowShouldClose;
import static org.lwjgl.system.MemoryUtil.NULL;

import java.nio.IntBuffer;
import java.util.Objects;
import org.lwjgl.glfw.GLFWCursorEnterCallback;
import org.lwjgl.glfw.GLFWCursorPosCallback;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.glfw.GLFWFramebufferSizeCallback;
import org.lwjgl.glfw.GLFWKeyCallback;
import org.lwjgl.glfw.GLFWMouseButtonCallback;
import org.lwjgl.glfw.GLFWScrollCallback;
import org.lwjgl.glfw.GLFWWindowSizeCallback;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.vulkan.VulkanAvailability;
import org.openra2.renderer.vulkan.VulkanIsoSceneRenderer;
import org.openra2.renderer.vulkan.VulkanProbe;
import org.openra2.renderer.vulkan.VulkanRenderBackend;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 封装桌面端可调整大小 GLFW 窗口、事件轮询与对应持久化 Vulkan 场景渲染器。
 *
 * <p>本类不直接触碰任何 {@code vk*} 符号；表面和交换链由 {@link VulkanRenderBackend} 维护。macOS 下必须在 JVM 主线程调用。
 */
public final class GlfwGameWindow implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlfwGameWindow.class);

    private final long window;
    private final VulkanIsoSceneRenderer renderer;
    private final GLFWErrorCallback errorCallback;
    private final GLFWErrorCallback previousErrorCallback;
    private final GLFWWindowSizeCallback windowSizeCallback;
    private final GLFWFramebufferSizeCallback framebufferSizeCallback;
    private final GLFWKeyCallback keyCallback;
    private final GLFWMouseButtonCallback mouseButtonCallback;
    private final GLFWCursorPosCallback cursorPosCallback;
    private final GLFWCursorEnterCallback cursorEnterCallback;
    private final GLFWScrollCallback scrollCallback;

    private int windowWidth;
    private int windowHeight;
    private int framebufferWidth;
    private int framebufferHeight;
    private boolean leftArrow;
    private boolean rightArrow;
    private boolean upArrow;
    private boolean downArrow;
    private boolean keyA;
    private boolean keyD;
    private boolean keyW;
    private boolean keyS;
    private boolean rightButtonDown;
    private boolean middleButtonDown;
    private boolean cursorInside;
    private double cursorX;
    private double cursorY;
    private double lastPanX;
    private double lastPanY;
    private float dragDeltaX;
    private float dragDeltaY;
    private float scrollDeltaY;
    private boolean closed;

    /**
     * 打开一个可缩放 GLFW 窗口并创建配套的持久化零回读 Vulkan 等距渲染器。
     *
     * @param title 初始窗口标题，不得为 {@code null} 或空白
     * @param initialWidth 初始逻辑宽度（像素），必须为正
     * @param initialHeight 初始逻辑高度（像素），必须为正
     * @return 已打开的窗口句柄包装，永不为 {@code null}
     * @throws NullPointerException 若 {@code title} 为 {@code null}
     * @throws IllegalArgumentException 若标题空白或尺寸非正
     * @throws RenderException 若当前环境没有可用显示服务器或 Vulkan 图形设备
     */
    public static GlfwGameWindow open(String title, int initialWidth, int initialHeight) {
        Objects.requireNonNull(title, "title");
        if (title.isBlank()) {
            throw new IllegalArgumentException("窗口标题不能为空白");
        }
        if (initialWidth <= 0 || initialHeight <= 0) {
            throw new IllegalArgumentException("窗口尺寸必须为正: " + initialWidth + "x" + initialHeight);
        }
        VulkanProbe probe = VulkanAvailability.probe();
        if (!probe.canRender()) {
            throw new RenderException("无法打开实时 Vulkan 桌面窗口: " + probe.summary());
        }
        return new GlfwGameWindow(title, initialWidth, initialHeight);
    }

    /** 初始化 GLFW、创建窗口、注册输入/尺寸回调并绑定 Vulkan 窗口后端。 */
    private GlfwGameWindow(String title, int initialWidth, int initialHeight) {
        this.errorCallback = GLFWErrorCallback.create(GlfwGameWindow::logGlfwError);
        this.previousErrorCallback = glfwSetErrorCallback(this.errorCallback);
        boolean glfwInitialized = false;
        long createdWindow = NULL;
        VulkanIsoSceneRenderer createdRenderer = null;
        try {
            if (!glfwInit()) {
                throw new RenderException("无法初始化 GLFW，当前环境可能没有可用的图形显示服务器");
            }
            glfwInitialized = true;
            glfwDefaultWindowHints();
            glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API);
            glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
            createdWindow = glfwCreateWindow(initialWidth, initialHeight, title, NULL, NULL);
            if (createdWindow == NULL) {
                throw new RenderException("创建 GLFW 窗口失败，请确认本机图形驱动与主线程启动参数");
            }
            this.window = createdWindow;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer wBuf = stack.mallocInt(1);
                IntBuffer hBuf = stack.mallocInt(1);
                glfwGetWindowSize(createdWindow, wBuf, hBuf);
                this.windowWidth = Math.max(1, wBuf.get(0));
                this.windowHeight = Math.max(1, hBuf.get(0));
                glfwGetFramebufferSize(createdWindow, wBuf, hBuf);
                this.framebufferWidth = Math.max(0, wBuf.get(0));
                this.framebufferHeight = Math.max(0, hBuf.get(0));
            }
            this.windowSizeCallback =
                    glfwSetWindowSizeCallback(
                            createdWindow,
                            (handle, w, h) -> {
                                if (w > 0 && h > 0) {
                                    this.windowWidth = w;
                                    this.windowHeight = h;
                                }
                            });
            this.framebufferSizeCallback =
                    glfwSetFramebufferSizeCallback(
                            createdWindow,
                            (handle, fw, fh) -> {
                                this.framebufferWidth = Math.max(0, fw);
                                this.framebufferHeight = Math.max(0, fh);
                            });
            this.keyCallback =
                    glfwSetKeyCallback(
                            createdWindow,
                            (handle, key, scancode, action, mods) -> onKey(key, action));
            this.mouseButtonCallback =
                    glfwSetMouseButtonCallback(
                            createdWindow,
                            (handle, button, action, mods) -> onMouseButton(button, action));
            this.cursorPosCallback =
                    glfwSetCursorPosCallback(createdWindow, (handle, x, y) -> onCursorPos(x, y));
            this.cursorEnterCallback =
                    glfwSetCursorEnterCallback(
                            createdWindow, (handle, entered) -> this.cursorInside = entered);
            this.scrollCallback =
                    glfwSetScrollCallback(
                            createdWindow,
                            (handle, xOffset, yOffset) -> this.scrollDeltaY += (float) yOffset);
            createdRenderer =
                    new VulkanIsoSceneRenderer(
                            VulkanRenderBackend.createForGlfwWindow(
                                    createdWindow, this.windowWidth, this.windowHeight));
            this.renderer = createdRenderer;
        } catch (RuntimeException exception) {
            if (createdRenderer != null) {
                createdRenderer.close();
            }
            freeCallbacksQuietly();
            if (createdWindow != NULL) {
                glfwDestroyWindow(createdWindow);
            }
            if (glfwInitialized) {
                glfwTerminate();
            }
            glfwSetErrorCallback(previousErrorCallback);
            errorCallback.free();
            throw exception;
        }
    }

    /** 轮询并分发 GLFW 窗口与输入事件。 */
    public void pollEvents() {
        ensureOpen();
        glfwPollEvents();
    }

    /**
     * 判断使用者或系统是否请求关闭窗口。
     *
     * @return 若窗口应关闭返回 {@code true}
     */
    public boolean shouldClose() {
        ensureOpen();
        return glfwWindowShouldClose(window);
    }

    /** 主动标记窗口关闭请求。 */
    public void requestClose() {
        if (!closed) {
            glfwSetWindowShouldClose(window, true);
        }
    }

    /**
     * 更新窗口标题栏文字。
     *
     * @param title 新标题，不得为 {@code null}
     * @throws NullPointerException 若 {@code title} 为 {@code null}
     */
    public void setTitle(String title) {
        Objects.requireNonNull(title, "title");
        ensureOpen();
        glfwSetWindowTitle(window, title);
    }

    /**
     * 返回当前窗口逻辑宽度（像素）。
     *
     * @return 宽度，恒为正
     */
    public int windowWidth() {
        return windowWidth;
    }

    /**
     * 返回当前窗口逻辑高度（像素）。
     *
     * @return 高度，恒为正
     */
    public int windowHeight() {
        return windowHeight;
    }

    /**
     * 判断窗口是否处于最小化（零尺寸帧缓冲）状态，避免提交零尺寸交换链绘制。
     *
     * @return 若物理帧缓冲任一边长为 0 返回 {@code true}
     */
    public boolean isMinimized() {
        return framebufferWidth <= 0 || framebufferHeight <= 0;
    }

    /**
     * 返回配套的持久化 Vulkan 场景渲染器。
     *
     * @return 渲染器，永不为 {@code null}
     */
    public VulkanIsoSceneRenderer renderer() {
        ensureOpen();
        return renderer;
    }

    /**
     * 判断向左滚屏键（方向左或 {@code A}）是否处于按下状态。
     *
     * @return 若按下返回 {@code true}
     */
    public boolean isKeyLeft() {
        return leftArrow || keyA;
    }

    /**
     * 判断向右滚屏键（方向右或 {@code D}）是否处于按下状态。
     *
     * @return 若按下返回 {@code true}
     */
    public boolean isKeyRight() {
        return rightArrow || keyD;
    }

    /**
     * 判断向上滚屏键（方向上或 {@code W}）是否处于按下状态。
     *
     * @return 若按下返回 {@code true}
     */
    public boolean isKeyUp() {
        return upArrow || keyW;
    }

    /**
     * 判断向下滚屏键（方向下或 {@code S}）是否处于按下状态。
     *
     * @return 若按下返回 {@code true}
     */
    public boolean isKeyDown() {
        return downArrow || keyS;
    }

    /**
     * 返回光标当前所在窗口逻辑 X 坐标（像素）。
     *
     * @return 光标 X 坐标
     */
    public float cursorX() {
        return (float) cursorX;
    }

    /**
     * 返回光标当前所在窗口逻辑 Y 坐标（像素）。
     *
     * @return 光标 Y 坐标
     */
    public float cursorY() {
        return (float) cursorY;
    }

    /**
     * 判断光标当前是否停留在窗口客户区内。
     *
     * @return 若在窗口内返回 {@code true}
     */
    public boolean isCursorInside() {
        return cursorInside;
    }

    /**
     * 读取并清零自上次消费以来右键/中键拖拽累计的屏幕 X 位移。
     *
     * @return X 像素位移
     */
    public float consumeDragDeltaX() {
        float value = dragDeltaX;
        dragDeltaX = 0.0f;
        return value;
    }

    /**
     * 读取并清零自上次消费以来右键/中键拖拽累计的屏幕 Y 位移。
     *
     * @return Y 像素位移
     */
    public float consumeDragDeltaY() {
        float value = dragDeltaY;
        dragDeltaY = 0.0f;
        return value;
    }

    /**
     * 读取并清零自上次消费以来鼠标滚轮垂直滚动累计增量。
     *
     * @return 垂直滚轮增量
     */
    public float consumeScrollDeltaY() {
        float value = scrollDeltaY;
        scrollDeltaY = 0.0f;
        return value;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            renderer.close();
        } finally {
            freeCallbacksQuietly();
            glfwDestroyWindow(window);
            glfwTerminate();
            glfwSetErrorCallback(previousErrorCallback);
            errorCallback.free();
        }
    }

    /** 处理按键事件。 */
    private void onKey(int key, int action) {
        boolean down = action != GLFW_RELEASE;
        if (key == GLFW_KEY_ESCAPE && action == GLFW_PRESS) {
            glfwSetWindowShouldClose(window, true);
        } else if (key == GLFW_KEY_LEFT) {
            leftArrow = down;
        } else if (key == GLFW_KEY_A) {
            keyA = down;
        } else if (key == GLFW_KEY_RIGHT) {
            rightArrow = down;
        } else if (key == GLFW_KEY_D) {
            keyD = down;
        } else if (key == GLFW_KEY_UP) {
            upArrow = down;
        } else if (key == GLFW_KEY_W) {
            keyW = down;
        } else if (key == GLFW_KEY_DOWN) {
            downArrow = down;
        } else if (key == GLFW_KEY_S) {
            keyS = down;
        }
    }

    /** 处理鼠标拖拽按键状态。 */
    private void onMouseButton(int button, int action) {
        boolean wasPanning = rightButtonDown || middleButtonDown;
        boolean down = action == GLFW_PRESS;
        if (button == GLFW_MOUSE_BUTTON_RIGHT) {
            rightButtonDown = down;
        } else if (button == GLFW_MOUSE_BUTTON_MIDDLE) {
            middleButtonDown = down;
        }
        boolean panning = rightButtonDown || middleButtonDown;
        if (!wasPanning && panning) {
            lastPanX = cursorX;
            lastPanY = cursorY;
        }
    }

    /** 处理光标移动并累计拖屏增量。 */
    private void onCursorPos(double x, double y) {
        this.cursorX = x;
        this.cursorY = y;
        if (rightButtonDown || middleButtonDown) {
            dragDeltaX += (float) (x - lastPanX);
            dragDeltaY += (float) (y - lastPanY);
            lastPanX = x;
            lastPanY = y;
        }
    }

    /** 释放所有非空 GLFW 回调，防止本机句柄泄漏。 */
    private void freeCallbacksQuietly() {
        freeIfNonNull(windowSizeCallback);
        freeIfNonNull(framebufferSizeCallback);
        freeIfNonNull(keyCallback);
        freeIfNonNull(mouseButtonCallback);
        freeIfNonNull(cursorPosCallback);
        freeIfNonNull(cursorEnterCallback);
        freeIfNonNull(scrollCallback);
    }

    /** 释放单个回调。 */
    private static void freeIfNonNull(org.lwjgl.system.Callback callback) {
        if (callback != null) {
            callback.free();
        }
    }

    /** 校验窗口未关闭。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("GLFW 游戏窗口已经关闭");
        }
    }

    /** 把 GLFW 底层错误输出到 SLF4J 日志。 */
    private static void logGlfwError(int error, long description) {
        String message = description == NULL ? "无说明" : MemoryUtil.memUTF8(description);
        LOGGER.error("GLFW 错误 {}: {}", error, message);
    }
}
