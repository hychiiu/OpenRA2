package org.openra2.mod.yr.ini;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import org.openra2.core.api.ArmorRules;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WeaponRules;

/**
 * 由 INI 规则文档导入的不可变规则表。
 *
 * <p>除 {@link Rules} 契约外，还支持按逻辑名称查找类型标识与规则记录。
 */
public final class IniRuleSet implements Rules {

    private final LinkedHashMap<Integer, UnitRules> units;
    private final LinkedHashMap<Integer, WeaponRules> weapons;
    private final LinkedHashMap<Integer, ArmorRules> armors;
    private final LinkedHashMap<String, Integer> unitIdsByName;
    private final int[] unitTypeIds;
    private final int[] weaponTypeIds;
    private final int[] armorTypeIds;

    /**
     * 用已导入的单位、武器和护甲构造规则表。
     *
     * @param units 按类型标识排列的单位，不得为 {@code null} 或空
     * @param weapons 按类型标识排列的武器，不得为 {@code null}
     * @param armors 按类型标识排列的护甲，不得为 {@code null} 或空
     * @param unitIdsByName 逻辑名（折叠后）到类型标识的映射，不得为 {@code null}
     * @throws NullPointerException 若任一参数或其元素为 {@code null}
     * @throws IllegalArgumentException 若单位或护甲为空
     */
    public IniRuleSet(
            Map<Integer, UnitRules> units,
            Map<Integer, WeaponRules> weapons,
            Map<Integer, ArmorRules> armors,
            Map<String, Integer> unitIdsByName) {
        Objects.requireNonNull(units, "units");
        Objects.requireNonNull(weapons, "weapons");
        Objects.requireNonNull(armors, "armors");
        Objects.requireNonNull(unitIdsByName, "unitIdsByName");
        if (units.isEmpty()) {
            throw new IllegalArgumentException("规则表至少需要一种单位类型");
        }
        if (armors.isEmpty()) {
            throw new IllegalArgumentException("规则表至少需要一种护甲类型");
        }
        this.units = new LinkedHashMap<>(copyUnits(units));
        this.weapons = new LinkedHashMap<>(copyWeapons(weapons));
        this.armors = new LinkedHashMap<>(copyArmors(armors));
        this.unitIdsByName = new LinkedHashMap<>(unitIdsByName);
        this.unitTypeIds = sortedIds(this.units);
        this.weaponTypeIds = sortedIdsWeapons(this.weapons);
        this.armorTypeIds = sortedIdsArmors(this.armors);
    }

    /**
     * 按逻辑名称查找单位类型标识，不区分大小写。
     *
     * @param logicalId 逻辑名称，不得为 {@code null}
     * @return 类型标识；不存在时为空
     * @throws NullPointerException 若 {@code logicalId} 为 {@code null}
     */
    public OptionalInt typeIdOf(String logicalId) {
        Objects.requireNonNull(logicalId, "logicalId");
        Integer id = unitIdsByName.get(logicalId.toLowerCase(Locale.ROOT));
        return id == null ? OptionalInt.empty() : OptionalInt.of(id);
    }

