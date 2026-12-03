package org.openra2.assets.fnt;

import java.util.Objects;

/** 一枚 FONT 第 2 版字形：每像素一字节，0 表示透明，其余值为覆盖或调色盘下标。 */
public final class FntGlyph {

    private final int code;
    private final int width;
    private final int height;
    private final int yOffset;
    private final byte[] pixels;

    /**
     * 构造字形并复制像素数组。
     *
     * @param code 字符编码，必须位于 {@code [0, 65535]}
     * @param width 像素宽度，必须非负
     * @param height 像素高度，必须非负
     * @param yOffset 在字框内的垂直起点，必须非负
     * @param pixels 行优先像素，长度为 {@code width * height}，不得为 {@code null}
     * @throws NullPointerException 若 {@code pixels} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸或编码不合法，或像素长度不匹配
     */
    public FntGlyph(int code, int width, int height, int yOffset, byte[] pixels) {
        Objects.requireNonNull(pixels, "pixels");
        if (code < 0 || code > 65535) {
            throw new IllegalArgumentException("字符编码必须位于 [0, 65535]: " + code);
        }
        if (width < 0 || height < 0 || yOffset < 0) {
            throw new IllegalArgumentException(
                    "字形尺寸必须非负: " + width + "x" + height + " y=" + yOffset);
        }
        if (pixels.length != width * height) {
            throw new IllegalArgumentException(
                    "像素长度应为 " + (width * height) + "，实际为 " + pixels.length);
        }
        this.code = code;
        this.width = width;
        this.height = height;
        this.yOffset = yOffset;
        this.pixels = pixels.clone();
    }

    /**
     * 返回字符编码。
     *
     * @return 编码
     */
    public int code() {
        return code;
    }

    /**
     * 返回像素宽度。
     *
     * @return 宽度，恒为非负
     */
    public int width() {
        return width;
    }

    /**
     * 返回像素高度。
     *
     * @return 高度，恒为非负
     */
    public int height() {
        return height;
    }

    /**
     * 返回字框内的垂直起点。
     *
     * @return 起点，恒为非负
     */
    public int yOffset() {
        return yOffset;
    }

    /**
     * 返回指定位置的像素值，范围 {@code [0, 255]}。
     *
     * @param x 列
     * @param y 行
     * @return 像素值
     * @throws IllegalArgumentException 若坐标越界
     */
    public int colorIndex(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            throw new IllegalArgumentException("字形坐标越界: " + x + "," + y);
        }
        return pixels[y * width + x] & 0xFF;
    }

    /**
     * 返回像素副本。
     *
     * @return 像素数组，永不为 {@code null}
     */
    public byte[] pixels() {
        return pixels.clone();
    }

    /**
     * 判断本字形是否有可见像素。
     *
     * @return 若宽或高为 0 则返回 {@code false}
     */
    public boolean blank() {
        return width == 0 || height == 0;
    }
}
