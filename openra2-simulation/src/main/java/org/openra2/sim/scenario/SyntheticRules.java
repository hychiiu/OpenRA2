package org.openra2.sim.scenario;

import java.util.Objects;
import org.openra2.core.api.ArmorRules;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WeaponRules;
import org.openra2.core.math.Fixed16;

/**
 * 本节点使用的最小规则表。
 *
 * <p>表中只有一种侦察单位和一种占位护甲，没有武器。{@link UnitRules#maxSpeed()}
 * 以「每秒单元格」解释，再按逻辑帧率换算成每帧位移。本节点不实现攻击或生产，因此武器表为空，护甲只是为了满足单位规则对护甲标识的要求。
 */
public final class SyntheticRules implements Rules {

    /** 默认侦察单位类型标识。 */
    public static final int UNIT_TYPE_ID = 1;

    /** 占位护甲类型标识。 */
    public static final int ARMOR_TYPE_ID = 0;

    /** 侦察单位的逻辑名称。 */
    public static final String UNIT_LOGICAL_ID = "scout";

    /** 占位护甲的逻辑名称。 */
    public static final String ARMOR_LOGICAL_ID = "none";

    /** 默认生命值上限。 */
    public static final int DEFAULT_MAX_HEALTH = 100;

    private static final int[] UNIT_TYPE_IDS = {UNIT_TYPE_ID};
    private static final int[] ARMOR_TYPE_IDS = {ARMOR_TYPE_ID};
    private static final int[] WEAPON_TYPE_IDS = new int[0];

    private final SyntheticUnitRules unit;
    private final SyntheticArmorRules armor;

    /**
     * 用指定移动速度构造规则表。
     *
     * @param maxSpeed 每秒可移动的单元格数，不得为 {@code null}，且必须非负
     * @throws NullPointerException 若 {@code maxSpeed} 为 {@code null}
     * @throws IllegalArgumentException 若速度为负
     */
    public SyntheticRules(Fixed16 maxSpeed) {
        Objects.requireNonNull(maxSpeed, "maxSpeed");
        if (maxSpeed.isNegative()) {
            throw new IllegalArgumentException("最大速度必须非负: " + maxSpeed);
        }
        this.unit =
                new SyntheticUnitRules(
                        UNIT_TYPE_ID,
                        UNIT_LOGICAL_ID,
                        DEFAULT_MAX_HEALTH,
                        ARMOR_TYPE_ID,
                        0,
                        maxSpeed,
                        UnitRules.NO_WEAPON,
                        1,
                        1);
        this.armor = new SyntheticArmorRules(ARMOR_TYPE_ID, ARMOR_LOGICAL_ID);
    }

    /**
     * 返回默认规则：侦察单位每秒移动 1 个单元格。
     *
     * @return 规则表，永不为 {@code null}
     */
    public static SyntheticRules standard() {
        return new SyntheticRules(Fixed16.ONE);
    }

    /**
     * 返回指定速度的规则表。
     *
     * @param maxSpeed 每秒可移动的单元格数，不得为 {@code null}，且必须非负
     * @return 规则表，永不为 {@code null}
     * @throws NullPointerException 若 {@code maxSpeed} 为 {@code null}
     * @throws IllegalArgumentException 若速度为负
     */
    public static SyntheticRules withSpeed(Fixed16 maxSpeed) {
        return new SyntheticRules(maxSpeed);
    }

    @Override
    public boolean hasUnit(int typeId) {
        return typeId == UNIT_TYPE_ID;
    }

    @Override
    public UnitRules unit(int typeId) {
        if (!hasUnit(typeId)) {
            throw new IllegalArgumentException("未知单位类型: " + typeId);
        }
        return unit;
    }

    @Override
    public int[] unitTypeIds() {
        return UNIT_TYPE_IDS.clone();
    }

    @Override
    public boolean hasWeapon(int typeId) {
        return false;
    }

    @Override
    public WeaponRules weapon(int typeId) {
        throw new IllegalArgumentException("本规则表没有武器类型: " + typeId);
    }

    @Override
    public int[] weaponTypeIds() {
        return WEAPON_TYPE_IDS.clone();
    }

    @Override
    public boolean hasArmor(int typeId) {
        return typeId == ARMOR_TYPE_ID;
    }

    @Override
    public ArmorRules armor(int typeId) {
        if (!hasArmor(typeId)) {
            throw new IllegalArgumentException("未知护甲类型: " + typeId);
        }
        return armor;
    }

    @Override
    public int[] armorTypeIds() {
        return ARMOR_TYPE_IDS.clone();
    }
}
