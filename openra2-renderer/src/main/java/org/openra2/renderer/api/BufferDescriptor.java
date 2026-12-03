package org.openra2.renderer.api;

import java.util.Objects;

/**
 * 创建 GPU 缓冲所需的描述。
 *
 * @param sizeInBytes 字节数，必须为正
 * @param usage 用途，不得为 {@code null}
 */
public record BufferDescriptor(long sizeInBytes, BufferUsage usage) {

    /**
     * 校验描述。
     *
     * @throws NullPointerException 若 {@code usage} 为 {@code null}
     * @throws IllegalArgumentException 若字节数不是正数
     */
    public BufferDescriptor {
        Objects.requireNonNull(usage, "usage");
        if (sizeInBytes <= 0L) {
            throw new IllegalArgumentException("缓冲大小必须为正: " + sizeInBytes);
        }
    }
}
