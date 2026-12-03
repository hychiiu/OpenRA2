package org.openra2.renderer.api;

import java.util.Objects;

/**
 * 创建 GPU 图像所需的描述。
 *
 * @param width 宽度（像素），必须为正
 * @param height 高度（像素），必须为正
 * @param mipLevels mip 层数，必须为正
 * @param format 像素格式，不得为 {@code null}
 */
public record ImageDescriptor(int width, int height, int mipLevels, ImageFormat format) {

    /**
     * 校验描述。
     *
     * @throws NullPointerException 若 {@code format} 为 {@code null}
     * @throws IllegalArgumentException 若任一尺寸或 mip 层数不是正数
     */
    public ImageDescriptor {
        Objects.requireNonNull(format, "format");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("图像尺寸必须为正: " + width + "x" + height);
        }
        if (mipLevels <= 0) {
            throw new IllegalArgumentException("mip 层数必须为正: " + mipLevels);
        }
    }

    /**
     * 创建单层 mip 的图像描述。
     *
     * @param width 宽度（像素），必须为正
     * @param height 高度（像素），必须为正
     * @param format 像素格式，不得为 {@code null}
     * @throws NullPointerException 若 {@code format} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数
     */
    public ImageDescriptor(int width, int height, ImageFormat format) {
        this(width, height, 1, format);
    }
}
