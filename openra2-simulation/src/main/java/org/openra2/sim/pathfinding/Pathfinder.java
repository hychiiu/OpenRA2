package org.openra2.sim.pathfinding;

import java.util.Optional;

/**
 * 寻路器契约。
 *
 * <p>相同查询在同一世界状态下必须返回相同路径。不可达时返回空，而不是一条不完整的路径。
 */
public interface Pathfinder {

    /**
     * 寻找从起点到终点的路径。
     *
     * @param query 查询，不得为 {@code null}
     * @return 完整路径；不可达时为空
     * @throws NullPointerException 若 {@code query} 为 {@code null}
     * @throws IllegalArgumentException 若查询中的单元格越界或单位类型未知
     */
    Optional<Path> findPath(PathQuery query);
}