    /**
     * 按逻辑名称读取单位规则。
     *
     * @param logicalId 逻辑名称，不得为 {@code null}
     * @return 单位规则，永不为 {@code null}
     * @throws NullPointerException 若 {@code logicalId} 为 {@code null}
     * @throws IllegalArgumentException 若名称不存在
     */
    public UnitRules unit(String logicalId) {
        OptionalInt id = typeIdOf(logicalId);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("未知单位逻辑名: " + logicalId);
        }
        return unit(id.getAsInt());
    }

    @Override
    public boolean hasUnit(int typeId) {
        return units.containsKey(typeId);
    }

    @Override
    public UnitRules unit(int typeId) {
        UnitRules unit = units.get(typeId);
        if (unit == null) {
            throw new IllegalArgumentException("未知单位类型: " + typeId);
        }
        return unit;
    }

    @Override
    public int[] unitTypeIds() {
        return Arrays.copyOf(unitTypeIds, unitTypeIds.length);
    }

    @Override
    public boolean hasWeapon(int typeId) {
        return weapons.containsKey(typeId);
    }

    @Override
    public WeaponRules weapon(int typeId) {
        WeaponRules weapon = weapons.get(typeId);
        if (weapon == null) {
            throw new IllegalArgumentException("未知武器类型: " + typeId);
        }
        return weapon;
    }

    @Override
    public int[] weaponTypeIds() {
        return Arrays.copyOf(weaponTypeIds, weaponTypeIds.length);
    }

    @Override
    public boolean hasArmor(int typeId) {
        return armors.containsKey(typeId);
    }

    @Override
    public ArmorRules armor(int typeId) {
        ArmorRules armor = armors.get(typeId);
        if (armor == null) {
            throw new IllegalArgumentException("未知护甲类型: " + typeId);
        }
        return armor;
    }

    @Override
    public int[] armorTypeIds() {
        return Arrays.copyOf(armorTypeIds, armorTypeIds.length);
    }

    /**
     * 深拷贝并校验单位规则映射。
     *
     * @param source 原始单位规则映射
     * @return 保序复制后的单位规则映射，永不为 {@code null}
     * @throws NullPointerException 当映射中存在 {@code null} 值时抛出
     */
    private static Map<Integer, UnitRules> copyUnits(Map<Integer, UnitRules> source) {
        LinkedHashMap<Integer, UnitRules> copy = new LinkedHashMap<>();
        for (Map.Entry<Integer, UnitRules> entry : source.entrySet()) {
            copy.put(entry.getKey(), Objects.requireNonNull(entry.getValue(), "unit"));
        }
        return copy;
    }

    /**
     * 深拷贝并校验武器规则映射。
     *
     * @param source 原始武器规则映射
     * @return 保序复制后的武器规则映射，永不为 {@code null}
     * @throws NullPointerException 当映射中存在 {@code null} 值时抛出
     */
    private static Map<Integer, WeaponRules> copyWeapons(Map<Integer, WeaponRules> source) {
        LinkedHashMap<Integer, WeaponRules> copy = new LinkedHashMap<>();
        for (Map.Entry<Integer, WeaponRules> entry : source.entrySet()) {
            copy.put(entry.getKey(), Objects.requireNonNull(entry.getValue(), "weapon"));
        }
        return copy;
    }

    /**
     * 深拷贝并校验护甲规则映射。
     *
     * @param source 原始护甲规则映射
     * @return 保序复制后的护甲规则映射，永不为 {@code null}
     * @throws NullPointerException 当映射中存在 {@code null} 值时抛出
     */
    private static Map<Integer, ArmorRules> copyArmors(Map<Integer, ArmorRules> source) {
        LinkedHashMap<Integer, ArmorRules> copy = new LinkedHashMap<>();
        for (Map.Entry<Integer, ArmorRules> entry : source.entrySet()) {
            copy.put(entry.getKey(), Objects.requireNonNull(entry.getValue(), "armor"));
        }
        return copy;
    }

    /**
     * 返回单位规则键集合的升序数组。
     *
     * @param map 单位规则映射
     * @return 升序排列的单位标识数组，永不为 {@code null}
     */
    private static int[] sortedIds(Map<Integer, UnitRules> map) {
        int[] ids = new int[map.size()];
        int index = 0;
        for (Integer id : map.keySet()) {
            ids[index++] = id;
        }
        Arrays.sort(ids);
        return ids;
    }

    /**
     * 返回武器规则键集合的升序数组。
     *
     * @param map 武器规则映射
     * @return 升序排列的武器标识数组，永不为 {@code null}
     */
    private static int[] sortedIdsWeapons(Map<Integer, WeaponRules> map) {
        int[] ids = new int[map.size()];
        int index = 0;
        for (Integer id : map.keySet()) {
            ids[index++] = id;
        }
        Arrays.sort(ids);
        return ids;
    }

    /**
     * 返回护甲规则键集合的升序数组。
     *
     * @param map 护甲规则映射
     * @return 升序排列的护甲标识数组，永不为 {@code null}
     */
    private static int[] sortedIdsArmors(Map<Integer, ArmorRules> map) {
        int[] ids = new int[map.size()];
        int index = 0;
        for (Integer id : map.keySet()) {
            ids[index++] = id;
        }
        Arrays.sort(ids);
        return ids;
    }
}
