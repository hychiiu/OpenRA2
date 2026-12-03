package org.openra2.sim.combat;

import java.util.Objects;
import org.openra2.core.api.ArmorRules;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WeaponRules;

/**
 * 使用规则表中的基础伤害与护甲万分比计算命中伤害。
 *
 * <p>计算公式为 {@code weapon.damage() * armor.damageFactorPerMyriad(weaponTypeId) /
 * 10_000}，向零取整。相同输入在任意平台上得到同一非负整数。
 */
public final class RulesDamageCalculator implements DamageCalculator {

    private final Rules rules;

    /**
     * 绑定一份只读规则表。
     *
     * @param rules 规则表，不得为 {@code null}
     * @throws NullPointerException 若 {@code rules} 为 {@code null}
     */
    public RulesDamageCalculator(Rules rules) {
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    @Override
    public int calculate(int weaponTypeId, int armorTypeId) {
        WeaponRules weapon = rules.weapon(weaponTypeId);
        ArmorRules armor = rules.armor(armorTypeId);
        long product = (long) weapon.damage() * (long) armor.damageFactorPerMyriad(weaponTypeId);
        return (int) (product / 10_000L);
    }
}
