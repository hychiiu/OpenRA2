package org.openra2.mod.yr.ini;

import java.util.Objects;
import org.openra2.core.api.UnitRules;
import org.openra2.core.math.Fixed16;

/**
 * 由 INI 规则导入的一种单位或建筑的只读规则。
 *
 * @param typeId 类型标识
 * @param logicalId 逻辑名称
 * @param maxHealth 生命值上限
 * @param armorTypeId 护甲类型标识
 * @param cost 造价
 * @param maxSpeed 每秒格数
 * @param weaponTypeId 主武器标识，或 {@link UnitRules#NO_WEAPON}
 * @param footprintWidth 占地宽度
 * @param footprintHeight 占地高度
 * @param productionTicks 生产逻辑帧
 * @param isStructure 是否为建筑
 * @param powerSupplied 供电量
 * @param powerConsumed 耗电量
 * @param sightRange 视野半径（单元格数）
 */
public record IniUnitRules(
        int typeId,
        String logicalId,
        int maxHealth,
        int armorTypeId,
        int cost,
        Fixed16 maxSpeed,
        int weaponTypeId,
        int footprintWidth,
        int footprintHeight,
        int productionTicks,
        boolean isStructure,
        int powerSupplied,
        int powerConsumed,
        int sightRange)
        implements UnitRules {

    /**
     * 兼容未显式指定视野半径的 13 参构造器（使用 {@link UnitRules#DEFAULT_SIGHT_RANGE}）。
     *
     * @param typeId 类型标识
     * @param logicalId 逻辑名称
     * @param maxHealth 生命值上限
     * @param armorTypeId 护甲类型标识
     * @param cost 造价
     * @param maxSpeed 每秒格数
     * @param weaponTypeId 主武器标识
     * @param footprintWidth 占地宽度
     * @param footprintHeight 占地高度
     * @param productionTicks 生产逻辑帧
     * @param isStructure 是否为建筑
     * @param powerSupplied 供电量
     * @param powerConsumed 耗电量
     */
    public IniUnitRules(
            int typeId,
            String logicalId,
            int maxHealth,
            int armorTypeId,
            int cost,
            Fixed16 maxSpeed,
            int weaponTypeId,
            int footprintWidth,
            int footprintHeight,
            int productionTicks,
            boolean isStructure,
            int powerSupplied,
            int powerConsumed) {
        this(
                typeId,
                logicalId,
                maxHealth,
                armorTypeId,
                cost,
                maxSpeed,
                weaponTypeId,
                footprintWidth,
                footprintHeight,
                productionTicks,
                isStructure,
                powerSupplied,
                powerConsumed,
                UnitRules.DEFAULT_SIGHT_RANGE);
    }

    /**
     * 校验字段。
     *
     * @throws NullPointerException 若逻辑名或速度为 {@code null}
     * @throws IllegalArgumentException 若数值不满足 {@link UnitRules} 的约束
     */
    public IniUnitRules {
        Objects.requireNonNull(logicalId, "logicalId");
        Objects.requireNonNull(maxSpeed, "maxSpeed");
        if (logicalId.isBlank()) {
            throw new IllegalArgumentException("逻辑名称不能为空白");
        }
        if (maxHealth <= 0) {
            throw new IllegalArgumentException("生命值上限必须为正: " + maxHealth);
        }
        if (cost < 0) {
            throw new IllegalArgumentException("造价不能为负: " + cost);
        }
        if (maxSpeed.raw() < 0) {
            throw new IllegalArgumentException("速度不能为负: " + maxSpeed.raw());
        }
        if (productionTicks <= 0) {
            throw new IllegalArgumentException("生产帧数必须为正: " + productionTicks);
        }
        if (footprintWidth <= 0 || footprintHeight <= 0) {
            throw new IllegalArgumentException("占地必须为正: " + footprintWidth + "x" + footprintHeight);
        }
        if (powerSupplied < 0) {
            throw new IllegalArgumentException("供电量必须非负: " + powerSupplied);
        }
        if (powerConsumed < 0) {
            throw new IllegalArgumentException("耗电量必须非负: " + powerConsumed);
        }
        if (sightRange < 0) {
            throw new IllegalArgumentException("视野半径不能为负: " + sightRange);
        }
    }
}
