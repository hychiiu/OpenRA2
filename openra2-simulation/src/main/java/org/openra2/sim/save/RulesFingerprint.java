package org.openra2.sim.save;

import java.util.Objects;
import org.openra2.core.api.ArmorRules;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WeaponRules;
import org.openra2.core.math.Checksum;

/** 为规则表计算确定性指纹，供存档校验规则是否与保存时一致。 */
public final class RulesFingerprint {

    private RulesFingerprint() {}

    /**
     * 计算规则表指纹。相同规则在任意平台上得到同一 64 位值。
     *
     * @param rules 规则表，不得为 {@code null}
     * @return 指纹
     * @throws NullPointerException 若 {@code rules} 为 {@code null}
     */
    public static long of(Rules rules) {
        Objects.requireNonNull(rules, "rules");
        Checksum checksum = new Checksum();
        int[] unitTypeIds = rules.unitTypeIds();
        checksum.updateInt(unitTypeIds.length);
        for (int i = 0; i < unitTypeIds.length; i++) {
            UnitRules unit = rules.unit(unitTypeIds[i]);
            checksum.updateInt(unit.typeId());
            updateString(checksum, unit.logicalId());
            checksum.updateInt(unit.maxHealth());
            checksum.updateInt(unit.armorTypeId());
            checksum.updateInt(unit.cost());
            checksum.updateFixed16(unit.maxSpeed());
            checksum.updateInt(unit.weaponTypeId());
            checksum.updateInt(unit.footprintWidth());
            checksum.updateInt(unit.footprintHeight());
            checksum.updateByte(unit.isStructure() ? 1 : 0);
            checksum.updateInt(unit.powerSupplied());
            checksum.updateInt(unit.powerConsumed());
            checksum.updateInt(unit.productionTicks());
            checksum.updateInt(unit.sightRange());
        }
        int[] weaponTypeIds = rules.weaponTypeIds();
        checksum.updateInt(weaponTypeIds.length);
        for (int i = 0; i < weaponTypeIds.length; i++) {
            WeaponRules weapon = rules.weapon(weaponTypeIds[i]);
            checksum.updateInt(weapon.typeId());
            updateString(checksum, weapon.logicalId());
            checksum.updateInt(weapon.damage());
            checksum.updateFixed16(weapon.range());
            checksum.updateInt(weapon.cooldownTicks());
            checksum.updateFixed16(weapon.projectileSpeed());
        }
        int[] armorTypeIds = rules.armorTypeIds();
        checksum.updateInt(armorTypeIds.length);
        for (int i = 0; i < armorTypeIds.length; i++) {
            ArmorRules armor = rules.armor(armorTypeIds[i]);
            checksum.updateInt(armor.typeId());
            updateString(checksum, armor.logicalId());
            for (int w = 0; w < weaponTypeIds.length; w++) {
                checksum.updateInt(weaponTypeIds[w]);
                checksum.updateInt(armor.damageFactorPerMyriad(weaponTypeIds[w]));
            }
        }
        return checksum.value();
    }

    /**
     * 把字符串按 UTF-16 代码单元写入校验和，以便名称参与指纹。
     *
     * @param checksum 累加器
     * @param value 字符串
     */
    private static void updateString(Checksum checksum, String value) {
        checksum.updateInt(value.length());
        for (int i = 0; i < value.length(); i++) {
            checksum.updateInt(value.charAt(i));
        }
    }
}
