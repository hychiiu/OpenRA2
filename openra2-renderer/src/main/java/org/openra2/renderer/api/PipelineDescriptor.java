package org.openra2.renderer.api;

import java.util.Objects;

/**
 * 创建图形管线所需的描述。
 *
 * <p>着色器以逻辑名引用 {@code shaders/} 目录中的 GLSL 源，由后端在实现阶段编译。骨架不包含占位着色器文件。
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
