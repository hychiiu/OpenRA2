package org.openra2.core.api;

import org.openra2.core.math.Fixed16;

/**
 * 一种单位的只读规则。
 *
 * <p>标识与数值在规则加载完成后不再改变。本接口不包含渲染资源路径。
 */
public interface UnitRules {

    /**
     * 返回本类型在规则表中的整数标识。
     *
     * @return 类型标识
     */
    int typeId();

    /**
     * 返回逻辑名称，与资源文件路径无关。
     *
     * @return 逻辑名称，永不为 {@code null} 或空白
     */
    String logicalId();

    /**
     * 返回生命值上限。
     *
     * @return 生命值上限，必须为正
     */
    int maxHealth();

    /**
     * 返回护甲类型标识。
     *
     * @return 护甲类型标识
     */
    int armorTypeId();

    /**
     * 返回生产或放置花费。
     *
     * @return 花费，必须为非负
     */
    int cost();

    /**
     * 返回最大移动速度。
     *
     * @return 最大速度，永不为 {@code null}，且必须非负
     */
    Fixed16 maxSpeed();

    /**
     * 返回主武器类型标识；没有武器时为 {@link #NO_WEAPON}。
     *
     * @return 武器类型标识，或 {@link #NO_WEAPON}
     */
    int weaponTypeId();

    /**
     * 返回生产完成所需的逻辑帧数。
     *
     * @return 逻辑帧数，必须为正
     */
    int productionTicks();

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
     * 判断该类型是否为建筑。
     *
     * <p>建筑在生产完成后进入待放置队列，必须通过 {@code PLACE} 落成，不会在生产者附近自动出现。建筑不能移动。
     *
     * @return 若为建筑返回 {@code true}
     */
    boolean isStructure();

    /**
     * 返回该类型在存活时向所属玩家提供的电力。
     *
     * @return 供电量，必须为非负
     */
    int powerSupplied();

    /**
     * 返回该类型在存活时消耗的电力。
     *
     * @return 耗电量，必须为非负
     */
    int powerConsumed();

    /**
     * 返回单位或建筑的视野半径（单元格数）。
     *
     * @return 视野半径，恒为非负
     */
    default int sightRange() {
        return DEFAULT_SIGHT_RANGE;
    }

    /** 未显式声明视野半径时的默认值（单元格数）。 */
    int DEFAULT_SIGHT_RANGE = 6;

    /** 表示该单位没有主武器。 */
    int NO_WEAPON = -1;
}
