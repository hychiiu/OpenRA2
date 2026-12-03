package org.openra2.sim.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.openra2.sim.scenario.SyntheticRules;

final class RulesDamageCalculatorTest {

    @Test
    void appliesFullDamageAgainstDefaultArmor() {
        RulesDamageCalculator calculator = new RulesDamageCalculator(SyntheticRules.combat());
        assertEquals(
                SyntheticRules.RIFLE_DAMAGE,
                calculator.calculate(
                        SyntheticRules.RIFLE_WEAPON_TYPE_ID, SyntheticRules.ARMOR_TYPE_ID));
    }

    @Test
    void appliesHalfDamageAgainstLightArmorTowardZero() {
        RulesDamageCalculator calculator = new RulesDamageCalculator(SyntheticRules.combat());
        assertEquals(
                SyntheticRules.RIFLE_DAMAGE / 2,
                calculator.calculate(
                        SyntheticRules.RIFLE_WEAPON_TYPE_ID, SyntheticRules.LIGHT_ARMOR_TYPE_ID));
    }
}
