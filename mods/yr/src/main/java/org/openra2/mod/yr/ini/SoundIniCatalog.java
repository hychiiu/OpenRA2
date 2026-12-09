package org.openra2.mod.yr.ini;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WeaponRules;
import org.openra2.mod.retail.RetailAudioCatalog;

/**
 * 将原版 {@code sound(md).ini}、{@code eva(md).ini} 与 {@code rules(md).ini} 中的音效与语音规则解析为 {@link
 * RetailAudioCatalog}。
 */
public final class SoundIniCatalog {

    private static final Set<String> KNOWN_UI_SOUND_KEYS =
            Set.of(
                    "placebuilding",
                    "buildingslam",
                    "sellsound",
                    "repairsound",
                    "clicksound",
                    "genericclick",
                    "tabsound",
                    "radaron",
                    "radaroff",
                    "cashtick",
                    "cantplacesound");

    /** 禁止实例化工具类。 */
    private SoundIniCatalog() {}

    /**
     * 基于可选的音频、对白与规则文档构建不可变零售音频目录。
     *
     * @param soundDoc 合并后的 {@code sound(md).ini} 文档，可为 {@code null}
     * @param evaDoc 合并后的 {@code eva(md).ini} 文档，可为 {@code null}
     * @param rulesDoc 合并后的 {@code rules(md).ini} 文档，可为 {@code null}
     * @param ruleSet 已导入的引擎规则集，可为 {@code null}
     * @return 构建完成的只读 {@link RetailAudioCatalog}，永不为 {@code null}
     */
    public static RetailAudioCatalog build(
            IniDocument soundDoc, IniDocument evaDoc, IniDocument rulesDoc, IniRuleSet ruleSet) {
        Map<String, RetailAudioCatalog.SoundSpec> sounds = parseSounds(soundDoc);
        Map<String, RetailAudioCatalog.EvaDialogSpec> evaDialogs = parseEvaDialogs(evaDoc);
        Map<Integer, RetailAudioCatalog.UnitAudioSpec> unitAudio =
                parseUnitAudio(rulesDoc, ruleSet);
        Map<Integer, RetailAudioCatalog.WeaponAudioSpec> weaponAudio =
                parseWeaponAudio(rulesDoc, ruleSet);
        Map<String, String> uiSounds = parseUiSounds(rulesDoc);
        return new RetailAudioCatalog(sounds, evaDialogs, unitAudio, weaponAudio, uiSounds);
    }

    /** 解析 {@code sound(md).ini} 中的 {@code [SoundList]} 与各声效定义节。 */
    private static Map<String, RetailAudioCatalog.SoundSpec> parseSounds(IniDocument soundDoc) {
        if (soundDoc == null) {
            return Map.of();
        }
        List<String> candidates = new ArrayList<>();
        Set<String> seenLower = new LinkedHashSet<>();
        Optional<IniSection> soundList = soundDoc.section("SoundList");
        if (soundList.isPresent()) {
            List<String> keys = soundList.get().keyNames();
            for (int i = 0; i < keys.size(); i++) {
                String value = soundList.get().get(keys.get(i)).orElse("").strip();
                addCandidateIfAbsent(value, seenLower, candidates);
            }
        }
        List<IniSection> allSections = soundDoc.sections();
        for (int i = 0; i < allSections.size(); i++) {
            IniSection section = allSections.get(i);
            String lowerName = section.name().toLowerCase(Locale.ROOT);
            if (lowerName.equals("soundlist")
                    || lowerName.equals("audioattributes")
                    || lowerName.equals("general")) {
                continue;
            }
            if (section.contains("Sounds")) {
                addCandidateIfAbsent(section.name(), seenLower, candidates);
            }
        }

        LinkedHashMap<String, RetailAudioCatalog.SoundSpec> result = new LinkedHashMap<>();
        for (int i = 0; i < candidates.size(); i++) {
            String candidate = candidates.get(i);
            Optional<IniSection> optSection = soundDoc.section(candidate);
            if (optSection.isEmpty()) {
                continue;
            }
            IniSection section = optSection.get();
            List<String> stems = parseSampleStems(section.get("Sounds").orElse(""));
            if (stems.isEmpty()) {
                continue;
            }
            int volume = parseVolumePercent(section.get("Volume").orElse("100"));
            int priority = section.getInt("Priority", 10);
            int limit = Math.max(0, section.getInt("Limit", 0));
            List<String> controlTokens = parseTokensLower(section.get("Control").orElse(""));
            boolean random = hasTokenContaining(controlTokens, "random");
            boolean loop = hasTokenContaining(controlTokens, "loop");
            List<String> typeTokens = parseTokensLower(section.get("Type").orElse(""));
            boolean global =
                    hasTokenContaining(typeTokens, "global")
                            || hasTokenContaining(typeTokens, "screen");
            int rangeCells = Math.max(0, section.getInt("Range", 0));
            RetailAudioCatalog.SoundSpec spec =
                    new RetailAudioCatalog.SoundSpec(
                            section.name(),
                            stems,
                            volume,
                            priority,
                            limit,
                            random,
                            loop,
                            global,
                            rangeCells);
            result.put(section.name().toLowerCase(Locale.ROOT), spec);
        }
        return result;
    }

