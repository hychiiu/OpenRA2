package org.openra2.client.app;

import static org.lwjgl.glfw.GLFW.GLFW_CLIENT_API;
import static org.lwjgl.glfw.GLFW.GLFW_CURSOR;
import static org.lwjgl.glfw.GLFW.GLFW_CURSOR_HIDDEN;
import static org.lwjgl.glfw.GLFW.GLFW_CURSOR_NORMAL;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_0;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_9;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_D;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_H;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_TAB;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_X;
import static org.lwjgl.glfw.GLFW.GLFW_MOD_ALT;
import static org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL;
import static org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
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
import static org.lwjgl.glfw.GLFW.glfwSetInputMode;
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
import java.util.ArrayList;
import java.util.List;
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
    private static final double PAN_DRAG_THRESHOLD_SQ =
            TacticalInputController.DRAG_THRESHOLD_PX * TacticalInputController.DRAG_THRESHOLD_PX;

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
    private final List<WindowInputEvent> inputEvents = new ArrayList<>();
    private final int pixelScale;

    private int windowWidth;
    private int windowHeight;
    private int framebufferWidth;
    private int framebufferHeight;
    private boolean leftArrow;
    private boolean rightArrow;
    private boolean upArrow;
    private boolean downArrow;
    private boolean rightButtonDown;
    private boolean rightPanActive;
    private boolean middleButtonDown;
    private boolean cursorInside;
    private double cursorX;
    private double cursorY;
    private double rightPressX;
    private double rightPressY;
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
        return open(title, initialWidth, initialHeight, DesktopLaunchOptions.DEFAULT_PIXEL_SCALE);
    }

    /**
     * 打开一个以指定整数像素缩放渲染的可缩放 GLFW 窗口：游戏画布尺寸为物理帧缓冲尺寸除以 {@code pixelScale}，最终整数倍最近邻放大到交换链。
     *
     * @param title 初始窗口标题，不得为 {@code null} 或空白
     * @param initialWidth 初始逻辑宽度（窗口点），必须为正
     * @param initialHeight 初始逻辑高度（窗口点），必须为正
     * @param pixelScale 每个游戏像素占用的物理像素边长，必须位于 {@code [1, DesktopLaunchOptions.MAX_PIXEL_SCALE]}
     * @return 已打开的窗口句柄包装，永不为 {@code null}
     * @throws NullPointerException 若 {@code title} 为 {@code null}
     * @throws IllegalArgumentException 若标题空白、尺寸非正或像素缩放越界
     * @throws RenderException 若当前环境没有可用显示服务器或 Vulkan 图形设备
     */
    public static GlfwGameWindow open(
            String title, int initialWidth, int initialHeight, int pixelScale) {
        Objects.requireNonNull(title, "title");
        if (pixelScale < 1 || pixelScale > DesktopLaunchOptions.MAX_PIXEL_SCALE) {
            throw new IllegalArgumentException("像素缩放越界: " + pixelScale);
        }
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
        return new GlfwGameWindow(title, initialWidth, initialHeight, pixelScale);
    }

    /** 初始化 GLFW、创建窗口、注册输入/尺寸回调并绑定 Vulkan 窗口后端。 */
    private GlfwGameWindow(String title, int initialWidth, int initialHeight, int pixelScale) {
        this.pixelScale = pixelScale;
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
                            (handle, key, scancode, action, mods) -> onKey(key, action, mods));
            this.mouseButtonCallback =
                    glfwSetMouseButtonCallback(
                            createdWindow,
                            (handle, button, action, mods) -> onMouseButton(button, action, mods));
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
                                    createdWindow, canvasWidth(), canvasHeight()));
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
     * 返回游戏画布宽度（游戏像素）：物理帧缓冲宽度除以像素缩放；渲染、界面布局与输入坐标统一使用此空间。
     *
     * @return 画布宽度，恒为正
     */
    public int canvasWidth() {
        int physical = framebufferWidth > 0 ? framebufferWidth : windowWidth;
        return Math.max(1, physical / pixelScale);
    }

    /**
     * 返回游戏画布高度（游戏像素）：物理帧缓冲高度除以像素缩放。
     *
     * @return 画布高度，恒为正
     */
    public int canvasHeight() {
        int physical = framebufferHeight > 0 ? framebufferHeight : windowHeight;
        return Math.max(1, physical / pixelScale);
    }

    /** 返回窗口点坐标到画布游戏像素的横向换算系数（Retina 内容缩放除以像素缩放）。 */
    private double cursorScaleX() {
        int physical = framebufferWidth > 0 ? framebufferWidth : windowWidth;
        return (double) physical / Math.max(1, windowWidth) / pixelScale;
    }

    /** 返回窗口点坐标到画布游戏像素的纵向换算系数。 */
    private double cursorScaleY() {
        int physical = framebufferHeight > 0 ? framebufferHeight : windowHeight;
        return (double) physical / Math.max(1, windowHeight) / pixelScale;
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
     * 判断向左滚屏键（方向左）是否处于按下状态。
     *
     * @return 若按下返回 {@code true}
     */
    public boolean isKeyLeft() {
        return leftArrow;
    }

    /**
     * 判断向右滚屏键（方向右）是否处于按下状态。
     *
     * @return 若按下返回 {@code true}
     */
    public boolean isKeyRight() {
        return rightArrow;
    }

    /**
     * 判断向上滚屏键（方向上）是否处于按下状态。
     *
     * @return 若按下返回 {@code true}
     */
    public boolean isKeyUp() {
        return upArrow;
    }

    /**
     * 判断向下滚屏键（方向下）是否处于按下状态。
     *
     * @return 若按下返回 {@code true}
     */
    public boolean isKeyDown() {
        return downArrow;
    }

    /**
     * 排空并返回自上次调用以来收集的全部窗口输入事件。
     *
     * @return 只读事件快照列表，永不为 {@code null}
     */
    public List<WindowInputEvent> drainInputEvents() {
        ensureOpen();
        if (inputEvents.isEmpty()) {
            return List.of();
        }
        List<WindowInputEvent> copy = List.copyOf(inputEvents);
        inputEvents.clear();
        return copy;
    }

    /**
     * 返回光标当前所在画布 X 坐标（游戏像素）。
     *
     * @return 光标 X 坐标
     */
    public float cursorX() {
        return (float) cursorX;
    }

    /**
     * 返回光标当前所在画布 Y 坐标（游戏像素）。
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
     * 隐藏或恢复系统箭头。画出原版光标后应隐藏，避免两套箭头叠在一起。
     *
     * @param hidden 为 {@code true} 时隐藏系统光标
     */
    public void setSystemCursorHidden(boolean hidden) {
        if (window == NULL) {
            return;
        }
        glfwSetInputMode(window, GLFW_CURSOR, hidden ? GLFW_CURSOR_HIDDEN : GLFW_CURSOR_NORMAL);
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

    /** 处理按键事件：更新方向键滚屏标志并将战术快捷键排入输入队列。 */
    private void onKey(int key, int action, int mods) {
        boolean down = action != GLFW_RELEASE;
        if (key == GLFW_KEY_LEFT) {
            leftArrow = down;
        } else if (key == GLFW_KEY_RIGHT) {
            rightArrow = down;
        } else if (key == GLFW_KEY_UP) {
            upArrow = down;
        } else if (key == GLFW_KEY_DOWN) {
            downArrow = down;
        }
        if (action == GLFW_PRESS || action == GLFW_RELEASE) {
            int mapped = mapKeyCode(key);
            if (mapped != InputEvent.NO_KEY) {
                inputEvents.add(
                        new WindowInputEvent.Key(mapped, action == GLFW_PRESS, mapModifiers(mods)));
            }
        }
    }

    /** 处理鼠标按键按下与抬起，既入队战术事件又管理右键拖拽阈值和中键即时平移。 */
    private void onMouseButton(int button, int action, int mods) {
        boolean press = action == GLFW_PRESS;
        if (button == GLFW_MOUSE_BUTTON_RIGHT) {
            rightButtonDown = press;
            if (press) {
                rightPressX = cursorX;
                rightPressY = cursorY;
                rightPanActive = false;
            } else {
                rightPanActive = false;
            }
        } else if (button == GLFW_MOUSE_BUTTON_MIDDLE) {
            middleButtonDown = press;
            if (press) {
                lastPanX = cursorX;
                lastPanY = cursorY;
            }
        }
        if (action == GLFW_PRESS || action == GLFW_RELEASE) {
            int mappedButton = mapMouseButton(button);
            if (mappedButton >= 0) {
                inputEvents.add(
                        new WindowInputEvent.MouseButton(
                                mappedButton,
                                press,
                                (float) cursorX,
                                (float) cursorY,
                                mapModifiers(mods)));
            }
        }
    }

    /** 处理光标移动：入队指针移动事件并在达到拖拽阈值后累计拖屏增量。 */
    private void onCursorPos(double windowX, double windowY) {
        // GLFW 光标以窗口点为单位，换算到与渲染一致的画布游戏像素空间，避免 Retina 下点击与画面错位。
        double x = windowX * cursorScaleX();
        double y = windowY * cursorScaleY();
        this.cursorX = x;
        this.cursorY = y;
        inputEvents.add(new WindowInputEvent.MouseMove((float) x, (float) y));
        if (middleButtonDown || rightPanActive) {
            dragDeltaX += (float) (x - lastPanX);
            dragDeltaY += (float) (y - lastPanY);
            lastPanX = x;
            lastPanY = y;
        } else if (rightButtonDown) {
            double dx = x - rightPressX;
            double dy = y - rightPressY;
            if (dx * dx + dy * dy >= PAN_DRAG_THRESHOLD_SQ) {
                rightPanActive = true;
                dragDeltaX += (float) dx;
                dragDeltaY += (float) dy;
                lastPanX = x;
                lastPanY = y;
            }
        }
    }

    /** 将 GLFW 键码映射为平台无关 {@link KeyCodes}。 */
    private static int mapKeyCode(int key) {
        if (key >= GLFW_KEY_0 && key <= GLFW_KEY_9) {
            return KeyCodes.DIGIT_0 + (key - GLFW_KEY_0);
        }
        return switch (key) {
            case GLFW_KEY_A -> KeyCodes.A;
            case GLFW_KEY_D -> KeyCodes.D;
            case GLFW_KEY_G -> KeyCodes.G;
            case GLFW_KEY_H -> KeyCodes.H;
            case GLFW_KEY_P -> KeyCodes.P;
            case GLFW_KEY_S -> KeyCodes.S;
            case GLFW_KEY_X -> KeyCodes.X;
            case GLFW_KEY_ESCAPE -> KeyCodes.ESCAPE;
            case GLFW_KEY_TAB -> KeyCodes.TAB;
            default -> InputEvent.NO_KEY;
        };
    }

    /** 将 GLFW 鼠标键映射为 {@link KeyCodes}。 */
    private static int mapMouseButton(int button) {
        return switch (button) {
            case GLFW_MOUSE_BUTTON_LEFT -> KeyCodes.MOUSE_LEFT;
            case GLFW_MOUSE_BUTTON_RIGHT -> KeyCodes.MOUSE_RIGHT;
            case GLFW_MOUSE_BUTTON_MIDDLE -> KeyCodes.MOUSE_MIDDLE;
            default -> -1;
        };
    }

    /** 将 GLFW 修饰键位映射为 {@link KeyCodes#MOD_SHIFT} 等平台无关掩码。 */
    private static int mapModifiers(int glfwMods) {
        int mods = 0;
        if ((glfwMods & GLFW_MOD_SHIFT) != 0) {
            mods |= KeyCodes.MOD_SHIFT;
        }
        if ((glfwMods & GLFW_MOD_CONTROL) != 0) {
            mods |= KeyCodes.MOD_CTRL;
        }
        if ((glfwMods & GLFW_MOD_ALT) != 0) {
            mods |= KeyCodes.MOD_ALT;
        }
        return mods;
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
