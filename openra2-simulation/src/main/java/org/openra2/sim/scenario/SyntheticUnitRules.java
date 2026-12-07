package org.openra2.sim.scenario;

import java.util.Objects;
import org.openra2.core.api.UnitRules;
import org.openra2.core.math.Fixed16;

/**
 * 一条不可变的合成单位规则。
 *
 * @param typeId 类型标识
 * @param logicalId 逻辑名称，不得为 {@code null} 或空白
 * @param maxHealth 生命值上限，必须为正
 * @param armorTypeId 护甲类型标识
 * @param cost 花费，必须为非负
 * @param maxSpeed 每秒最大移动速度，不得为 {@code null}，且必须非负
 * @param weaponTypeId 主武器标识，或 {@link UnitRules#NO_WEAPON}
 * @param footprintWidth 占地宽度，必须为正
 * @param footprintHeight 占地高度，必须为正
 * @param productionTicks 生产所需逻辑帧，必须为正
 * @param structure 是否为建筑；建筑必须速度为零，生产完成后进入待放置队列
 * @param powerSupplied 供电量，必须为非负
 * @param powerConsumed 耗电量，必须为非负
 * @param sightRange 视野半径（单元格数），必须为非负
 */
public record SyntheticUnitRules(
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
        boolean structure,
        int powerSupplied,
        int powerConsumed,
        int sightRange)
        implements UnitRules {

    /**
     * 兼容未显式指定视野半径的 13 参构造器（使用 {@link UnitRules#DEFAULT_SIGHT_RANGE}）。
     *
     * @param typeId 类型标识
     * @param logicalId 逻辑名称，不得为 {@code null} 或空白
     * @param maxHealth 生命值上限，必须为正
     * @param armorTypeId 护甲类型标识
     * @param cost 花费，必须为非负
     * @param maxSpeed 每秒最大移动速度，不得为 {@code null}，且必须非负
     * @param weaponTypeId 主武器标识，或 {@link UnitRules#NO_WEAPON}
     * @param footprintWidth 占地宽度，必须为正
     * @param footprintHeight 占地高度，必须为正
     * @param productionTicks 生产所需逻辑帧，必须为正
     * @param structure 是否为建筑
     * @param powerSupplied 供电量，必须为非负
     * @param powerConsumed 耗电量，必须为非负
     */
    public SyntheticUnitRules(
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
            boolean structure,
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
                structure,
                powerSupplied,
                powerConsumed,
                UnitRules.DEFAULT_SIGHT_RANGE);
    }

    /**
     * 校验规则字段。
     *
     * @throws NullPointerException 若逻辑名称或速度为 {@code null}
     * @throws IllegalArgumentException 若名称空白，或数值约束被打破
     */
    public SyntheticUnitRules {
        Objects.requireNonNull(logicalId, "logicalId");
        Objects.requireNonNull(maxSpeed, "maxSpeed");
        if (logicalId.isBlank()) {
            throw new IllegalArgumentException("单位逻辑名称不能为空白");
        }
        if (maxHealth <= 0) {
            throw new IllegalArgumentException("生命值上限必须为正: " + maxHealth);
        }
        if (cost < 0) {
            throw new IllegalArgumentException("花费必须非负: " + cost);
        }
        if (maxSpeed.isNegative()) {
            throw new IllegalArgumentException("最大速度必须非负: " + maxSpeed);
        }
        if (footprintWidth <= 0 || footprintHeight <= 0) {
            throw new IllegalArgumentException("占地必须为正: " + footprintWidth + "x" + footprintHeight);
        }
        if (productionTicks <= 0) {
            throw new IllegalArgumentException("生产帧数必须为正: " + productionTicks);
        }
        if (structure && !maxSpeed.isZero()) {
            throw new IllegalArgumentException("建筑的最大速度必须为零: " + maxSpeed);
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

    @Override
    public int typeId() {
        return typeId;
    }

    @Override
    public String logicalId() {
        return logicalId;
    }

    @Override
    public int maxHealth() {
        return maxHealth;
    }

    @Override
    public int armorTypeId() {
        return armorTypeId;
    }

    @Override
    public int cost() {
        return cost;
    }

    @Override
    public Fixed16 maxSpeed() {
        return maxSpeed;
    }

    @Override
    public int weaponTypeId() {
        return weaponTypeId;
    }

    @Override
    public int footprintWidth() {
        return footprintWidth;
    }

    @Override
    public int footprintHeight() {
        return footprintHeight;
    }

    @Override
    public int productionTicks() {
        return productionTicks;
    }

    @Override
    public boolean isStructure() {
        return structure;
    }

    @Override
    public int powerSupplied() {
        return powerSupplied;
    }

    @Override
    public int powerConsumed() {
        return powerConsumed;
    }

    @Override
    public int sightRange() {
        return sightRange;
    }
}
