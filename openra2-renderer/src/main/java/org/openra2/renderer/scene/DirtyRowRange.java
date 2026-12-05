package org.openra2.renderer.scene;

import java.util.Objects;

/**
 * 表示纹理中发生变动的连续水平行区间 {@code [startY, startY + height)}，用于增量上传 GPU 子区域。
 *
 * @param startY 起始行下标（像素或调色盘行），必须非负
 * @param height 行数，必须为正
 */
public record DirtyRowRange(int startY, int height) {

    /**
     * 校验脏行区间。
     *
     * @throws IllegalArgumentException 若起始行小于 0 或行数不是正数
     */
    public DirtyRowRange {
        if (startY < 0) {
            throw new IllegalArgumentException("脏行起始下标必须非负: " + startY);
        }
        if (height <= 0) {
            throw new IllegalArgumentException("脏行高度必须为正: " + height);
        }
    }

    /**
     * 返回区间的开区间上界 {@code startY + height}。
     *
     * @return 结束行下标，恒为正
     */
    public int endY() {
        return startY + height;
    }

    /**
     * 计算覆盖当前区间与另一区间的最小连续脏行区间。
     *
     * @param other 另一个区间，不得为 {@code null}
     * @return 合并后的连续脏行区间，永不为 {@code null}
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     */
    public DirtyRowRange union(DirtyRowRange other) {
        Objects.requireNonNull(other, "other");
        int min = Math.min(startY, other.startY);
        int max = Math.max(endY(), other.endY());
        return new DirtyRowRange(min, max - min);
    }
}