    /** 解析 {@code eva(md).ini} 中的 {@code [DialogList]} 与各阵营副官对白节。 */
    private static Map<String, RetailAudioCatalog.EvaDialogSpec> parseEvaDialogs(
            IniDocument evaDoc) {
        if (evaDoc == null) {
            return Map.of();
        }
        List<String> candidates = new ArrayList<>();
        Set<String> seenLower = new LinkedHashSet<>();
        Optional<IniSection> dialogList = evaDoc.section("DialogList");
        if (dialogList.isPresent()) {
            List<String> keys = dialogList.get().keyNames();
            for (int i = 0; i < keys.size(); i++) {
                String value = dialogList.get().get(keys.get(i)).orElse("").strip();
                addCandidateIfAbsent(value, seenLower, candidates);
            }
        }
        List<IniSection> allSections = evaDoc.sections();
        for (int i = 0; i < allSections.size(); i++) {
            IniSection section = allSections.get(i);
            String lowerName = section.name().toLowerCase(Locale.ROOT);
            if (lowerName.equals("dialoglist") || lowerName.equals("general")) {
                continue;
            }
            if (section.contains("Allied")
                    || section.contains("Russian")
                    || section.contains("Soviet")
                    || section.contains("Yuri")) {
                addCandidateIfAbsent(section.name(), seenLower, candidates);
            }
        }

        LinkedHashMap<String, RetailAudioCatalog.EvaDialogSpec> result = new LinkedHashMap<>();
        for (int i = 0; i < candidates.size(); i++) {
            String candidate = candidates.get(i);
            Optional<IniSection> optSection = evaDoc.section(candidate);
            if (optSection.isEmpty()) {
                continue;
            }
            IniSection section = optSection.get();
            String allied = firstStemOrNull(section.get("Allied").orElse(""));
            String soviet =
                    firstStemOrNull(
                            section.get("Russian").or(() -> section.get("Soviet")).orElse(""));
            String yuri = firstStemOrNull(section.get("Yuri").orElse(""));
            if (allied == null && soviet == null && yuri == null) {
                continue;
            }
            int priority = section.getInt("Priority", 50);
            RetailAudioCatalog.EvaDialogSpec spec =
                    new RetailAudioCatalog.EvaDialogSpec(
                            section.name(), allied, soviet, yuri, priority);
            result.put(section.name().toLowerCase(Locale.ROOT), spec);
        }
        return result;
    }

    /** 提取单位和建筑节的选中、移动、攻击、死亡与生产语音/音效键名。 */
    private static Map<Integer, RetailAudioCatalog.UnitAudioSpec> parseUnitAudio(
            IniDocument rulesDoc, IniRuleSet ruleSet) {
        if (rulesDoc == null || ruleSet == null) {
            return Map.of();
        }
        LinkedHashMap<Integer, RetailAudioCatalog.UnitAudioSpec> result = new LinkedHashMap<>();
        int[] unitIds = ruleSet.unitTypeIds();
        for (int i = 0; i < unitIds.length; i++) {
            int typeId = unitIds[i];
            UnitRules unit = ruleSet.unit(typeId);
            Optional<IniSection> optSection = rulesDoc.section(unit.logicalId());
            if (optSection.isEmpty()) {
                continue;
            }
            IniSection section = optSection.get();
            RetailAudioCatalog.UnitAudioSpec spec =
                    new RetailAudioCatalog.UnitAudioSpec(
                            firstTokenOrNull(section.get("VoiceSelect").orElse("")),
                            firstTokenOrNull(section.get("VoiceMove").orElse("")),
                            firstTokenOrNull(section.get("VoiceAttack").orElse("")),
                            firstTokenOrNull(section.get("DieSound").orElse("")),
                            firstTokenOrNull(section.get("CreateSound").orElse("")));
            if (!spec.isEmpty()) {
                result.put(typeId, spec);
            }
        }
        return result;
    }

