package org.openra2.mod.yr.ini;

import java.util.Objects;
import org.openra2.core.api.WeaponRules;
import org.openra2.core.math.Fixed16;

/**
 * 由 INI 规则导入的一种武器的只读规则。
 *
 * @param typeId 类型标识
 * @param logicalId 逻辑名称
 * @param damage 基础伤害
 * @param range 射程（单元格）
 * @param cooldownTicks 冷却逻辑帧
 * @param projectileSpeed 弹道每秒格数
 */
public record IniWeaponRules(
        int typeId,
        String logicalId,
        int damage,
        Fixed16 range,
        int cooldownTicks,
        Fixed16 projectileSpeed)
        implements WeaponRules {

    /**
     * 校验字段。
     *
     * @throws NullPointerException 若逻辑名、射程或弹道速度为 {@code null}
     * @throws IllegalArgumentException 若数值不满足 {@link WeaponRules} 的约束
     */
    public IniWeaponRules {
        Objects.requireNonNull(logicalId, "logicalId");
        Objects.requireNonNull(range, "range");
        Objects.requireNonNull(projectileSpeed, "projectileSpeed");
        if (logicalId.isBlank()) {
            throw new IllegalArgumentException("逻辑名称不能为空白");
        }
        if (damage < 0) {
            throw new IllegalArgumentException("伤害不能为负: " + damage);
        }
        if (range.raw() < 0) {
            throw new IllegalArgumentException("射程不能为负: " + range.raw());
        }
        if (cooldownTicks < 0) {
            throw new IllegalArgumentException("冷却不能为负: " + cooldownTicks);
        }
        if (projectileSpeed.raw() < 0) {
            throw new IllegalArgumentException("弹道速度不能为负: " + projectileSpeed.raw());
        }
    }
}
