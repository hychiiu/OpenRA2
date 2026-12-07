package org.openra2.sim.scenario;

import java.util.Objects;
import org.openra2.core.api.ArmorRules;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WeaponRules;
import org.openra2.core.math.Fixed16;

/**
 * 本节点使用的合成规则表。
 *
 * <p>{@link #standard()} 仍只包含一种无武器的侦察单位，以保持最小模拟测试不变。{@link #combat()}
 * 增加步兵、步枪和可选的减伤护甲，供攻击与生产使用。{@link #placement()} 再增加发电厂与兵营，用于建筑放置。 {@link UnitRules#maxSpeed()}
 * 以「每秒单元格」解释；{@link UnitRules#productionTicks()} 是预扣资源后的建造时间。 建筑在生产完成后进入待放置队列，步兵与载具仍在合法空格直接生成。
 */
public final class SyntheticRules implements Rules {

    /** 默认侦察 / 步兵单位类型标识。 */
    public static final int UNIT_TYPE_ID = 1;

    /** 占位护甲类型标识。 */
    public static final int ARMOR_TYPE_ID = 0;

    /** 战斗规则中的减伤护甲类型标识。 */
    public static final int LIGHT_ARMOR_TYPE_ID = 1;

    /** 步枪武器类型标识。 */
    public static final int RIFLE_WEAPON_TYPE_ID = 1;

    /** 侦察单位的逻辑名称。 */
    public static final String UNIT_LOGICAL_ID = "scout";

    /** 步兵单位的逻辑名称。 */
    public static final String SOLDIER_LOGICAL_ID = "soldier";

    /** 占位护甲的逻辑名称。 */
    public static final String ARMOR_LOGICAL_ID = "none";

    /** 减伤护甲的逻辑名称。 */
    public static final String LIGHT_ARMOR_LOGICAL_ID = "light";

    /** 步枪的逻辑名称。 */
    public static final String RIFLE_LOGICAL_ID = "rifle";

    /** 默认生命值上限。 */
    public static final int DEFAULT_MAX_HEALTH = 100;

    /** 步兵生命值上限。 */
    public static final int SOLDIER_MAX_HEALTH = 40;

    /** 步兵花费。 */
    public static final int SOLDIER_COST = 100;

    /** 步兵生产所需逻辑帧。 */
    public static final int SOLDIER_PRODUCTION_TICKS = 15;

    /** 步枪基础伤害。 */
    public static final int RIFLE_DAMAGE = 20;

    /** 步枪冷却逻辑帧。 */
    public static final int RIFLE_COOLDOWN_TICKS = 10;

    /** 减伤护甲的伤害万分比，表示 50%。 */
    public static final int LIGHT_ARMOR_FACTOR = 5_000;

    /** 合成发电厂的类型标识。 */
    public static final int POWER_PLANT_TYPE_ID = 2;

    /** 合成兵营的类型标识。 */
    public static final int BARRACKS_TYPE_ID = 3;

    /** 放置规则表中的步兵类型标识，与开局侦察单位相区分。 */
    public static final int PLACEMENT_SOLDIER_TYPE_ID = 4;

    /** 发电厂的逻辑名称。 */
    public static final String POWER_PLANT_LOGICAL_ID = "power-plant";

    /** 兵营的逻辑名称。 */
    public static final String BARRACKS_LOGICAL_ID = "barracks";

    /** 发电厂生命值上限。 */
    public static final int POWER_PLANT_MAX_HEALTH = 400;

    /** 兵营生命值上限。 */
    public static final int BARRACKS_MAX_HEALTH = 300;

    /** 发电厂花费。 */
    public static final int POWER_PLANT_COST = 200;

    /** 兵营花费。 */
    public static final int BARRACKS_COST = 300;

    /** 发电厂生产所需逻辑帧。 */
    public static final int POWER_PLANT_PRODUCTION_TICKS = 12;

    /** 兵营生产所需逻辑帧。 */
    public static final int BARRACKS_PRODUCTION_TICKS = 18;

    /** 发电厂占地宽度。 */
    public static final int POWER_PLANT_FOOTPRINT_WIDTH = 2;

    /** 发电厂占地高度。 */
    public static final int POWER_PLANT_FOOTPRINT_HEIGHT = 2;

