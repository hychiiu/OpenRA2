package org.openra2.client.app;

import java.nio.file.Path;
import java.util.Objects;

/**
 * 桌面实时客户端启动命令行选项。
 *
 * @param width 初始窗口逻辑宽度（像素），必须为正
 * @param height 初始窗口逻辑高度（像素），必须为正
 * @param zoom 初始摄像机缩放倍数，必须为正有限值
 * @param mapName 可选的地图逻辑名称；为 {@code null} 时使用默认查找顺序
 * @param retailDirectory 可选的零售游戏目录覆盖路径，可为 {@code null}
 * @param forceSynthetic 为真时跳过零售目录探测并直接进入内置合成沙盒场景
 * @param edgeScrollEnabled 是否启用光标靠近窗口边缘时的自动滚屏
 * @param controlScheme 鼠标与按键操作方案（默认经典 RA2 左键，可选现代右键），不得为 {@code null}
 * @param helpRequested 是否请求输出命令行帮助说明后退出
 * @param pixelScale 每个游戏像素占用的物理帧缓冲像素边长（整数）；默认 {@code 1} 即原生物理像素（Retina 上最锐利），{@code 2} 在 Retina
 *     上等价于按窗口逻辑点渲染后整数 2× 放大
 */
public record DesktopLaunchOptions(
        int width,
        int height,
        float zoom,
        String mapName,
        Path retailDirectory,
        boolean forceSynthetic,
        boolean edgeScrollEnabled,
        ControlScheme controlScheme,
        boolean helpRequested,
        int pixelScale) {

    /** 默认初始窗口宽度。 */
    public static final int DEFAULT_WIDTH = 1280;

    /** 默认初始窗口高度。 */
    public static final int DEFAULT_HEIGHT = 800;

    /** 默认初始摄像机缩放。 */
    public static final float DEFAULT_ZOOM = 1.0f;

    /** 默认像素缩放：一个游戏像素对应一个物理帧缓冲像素。 */
    public static final int DEFAULT_PIXEL_SCALE = 1;

    /** 允许的最大像素缩放。 */
    public static final int MAX_PIXEL_SCALE = 8;

    /**
     * 校验命令行启动选项。
     *
     * @throws NullPointerException 若 {@code controlScheme} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸非正、缩放非法、像素缩放越界或地图名为空白
     */
    public DesktopLaunchOptions {
        Objects.requireNonNull(controlScheme, "controlScheme");
        if (pixelScale < 1 || pixelScale > MAX_PIXEL_SCALE) {
            throw new IllegalArgumentException(
                    "像素缩放必须位于 [1, " + MAX_PIXEL_SCALE + "]: " + pixelScale);
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("窗口尺寸必须为正: " + width + "x" + height);
        }
        if (!(zoom > 0.0f) || Float.isInfinite(zoom)) {
            throw new IllegalArgumentException("初始缩放必须是正的有限值: " + zoom);
        }
        if (mapName != null && mapName.isBlank()) {
            throw new IllegalArgumentException("地图名称不能为空白");
        }
    }

    /**
     * 使用默认原生像素缩放构造启动选项（兼容旧 9 参数构造）。
     *
     * @param width 初始窗口逻辑宽度（像素），必须为正
     * @param height 初始窗口逻辑高度（像素），必须为正
     * @param zoom 初始摄像机缩放倍数，必须为正有限值
     * @param mapName 可选地图名称，可为 {@code null}
     * @param retailDirectory 可选零售目录，可为 {@code null}
     * @param forceSynthetic 为真时强制使用内置合成沙盒
     * @param edgeScrollEnabled 是否开启边缘滚屏
     * @param controlScheme 操作方案，不得为 {@code null}
     * @param helpRequested 是否请求输出帮助
     */
    public DesktopLaunchOptions(
            int width,
            int height,
            float zoom,
            String mapName,
            Path retailDirectory,
            boolean forceSynthetic,
            boolean edgeScrollEnabled,
            ControlScheme controlScheme,
            boolean helpRequested) {
        this(
                width,
                height,
                zoom,
                mapName,
                retailDirectory,
                forceSynthetic,
                edgeScrollEnabled,
                controlScheme,
                helpRequested,
                DEFAULT_PIXEL_SCALE);
    }

    /**
     * 使用默认经典 RA2 操作方案构造启动选项（兼容旧 8 参数构造）。
     *
     * @param width 初始窗口逻辑宽度（像素），必须为正
     * @param height 初始窗口逻辑高度（像素），必须为正
     * @param zoom 初始摄像机缩放倍数，必须为正有限值
     * @param mapName 可选地图名称，可为 {@code null}
     * @param retailDirectory 可选零售目录，可为 {@code null}
     * @param forceSynthetic 为真时强制使用内置合成沙盒
     * @param edgeScrollEnabled 是否开启边缘滚屏
     * @param helpRequested 是否请求输出帮助
     */
    public DesktopLaunchOptions(
            int width,
            int height,
            float zoom,
            String mapName,
            Path retailDirectory,
            boolean forceSynthetic,
            boolean edgeScrollEnabled,
            boolean helpRequested) {
        this(
                width,
                height,
                zoom,
                mapName,
                retailDirectory,
                forceSynthetic,
                edgeScrollEnabled,
                ControlScheme.CLASSIC,
                helpRequested);
    }

    /**
     * 返回使用默认窗口尺寸、1.0 倍缩放、经典 RA2 左键操作方案且开启边缘滚屏的启动选项。
     *
     * @return 默认启动选项，永不为 {@code null}
     */
    public static DesktopLaunchOptions defaults() {
        return new DesktopLaunchOptions(
                DEFAULT_WIDTH,
                DEFAULT_HEIGHT,
                DEFAULT_ZOOM,
                null,
                null,
                false,
                true,
                ControlScheme.CLASSIC,
                false);
    }

    /**
     * 返回命令行用法帮助说明。
     *
     * @return 用法文本，永不为 {@code null}
     */
    public static String usage() {
        return "用法: openra2-client [--width 像素] [--height 像素] [--zoom 倍率] "
                + "[--map 地图名] [--retail-dir 目录] [--synthetic] [--no-edge-scroll] "
                + "[--control-scheme modern|classic] [--pixel-scale 物理像素倍数] [--help]";
    }

    /**
     * 解析桌面客户端命令行参数。
     *
     * @param args 命令行参数数组，不得为 {@code null}
     * @return 解析后的选项记录，永不为 {@code null}
     * @throws NullPointerException 若 {@code args} 或其中元素为 {@code null}
     * @throws IllegalArgumentException 若参数格式非法、缺少值或数值越界
     */
    public static DesktopLaunchOptions parse(String[] args) {
        Objects.requireNonNull(args, "args");
        int width = DEFAULT_WIDTH;
        int height = DEFAULT_HEIGHT;
        float zoom = DEFAULT_ZOOM;
        String mapName = null;
        Path retailDirectory = null;
        boolean forceSynthetic = false;
        boolean edgeScrollEnabled = true;
        ControlScheme controlScheme = ControlScheme.CLASSIC;
        boolean helpRequested = false;
        int pixelScale = DEFAULT_PIXEL_SCALE;

        for (int i = 0; i < args.length; i++) {
            String arg = Objects.requireNonNull(args[i], "args element");
            switch (arg) {
                case "--help", "-h" -> helpRequested = true;
                case "--synthetic" -> forceSynthetic = true;
                case "--no-edge-scroll" -> edgeScrollEnabled = false;
                case "--width" -> {
                    width = parsePositiveInt(requireValue(args, i, arg), arg);
                    i++;
                }
                case "--height" -> {
                    height = parsePositiveInt(requireValue(args, i, arg), arg);
                    i++;
                }
                case "--zoom" -> {
                    zoom = parsePositiveFloat(requireValue(args, i, arg), arg);
                    i++;
                }
                case "--map" -> {
                    mapName = requireValue(args, i, arg);
                    i++;
                }
                case "--retail-dir" -> {
                    String dir = requireValue(args, i, arg);
                    if (dir.isBlank()) {
                        throw new IllegalArgumentException("--retail-dir 不能为空白");
                    }
                    retailDirectory = Path.of(dir);
                    i++;
                }
                case "--control-scheme" -> {
                    controlScheme = ControlScheme.parse(requireValue(args, i, arg));
                    i++;
                }
                case "--pixel-scale" -> {
                    pixelScale = parsePositiveInt(requireValue(args, i, arg), arg);
                    i++;
                }
                default -> throw new IllegalArgumentException("未知参数: " + arg);
            }
        }
        return new DesktopLaunchOptions(
                width,
                height,
                zoom,
                mapName,
                retailDirectory,
                forceSynthetic,
                edgeScrollEnabled,
                controlScheme,
                helpRequested,
                pixelScale);
    }

    /**
     * 读取标志位紧随其后的值参数。
     *
     * @param args 参数数组
     * @param index 当前标志下标
     * @param flag 标志名
     * @return 值字符串
     */
    private static String requireValue(String[] args, int index, String flag) {
        if (index + 1 >= args.length) {
            throw new IllegalArgumentException("参数 " + flag + " 缺少取值");
        }
        return Objects.requireNonNull(args[index + 1], "args element");
    }

    /**
     * 解析正整数参数。
     *
     * @param raw 原始文本
     * @param flag 标志名
     * @return 正整数
     */
    private static int parsePositiveInt(String raw, String flag) {
        int value;
        try {
            value = Integer.parseInt(raw);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("参数 " + flag + " 需要正整数: " + raw, exception);
        }
        if (value <= 0) {
            throw new IllegalArgumentException("参数 " + flag + " 必须为正: " + raw);
        }
        return value;
    }

    /**
     * 解析正有限浮点数参数。
     *
     * @param raw 原始文本
     * @param flag 标志名
     * @return 正有限浮点值
     */
    private static float parsePositiveFloat(String raw, String flag) {
        float value;
        try {
            value = Float.parseFloat(raw);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("参数 " + flag + " 需要数值: " + raw, exception);
        }
        if (!(value > 0.0f) || Float.isInfinite(value)) {
            throw new IllegalArgumentException("参数 " + flag + " 必须是正的有限值: " + raw);
        }
        return value;
    }
}
