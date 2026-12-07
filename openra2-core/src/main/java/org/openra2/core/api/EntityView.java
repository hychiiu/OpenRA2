package org.openra2.core.api;

import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;

/**
 * 单个实体在快照中的只读状态。
 *
 * <p>位置与朝向使用定点与确定性角度。视觉插值不得写回这些字段，只允许发生在渲染层。
 */
public interface EntityView {

    /**
     * 返回实体标识。
     *
     * @return 实体标识
     */
    int id();

    /**
     * 返回所属玩家标识。
     *
     * @return 玩家标识，恒为非负
     */
    int ownerId();

    /**
     * 返回单位类型标识。
     *
     * @return 类型标识
     */
    int typeId();

    /**
     * 返回世界 X 坐标。
     *
     * @return X 坐标，永不为 {@code null}
     */
    Fixed16 x();

    /**
     * 返回世界 Y 坐标。
     *
     * @return Y 坐标，永不为 {@code null}
     */
    Fixed16 y();

    /**
     * 返回朝向。
     *
     * @return 朝向，永不为 {@code null}
     */
    Angle heading();

    /**
     * 返回当前生命值。
     *
     * @return 生命值，必须为非负且不超过类型上限
     */
    int health();

    /**
     * 返回生命值上限。
     *
     * @return 上限，必须为正
     */
    int maxHealth();

    /**
     * 判断该实体是否仍被视为存活。
     *
     * @return 若存活返回 {@code true}
     */
    boolean isAlive();

    /**
     * 返回当前占地矩形西北角的单元格 X。
     *
     * @return 单元格 X
     */
    int occupiedCellX();

    /**
     * 返回当前占地矩形西北角的单元格 Y。
     *
     * @return 单元格 Y
     */
    int occupiedCellY();

    /**
     * 返回占地宽度（单元格数）。
     *
     * @return 占地宽度，必须为正
     */
    int footprintWidth();

    /**
     * 返回占地高度（单元格数）。
     *
     * @return 占地高度，必须为正
     */
    int footprintHeight();

    /**
     * 当前实体是否正在移动中，用于渲染层在待机与行进动画之间切换。
     *
     * @return 若处于移动行进状态则返回 {@code true}
     */
    default boolean isMoving() {
        return false;
    }
}
