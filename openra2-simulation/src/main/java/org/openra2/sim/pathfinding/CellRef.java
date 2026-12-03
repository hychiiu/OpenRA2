package org.openra2.sim.pathfinding;

/**
 * 地图上的单元格坐标。
 *
 * <p>本类型是不可变的，比较与排序按先 X 后 Y 的字典序进行，保证确定性。
 *
 * @param x 单元格 X 坐标
 * @param y 单元格 Y 坐标
 */
public record CellRef(int x, int y) implements Comparable<CellRef> {

    /**
     * 按先 X 后 Y 的字典序比较两个单元格。
     *
     * @param other 另一个单元格，不得为 {@code null}
     * @return 负、零或正，含义与 {@link Integer#compare(int, int)} 相同
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     */
    @Override
    public int compareTo(CellRef other) {
        int compareX = Integer.compare(x, other.x);
        if (compareX != 0) {
            return compareX;
        }
        return Integer.compare(y, other.y);
    }
}
