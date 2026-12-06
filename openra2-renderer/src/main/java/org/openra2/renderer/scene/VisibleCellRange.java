package org.openra2.renderer.scene;

import java.util.Objects;

/**
 * 视口可见单元格下标范围，支持普通矩形范围以及按等距菱形斜边逐行收窄的范围。
 *
 * <p>配合 {@code for (int y = minCellY(); y <= maxCellY(); y++)} 与 {@code for (int x = rowMinX(y); x
 * <= rowMaxX(y); x++)} 遍历时，可只访问落在扩展视口内的地形单元格。
 */
public final class VisibleCellRange {

    private static final VisibleCellRange EMPTY =
            new VisibleCellRange(true, 0, -1, 0, -1, false, 0.0f, 0.0f, 0.0f, 0.0f);

    private final boolean empty;
    private final int minCellX;
    private final int maxCellX;
    private final int minCellY;
    private final int maxCellY;
    private final boolean diamondClipped;
    private final float minXMinusY;
    private final float maxXMinusY;
    private final float minXPlusY;
    private final float maxXPlusY;

    /**
     * 构造不可变单元格范围。
     *
     * @param empty 是否为空范围
     * @param minCellX 外包矩形最小 X
     * @param maxCellX 外包矩形最大 X
     * @param minCellY 外包矩形最小 Y
     * @param maxCellY 外包矩形最大 Y
     * @param diamondClipped 是否启用菱形斜边逐行裁剪
     * @param minXMinusY 最小 {@code x - y} 边界
     * @param maxXMinusY 最大 {@code x - y} 边界
     * @param minXPlusY 最小 {@code x + y} 边界
     * @param maxXPlusY 最大 {@code x + y} 边界
     */
    private VisibleCellRange(
            boolean empty,
            int minCellX,
            int maxCellX,
            int minCellY,
            int maxCellY,
            boolean diamondClipped,
            float minXMinusY,
            float maxXMinusY,
            float minXPlusY,
            float maxXPlusY) {
        this.empty = empty;
        this.minCellX = minCellX;
        this.maxCellX = maxCellX;
        this.minCellY = minCellY;
        this.maxCellY = maxCellY;
        this.diamondClipped = diamondClipped;
        this.minXMinusY = minXMinusY;
        this.maxXMinusY = maxXMinusY;
        this.minXPlusY = minXPlusY;
        this.maxXPlusY = maxXPlusY;
    }

    /**
     * 返回不包含任何单元格的空范围。
     *
     * @return 空范围，永不为 {@code null}
     */
    public static VisibleCellRange empty() {
        return EMPTY;
    }

    /**
     * 构造普通轴对齐矩形单元格范围；若上下界倒置则返回空范围。
     *
     * @param minCellX 最小单元格 X（含）
     * @param maxCellX 最大单元格 X（含）
     * @param minCellY 最小单元格 Y（含）
     * @param maxCellY 最大单元格 Y（含）
     * @return 单元格范围，永不为 {@code null}
     */
    public static VisibleCellRange rectangle(
            int minCellX, int maxCellX, int minCellY, int maxCellY) {
        if (minCellX > maxCellX || minCellY > maxCellY) {
            return EMPTY;
        }
        return new VisibleCellRange(
                false, minCellX, maxCellX, minCellY, maxCellY, false, 0.0f, 0.0f, 0.0f, 0.0f);
    }

