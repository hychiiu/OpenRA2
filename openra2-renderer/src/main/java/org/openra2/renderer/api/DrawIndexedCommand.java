package org.openra2.renderer.api;

import java.util.Objects;

/**
 * 一次索引化实例绘制命令。
 *
 * @param pipeline 管线，不得为 {@code null}
 * @param vertexBuffer 单位四边形所在的顶点缓冲，不得为 {@code null}
 * @param instanceBuffer 逐实例数据缓冲，不得为 {@code null}
 * @param indexBuffer 索引缓冲，不得为 {@code null}
 * @param indexCount 索引数量，必须为正
 * @param instanceCount 实例数量，必须为正
 * @param firstIndex 起始索引，必须非负
 * @param vertexOffset 顶点偏移，必须非负
 * @param firstInstance 起始实例，必须非负
 */
public record DrawIndexedCommand(
        GpuPipeline pipeline,
        GpuBuffer vertexBuffer,
        GpuBuffer instanceBuffer,
        GpuBuffer indexBuffer,
        int indexCount,
        int instanceCount,
        int firstIndex,
        int vertexOffset,
        int firstInstance) {

    /**
     * 校验绘制命令。
     *
     * @throws NullPointerException 若任一句柄为 {@code null}
     * @throws IllegalArgumentException 若计数不是正数或偏移为负
     */
    public DrawIndexedCommand {
        Objects.requireNonNull(pipeline, "pipeline");
        Objects.requireNonNull(vertexBuffer, "vertexBuffer");
        Objects.requireNonNull(instanceBuffer, "instanceBuffer");
        Objects.requireNonNull(indexBuffer, "indexBuffer");
        if (indexCount <= 0 || instanceCount <= 0) {
            throw new IllegalArgumentException(
                    "索引数与实例数必须为正: indexCount=" + indexCount + ", instanceCount=" + instanceCount);
        }
        if (firstIndex < 0 || vertexOffset < 0 || firstInstance < 0) {
            throw new IllegalArgumentException("索引起始、顶点偏移和实例起始必须非负");
        }
    }
}