    /** 兵营占地宽度。 */
    public static final int BARRACKS_FOOTPRINT_WIDTH = 2;

    /** 兵营占地高度。 */
    public static final int BARRACKS_FOOTPRINT_HEIGHT = 3;

    /** 发电厂供电量。 */
    public static final int POWER_PLANT_POWER_SUPPLIED = 100;

    /** 兵营耗电量。 */
    public static final int BARRACKS_POWER_CONSUMED = 10;

    /**
     * 发电厂在开局于第 0 帧入队后，可以发出 {@code PLACE} 的最早逻辑帧号。
     *
     * <p>入队当帧就会消耗一帧建造时间，因此可放置帧等于生产帧数。
     */
    public static final int POWER_PLANT_PLACE_TICK = POWER_PLANT_PRODUCTION_TICKS;

    /** 合成建造场（基地）的类型标识。 */
    public static final int CONYARD_TYPE_ID = 5;

    /** 合成机动基地车（MCV）的类型标识。 */
    public static final int MCV_TYPE_ID = 6;

    /** 合成矿石精炼厂的类型标识。 */
    public static final int REFINERY_TYPE_ID = 7;

    /** 合成采矿车的类型标识。 */
    public static final int HARVESTER_TYPE_ID = 8;

    /** 合成防御炮塔的类型标识。 */
    public static final int TURRET_TYPE_ID = 9;

    /** 建造场的逻辑名称。 */
    public static final String CONYARD_LOGICAL_ID = "conyard";

    /** 机动基地车的逻辑名称。 */
    public static final String MCV_LOGICAL_ID = "mcv";

    /** 矿石精炼厂的逻辑名称。 */
    public static final String REFINERY_LOGICAL_ID = "refinery";

    /** 采矿车的逻辑名称。 */
    public static final String HARVESTER_LOGICAL_ID = "harvester";

    /** 防御炮塔的逻辑名称。 */
    public static final String TURRET_LOGICAL_ID = "turret";

    /** 在第 0 帧同时排队发电厂与兵营、并在 {@link #POWER_PLANT_PLACE_TICK} 放置发电厂后，可以放置兵营的最早逻辑帧号。 */
    public static final int BARRACKS_PLACE_TICK =
            POWER_PLANT_PRODUCTION_TICKS + BARRACKS_PRODUCTION_TICKS;

    private final int[] unitTypeIds;
    private final SyntheticUnitRules[] units;
    private final int[] weaponTypeIds;
    private final SyntheticWeaponRules[] weapons;
    private final int[] armorTypeIds;
    private final SyntheticArmorRules[] armors;

    /**
     * 用给定的单位、武器和护甲构造规则表。
     *
     * @param units 单位规则，不得为 {@code null} 或空
     * @param weapons 武器规则，不得为 {@code null}，可以为空
     * @param armors 护甲规则，不得为 {@code null} 或空
     * @throws NullPointerException 若任一数组或其元素为 {@code null}
     * @throws IllegalArgumentException 若单位或护甲为空
     */
    public SyntheticRules(
            SyntheticUnitRules[] units,
            SyntheticWeaponRules[] weapons,
            SyntheticArmorRules[] armors) {
        Objects.requireNonNull(units, "units");
        Objects.requireNonNull(weapons, "weapons");
        Objects.requireNonNull(armors, "armors");
        if (units.length == 0) {
            throw new IllegalArgumentException("规则表至少需要一种单位类型");
        }
        if (armors.length == 0) {
            throw new IllegalArgumentException("规则表至少需要一种护甲类型");
        }
        this.units = copyUnits(units);
        this.weapons = copyWeapons(weapons);
        this.armors = copyArmors(armors);
        this.unitTypeIds = idsOfUnits(this.units);
        this.weaponTypeIds = idsOfWeapons(this.weapons);
        this.armorTypeIds = idsOfArmors(this.armors);
    }

