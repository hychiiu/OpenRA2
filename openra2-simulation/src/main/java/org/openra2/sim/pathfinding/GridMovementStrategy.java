package org.openra2.sim.pathfinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.EntityView;
import org.openra2.core.math.Fixed16;

/**
 * 沿着既定格子路径做切比雪夫定点跟随的移动策略。
 *
 * <p>每帧最多向路径中的下一格走近 {@code speedPerTick}。到达该格后，剩余路径去掉这一格；未到达时路径保持不变。占格的预定与释放不在本策略内，由模拟状态负责。
 */
public final class GridMovementStrategy implements MovementStrategy {

    private final Fixed16 speedPerTick;

    /**
     * 用每一逻辑帧的位移上限构造策略。
     *
     * @param speedPerTick 每帧最大位移，不得为 {@code null}，且必须非负
     * @throws NullPointerException 若 {@code speedPerTick} 为 {@code null}
     * @throws IllegalArgumentException 若步长为负
     */
    public GridMovementStrategy(Fixed16 speedPerTick) {
        this.speedPerTick = Objects.requireNonNull(speedPerTick, "speedPerTick");
        if (speedPerTick.isNegative()) {
            throw new IllegalArgumentException("每帧位移必须非负: " + speedPerTick);
        }
    }

    @Override
    public MovementStep step(EntityView entity, Path path) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(path, "path");
        if (path.isEmpty()) {
            return new MovementStep(entity.x(), entity.y(), path);
        }
        CellRef waypoint = path.cells().get(0);
        Fixed16 destX = Fixed16.fromInt(waypoint.x());
        Fixed16 destY = Fixed16.fromInt(waypoint.y());
        Fixed16 nextX = MovementMath.approach(entity.x(), destX, speedPerTick);
        Fixed16 nextY = MovementMath.approach(entity.y(), destY, speedPerTick);
        if (nextX.equals(destX) && nextY.equals(destY)) {
            List<CellRef> remaining = new ArrayList<>(path.cells());
            remaining.remove(0);
            return new MovementStep(nextX, nextY, new Path(remaining));
        }
        return new MovementStep(nextX, nextY, path);
    }
}
