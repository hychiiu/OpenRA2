package org.openra2.sim.pathfinding;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 一条已经确定的单元格路径。
 *
 * <p>单元格顺序从起点的下一格到终点（若起点与终点相同，则路径为空）。本类型是不可变的。
 *
 * @param cells 单元格列表，不得为 {@code null}，元素不得为 {@code null}
 */
public record Path(List<CellRef> cells) {

    /**
     * 复制并固化路径单元格。
     *
     * @throws NullPointerException 若列表或其元素为 {@code null}
     */
    public Path {
        Objects.requireNonNull(cells, "cells");
        List<CellRef> copy = new ArrayList<>(cells.size());
        for (CellRef cell : cells) {
            copy.add(Objects.requireNonNull(cell, "cell"));
        }
        cells = Collections.unmodifiableList(copy);
    }

    /**
     * 构造一条空路径，表示起点即终点或无需移动。
     *
     * @return 空路径，永不为 {@code null}
     */
    public static Path empty() {
        return new Path(List.of());
    }

    /**
     * 返回路径长度（单元格数）。
     *
     * @return 单元格数，恒为非负
     */
    public int length() {
        return cells.size();
    }

    /**
     * 判断路径是否不含任何单元格。
     *
     * @return 若为空返回 {@code true}
     */
    public boolean isEmpty() {
        return cells.isEmpty();
    }
}
