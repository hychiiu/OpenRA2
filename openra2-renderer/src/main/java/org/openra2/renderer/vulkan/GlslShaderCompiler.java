package org.openra2.renderer.vulkan;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.lwjgl.util.shaderc.Shaderc;
import org.openra2.renderer.api.RenderException;

/**
 * 用 shaderc 把仓库中的 GLSL 源编译为 SPIR-V。
 *
 * <p>源文件放在类路径 {@code shaders/} 下。编译器以 Vulkan 1.1 为对象环境，入口点固定为 {@code main}。
 */
public final class GlslShaderCompiler implements AutoCloseable {

    private static final String RESOURCE_PREFIX = "/shaders/";

    private long compiler;
    private long options;

    /**
     * 创建编译器。
     *
     * @throws RenderException 若无法初始化 shaderc
     */
    public GlslShaderCompiler() {
        this.compiler = Shaderc.shaderc_compiler_initialize();
        if (compiler == 0L) {
            throw new RenderException("无法初始化 shaderc 编译器");
        }
        this.options = Shaderc.shaderc_compile_options_initialize();
        if (options == 0L) {
            Shaderc.shaderc_compiler_release(compiler);
            compiler = 0L;
            throw new RenderException("无法初始化 shaderc 编译选项");
        }
        Shaderc.shaderc_compile_options_set_source_language(
                options, Shaderc.shaderc_source_language_glsl);
        Shaderc.shaderc_compile_options_set_target_env(
                options, Shaderc.shaderc_target_env_vulkan, Shaderc.shaderc_env_version_vulkan_1_1);
        Shaderc.shaderc_compile_options_set_optimization_level(
                options, Shaderc.shaderc_optimization_level_performance);
    }

    /**
     * 探测 shaderc 本地库是否可以加载。失败时不抛出异常。
     *
     * @return 探测结果说明；{@link NativeProbe#available()} 为 {@code true} 时可以编译
     */
    public static NativeProbe probeNatives() {
        try {
            Objects.requireNonNull(Shaderc.getLibrary(), "shaderc library");
            try (GlslShaderCompiler compiler = new GlslShaderCompiler()) {
                if (compiler.compiler == 0L) {
                    return new NativeProbe(false, "shaderc 编译器句柄为空");
                }
            }
            return new NativeProbe(true, "shaderc 本地库已加载");
        } catch (UnsatisfiedLinkError | NoClassDefFoundError | RuntimeException exception) {
            return new NativeProbe(false, "无法加载 shaderc 本地库: " + describe(exception));
        }
    }

    /**
     * 从类路径 {@code /shaders/<name>} 读取 GLSL 并编译。
     *
     * @param name 文件名，例如 {@code palette_sprite.vert}，不得为 {@code null} 或空白
     * @param kind 着色器阶段，不得为 {@code null}
     * @return SPIR-V 字节，永不为 {@code null} 且非空
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     * @throws RenderException 若资源不存在或编译失败
     * @throws IllegalStateException 若编译器已关闭
     */
    public byte[] compileResource(String name, ShaderKind kind) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(kind, "kind");
        if (name.isBlank()) {
            throw new IllegalArgumentException("着色器名称不能为空白");
        }
        return compile(name, loadResource(name), kind);
    }

    /**
     * 编译一段 GLSL 源。
     *
     * @param name 用于诊断的逻辑名，不得为 {@code null} 或空白
     * @param source GLSL 源，不得为 {@code null} 或空白
     * @param kind 着色器阶段，不得为 {@code null}
     * @return SPIR-V 字节，永不为 {@code null} 且非空
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若名称或源为空白
     * @throws RenderException 若编译失败
     * @throws IllegalStateException 若编译器已关闭
     */
    public byte[] compile(String name, String source, ShaderKind kind) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(kind, "kind");
        if (name.isBlank() || source.isBlank()) {
            throw new IllegalArgumentException("着色器名称和源不能为空白");
        }
        if (compiler == 0L || options == 0L) {
            throw new IllegalStateException("shaderc 编译器已经关闭");
        }
        int shaderKind =
                kind == ShaderKind.VERTEX
                        ? Shaderc.shaderc_vertex_shader
                        : Shaderc.shaderc_fragment_shader;
        long result =
                Shaderc.shaderc_compile_into_spv(
                        compiler, source, shaderKind, name, "main", options);
        if (result == 0L) {
            throw new RenderException("shaderc 未能返回编译结果: " + name);
        }
        try {
            int status = Shaderc.shaderc_result_get_compilation_status(result);
            if (status != Shaderc.shaderc_compilation_status_success) {
                String message = Shaderc.shaderc_result_get_error_message(result);
                throw new RenderException(
                        "编译 GLSL 失败 (" + name + "): " + (message == null ? "未知错误" : message));
            }
            ByteBuffer bytes = Shaderc.shaderc_result_get_bytes(result);
            if (bytes == null || bytes.remaining() == 0) {
                throw new RenderException("编译结果为空: " + name);
            }
            byte[] spirv = new byte[bytes.remaining()];
            bytes.get(spirv);
            return spirv;
        } finally {
            Shaderc.shaderc_result_release(result);
        }
    }

    @Override
    public void close() {
        if (options != 0L) {
            Shaderc.shaderc_compile_options_release(options);
            options = 0L;
        }
        if (compiler != 0L) {
            Shaderc.shaderc_compiler_release(compiler);
            compiler = 0L;
        }
    }

    /**
     * 读取类路径中的着色器源。
     *
     * @param name 文件名
     * @return 源文本
     */
    private static String loadResource(String name) {
        if (name.contains("..") || name.startsWith("/") || name.indexOf('\\') >= 0) {
            throw new IllegalArgumentException("非法的着色器资源名: " + name);
        }
        String path = RESOURCE_PREFIX + name;
        try (InputStream stream = GlslShaderCompiler.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new RenderException("找不到着色器资源: " + path);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new RenderException("读取着色器资源失败: " + path, exception);
        }
    }

    /**
     * 把异常整理成一行说明。
     *
     * @param exception 异常
     * @return 说明
     */
    static String describe(Throwable exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return exception.getClass().getName();
        }
        return exception.getClass().getSimpleName() + ": " + message;
    }

    /**
     * shaderc 本地库探测结果。
     *
     * @param available 是否可用
     * @param summary 说明，不得为 {@code null} 或空白
     */
    public record NativeProbe(boolean available, String summary) {

        /**
         * 校验探测结果。
         *
         * @throws NullPointerException 若说明为 {@code null}
         * @throws IllegalArgumentException 若说明为空白
         */
        public NativeProbe {
            Objects.requireNonNull(summary, "summary");
            if (summary.isBlank()) {
                throw new IllegalArgumentException("探测说明不能为空白");
            }
        }
    }
}
