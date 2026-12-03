package org.openra2.core.api;

import org.openra2.core.math.Fixed16;

/** 单个弹道在快照中的只读状态。 */
public interface ProjectileView {

    /**
     * 返回弹道标识。
     *
     * @return 弹道标识
     */
    int id();

    /**
     * 返回发射者所属玩家标识。
     *
     * @return 玩家标识，恒为非负
     */
    int ownerId();

    /**
     * 返回武器类型标识。
     *
     * @return 武器类型标识
     */
    int weaponTypeId();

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
     * 返回目标实体标识；对地弹道可以为 {@link #NO_TARGET}。
     *
     * @return 目标标识，或 {@link #NO_TARGET}
     */
    int targetId();

    /** 表示弹道没有实体目标。 */
    int NO_TARGET = -1;
}
