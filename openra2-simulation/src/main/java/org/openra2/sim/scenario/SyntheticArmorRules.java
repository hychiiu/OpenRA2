package org.openra2.sim.scenario;

import java.util.Objects;
import org.openra2.core.api.ArmorRules;

/**
 * 一条不可变的合成护甲规则。
 *
 * @param typeId 类型标识
 * @param logicalId 逻辑名称，不得为 {@code null} 或空白
 * @param damageFactorPerMyriad 相对武器伤害的万分比，必须为非负；10_000 表示原值
 */
public record SyntheticArmorRules(int typeId, String logicalId, int damageFactorPerMyriad)
        implements ArmorRules {

    /** 原值伤害对应的万分比。 */
    public static final int FULL_DAMAGE_PER_MYRIAD = 10_000;

    /**
     * 校验字段。
     *
     * @throws NullPointerException 若逻辑名称为 {@code null}
     * @throws IllegalArgumentException 若名称为空白或万分比为负
     */
    public SyntheticArmorRules {
        Objects.requireNonNull(logicalId, "logicalId");
        if (logicalId.isBlank()) {
            throw new IllegalArgumentException("护甲逻辑名称不能为空白");
        }
        if (damageFactorPerMyriad < 0) {
            throw new IllegalArgumentException("伤害万分比必须非负: " + damageFactorPerMyriad);
        }
    }

    /**
     * 构造原值伤害的护甲。
     *
     * @param typeId 类型标识
     * @param logicalId 逻辑名称，不得为 {@code null} 或空白
     * @return 护甲规则，永不为 {@code null}
     * @throws NullPointerException 若逻辑名称为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     */
    public static SyntheticArmorRules full(int typeId, String logicalId) {
        return new SyntheticArmorRules(typeId, logicalId, FULL_DAMAGE_PER_MYRIAD);
    }

    @Override
    public int typeId() {
        return typeId;
    }

    @Override
    public String logicalId() {
        return logicalId;
    }

    @Override
    public int damageFactorPerMyriad(int weaponTypeId) {
        return damageFactorPerMyriad;
    }
}
