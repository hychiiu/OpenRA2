package org.openra2.sim.scenario;

import java.util.Objects;
import org.openra2.core.api.WeaponRules;
import org.openra2.core.math.Fixed16;

/**
 * 一条不可变的合成武器规则。
 *
 * @param typeId 类型标识
 * @param logicalId 逻辑名称，不得为 {@code null} 或空白
 * @param damage 基础伤害，必须为非负
 * @param range 射程，不得为 {@code null}，且必须非负
 * @param cooldownTicks 冷却逻辑帧数，必须为非负
 * @param projectileSpeed 弹道速度，不得为 {@code null}，且必须非负；{@link Fixed16#ZERO} 表示即时命中
 */
public record SyntheticWeaponRules(
        int typeId,
        String logicalId,
        int damage,
        Fixed16 range,
        int cooldownTicks,
        Fixed16 projectileSpeed)
        implements WeaponRules {

    /**
     * 校验规则字段。
     *
     * @throws NullPointerException 若名称、射程或弹道速度为 {@code null}
     * @throws IllegalArgumentException 若名称空白，或数值约束被打破
     */
    public SyntheticWeaponRules {
        Objects.requireNonNull(logicalId, "logicalId");
        Objects.requireNonNull(range, "range");
        Objects.requireNonNull(projectileSpeed, "projectileSpeed");
        if (logicalId.isBlank()) {
            throw new IllegalArgumentException("武器逻辑名称不能为空白");
        }
        if (damage < 0) {
            throw new IllegalArgumentException("基础伤害必须非负: " + damage);
        }
        if (range.isNegative()) {
            throw new IllegalArgumentException("射程必须非负: " + range);
        }
        if (cooldownTicks < 0) {
            throw new IllegalArgumentException("冷却帧数必须非负: " + cooldownTicks);
        }
        if (projectileSpeed.isNegative()) {
            throw new IllegalArgumentException("弹道速度必须非负: " + projectileSpeed);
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
    public int damage() {
        return damage;
    }

    @Override
    public Fixed16 range() {
        return range;
    }

    @Override
    public int cooldownTicks() {
        return cooldownTicks;
    }

    @Override
    public Fixed16 projectileSpeed() {
        return projectileSpeed;
    }
}