    /**
     * 用指定移动速度构造仅含侦察单位的规则表。
     *
     * @param maxSpeed 每秒可移动的单元格数，不得为 {@code null}，且必须非负
     * @throws NullPointerException 若 {@code maxSpeed} 为 {@code null}
     * @throws IllegalArgumentException 若速度为负
     */
    public SyntheticRules(Fixed16 maxSpeed) {
        this(
                new SyntheticUnitRules[] {scout(maxSpeed)},
                new SyntheticWeaponRules[0],
                new SyntheticArmorRules[] {
                    SyntheticArmorRules.full(ARMOR_TYPE_ID, ARMOR_LOGICAL_ID)
                });
    }

    /**
     * 返回默认规则：侦察单位每秒移动 1 个单元格，没有武器。
     *
     * @return 规则表，永不为 {@code null}
     */
    public static SyntheticRules standard() {
        return new SyntheticRules(Fixed16.ONE);
    }

    /**
     * 返回指定速度的侦察规则表。
     *
     * @param maxSpeed 每秒可移动的单元格数，不得为 {@code null}，且必须非负
     * @return 规则表，永不为 {@code null}
     * @throws NullPointerException 若 {@code maxSpeed} 为 {@code null}
     * @throws IllegalArgumentException 若速度为负
     */
    public static SyntheticRules withSpeed(Fixed16 maxSpeed) {
        return new SyntheticRules(maxSpeed);
    }

    /**
     * 返回用于攻击与生产的规则：步兵携带步枪，默认原值护甲，另有一种 50% 减伤护甲。
     *
     * <p>步枪射程为 3 个单元格，弹道速度为每秒 2 个单元格，便于在测试中观察飞行与命中。即时命中可用 {@link #instantCombat()}。
     *
     * @return 规则表，永不为 {@code null}
     */
    public static SyntheticRules combat() {
        return combat(Fixed16.fromInt(2));
    }

    /**
     * 返回指定弹道速度的战斗规则。
     *
     * @param projectileSpeed 弹道速度，不得为 {@code null}
     * @return 规则表，永不为 {@code null}
     * @throws NullPointerException 若 {@code projectileSpeed} 为 {@code null}
     */
    public static SyntheticRules combat(Fixed16 projectileSpeed) {
        Objects.requireNonNull(projectileSpeed, "projectileSpeed");
        SyntheticUnitRules soldier =
                new SyntheticUnitRules(
                        UNIT_TYPE_ID,
                        SOLDIER_LOGICAL_ID,
                        SOLDIER_MAX_HEALTH,
                        ARMOR_TYPE_ID,
                        SOLDIER_COST,
                        Fixed16.ONE,
                        RIFLE_WEAPON_TYPE_ID,
                        1,
                        1,
                        SOLDIER_PRODUCTION_TICKS,
                        false,
                        0,
                        0);
        SyntheticWeaponRules rifle =
                new SyntheticWeaponRules(
                        RIFLE_WEAPON_TYPE_ID,
                        RIFLE_LOGICAL_ID,
                        RIFLE_DAMAGE,
                        Fixed16.fromInt(3),
                        RIFLE_COOLDOWN_TICKS,
                        projectileSpeed);
        return new SyntheticRules(
                new SyntheticUnitRules[] {soldier},
                new SyntheticWeaponRules[] {rifle},
                new SyntheticArmorRules[] {
                    SyntheticArmorRules.full(ARMOR_TYPE_ID, ARMOR_LOGICAL_ID),
                    new SyntheticArmorRules(
                            LIGHT_ARMOR_TYPE_ID, LIGHT_ARMOR_LOGICAL_ID, LIGHT_ARMOR_FACTOR)
                });
    }

    /**
     * 返回即时命中的战斗规则，弹道在发射当帧的弹道阶段就会命中。
     *
     * @return 规则表，永不为 {@code null}
     */
    public static SyntheticRules instantCombat() {
        return combat(Fixed16.ZERO);
    }

