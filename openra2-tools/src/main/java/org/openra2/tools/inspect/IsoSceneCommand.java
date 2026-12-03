package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.Objects;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.ArgbPng;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoSceneFrames;
import org.openra2.renderer.scene.IsoSceneRenderer;
import org.openra2.renderer.scene.SyntheticIsoScenes;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;
import org.openra2.renderer.vulkan.IsoSceneWindow;
import org.openra2.renderer.vulkan.VulkanAvailability;
import org.openra2.renderer.vulkan.VulkanIsoSceneRenderer;
import org.openra2.renderer.vulkan.VulkanProbe;

/**
 * 合成等距小地图的离屏 PNG 导出与可选的 GLFW 窗口预览。
 *
 * <p>默认使用软件渲染，便于在没有显示服务器或 Vulkan 设备的环境中验收。{@code --backend vulkan} 只在探测到图形设备时才会走 GPU。
 */
public final class IsoSceneCommand {

    /** 默认缩放。 */
    public static final float DEFAULT_ZOOM = 1.0f;

    /** 构造命令处理器。 */
    public IsoSceneCommand() {}

    /**
     * 把默认合成场景渲成 PNG。
     *
     * <p>用法：{@code scene-png <输出png> [--backend software|vulkan] [--width 宽] [--height 高] [--zoom
     * 缩放]}
     *
     * @param args 完整命令行，第一项为 {@code scene-png}
     * @param out 标准输出，不得为 {@code null}
     * @return 退出码
     * @throws NullPointerException 若参数或输出为 {@code null}
     * @throws IOException 若写文件失败
     * @throws RenderException 若选择了 Vulkan 但设备不可用，或渲染失败
     * @throws IllegalArgumentException 若参数不合法
     */
    public int runPng(String[] args, PrintWriter out) throws IOException {
        Objects.requireNonNull(args, "args");
        Objects.requireNonNull(out, "out");
        ScenePngOptions options = parsePngOptions(args);
        IsoSceneFrames.PreparedScene prepared =
                IsoSceneFrames.prepareDefault(options.width, options.height, options.zoom);
        ArgbImage image;
        String backendName;
        try (IsoSceneRenderer renderer =
                createRenderer(options.backend, options.width, options.height)) {
            image = renderer.render(prepared.request());
            backendName = renderer.backendName();
        }
        ArgbPng.write(image, options.output);
        out.println(
                "backend="
                        + backendName
                        + " size="
                        + image.width()
                        + "x"
                        + image.height()
                        + " terrain="
                        + prepared.plan().terrainCount()
                        + " sprites="
                        + prepared.plan().spriteCount()
                        + " checksum="
                        + Long.toUnsignedString(image.checksum(), 16)
                        + " output="
                        + options.output);
        return InspectApplication.EXIT_SUCCESS;
    }

    /**
     * 打开 GLFW + Vulkan 窗口预览默认合成场景。
     *
     * <p>用法：{@code scene-window [--width 宽] [--height 高] [--zoom 缩放]}
     *
     * @param args 完整命令行，第一项为 {@code scene-window}
     * @param out 标准输出，不得为 {@code null}
     * @return 退出码
     * @throws NullPointerException 若参数或输出为 {@code null}
     * @throws RenderException 若没有 Vulkan 设备或无法创建窗口
     * @throws IllegalArgumentException 若参数不合法
     */
    public int runWindow(String[] args, PrintWriter out) {
        Objects.requireNonNull(args, "args");
        Objects.requireNonNull(out, "out");
        WindowOptions options = parseWindowOptions(args);
        IsoRenderRequest request =
                IsoSceneFrames.prepareDefault(options.width, options.height, options.zoom)
                        .request();
        out.println("打开 Vulkan 窗口预览，尺寸 " + options.width + "x" + options.height + "。关闭窗口后命令结束。");
        out.flush();
        IsoSceneWindow.show("OpenRA2 等距场景预览", request);
        return InspectApplication.EXIT_SUCCESS;
    }

    /**
     * 按名称创建渲染器。
     *
     * @param backend 名称
     * @param width 宽
     * @param height 高
     * @return 渲染器
     */
    private static IsoSceneRenderer createRenderer(String backend, int width, int height) {
        if ("software".equals(backend)) {
            return new SoftwareIsoSceneRenderer();
        }
        if ("vulkan".equals(backend)) {
            VulkanProbe probe = VulkanAvailability.probe();
            return VulkanIsoSceneRenderer.tryCreateOffscreen(width, height)
                    .orElseThrow(() -> new RenderException("无法使用 Vulkan 后端: " + probe.summary()));
        }
        throw new IllegalArgumentException("未知渲染后端: " + backend + "，可选 software 或 vulkan");
    }

