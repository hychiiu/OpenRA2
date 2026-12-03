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

    /** 表示该单位没有主武器。 */
    int NO_WEAPON = -1;
}