    /**
     * 返回包含侦察单位、发电厂、兵营与可直接生成的步兵的放置规则表。
     *
     * <p>发电厂占地 2×2 并供电 {@link #POWER_PLANT_POWER_SUPPLIED}；兵营占地 2×3 并耗电 {@link
     * #BARRACKS_POWER_CONSUMED}。建筑生产完成后进入待放置队列。步兵（{@link #PLACEMENT_SOLDIER_TYPE_ID}）仍在合法空格直接生成。
     *
     * @return 规则表，永不为 {@code null}
     */
    public static SyntheticRules placement() {
        SyntheticUnitRules plant =
                new SyntheticUnitRules(
                        POWER_PLANT_TYPE_ID,
                        POWER_PLANT_LOGICAL_ID,
                        POWER_PLANT_MAX_HEALTH,
                        ARMOR_TYPE_ID,
                        POWER_PLANT_COST,
                        Fixed16.ZERO,
                        UnitRules.NO_WEAPON,
                        POWER_PLANT_FOOTPRINT_WIDTH,
                        POWER_PLANT_FOOTPRINT_HEIGHT,
                        POWER_PLANT_PRODUCTION_TICKS,
                        true,
                        POWER_PLANT_POWER_SUPPLIED,
                        0);
        SyntheticUnitRules barracks =
                new SyntheticUnitRules(
                        BARRACKS_TYPE_ID,
                        BARRACKS_LOGICAL_ID,
                        BARRACKS_MAX_HEALTH,
                        ARMOR_TYPE_ID,
                        BARRACKS_COST,
                        Fixed16.ZERO,
                        UnitRules.NO_WEAPON,
                        BARRACKS_FOOTPRINT_WIDTH,
                        BARRACKS_FOOTPRINT_HEIGHT,
                        BARRACKS_PRODUCTION_TICKS,
                        true,
                        0,
                        BARRACKS_POWER_CONSUMED);
        SyntheticUnitRules soldier =
                new SyntheticUnitRules(
                        PLACEMENT_SOLDIER_TYPE_ID,
                        SOLDIER_LOGICAL_ID,
                        SOLDIER_MAX_HEALTH,
                        ARMOR_TYPE_ID,
                        SOLDIER_COST,
                        Fixed16.ONE,
                        UnitRules.NO_WEAPON,
                        1,
                        1,
                        SOLDIER_PRODUCTION_TICKS,
                        false,
                        0,
                        0);
        return new SyntheticRules(
                new SyntheticUnitRules[] {scout(Fixed16.ONE), plant, barracks, soldier},
                new SyntheticWeaponRules[0],
                new SyntheticArmorRules[] {
                    SyntheticArmorRules.full(ARMOR_TYPE_ID, ARMOR_LOGICAL_ID)
                });
    }

