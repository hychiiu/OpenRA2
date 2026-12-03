package org.openra2.sim.scenario;

import java.util.Objects;
import org.openra2.core.api.ArmorRules;

/**
 * 本节点的占位护甲规则。
 *
 * <p>本节点不结算伤害，但单位规则需要一个护甲标识。对任意武器都返回万分比 10_000，表示原值伤害；因为规则表里没有武器，该系数在本节点不会被读取。
 *
 * @param typeId 类型标识
 * @param logicalId 逻辑名称，不得为 {@code null} 或空白
 */
public record SyntheticArmorRules(int typeId, String logicalId) implements ArmorRules {

    /** 原值伤害对应的万分比。 */
    public static final int FULL_DAMAGE_PER_MYRIAD = 10_000;

    /**
     * 校验名称。
     *
     * @throws NullPointerException 若逻辑名称为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     */
    public SyntheticArmorRules {
        Objects.requireNonNull(logicalId, "logicalId");
        if (logicalId.isBlank()) {
            throw new IllegalArgumentException("护甲逻辑名称不能为空白");
        }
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
        return FULL_DAMAGE_PER_MYRIAD;
    }
}
