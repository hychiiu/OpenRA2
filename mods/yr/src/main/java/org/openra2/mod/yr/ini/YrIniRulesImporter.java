package org.openra2.mod.yr.ini;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.openra2.core.api.ArmorRules;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WeaponRules;
import org.openra2.core.math.Fixed16;

/**
 * 将原版风格的规则与艺术 INI 转换为引擎内部 {@link Rules} 与 {@link YrArtCatalog}。
 *
 * <p>多份文档按名称分类：名称包含 {@code rules} 的并入规则表，包含 {@code art} 的并入艺术表；后至文档覆盖先至文档的同名键。散落的 {@code RA2MD.INI}
 * 是游戏选项，不作为对象规则。单一文档（例如测试夹具）会同时作为规则与艺术来源。本实现是清洁室重写，不得把原版 INI 正文写入仓库。
 */
public final class YrIniRulesImporter implements IniRulesImporter {

    /** 可移动单位的类型列表节，按此顺序分配较小的类型标识，以保证最小标识是 1×1 非建筑。 */
    private static final String[] MOBILE_LISTS = {"InfantryTypes", "VehicleTypes", "AircraftTypes"};

    /** 建筑类型列表节。 */
    private static final String[] BUILDING_LISTS = {"BuildingTypes"};

    /** 默认护甲逻辑名。 */
    private static final String DEFAULT_ARMOR = "none";

    @Override
    public Rules importRules(IniSource source) throws IOException {
        return importAll(source).rules();
    }

