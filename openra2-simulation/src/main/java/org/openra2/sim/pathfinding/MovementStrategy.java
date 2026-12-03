package org.openra2.sim.pathfinding;

import org.openra2.core.api.EntityView;
import org.openra2.core.math.Fixed16;

/**
 * 单位移动策略契约。
 *
 * <p>默认内容包应先实现格子占用与有限朝向。更丝滑的移动只能作为本接口的另一套完整实现出现，不得在默认策略里掺杂临时分支。
 */
public interface MovementStrategy {

    /**
     * 根据当前实体状态与既定路径，计算本逻辑帧应当到达的位置。
     *
     * @param entity 当前实体只读视图，不得为 {@code null}
     * @param path 既定路径，不得为 {@code null}
     * @return 本帧结束时应处的位置，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    MovementStep step(EntityView entity, Path path);

    /**
     * 一次移动步进的结果。
     *
     * @param x 新的世界 X 坐标，不得为 {@code null}
     * @param y 新的世界 Y 坐标，不得为 {@code null}
     * @param remaining 剩余路径，不得为 {@code null}
     */
    record MovementStep(Fixed16 x, Fixed16 y, Path remaining) {

        /**
         * 校验步进结果。
         *
         * @throws NullPointerException 若任一字段为 {@code null}
         */
        public MovementStep {
            java.util.Objects.requireNonNull(x, "x");
            java.util.Objects.requireNonNull(y, "y");
            java.util.Objects.requireNonNull(remaining, "remaining");
        }
    }
}
