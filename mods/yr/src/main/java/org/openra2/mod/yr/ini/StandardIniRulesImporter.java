package org.openra2.mod.yr.ini;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.openra2.core.api.ArmorRules;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WeaponRules;
import org.openra2.core.math.Fixed16;

/**
 * 将规则与艺术 INI 文档转换为引擎内部 {@link Rules} 与 {@link ArtCatalog}。
 *
 * <p>多份文档按名称分类：名称包含 {@code rules} 的并入规则表，包含 {@code art} 的并入艺术表；后至文档覆盖先至文档的同名键。散落的 {@code RA2MD.INI}
 * 是游戏选项，不作为对象规则。单一文档会同时作为规则与艺术来源。
 */
public final class StandardIniRulesImporter implements IniRulesImporter {

    private static final String[] MOBILE_LISTS = {"InfantryTypes", "VehicleTypes", "AircraftTypes"};
    private static final String[] BUILDING_LISTS = {"BuildingTypes"};
    private static final String DEFAULT_ARMOR = "none";

    /** 构造标准原版 INI 规则导入器。 */
    public StandardIniRulesImporter() {}

    @Override
    public Rules importRules(IniSource source) throws IOException {
        return importAll(source).rules();
    }

    @Override
    public ImportedIniContent importAll(IniSource source) throws IOException {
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
     * 根据文件名与包含的 INI 节推断配置文档类别。
     *
     * @param name 文档文件名，不可为 {@code null}
     * @param document 已解析的 INI 文档，不可为 {@code null}
     * @param documentCount 本次导入源中文档总数
     * @return 判定后的文档类别，永不为 {@code null}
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
     * 基于合并后的规则与美术文档构建不可变规则集合与美术目录。
     *
     * @param rulesDocument 合并后的规则 INI 文档，不可为 {@code null}
     * @param artDocument 合并后的美术 INI 文档，不可为 {@code null}
     * @param loaded 本次成功加载的 INI 文件名列表，不可为 {@code null}
     * @param skipped 被跳过未参与解析的 INI 文件名列表，不可为 {@code null}
     * @return 封装完整规则、美术目录与加载清单的导入结果，永不为 {@code null}
     * @throws IllegalArgumentException 当规则文档缺少可用单位或建筑类型定义时抛出
     */
    private static ImportedIniContent build(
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
        LinkedHashMap<String, ArtEntry> artEntries = new LinkedHashMap<>();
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
            ArtEntry art = readArt(item.name, section.get(), artDocument);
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
        IniRuleSet rules = new IniRuleSet(units, weapons, armors, unitIdsByName);
        return new ImportedIniContent(rules, new ArtCatalog(artEntries), loaded, skipped);
    }

    /**
     * 从规则文档的 {@code [General]} 节读取建筑生产速率基准（毫分比）。
     *
     * @param rules 规则 INI 文档，不可为 {@code null}
     * @return 建造速率毫分比，未配置或非正数时回退到默认值
     */
    private static int readBuildSpeedMilli(IniDocument rules) {
        Optional<IniSection> general = rules.section("General");
        if (general.isEmpty()) {
            return RuleUnitConversions.DEFAULT_BUILD_SPEED_MILLI;
        }
        Optional<String> raw = general.get().get("BuildSpeed");
        if (raw.isEmpty()) {
            return RuleUnitConversions.DEFAULT_BUILD_SPEED_MILLI;
        }
        OptionalInt milli = IniValueParser.parseMilli(raw.get());
        if (milli.isEmpty() || milli.getAsInt() <= 0) {
            return RuleUnitConversions.DEFAULT_BUILD_SPEED_MILLI;
        }
        return milli.getAsInt();
    }

    /**
     * 按数字索引顺序从指定的类型列表节收集单位或建筑条目名称。
     *
     * @param rules 规则 INI 文档，不可为 {@code null}
     * @param lists 需要扫描的类型列表节名数组，不可为 {@code null}
     * @param structures 这些列表中的条目是否均视为建筑类型
     * @param out 用于追加收集结果的列表，不可为 {@code null}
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
                OptionalInt index = IniValueParser.parseInt(key);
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
     * 解析单个单位或建筑规则节并构建 {@link UnitRules} 实例。
     *
     * @param typeId 分配给该单位类型的唯一数字标识
     * @param listed 来自类型列表的条目元数据，不可为 {@code null}
     * @param section 单位在 {@code rules} 中的配置节，不可为 {@code null}
     * @param art 已解析的对应美术条目，不可为 {@code null}
     * @param buildSpeedMilli 全局建造速率基准（毫分比）
     * @param armorIds 护甲名称到数字标识的映射表，不可为 {@code null}
     * @param armors 已注册的护甲规则映射表，不可为 {@code null}
     * @param weaponIds 武器名称到数字标识的映射表，不可为 {@code null}
     * @param weapons 已注册的武器规则映射表，不可为 {@code null}
     * @param rulesDocument 合并后的规则 INI 文档，不可为 {@code null}
     * @return 构建完成的不可变单位规则对象，永不为 {@code null}
     */
    private static UnitRules readUnit(
            int typeId,
            ListedType listed,
            IniSection section,
            ArtEntry art,
            int buildSpeedMilli,
            Map<String, Integer> armorIds,
            Map<Integer, ArmorRules> armors,
            Map<String, Integer> weaponIds,
            Map<Integer, WeaponRules> weapons,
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
        Fixed16 maxSpeed = RuleUnitConversions.cellsPerSecond(rawSpeed);
        int weaponTypeId = UnitRules.NO_WEAPON;
        Optional<String> primary = section.get("Primary");
        if (primary.isPresent() && !primary.get().isBlank()) {
            weaponTypeId = weaponId(primary.get().strip(), weaponIds, weapons, rulesDocument);
        }
        int production = RuleUnitConversions.productionTicks(cost, buildSpeedMilli);
        Optional<String> buildTime = section.get("BuildTime");
        if (buildTime.isPresent()) {
            OptionalInt minutesMilli = IniValueParser.parseMilli(buildTime.get());
            if (minutesMilli.isPresent() && minutesMilli.getAsInt() > 0) {
                production = RuleUnitConversions.productionTicks(1000, minutesMilli.getAsInt());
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
        int sightRange = atLeastZero(section.getInt("Sight", UnitRules.DEFAULT_SIGHT_RANGE));
        return new IniUnitRules(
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
                consumed,
                sightRange);
    }

    /**
     * 解析指定逻辑单位的美术节定义并构造 {@link ArtEntry}。
     *
     * @param logicalId 单位或建筑的规则逻辑标识，不可为 {@code null}
     * @param rulesSection 规则文档中该单位对应的配置节，不可为 {@code null}
     * @param artDocument 美术 INI 文档，不可为 {@code null}
     * @return 解析后的不可变美术条目，永不为 {@code null}
     */
    private static ArtEntry readArt(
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
                int[] size = IniValueParser.parseFoundation(foundation.get());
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
        return new ArtEntry(
                logicalId, image, newTheater, width, height, buildup, activeAnim, cameo, altCameo);
    }

    /**
     * 查找或分配指定护甲名称对应的整数类型标识，并登记默认护甲规则。
     *
     * @param name 护甲类型名称，不可为 {@code null}
     * @param ids 护甲名称（小写）到数字标识的映射表，不可为 {@code null}
     * @param armors 数字标识到护甲规则对象的映射表，不可为 {@code null}
     * @return 该护甲对应的非负数字类型标识
     */
    private static int armorId(
            String name, Map<String, Integer> ids, Map<Integer, ArmorRules> armors) {
        String folded = name.toLowerCase(Locale.ROOT);
        Integer existing = ids.get(folded);
        if (existing != null) {
            return existing;
        }
        int typeId = ids.size();
        ids.put(folded, typeId);
        armors.put(typeId, new IniArmorRules(typeId, name));
        return typeId;
    }

    /**
     * 查找或解析指定武器节并分配正整数类型标识。
     *
     * @param name 武器节名称，不可为 {@code null}
     * @param ids 武器名称（小写）到数字标识的映射表，不可为 {@code null}
     * @param weapons 数字标识到武器规则对象的映射表，不可为 {@code null}
     * @param rules 合并后的规则 INI 文档，不可为 {@code null}
     * @return 该武器对应的正整数类型标识
     */
    private static int weaponId(
            String name,
            Map<String, Integer> ids,
            Map<Integer, WeaponRules> weapons,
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
                new IniWeaponRules(
                        typeId,
                        name,
                        damage,
                        Fixed16.fromInt(rawRange),
                        RuleUnitConversions.cooldownTicks(rawRof),
                        RuleUnitConversions.projectileCellsPerSecond(rawSpeed)));
        return typeId;
    }

    /**
     * 将负数整数钳位到 {@code 0}。
     *
     * @param value 输入整数值
     * @return 不小于 {@code 0} 的整数结果
     */
    private static int atLeastZero(int value) {
        return value < 0 ? 0 : value;
    }

    /**
     * 在类型列表中声明的单位或建筑条目。
     *
     * @param name 规则节名称，永不为 {@code null}
     * @param structure 是否为建筑类型
     */
    private record ListedType(String name, boolean structure) {}

    /**
     * 类型列表中的数字索引键与对应条目名称。
     *
     * @param index INI 键名解析得到的整数顺序号
     * @param name 对应的单位或建筑类型名称，永不为 {@code null}
     */
    private record NumericKey(int index, String name) {}

    /** 导入过程中识别出的 INI 文档类别。 */
    enum DocumentKind {
        /** 规则配置文档（如 {@code rules.ini} / {@code rulesmd.ini}）。 */
        RULES,
        /** 美术配置文档（如 {@code art.ini} / {@code artmd.ini}）。 */
        ART,
        /** 同时包含规则与美术定义的单一文档。 */
        BOTH,
        /** 无需纳入规则导入的辅助或主配置文档。 */
        SKIP
    }
}