    @Override
    public ImportedYrContent importAll(IniSource source) throws IOException {
        Objects.requireNonNull(source, "source");
        List<String> names = source.documentNames();
        if (names.isEmpty()) {
            throw new IllegalArgumentException("INI 来源没有任何文档");
        }
        IniDocument rulesDocument = new IniDocument();
        IniDocument artDocument = new IniDocument();
        List<String> loaded = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        boolean anyRules = false;
        boolean anyArt = false;
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            IniDocument parsed;
            try (Reader reader = source.openDocument(name)) {
                parsed = IniParser.parse(reader);
            }
            DocumentKind kind = classify(name, parsed, names.size());
            if (kind == DocumentKind.RULES || kind == DocumentKind.BOTH) {
                rulesDocument = rulesDocument.merge(parsed);
                anyRules = true;
                loaded.add(name);
            }
            if (kind == DocumentKind.ART || kind == DocumentKind.BOTH) {
                artDocument = artDocument.merge(parsed);
                anyArt = true;
                if (kind == DocumentKind.ART) {
                    loaded.add(name);
                }
            }
            if (kind == DocumentKind.SKIP) {
                skipped.add(name);
            }
        }
        if (!anyRules) {
            throw new IllegalArgumentException("没有可用的规则文档");
        }
        if (!anyArt) {
            artDocument = rulesDocument;
        }
        return build(rulesDocument, artDocument, List.copyOf(loaded), List.copyOf(skipped));
    }

    /**
     * 根据文件名与内容判断文档类别。
     *
     * @param name 文档名
     * @param document 已解析文档
     * @param documentCount 来源中的文档总数
     * @return 类别
     */
    static DocumentKind classify(String name, IniDocument document, int documentCount) {
        String folded = name.toLowerCase(Locale.ROOT);
        if (folded.equals("ra2md.ini")) {
            return DocumentKind.SKIP;
        }
        boolean artName = folded.contains("art");
        boolean rulesName = folded.contains("rules");
        if (artName && !rulesName) {
            return DocumentKind.ART;
        }
        if (rulesName && !artName) {
            return DocumentKind.RULES;
        }
        if (documentCount == 1) {
            return DocumentKind.BOTH;
        }
        if (document.hasSection("BuildingTypes")
                || document.hasSection("InfantryTypes")
                || document.hasSection("VehicleTypes")) {
            return DocumentKind.RULES;
        }
        return DocumentKind.SKIP;
    }

    /**
     * 把合并后的规则与艺术文档转换成内容包。
     *
     * @param rulesDocument 规则文档
     * @param artDocument 艺术文档
     * @param loaded 已加载文档名
     * @param skipped 已跳过文档名
     * @return 内容包
     */
    private static ImportedYrContent build(
            IniDocument rulesDocument,
            IniDocument artDocument,
            List<String> loaded,
            List<String> skipped) {
        int buildSpeedMilli = readBuildSpeedMilli(rulesDocument);
        LinkedHashMap<String, Integer> armorIds = new LinkedHashMap<>();
        LinkedHashMap<Integer, ArmorRules> armors = new LinkedHashMap<>();
        armorId(DEFAULT_ARMOR, armorIds, armors);

        LinkedHashMap<String, Integer> weaponIds = new LinkedHashMap<>();
        LinkedHashMap<Integer, WeaponRules> weapons = new LinkedHashMap<>();

        List<ListedType> listed = new ArrayList<>();
        collectList(rulesDocument, MOBILE_LISTS, false, listed);
        collectList(rulesDocument, BUILDING_LISTS, true, listed);
        if (listed.isEmpty()) {
            throw new IllegalArgumentException("规则文档中没有任何单位或建筑类型列表");
        }

        LinkedHashMap<Integer, UnitRules> units = new LinkedHashMap<>();
        LinkedHashMap<String, Integer> unitIdsByName = new LinkedHashMap<>();
        LinkedHashMap<String, YrArtEntry> artEntries = new LinkedHashMap<>();
        int nextTypeId = 1;
        for (int i = 0; i < listed.size(); i++) {
            ListedType item = listed.get(i);
            Optional<IniSection> section = rulesDocument.section(item.name);
            if (section.isEmpty()) {
                continue;
            }
            String folded = item.name.toLowerCase(Locale.ROOT);
            if (unitIdsByName.containsKey(folded)) {
                continue;
            }
            YrArtEntry art = readArt(item.name, section.get(), artDocument);
            UnitRules unit =
                    readUnit(
                            nextTypeId,
                            item,
                            section.get(),
                            art,
                            buildSpeedMilli,
                            armorIds,
                            armors,
                            weaponIds,
                            weapons,
                            rulesDocument);
            units.put(nextTypeId, unit);
            unitIdsByName.put(folded, nextTypeId);
            artEntries.put(folded, art);
            nextTypeId++;
        }
        if (units.isEmpty()) {
            throw new IllegalArgumentException("类型列表中没有任何可导入的单位节");
        }
        ImportedYrRules rules = new ImportedYrRules(units, weapons, armors, unitIdsByName);
        return new ImportedYrContent(rules, new YrArtCatalog(artEntries), loaded, skipped);
    }

    /**
     * 读取 {@code [General] BuildSpeed}，缺失时使用缺省千分值。
     *
     * @param rules 规则文档
     * @return 千分之一单位的建造速度
     */
    private static int readBuildSpeedMilli(IniDocument rules) {
        Optional<IniSection> general = rules.section("General");
        if (general.isEmpty()) {
            return YrRuleConversions.DEFAULT_BUILD_SPEED_MILLI;
        }
        Optional<String> raw = general.get().get("BuildSpeed");
        if (raw.isEmpty()) {
            return YrRuleConversions.DEFAULT_BUILD_SPEED_MILLI;
        }
        OptionalInt milli = YrIniValues.parseMilli(raw.get());
        if (milli.isEmpty() || milli.getAsInt() <= 0) {
            return YrRuleConversions.DEFAULT_BUILD_SPEED_MILLI;
        }
        return milli.getAsInt();
    }

    /**
     * 从类型列表节收集名称，按数字键升序排列。
     *
     * @param rules 规则文档
     * @param lists 节名
     * @param structures 是否视为建筑
     * @param out 输出列表
     */
    private static void collectList(
            IniDocument rules, String[] lists, boolean structures, List<ListedType> out) {
        for (int i = 0; i < lists.length; i++) {
            Optional<IniSection> section = rules.section(lists[i]);
            if (section.isEmpty()) {
                continue;
            }
            List<String> keys = section.get().keyNames();
            List<NumericKey> numeric = new ArrayList<>();
            for (int k = 0; k < keys.size(); k++) {
                String key = keys.get(k);
                OptionalInt index = YrIniValues.parseInt(key);
                if (index.isEmpty()) {
                    continue;
                }
                String value = section.get().get(key).orElse("");
                String name = value.strip();
                if (name.isEmpty()) {
                    continue;
                }
                numeric.add(new NumericKey(index.getAsInt(), name));
            }
            numeric.sort((left, right) -> Integer.compare(left.index, right.index));
            for (int k = 0; k < numeric.size(); k++) {
                out.add(new ListedType(numeric.get(k).name, structures));
            }
        }
    }

    /**
     * 读取一种单位的规则。
     *
     * @param typeId 分配的类型标识
     * @param listed 类型列表项
     * @param section 规则节
     * @param art 艺术记录
     * @param buildSpeedMilli 建造速度
     * @param armorIds 护甲名到标识
     * @param armors 护甲表
     * @param weaponIds 武器名到标识
     * @param weapons 武器表
     * @param rulesDocument 完整规则文档，用于读取武器节
     * @return 单位规则
     */
    private static UnitRules readUnit(
            int typeId,
            ListedType listed,
            IniSection section,
            YrArtEntry art,
            int buildSpeedMilli,
            java.util.Map<String, Integer> armorIds,
            java.util.Map<Integer, ArmorRules> armors,
            java.util.Map<String, Integer> weaponIds,
            java.util.Map<Integer, WeaponRules> weapons,
            IniDocument rulesDocument) {
        int maxHealth = section.getInt("Strength", 1);
        if (maxHealth <= 0) {
            maxHealth = 1;
        }
        String armorName = section.get("Armor").orElse(DEFAULT_ARMOR).strip();
        if (armorName.isEmpty()) {
            armorName = DEFAULT_ARMOR;
        }
        int armorTypeId = armorId(armorName, armorIds, armors);
        int cost = atLeastZero(section.getInt("Cost", 0));
        int rawSpeed = listed.structure ? 0 : atLeastZero(section.getInt("Speed", 0));
        Fixed16 maxSpeed = YrRuleConversions.cellsPerSecond(rawSpeed);
        int weaponTypeId = UnitRules.NO_WEAPON;
        Optional<String> primary = section.get("Primary");
        if (primary.isPresent() && !primary.get().isBlank()) {
            weaponTypeId = weaponId(primary.get().strip(), weaponIds, weapons, rulesDocument);
        }
        int production = YrRuleConversions.productionTicks(cost, buildSpeedMilli);
        Optional<String> buildTime = section.get("BuildTime");
        if (buildTime.isPresent()) {
            OptionalInt minutesMilli = YrIniValues.parseMilli(buildTime.get());
            if (minutesMilli.isPresent() && minutesMilli.getAsInt() > 0) {
                production = YrRuleConversions.productionTicks(1000, minutesMilli.getAsInt());
            }
        }
        int power = section.getInt("Power", 0);
        int supplied = 0;
        int consumed = 0;
        if (power > 0) {
            supplied = power;
        } else if (power < 0) {
            if (power == Integer.MIN_VALUE) {
                consumed = Integer.MAX_VALUE;
            } else {
                consumed = -power;
            }
        }
        return new YrUnitRules(
                typeId,
                listed.name,
                maxHealth,
                armorTypeId,
                cost,
                maxSpeed,
                weaponTypeId,
                art.footprintWidth(),
                art.footprintHeight(),
                production,
                listed.structure,
                supplied,
                consumed);
    }

    /**
     * 读取一种单位的艺术记录。规则中的 {@code Image} 优先作为图像名，占地取自艺术节 {@code Foundation}，缺失时单位为 1×1、建筑仍为 1×1。
     *
     * @param logicalId 逻辑名称
     * @param rulesSection 规则节
     * @param artDocument 艺术文档
     * @return 艺术记录
     */
    private static YrArtEntry readArt(
            String logicalId, IniSection rulesSection, IniDocument artDocument) {
        String image = rulesSection.get("Image").orElse(logicalId).strip();
        if (image.isEmpty()) {
            image = logicalId;
        }
        IniSection artSection =
                artDocument.section(image).or(() -> artDocument.section(logicalId)).orElse(null);
        boolean newTheater = false;
        int width = 1;
        int height = 1;
        String buildup = "";
        String activeAnim = "";
        String cameo = "";
        String altCameo = "";
        if (artSection != null) {
            if (artSection.contains("Image") && artSection.get("Image").isPresent()) {
                String artImage = artSection.get("Image").orElse(image).strip();
                if (!artImage.isEmpty()) {
                    image = artImage;
                }
            }
            newTheater = artSection.getBoolean("NewTheater", false);
            Optional<String> foundation = artSection.get("Foundation");
            if (foundation.isPresent()) {
                int[] size = YrIniValues.parseFoundation(foundation.get());
                if (size.length == 2) {
                    width = size[0];
                    height = size[1];
                }
            }
            buildup = artSection.get("Buildup").orElse("").strip();
            activeAnim = artSection.get("ActiveAnim").orElse("").strip();
            cameo = artSection.get("Cameo").orElse("").strip();
            altCameo = artSection.get("AltCameo").orElse("").strip();
        }
        return new YrArtEntry(
                logicalId, image, newTheater, width, height, buildup, activeAnim, cameo, altCameo);
    }

    /**
     * 分配或复用护甲标识。
     *
     * @param name 护甲名
     * @param ids 名称表
     * @param armors 护甲表
     * @return 类型标识
     */
    private static int armorId(
            String name,
            java.util.Map<String, Integer> ids,
            java.util.Map<Integer, ArmorRules> armors) {
        String folded = name.toLowerCase(Locale.ROOT);
        Integer existing = ids.get(folded);
        if (existing != null) {
            return existing;
        }
        int typeId = ids.size();
        ids.put(folded, typeId);
        armors.put(typeId, new YrArmorRules(typeId, name));
        return typeId;
    }

    /**
     * 分配或复用武器标识，并按需解析武器节。
     *
     * @param name 武器名
     * @param ids 名称表
     * @param weapons 武器表
     * @param rules 规则文档
     * @return 类型标识
     */
    private static int weaponId(
            String name,
            java.util.Map<String, Integer> ids,
            java.util.Map<Integer, WeaponRules> weapons,
            IniDocument rules) {
        String folded = name.toLowerCase(Locale.ROOT);
        Integer existing = ids.get(folded);
        if (existing != null) {
            return existing;
        }
        int typeId = ids.size() + 1;
        ids.put(folded, typeId);
        Optional<IniSection> section = rules.section(name);
        int damage = 0;
        int rawRange = 0;
        int rawRof = 0;
        int rawSpeed = 0;
        if (section.isPresent()) {
            damage = atLeastZero(section.get().getInt("Damage", 0));
            rawRange = atLeastZero(section.get().getInt("Range", 0));
            rawRof = atLeastZero(section.get().getInt("ROF", 0));
            rawSpeed = atLeastZero(section.get().getInt("Speed", 0));
        }
        weapons.put(
                typeId,
                new YrWeaponRules(
                        typeId,
                        name,
                        damage,
                        Fixed16.fromInt(rawRange),
                        YrRuleConversions.cooldownTicks(rawRof),
                        YrRuleConversions.projectileCellsPerSecond(rawSpeed)));
        return typeId;
    }

    /**
     * 把负数截成 0。
     *
     * @param value 原值
     * @return 非负整数
     */
    private static int atLeastZero(int value) {
        return value < 0 ? 0 : value;
    }

    /** 类型列表中的一项。 */
    private record ListedType(String name, boolean structure) {}

    /** 带数字下标的列表键。 */
    private record NumericKey(int index, String name) {}

    /** 文档分类。 */
    enum DocumentKind {
        /** 并入规则表。 */
        RULES,
        /** 并入艺术表。 */
        ART,
        /** 同时作为规则与艺术。 */
        BOTH,
        /** 打开但不导入对象规则。 */
        SKIP
    }
}
