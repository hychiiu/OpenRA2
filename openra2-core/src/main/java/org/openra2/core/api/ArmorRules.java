package org.openra2.core.api;

/**
 * 一种护甲的只读规则。
 *
 * <p>对某一武器的伤害系数以万分比表示（10_000 表示 100%），以避免在模拟中引入浮点。
 */
public interface ArmorRules {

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
     * 返回该护甲相对指定武器的伤害万分比。
     *
     * @param weaponTypeId 武器类型标识
     * @return 万分比，必须为非负；10_000 表示原值伤害
     * @throws IllegalArgumentException 若武器类型未知且本规则集不提供默认值
     */
    int damageFactorPerMyriad(int weaponTypeId);
}