    /**
     * 解析 scene-png 参数。
     *
     * @param args 参数
     * @return 选项
     */
    private static ScenePngOptions parsePngOptions(String[] args) {
        if (args.length < 2 || looksLikeOption(args[1])) {
            throw new IllegalArgumentException(
                    "用法: scene-png <输出png> [--backend software|vulkan] [--width 宽] [--height 高] [--zoom 缩放]");
        }
        Path output = Path.of(args[1]);
        String backend = "software";
        int width = SyntheticIsoScenes.DEFAULT_WIDTH;
        int height = SyntheticIsoScenes.DEFAULT_HEIGHT;
        float zoom = DEFAULT_ZOOM;
        int index = 2;
        while (index < args.length) {
            String option = args[index];
            if ("--backend".equals(option) && index + 1 < args.length) {
                backend = args[index + 1];
                index += 2;
            } else if ("--width".equals(option) && index + 1 < args.length) {
                width = parsePositiveInt(args[index + 1], "width");
                index += 2;
            } else if ("--height".equals(option) && index + 1 < args.length) {
                height = parsePositiveInt(args[index + 1], "height");
                index += 2;
            } else if ("--zoom".equals(option) && index + 1 < args.length) {
                zoom = parsePositiveFloat(args[index + 1], "zoom");
                index += 2;
            } else {
                throw new IllegalArgumentException("无法识别的参数: " + option);
            }
        }
        return new ScenePngOptions(output, backend, width, height, zoom);
    }

    /**
     * 解析 scene-window 参数。
     *
     * @param args 参数
     * @return 选项
     */
    private static WindowOptions parseWindowOptions(String[] args) {
        int width = SyntheticIsoScenes.DEFAULT_WIDTH;
        int height = SyntheticIsoScenes.DEFAULT_HEIGHT;
        float zoom = DEFAULT_ZOOM;
        int index = 1;
        while (index < args.length) {
            String option = args[index];
            if ("--width".equals(option) && index + 1 < args.length) {
                width = parsePositiveInt(args[index + 1], "width");
                index += 2;
            } else if ("--height".equals(option) && index + 1 < args.length) {
                height = parsePositiveInt(args[index + 1], "height");
                index += 2;
            } else if ("--zoom".equals(option) && index + 1 < args.length) {
                zoom = parsePositiveFloat(args[index + 1], "zoom");
                index += 2;
            } else {
                throw new IllegalArgumentException("无法识别的参数: " + option);
            }
        }
        return new WindowOptions(width, height, zoom);
    }

    /**
     * 判断参数是否是选项。
     *
     * @param value 参数
     * @return 若以 -- 开头返回 {@code true}
     */
    private static boolean looksLikeOption(String value) {
        return value.startsWith("--");
    }

    /**
     * 解析正整数。
     *
     * @param text 文本
     * @param name 名称
     * @return 数值
     */
    private static int parsePositiveInt(String text, String name) {
        try {
            int value = Integer.parseInt(text);
            if (value <= 0) {
                throw new IllegalArgumentException(name + " 必须为正: " + text);
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(name + " 不是整数: " + text, exception);
        }
    }

    /**
     * 解析正有限浮点数。
     *
     * @param text 文本
     * @param name 名称
     * @return 数值
     */
    private static float parsePositiveFloat(String text, String name) {
        try {
            float value = Float.parseFloat(text);
            if (!(value > 0.0f) || Float.isInfinite(value)) {
                throw new IllegalArgumentException(name + " 必须是正的有限值: " + text);
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(name + " 不是数字: " + text, exception);
        }
    }

    /**
     * scene-png 的解析结果。
     *
     * @param output 输出路径
     * @param backend 后端名
     * @param width 宽
     * @param height 高
     * @param zoom 缩放
     */
    private record ScenePngOptions(
            Path output, String backend, int width, int height, float zoom) {}

    /**
     * scene-window 的解析结果。
     *
     * @param width 宽
     * @param height 高
     * @param zoom 缩放
     */
    private record WindowOptions(int width, int height, float zoom) {}
}
