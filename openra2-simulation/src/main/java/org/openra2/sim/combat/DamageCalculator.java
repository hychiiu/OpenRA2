package org.openra2.sim.combat;

/**
 * 伤害结算契约。
 *
 * <p>计算必须是纯函数且确定：相同武器、护甲与上下文必须得到相同整数伤害。
 */
public interface DamageCalculator {

    /**
     * 计算一次命中应结算的伤害。
     *
     * @param weaponTypeId 武器类型标识
     * @param armorTypeId 目标护甲类型标识
     * @return 非负整数伤害
     * @throws IllegalArgumentException 若武器或护甲类型未知
     */
    int calculate(int weaponTypeId, int armorTypeId);
}
