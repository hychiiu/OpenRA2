package org.openra2.sim.pathfinding;

import java.util.Objects;

/**
 * 一次寻路查询。
 *
 * @param origin 起点，不得为 {@code null}
 * @param destination 终点，不得为 {@code null}
 * @param unitTypeId 发起寻路的单位类型标识
 */
public record PathQuery(CellRef origin, CellRef destination, int unitTypeId) {

    /**
     * 校验查询字段。
     *
     * @throws NullPointerException 若起点或终点为 {@code null}
     */
    public PathQuery {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");
    }
}
