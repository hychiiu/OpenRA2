package org.openra2.renderer.scene;

import java.util.Arrays;
import java.util.Objects;
import org.openra2.core.math.Checksums;

/**
 * 一块紧密排列的 ARGB 画布，原点在左上，X 向右，Y 向下。
 *
 * <p>像素以 {@code 0xAARRGGBB} 存储。本类型是渲染输出，不属于模拟状态。
 */
public final class ArgbImage {

    private final int width;
    private final int height;
    private final int[] pixels;

    /**
     * 用指定尺寸和填充色构造画布。
     *
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param fillArgb 填充色
     * @throws IllegalArgumentException 若尺寸不是正数
     */
    public ArgbImage(int width, int height, int fillArgb) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("画布尺寸必须为正: " + width + "x" + height);
        }
        this.width = width;
        this.height = height;
        this.pixels = new int[width * height];
        Arrays.fill(this.pixels, fillArgb);
    }

    /**
     * 用已有像素构造画布，会复制数组。
     *
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param pixels 长度为 {@code width * height} 的 ARGB 数组，不得为 {@code null}
     * @throws NullPointerException 若 {@code pixels} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数或长度不匹配
     */
    public ArgbImage(int width, int height, int[] pixels) {
        Objects.requireNonNull(pixels, "pixels");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("画布尺寸必须为正: " + width + "x" + height);
        }
        if (pixels.length != width * height) {
            throw new IllegalArgumentException(
                    "像素长度应为 " + (width * height) + "，实际为 " + pixels.length);
        }
        this.width = width;
        this.height = height;
        this.pixels = pixels.clone();
    }

    /**
     * 从紧密排列的 R、G、B、A 字节构造画布。
     *
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param rgba 长度为 {@code width * height * 4} 的字节，不得为 {@code null}
     * @return 画布，永不为 {@code null}
     * @throws NullPointerException 若 {@code rgba} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸或长度不合法
     */
    public static ArgbImage fromRgba(int width, int height, byte[] rgba) {
        Objects.requireNonNull(rgba, "rgba");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("画布尺寸必须为正: " + width + "x" + height);
        }
        int expected = width * height * 4;
        if (rgba.length != expected) {
            throw new IllegalArgumentException("RGBA 长度应为 " + expected + "，实际为 " + rgba.length);
        }
        int[] pixels = new int[width * height];
        for (int i = 0; i < pixels.length; i++) {
            int base = i * 4;
            int red = rgba[base] & 0xFF;
            int green = rgba[base + 1] & 0xFF;
            int blue = rgba[base + 2] & 0xFF;
            int alpha = rgba[base + 3] & 0xFF;
            pixels[i] = (alpha << 24) | (red << 16) | (green << 8) | blue;
        }
        return new ArgbImage(width, height, pixels);
    }

    /**
     * 返回宽度。
     *
     * @return 宽度
     */
    public int width() {
        return width;
    }

    /**
     * 返回高度。
     *
     * @return 高度
     */
    public int height() {
        return height;
    }

    /**
     * 读取一个像素。
     *
     * @param x 像素 X
     * @param y 像素 Y
     * @return ARGB 颜色
     * @throws IllegalArgumentException 若坐标越界
     */
    public int pixel(int x, int y) {
        check(x, y);
        return pixels[y * width + x];
    }

    /**
     * 写入一个像素。
     *
     * @param x 像素 X
     * @param y 像素 Y
     * @param argb ARGB 颜色
     * @throws IllegalArgumentException 若坐标越界
     */
    public void setPixel(int x, int y, int argb) {
        check(x, y);
        pixels[y * width + x] = argb;
    }

    /**
     * 若坐标位于画布内则写入像素，否则忽略。
     *
     * @param x 像素 X
     * @param y 像素 Y
     * @param argb ARGB 颜色；当 alpha 为 0 时不会覆盖
     */
    public void setPixelIfVisible(int x, int y, int argb) {
        if ((argb >>> 24) == 0) {
            return;
        }
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return;
        }
        pixels[y * width + x] = argb;
    }

    /**
     * 若坐标位于画布内，把该像素的红、绿、蓝各整除 2，透明度不变。对齐官方阴影叠画 {@code destRGB /= 2}。
     *
     * @param x 像素 X
     * @param y 像素 Y
     */
    public void darkenPixelByHalfIfVisible(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return;
        }
        int argb = pixels[y * width + x];
        int red = ((argb >>> 16) & 0xFF) / 2;
        int green = ((argb >>> 8) & 0xFF) / 2;
        int blue = (argb & 0xFF) / 2;
        pixels[y * width + x] = (argb & 0xFF000000) | (red << 16) | (green << 8) | blue;
    }

    /**
     * 若坐标位于画布内，把给定源颜色按 {@code opacity} 乘数累加到目标像素上（saturating add），透明度保持不变。
     *
     * @param x 像素 X
     * @param y 像素 Y
     * @param red 源红色 {@code [0, 255]}
     * @param green 源绿色 {@code [0, 255]}
     * @param blue 源蓝色 {@code [0, 255]}
     * @param opacity 强度乘数 {@code [0, 1]}
     */
    public void addPixelIfVisible(int x, int y, int red, int green, int blue, float opacity) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return;
        }
        int dst = pixels[y * width + x];
        int dr = (dst >>> 16) & 0xFF;
        int dg = (dst >>> 8) & 0xFF;
        int db = dst & 0xFF;
        int r = Math.min(255, dr + Math.round((red & 0xFF) * opacity));
        int g = Math.min(255, dg + Math.round((green & 0xFF) * opacity));
        int b = Math.min(255, db + Math.round((blue & 0xFF) * opacity));
        pixels[y * width + x] = (dst & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /**
     * 若坐标位于画布内，按 {@code src * opacity + dst * (1 - opacity)} 对目标像素做半透明 Alpha 混合，透明度保持不变。
     *
     * @param x 像素 X
     * @param y 像素 Y
     * @param red 源红色 {@code [0, 255]}
     * @param green 源绿色 {@code [0, 255]}
     * @param blue 源蓝色 {@code [0, 255]}
     * @param opacity 不透明度 {@code [0, 1]}
     */
    public void blendPixelAlphaIfVisible(
            int x, int y, int red, int green, int blue, float opacity) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return;
        }
        int dst = pixels[y * width + x];
        int dr = (dst >>> 16) & 0xFF;
        int dg = (dst >>> 8) & 0xFF;
        int db = dst & 0xFF;
        float inv = 1.0f - opacity;
        int r = clampByte(Math.round((red & 0xFF) * opacity + dr * inv));
        int g = clampByte(Math.round((green & 0xFF) * opacity + dg * inv));
        int b = clampByte(Math.round((blue & 0xFF) * opacity + db * inv));
        pixels[y * width + x] = (dst & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /**
     * 若坐标位于画布内，把目标像素的红、绿、蓝分量按 {@code factor} 调制并截断到 {@code [0, 255]}，对应 {@code AlphaImage} 聚光照明与压暗。
     *
     * @param x 像素 X
     * @param y 像素 Y
     * @param factor 亮度倍率（1.0 不变，小于 1 变暗，大于 1 变亮）
     */
    public void modulatePixelIfVisible(int x, int y, float factor) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return;
        }
        int dst = pixels[y * width + x];
        int dr = (dst >>> 16) & 0xFF;
        int dg = (dst >>> 8) & 0xFF;
        int db = dst & 0xFF;
        int r = clampByte(Math.round(dr * factor));
        int g = clampByte(Math.round(dg * factor));
        int b = clampByte(Math.round(db * factor));
        pixels[y * width + x] = (dst & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /**
     * 返回像素数组的防御性副本。
     *
     * @return 副本，永不为 {@code null}
     */
    public int[] pixelsCopy() {
        return pixels.clone();
    }

    /**
     * 用 FNV-1a 64 计算全部像素的稳定校验和，便于对比软件与 GPU 结果。
     *
     * @return 校验和
     */
    public long checksum() {
        long current = Checksums.empty();
        current = Checksums.updateInt(current, width);
        current = Checksums.updateInt(current, height);
        for (int pixel : pixels) {
            current = Checksums.updateInt(current, pixel);
        }
        return current;
    }

    /**
     * 把整数截断到 {@code [0, 255]}。
     *
     * @param value 原值
     * @return 截断后的字节值
     */
    private static int clampByte(int value) {
        if (value <= 0) {
            return 0;
        }
        if (value >= 255) {
            return 255;
        }
        return value;
    }

    /**
     * 校验坐标。
     *
     * @param x X
     * @param y Y
     */
    private void check(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IllegalArgumentException(
                    "像素坐标越界: " + x + "," + y + " 于 " + width + "x" + height);
        }
    }
}