    /**
     * 返回包含基地车、建造场、电厂、兵营、矿场、矿车、防御炮塔与武装步兵的完整遭遇战规则表。
     *
     * <p>将 {@link #MCV_TYPE_ID} 置于首位以便开局生成可部署的 1×1 机动基地车。
     *
     * @return 规则表，永不为 {@code null}
     */
    public static SyntheticRules skirmish() {
        SyntheticUnitRules mcv =
                new SyntheticUnitRules(
                        MCV_TYPE_ID,
                        MCV_LOGICAL_ID,
                        600,
                        ARMOR_TYPE_ID,
                        2500,
                        Fixed16.ONE,
                        UnitRules.NO_WEAPON,
                        1,
                        1,
                        25,
                        false,
                        0,
                        0);
        SyntheticUnitRules conyard =
                new SyntheticUnitRules(
                        CONYARD_TYPE_ID,
                        CONYARD_LOGICAL_ID,
                        1000,
                        ARMOR_TYPE_ID,
                        2500,
                        Fixed16.ZERO,
                        UnitRules.NO_WEAPON,
                        4,
                        4,
                        30,
                        true,
                        20,
                        0);
        SyntheticUnitRules plant =
                new SyntheticUnitRules(
                        POWER_PLANT_TYPE_ID,
                        POWER_PLANT_LOGICAL_ID,
                        POWER_PLANT_MAX_HEALTH,
                        ARMOR_TYPE_ID,
                        POWER_PLANT_COST,
                        Fixed16.ZERO,
                        UnitRules.NO_WEAPON,
                        POWER_PLANT_FOOTPRINT_WIDTH,
                        POWER_PLANT_FOOTPRINT_HEIGHT,
                        POWER_PLANT_PRODUCTION_TICKS,
                        true,
                        POWER_PLANT_POWER_SUPPLIED,
                        0);
        SyntheticUnitRules barracks =
                new SyntheticUnitRules(
                        BARRACKS_TYPE_ID,
                        BARRACKS_LOGICAL_ID,
                        BARRACKS_MAX_HEALTH,
                        ARMOR_TYPE_ID,
                        BARRACKS_COST,
                        Fixed16.ZERO,
                        UnitRules.NO_WEAPON,
                        BARRACKS_FOOTPRINT_WIDTH,
                        BARRACKS_FOOTPRINT_HEIGHT,
                        BARRACKS_PRODUCTION_TICKS,
                        true,
                        0,
                        BARRACKS_POWER_CONSUMED);
        SyntheticUnitRules refinery =
                new SyntheticUnitRules(
                        REFINERY_TYPE_ID,
                        REFINERY_LOGICAL_ID,
                        900,
                        ARMOR_TYPE_ID,
                        2000,
                        Fixed16.ZERO,
                        UnitRules.NO_WEAPON,
                        3,
                        3,
                        20,
                        true,
                        0,
                        50);
        SyntheticUnitRules turret =
                new SyntheticUnitRules(
                        TURRET_TYPE_ID,
                        TURRET_LOGICAL_ID,
                        450,
                        LIGHT_ARMOR_TYPE_ID,
                        600,
                        Fixed16.ZERO,
                        RIFLE_WEAPON_TYPE_ID,
                        1,
                        1,
                        12,
                        true,
                        0,
                        40);
        SyntheticUnitRules soldier =
                new SyntheticUnitRules(
                        PLACEMENT_SOLDIER_TYPE_ID,
                        SOLDIER_LOGICAL_ID,
                        SOLDIER_MAX_HEALTH,
                        ARMOR_TYPE_ID,
                        SOLDIER_COST,
                        Fixed16.ONE,
                        RIFLE_WEAPON_TYPE_ID,
                        1,
                        1,
                        SOLDIER_PRODUCTION_TICKS,
                        false,
                        0,
                        0);
        SyntheticUnitRules harvester =
                new SyntheticUnitRules(
                        HARVESTER_TYPE_ID,
                        HARVESTER_LOGICAL_ID,
                        800,
                        LIGHT_ARMOR_TYPE_ID,
                        1400,
                        Fixed16.ONE,
                        UnitRules.NO_WEAPON,
                        1,
                        1,
                        20,
                        false,
                        0,
                        0);
        SyntheticWeaponRules rifle =
                new SyntheticWeaponRules(
                        RIFLE_WEAPON_TYPE_ID,
                        RIFLE_LOGICAL_ID,
                        RIFLE_DAMAGE,
                        Fixed16.fromInt(4),
                        RIFLE_COOLDOWN_TICKS,
                        Fixed16.fromInt(2));
        return new SyntheticRules(
                new SyntheticUnitRules[] {
                    mcv, conyard, plant, barracks, refinery, turret, soldier, harvester
                },
                new SyntheticWeaponRules[] {rifle},
                new SyntheticArmorRules[] {
                    SyntheticArmorRules.full(ARMOR_TYPE_ID, ARMOR_LOGICAL_ID),
                    new SyntheticArmorRules(
                            LIGHT_ARMOR_TYPE_ID, LIGHT_ARMOR_LOGICAL_ID, LIGHT_ARMOR_FACTOR)
                });
    }

    @Override
    public boolean hasUnit(int typeId) {
        return findUnit(typeId) != null;
    }

    @Override
    public UnitRules unit(int typeId) {
        SyntheticUnitRules unit = findUnit(typeId);
        if (unit == null) {
            throw new IllegalArgumentException("未知单位类型: " + typeId);
        }
        return unit;
    }

    @Override
    public int[] unitTypeIds() {
        return unitTypeIds.clone();
    }

    @Override
    public boolean hasWeapon(int typeId) {
        return findWeapon(typeId) != null;
    }

    @Override
    public WeaponRules weapon(int typeId) {
        SyntheticWeaponRules weapon = findWeapon(typeId);
        if (weapon == null) {
            throw new IllegalArgumentException("未知武器类型: " + typeId);
        }
        return weapon;
    }

    @Override
    public int[] weaponTypeIds() {
        return weaponTypeIds.clone();
    }

    @Override
    public boolean hasArmor(int typeId) {
        return findArmor(typeId) != null;
    }

