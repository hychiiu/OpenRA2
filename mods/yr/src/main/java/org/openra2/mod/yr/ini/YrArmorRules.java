package org.openra2.mod.yr.ini;

import java.util.Objects;
import org.openra2.core.api.ArmorRules;

/**
 * 由原版 {@code Armor=} 名称导入的护甲。本节点按原值伤害（万分比 10_000）占位，不展开弹头对照表。
 *
 * @param typeId 类型标识
 * @param logicalId 逻辑名称
 */
public record YrArmorRules(int typeId, String logicalId) implements ArmorRules {

    /** 原值伤害的万分比。 */
    public static final int FULL_FACTOR = 10_000;

    /**
     * 校验字段。
     *
     * @throws NullPointerException 若逻辑名为 {@code null}
     * @throws IllegalArgumentException 若逻辑名为空白
     */
    public YrArmorRules {
        Objects.requireNonNull(logicalId, "logicalId");
        if (logicalId.isBlank()) {
            throw new IllegalArgumentException("逻辑名称不能为空白");
        }
    }

    @Override
    public int damageFactorPerMyriad(int weaponTypeId) {
        if (weaponTypeId < 0) {
            throw new IllegalArgumentException("武器类型未知: " + weaponTypeId);
        }
        return FULL_FACTOR;
    }
}
