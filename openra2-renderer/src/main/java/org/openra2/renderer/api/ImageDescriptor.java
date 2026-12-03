package org.openra2.renderer.api;

/**
 * 创建 GPU 图像所需的描述。
 *
 * @param width 宽度（像素），必须为正
 * @param height 高度（像素），必须为正
 * @param mipLevels mip 层数，必须为正
 */
public record ImageDescriptor(int width, int height, int mipLevels) {

    /**
     * 校验描述。
     *
     * @throws IllegalArgumentException 若任一尺寸或 mip 层数不是正数
     */
    public ImageDescriptor {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("图像尺寸必须为正: " + width + "x" + height);
        }
        if (mipLevels <= 0) {
            throw new IllegalArgumentException("mip 层数必须为正: " + mipLevels);
        }
    }
}
