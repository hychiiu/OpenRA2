package org.openra2.core.api;

import org.openra2.core.math.Fixed16;

/** 一种武器的只读规则。 */
public interface WeaponRules {

    /**
     * 返回本类型在规则表中的整数标识。
     *
     * @return 类型标识
     */
    int typeId();

    /**
     * 返回逻辑名称。
     *
     * @return 逻辑名称，永不为 {@code null} 或空白
     */
    String logicalId();

    /**
     * 返回基础伤害。
     *
     * @return 基础伤害，必须为非负
     */
    int damage();

    /**
     * 返回射程。
     *
     * @return 射程，永不为 {@code null}，且必须非负
     */
    Fixed16 range();

    /**
     * 返回两次攻击之间的逻辑帧间隔。
     *
     * @return 冷却逻辑帧数，必须为非负
     */
    int cooldownTicks();

    /**
     * 返回弹道飞行速度；即时命中武器可以返回 {@link Fixed16#ZERO}。
     *
     * @return 飞行速度，永不为 {@code null}，且必须非负
     */
    Fixed16 projectileSpeed();
}