    /** 提取各武器节绑定的 {@code Report} 开火音效键名。 */
    private static Map<Integer, RetailAudioCatalog.WeaponAudioSpec> parseWeaponAudio(
            IniDocument rulesDoc, IniRuleSet ruleSet) {
        if (rulesDoc == null || ruleSet == null) {
            return Map.of();
        }
        LinkedHashMap<Integer, RetailAudioCatalog.WeaponAudioSpec> result = new LinkedHashMap<>();
        int[] weaponIds = ruleSet.weaponTypeIds();
        for (int i = 0; i < weaponIds.length; i++) {
            int weaponId = weaponIds[i];
            WeaponRules weapon = ruleSet.weapon(weaponId);
            Optional<IniSection> optSection = rulesDoc.section(weapon.logicalId());
            if (optSection.isEmpty()) {
                continue;
            }
            String report = firstTokenOrNull(optSection.get().get("Report").orElse(""));
            if (report != null) {
                result.put(weaponId, new RetailAudioCatalog.WeaponAudioSpec(report));
            }
        }
        return result;
    }

    /** 提取 {@code [AudioVisual]} 节下的界面交互与建造提示音键映射。 */
    private static Map<String, String> parseUiSounds(IniDocument rulesDoc) {
        if (rulesDoc == null) {
            return Map.of();
        }
        Optional<IniSection> optAudioVisual = rulesDoc.section("AudioVisual");
        if (optAudioVisual.isEmpty()) {
            return Map.of();
        }
        IniSection section = optAudioVisual.get();
        LinkedHashMap<String, String> result = new LinkedHashMap<>();
        List<String> keys = section.keyNames();
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            String lowerKey = key.toLowerCase(Locale.ROOT);
            if (!KNOWN_UI_SOUND_KEYS.contains(lowerKey) && !lowerKey.endsWith("sound")) {
                continue;
            }
            String val = firstTokenOrNull(section.get(key).orElse(""));
            if (val != null) {
                result.put(lowerKey, val);
            }
        }
        return result;
    }

    private static void addCandidateIfAbsent(
            String name, Set<String> seenLower, List<String> candidates) {
        if (name == null) {
            return;
        }
        String trimmed = name.strip();
        if (trimmed.isEmpty()) {
            return;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (seenLower.add(lower)) {
            candidates.add(trimmed);
        }
    }

    private static List<String> parseSampleStems(String raw) {
        List<String> tokens = splitTokens(raw);
        if (tokens.isEmpty()) {
            return List.of();
        }
        List<String> stems = new ArrayList<>(tokens.size());
        for (int i = 0; i < tokens.size(); i++) {
            String normalized = normalizeStem(tokens.get(i));
            if (!normalized.isEmpty()) {
                stems.add(normalized);
            }
        }
        return stems;
    }

    private static String firstStemOrNull(String raw) {
        String first = firstTokenOrNull(raw);
        if (first == null) {
            return null;
        }
        String normalized = normalizeStem(first);
        return normalized.isEmpty() ? null : normalized;
    }

    private static String firstTokenOrNull(String raw) {
        List<String> tokens = splitTokens(raw);
        return tokens.isEmpty() ? null : tokens.get(0);
    }

    private static List<String> parseTokensLower(String raw) {
        List<String> tokens = splitTokens(raw);
        if (tokens.isEmpty()) {
            return List.of();
        }
        List<String> lowered = new ArrayList<>(tokens.size());
        for (int i = 0; i < tokens.size(); i++) {
            lowered.add(tokens.get(i).toLowerCase(Locale.ROOT));
        }
        return lowered;
    }

    private static boolean hasTokenContaining(List<String> tokens, String needle) {
        for (int i = 0; i < tokens.size(); i++) {
            if (tokens.get(i).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static List<String> splitTokens(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        int start = -1;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            boolean sep = ch == ',' || Character.isWhitespace(ch);
            if (sep) {
                if (start >= 0) {
                    tokens.add(raw.substring(start, i));
                    start = -1;
                }
            } else if (start < 0) {
                start = i;
            }
        }
        if (start >= 0) {
            tokens.add(raw.substring(start));
        }
        return tokens;
    }

    private static String normalizeStem(String token) {
        String lower = token.strip().toLowerCase(Locale.ROOT);
        // sound(md).ini 用前导 $ 标记 BAG 样本，索引里的名字不含这个符号。
        if (lower.startsWith("$")) {
            lower = lower.substring(1);
        }
        if (lower.endsWith(".wav") || lower.endsWith(".aud")) {
            return lower.substring(0, lower.length() - 4);
        }
        return lower;
    }

    private static int parseVolumePercent(String raw) {
        if (raw == null || raw.isBlank()) {
            return 100;
        }
        String trimmed = raw.strip();
        try {
            int parsed;
            if (trimmed.indexOf('.') >= 0) {
                double d = Double.parseDouble(trimmed);
                parsed = d <= 1.0 ? (int) Math.round(d * 100.0) : (int) Math.round(d);
            } else {
                parsed = Integer.parseInt(trimmed);
            }
            if (parsed < 0) {
                return 0;
            }
            return Math.min(100, parsed);
        } catch (NumberFormatException ignored) {
            return 100;
        }
    }
}
