package org.openra2.assets.tmp;

import org.openra2.assets.AssetFormatException;

/**
 * TS/RA2 等距地形块的菱形像素布局。
 *
 * <p>图块在文件中只存放菱形内部的像素，总长度为 {@code width * height / 2}。以 60×30 的 RA2 单元格为例，各行宽度为
 * 4、8、…、60、56、…、4，最后一行没有像素。展开到矩形画布时，菱形外的位置填充 0。
 */
public final class IsoDiamondLayout {

    /** 禁止实例化。 */
    private IsoDiamondLayout() {}

    /**
     * 返回菱形打包后的像素个数。
     *
     * @param width 矩形宽度，必须为正偶数，且等于 {@code height * 2}
     * @param height 矩形高度，必须为正偶数
     * @return 打包长度
     * @throws IllegalArgumentException 若尺寸不满足等距约定
     */
    public static int packedLength(int width, int height) {
        checkDimensions(width, height);
        return (width * height) / 2;
    }

    /**
     * 返回指定行在菱形中的像素个数。
     *
     * @param row 行下标，必须位于 {@code [0, height)}
     * @param width 矩形宽度
     * @param height 矩形高度
     * @return 该行的像素个数，可能为 0
     * @throws IllegalArgumentException 若尺寸不合法或行下标越界
     */
    public static int rowWidth(int row, int width, int height) {
        checkDimensions(width, height);
        if (row < 0 || row >= height) {
            throw new IllegalArgumentException("行下标越界: " + row + ", height=" + height);
        }
        int half = height / 2;
        if (row < half) {
            return 4 * (row + 1);
        }
        int descending = height - 1 - row;
        if (descending <= 0) {
            return 0;
        }
        return 4 * descending;
    }

    /**
     * 返回指定行菱形像素在矩形画布中的起始 X。
     *
     * @param row 行下标，必须位于 {@code [0, height)}
     * @param width 矩形宽度
     * @param height 矩形高度
     * @return 起始 X；若该行没有像素则返回 {@code width / 2}
     * @throws IllegalArgumentException 若尺寸不合法或行下标越界
     */
    public static int rowStartX(int row, int width, int height) {
        int span = rowWidth(row, width, height);
        return (width - span) / 2;
    }

    /**
     * 把矩形画布内的像素坐标 {@code (x, y)} 映射为菱形打包数组中的下标；若坐标落在菱形外则返回 {@code -1}。
     *
     * @param x 像素 X，必须位于 {@code [0, width)}
     * @param y 像素 Y，必须位于 {@code [0, height)}
     * @param width 矩形宽度
     * @param height 矩形高度
     * @return 打包下标；菱形外返回 {@code -1}
     * @throws IllegalArgumentException 若尺寸不合法或坐标越界
     */
    public static int packedIndex(int x, int y, int width, int height) {
        checkDimensions(width, height);
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IllegalArgumentException(
                    "像素坐标越界: x=" + x + ", y=" + y + ", size=" + width + "x" + height);
        }
        int span = rowWidth(y, width, height);
        int startX = (width - span) / 2;
        if (span == 0 || x < startX || x >= startX + span) {
            return -1;
        }
        int half = height / 2;
        int rowOffset =
                y < half
                        ? 2 * y * (y + 1)
                        : 2 * half * (half + 1) + 2 * (y - half) * (2 * half - 1 - (y - half));
        return rowOffset + (x - startX);
    }

    /**
     * 把菱形打包数据展开到矩形画布，菱形外的位置写 0。
     *
     * @param packed 打包像素，不得为 {@code null}
     * @param width 矩形宽度
     * @param height 矩形高度
     * @return 长度为 {@code width * height} 的矩形像素，永不为 {@code null}
     * @throws NullPointerException 若 {@code packed} 为 {@code null}
     * @throws AssetFormatException 若打包长度与尺寸不匹配
     * @throws IllegalArgumentException 若尺寸不合法
     */
    public static byte[] unpack(byte[] packed, int width, int height) {
        if (packed == null) {
            throw new NullPointerException("packed");
        }
        int expected = packedLength(width, height);
        if (packed.length != expected) {
            throw new AssetFormatException(
                    "菱形像素长度应为 "
                            + expected
                            + "，实际为 "
                            + packed.length
                            + "（"
                            + width
                            + "x"
                            + height
                            + "）");
        }
        byte[] rectangle = new byte[width * height];
        int cursor = 0;
        for (int row = 0; row < height; row++) {
            int span = rowWidth(row, width, height);
            int startX = rowStartX(row, width, height);
            if (span > 0) {
                System.arraycopy(packed, cursor, rectangle, row * width + startX, span);
                cursor += span;
            }
        }
        return rectangle;
    }

    /**
     * 把矩形画布中的菱形区域重新打包。
     *
     * @param rectangle 矩形像素，不得为 {@code null}
     * @param width 矩形宽度
     * @param height 矩形高度
     * @return 打包像素，永不为 {@code null}
     * @throws NullPointerException 若 {@code rectangle} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸不合法或数组长度不匹配
     */
    public static byte[] pack(byte[] rectangle, int width, int height) {
        if (rectangle == null) {
            throw new NullPointerException("rectangle");
        }
        checkDimensions(width, height);
        if (rectangle.length != width * height) {
            throw new IllegalArgumentException(
                    "矩形像素长度应为 " + (width * height) + "，实际为 " + rectangle.length);
        }
        byte[] packed = new byte[packedLength(width, height)];
        int cursor = 0;
        for (int row = 0; row < height; row++) {
            int span = rowWidth(row, width, height);
            int startX = rowStartX(row, width, height);
            if (span > 0) {
                System.arraycopy(rectangle, row * width + startX, packed, cursor, span);
                cursor += span;
            }
        }
        return packed;
    }

    /**
     * 校验宽高等于标准等距约定：均为正偶数，且宽度为高度的两倍。
     *
     * @param width 宽度
     * @param height 高度
     */
    private static void checkDimensions(int width, int height) {
        if (width <= 0
                || height <= 0
                || (width & 1) != 0
                || (height & 1) != 0
                || width != height * 2) {
            throw new IllegalArgumentException(
                    "等距图块尺寸必须是正偶数且宽度为高度的两倍，例如 60x30 或 48x24，实际为 " + width + "x" + height);
        }
    }
}
