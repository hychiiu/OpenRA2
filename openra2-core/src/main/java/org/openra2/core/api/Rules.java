package org.openra2.core.api;

/**
 * 引擎内部的不可变规则表。
 *
 * <p>规则在加载完成后视为只读。原版 INI 文本不得进入本接口，转换工作由对应 MOD（例如 {@code mods/yr}）完成。
 */
public interface Rules {

    /**
     * 判断是否存在指定单位类型。
     *
     * @param typeId 单位类型标识
     * @return 若存在返回 {@code true}
     */
    boolean hasUnit(int typeId);

    /**
     * 返回指定单位类型的规则。
     *
     * @param typeId 单位类型标识
     * @return 单位规则，永不为 {@code null}
     * @throws IllegalArgumentException 若类型不存在
     */
    UnitRules unit(int typeId);

    /**
     * 返回全部单位类型标识，按升序排列，以保证遍历确定。
     *
     * @return 升序标识数组，永不为 {@code null}；可能为空数组
     */
    int[] unitTypeIds();

    /**
     * 判断是否存在指定武器类型。
     *
     * @param typeId 武器类型标识
     * @return 若存在返回 {@code true}
     */
    boolean hasWeapon(int typeId);

    /**
     * 返回指定武器类型的规则。
     *
     * @param typeId 武器类型标识
     * @return 武器规则，永不为 {@code null}
     * @throws IllegalArgumentException 若类型不存在
     */
    WeaponRules weapon(int typeId);

    /**
     * 返回全部武器类型标识，按升序排列。
     *
     * @return 升序标识数组，永不为 {@code null}；可能为空数组
     */
    int[] weaponTypeIds();

    /**
     * 判断是否存在指定护甲类型。
     *
     * @param typeId 护甲类型标识
     * @return 若存在返回 {@code true}
     */
    boolean hasArmor(int typeId);

    /**
     * 返回指定护甲类型的规则。
     *
     * @param typeId 护甲类型标识
     * @return 护甲规则，永不为 {@code null}
     * @throws IllegalArgumentException 若类型不存在
     */
    ArmorRules armor(int typeId);

    /**
     * 返回全部护甲类型标识，按升序排列。
     *
     * @return 升序标识数组，永不为 {@code null}；可能为空数组
     */
    int[] armorTypeIds();
}
