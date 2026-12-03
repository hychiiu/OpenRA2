package org.openra2.renderer.api;

import java.util.Objects;

/**
 * 创建图形管线所需的描述。
 *
 * <p>着色器以逻辑名引用类路径 {@code shaders/} 目录中的 GLSL 源，由后端用 shaderc 编译为 SPIR-V。本阶段的图形管线固定为调色盘精灵批约定：顶点绑定 0
 * 提供单位四边形的二维偏移，实例绑定 1 提供目标矩形、图集 UV 与调色盘行，push constant 提供视口像素尺寸；描述符集 0 的 binding 0 是索引图集，binding 1
 * 是调色盘表。
 *
 * @param name 管线逻辑名，不得为 {@code null} 或空白
 * @param vertexShader 顶点着色器逻辑名，不得为 {@code null} 或空白
 * @param fragmentShader 片段着色器逻辑名，不得为 {@code null} 或空白
 */
public record PipelineDescriptor(String name, String vertexShader, String fragmentShader) {

    /**
     * 校验描述。
     *
     * @throws NullPointerException 若任一字段为 {@code null}
     * @throws IllegalArgumentException 若任一字段为空白
     */
    public PipelineDescriptor {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(vertexShader, "vertexShader");
        Objects.requireNonNull(fragmentShader, "fragmentShader");
        if (name.isBlank() || vertexShader.isBlank() || fragmentShader.isBlank()) {
            throw new IllegalArgumentException("管线与着色器名称不能为空白");
        }
    }
}