    @Override
    public ArmorRules armor(int typeId) {
        SyntheticArmorRules armor = findArmor(typeId);
        if (armor == null) {
            throw new IllegalArgumentException("未知护甲类型: " + typeId);
        }
        return armor;
    }

    @Override
    public int[] armorTypeIds() {
        return armorTypeIds.clone();
    }

    /**
     * 构造默认侦察单位。
     *
     * @param maxSpeed 速度
     * @return 单位规则
     */
    private static SyntheticUnitRules scout(Fixed16 maxSpeed) {
        Objects.requireNonNull(maxSpeed, "maxSpeed");
        if (maxSpeed.isNegative()) {
            throw new IllegalArgumentException("最大速度必须非负: " + maxSpeed);
        }
        return new SyntheticUnitRules(
                UNIT_TYPE_ID,
                UNIT_LOGICAL_ID,
                DEFAULT_MAX_HEALTH,
                ARMOR_TYPE_ID,
                0,
                maxSpeed,
                UnitRules.NO_WEAPON,
                1,
                1,
                1,
                false,
                0,
                0);
    }

    /**
     * 按类型标识查找单位。
     *
     * @param typeId 类型标识
     * @return 单位规则；找不到时为 {@code null}
     */
    private SyntheticUnitRules findUnit(int typeId) {
        for (int i = 0; i < units.length; i++) {
            if (units[i].typeId() == typeId) {
                return units[i];
            }
        }
        return null;
    }

    /**
     * 按类型标识查找武器。
     *
     * @param typeId 类型标识
     * @return 武器规则；找不到时为 {@code null}
     */
    private SyntheticWeaponRules findWeapon(int typeId) {
        for (int i = 0; i < weapons.length; i++) {
            if (weapons[i].typeId() == typeId) {
                return weapons[i];
            }
        }
        return null;
    }

    /**
     * 按类型标识查找护甲。
     *
     * @param typeId 类型标识
     * @return 护甲规则；找不到时为 {@code null}
     */
    private SyntheticArmorRules findArmor(int typeId) {
        for (int i = 0; i < armors.length; i++) {
            if (armors[i].typeId() == typeId) {
                return armors[i];
            }
        }
        return null;
    }

    /**
     * 复制单位数组。
     *
     * @param source 源数组
     * @return 副本
     */
    private static SyntheticUnitRules[] copyUnits(SyntheticUnitRules[] source) {
        SyntheticUnitRules[] copy = new SyntheticUnitRules[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = Objects.requireNonNull(source[i], "unit");
        }
        return copy;
    }

    /**
     * 复制武器数组。
     *
     * @param source 源数组
     * @return 副本
     */
    private static SyntheticWeaponRules[] copyWeapons(SyntheticWeaponRules[] source) {
        SyntheticWeaponRules[] copy = new SyntheticWeaponRules[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = Objects.requireNonNull(source[i], "weapon");
        }
        return copy;
    }

    /**
     * 复制护甲数组。
     *
     * @param source 源数组
     * @return 副本
     */
    private static SyntheticArmorRules[] copyArmors(SyntheticArmorRules[] source) {
        SyntheticArmorRules[] copy = new SyntheticArmorRules[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = Objects.requireNonNull(source[i], "armor");
        }
        return copy;
    }

    /**
     * 提取单位标识。
     *
     * @param source 单位
     * @return 标识数组
     */
    private static int[] idsOfUnits(SyntheticUnitRules[] source) {
        int[] ids = new int[source.length];
        for (int i = 0; i < source.length; i++) {
            ids[i] = source[i].typeId();
        }
        return ids;
    }

    /**
     * 提取武器标识。
     *
     * @param source 武器
     * @return 标识数组
     */
    private static int[] idsOfWeapons(SyntheticWeaponRules[] source) {
        int[] ids = new int[source.length];
        for (int i = 0; i < source.length; i++) {
            ids[i] = source[i].typeId();
        }
        return ids;
    }

    /**
     * 提取护甲标识。
     *
     * @param source 护甲
     * @return 标识数组
     */
    private static int[] idsOfArmors(SyntheticArmorRules[] source) {
        int[] ids = new int[source.length];
        for (int i = 0; i < source.length; i++) {
            ids[i] = source[i].typeId();
        }
        return ids;
    }
}
