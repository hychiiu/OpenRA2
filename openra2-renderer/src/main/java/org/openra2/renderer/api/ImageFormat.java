package org.openra2.renderer.api;

/**
 * GPU 图像的像素格式。
 *
 * <p>CPU 与 GPU 之间按紧密排列、无行对齐填充的约定交换像素。
 */
public enum ImageFormat {

    /** 每像素 1 字节的无符号索引，取值位于 {@code [0, 255]}。 */
    R8_UINT(1),

    /** 每像素 2 字节：R 通道为调色盘索引 {@code [0, 255]}，G 通道为像素级高度深度偏移 {@code [0, 255]}。 */
    R8G8_UINT(2),

    /** 每像素 4 字节，按 R、G、B、A 的顺序存储，每个通道 8 位。 */
    R8G8B8A8_UNORM(4);

    private final int bytesPerPixel;

    /**
     * 记录该格式的每像素字节数。
     *
     * @param bytesPerPixel 每像素字节数，必须为正
     */
    ImageFormat(int bytesPerPixel) {
        this.bytesPerPixel = bytesPerPixel;
    }

    /**
     * 返回每像素字节数。
     *
     * @return 每像素字节数，恒为正
     */
    public int bytesPerPixel() {
        return bytesPerPixel;
    }

    /**
     * 计算指定尺寸图像的紧密排列字节数。
     *
     * @param width 宽度（像素），必须为正
     * @param height 高度（像素），必须为正
     * @return 字节数
     * @throws IllegalArgumentException 若尺寸不是正数，或乘积溢出
     */
    public int packedSize(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("图像尺寸必须为正: " + width + "x" + height);
        }
        long bytes = (long) width * (long) height * (long) bytesPerPixel;
        if (bytes > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("图像字节数溢出: " + width + "x" + height);
        }
        return (int) bytes;
    }
}