    /**
     * 构造在给定外包矩形内、按四条等距对角线逐行裁剪的单元格范围；若没有任何有效格则返回空范围。
     *
     * @param minCellX 外包矩形最小 X（含）
     * @param maxCellX 外包矩形最大 X（含）
     * @param minCellY 外包矩形最小 Y（含）
     * @param maxCellY 外包矩形最大 Y（含）
     * @param minXMinusY 最小 {@code x - y} 边界
     * @param maxXMinusY 最大 {@code x - y} 边界
     * @param minXPlusY 最小 {@code x + y} 边界
     * @param maxXPlusY 最大 {@code x + y} 边界
     * @return 逐行菱形裁剪后的单元格范围，永不为 {@code null}
     */
    public static VisibleCellRange diamondClipped(
            int minCellX,
            int maxCellX,
            int minCellY,
            int maxCellY,
            float minXMinusY,
            float maxXMinusY,
            float minXPlusY,
            float maxXPlusY) {
        if (minCellX > maxCellX || minCellY > maxCellY) {
            return EMPTY;
        }
        VisibleCellRange candidate =
                new VisibleCellRange(
                        false,
                        minCellX,
                        maxCellX,
                        minCellY,
                        maxCellY,
                        true,
                        minXMinusY,
                        maxXMinusY,
                        minXPlusY,
                        maxXPlusY);
        for (int y = minCellY; y <= maxCellY; y++) {
            if (candidate.rowMinX(y) <= candidate.rowMaxX(y)) {
                return candidate;
            }
        }
        return EMPTY;
    }

    /**
     * 判断范围是否为空。
     *
     * @return 若不含任何单元格返回 {@code true}
     */
    public boolean isEmpty() {
        return empty;
    }

    /**
     * 返回外包矩形最小单元格 X（含）；为空时返回 0。
     *
     * @return 最小 X
     */
    public int minCellX() {
        return minCellX;
    }

    /**
     * 返回外包矩形最大单元格 X（含）；为空时返回 -1。
     *
     * @return 最大 X
     */
    public int maxCellX() {
        return maxCellX;
    }

    /**
     * 返回外包矩形最小单元格 Y（含）；为空时返回 0。
     *
     * @return 最小 Y
     */
    public int minCellY() {
        return minCellY;
    }

    /**
     * 返回外包矩形最大单元格 Y（含）；为空时返回 -1。
     *
     * @return 最大 Y
     */
    public int maxCellY() {
        return maxCellY;
    }

    /**
     * 返回指定行经过斜边收窄后的起始单元格 X（含）；当范围为空或该行无有效格时返回值大于 {@link #rowMaxX(int)}。
     *
     * @param cellY 行下标
     * @return 该行起始单元格 X
     */
    public int rowMinX(int cellY) {
        if (empty || cellY < minCellY || cellY > maxCellY) {
            return 1;
        }
        if (!diamondClipped) {
            return minCellX;
        }
        return Math.max(
                minCellX, (int) Math.floor(Math.max(minXMinusY + cellY, minXPlusY - cellY)));
    }

    /**
     * 返回指定行经过斜边收窄后的结束单元格 X（含）；当范围为空或该行无有效格时返回值小于 {@link #rowMinX(int)}。
     *
     * @param cellY 行下标
     * @return 该行结束单元格 X
     */
    public int rowMaxX(int cellY) {
        if (empty || cellY < minCellY || cellY > maxCellY) {
            return 0;
        }
        if (!diamondClipped) {
            return maxCellX;
        }
        return Math.min(maxCellX, (int) Math.ceil(Math.min(maxXMinusY + cellY, maxXPlusY - cellY)));
    }

    /**
     * 判断指定单元格是否落在本范围内。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 若可见返回 {@code true}
     */
    public boolean contains(int cellX, int cellY) {
        return !empty
                && cellY >= minCellY
                && cellY <= maxCellY
                && cellX >= rowMinX(cellY)
                && cellX <= rowMaxX(cellY);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof VisibleCellRange other)) {
            return false;
        }
        return empty == other.empty
                && minCellX == other.minCellX
                && maxCellX == other.maxCellX
                && minCellY == other.minCellY
                && maxCellY == other.maxCellY
                && diamondClipped == other.diamondClipped
                && Float.compare(minXMinusY, other.minXMinusY) == 0
                && Float.compare(maxXMinusY, other.maxXMinusY) == 0
                && Float.compare(minXPlusY, other.minXPlusY) == 0
                && Float.compare(maxXPlusY, other.maxXPlusY) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                empty,
                minCellX,
                maxCellX,
                minCellY,
                maxCellY,
                diamondClipped,
                minXMinusY,
                maxXMinusY,
                minXPlusY,
                maxXPlusY);
    }
}
