package org.openra2.mod.retail;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 引擎无关的零售音频规则只读目录，统一汇集 {@code sound(md).ini}、{@code eva(md).ini} 与 {@code rules(md).ini}
 * 中单位/武器/界面音效绑定。
 *
 * <p>本目录只保留逻辑声音名、采样主文件名与混音参数，绝不接触音频字节解码或 OpenAL API。
 */
public final class RetailAudioCatalog {

    /** 不含任何声音映射的空音频目录。 */
    public static final RetailAudioCatalog EMPTY =
            new RetailAudioCatalog(Map.of(), Map.of(), Map.of(), Map.of(), Map.of());

    /**
     * {@code sound(md).ini} 中单条音效事件定义。
     *
     * @param id 逻辑声音名（保留大小写，查询时大小写不敏感），不得为 {@code null} 或空白
     * @param sampleStems 关联的样本主文件名列表（小写、无扩展名），不得为 {@code null}
     * @param volume 音量百分比（{@code [0, 100]}）
     * @param priority 调度优先级，数值越大越不易被抢占
     * @param limit 同一声音同时允许播放的最大并发实例数（{@code 0} 表示不限）
     * @param random 当包含多个变体样本时是否随机挑选
     * @param loop 是否循环播放
     * @param global 是否为全局非衰减声效
     * @param rangeCells 空间衰减半径（单元格数，{@code >= 0}）
     */
    public record SoundSpec(
            String id,
            List<String> sampleStems,
            int volume,
            int priority,
            int limit,
            boolean random,
            boolean loop,
            boolean global,
            int rangeCells) {

        /**
         * 校验并规范化音效参数与样本变体列表。
         *
         * @throws NullPointerException 若 {@code id} 或 {@code sampleStems} 为 {@code null}
         * @throws IllegalArgumentException 若 {@code id} 为空白
         */
        public SoundSpec {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(sampleStems, "sampleStems");
            if (id.isBlank()) {
                throw new IllegalArgumentException("音效标识不能为空白");
            }
            sampleStems = List.copyOf(sampleStems);
            volume = clampInt(volume, 0, 100);
            limit = Math.max(0, limit);
            rangeCells = Math.max(0, rangeCells);
        }

        /**
         * 返回归一化到 {@code [0.0, 1.0]} 的线性播放增益。
         *
         * @return 音量增益
         */
        public float gain() {
            return volume / 100.0f;
        }
    }

    /**
     * {@code eva(md).ini} 中的 EVA 语音提示对白定义。
     *
     * @param id 语音事件名（如 {@code EVA_UnitReady}），不得为 {@code null} 或空白
     * @param alliedStem 盟军副官样本名，可为 {@code null}
     * @param sovietStem 苏联副官样本名，可为 {@code null}
     * @param yuriStem 尤里副官样本名，可为 {@code null}
     * @param priority 播报优先级
     */
    public record EvaDialogSpec(
            String id, String alliedStem, String sovietStem, String yuriStem, int priority) {

        /**
         * 校验语音标识有效。
         *
         * @throws NullPointerException 若 {@code id} 为 {@code null}
         * @throws IllegalArgumentException 若 {@code id} 为空白
         */
        public EvaDialogSpec {
            Objects.requireNonNull(id, "id");
            if (id.isBlank()) {
                throw new IllegalArgumentException("EVA 对白标识不能为空白");
            }
        }

        /**
         * 按阵营标识选择对应的副官语音样本名（缺失时安全回退至任意可用副官语音）。
         *
         * @param faction 阵营名称（如 {@code allied}/{@code soviet}/{@code yuri}），可为 {@code null}
         * @return 样本主文件名（不含扩展名），没有任何可用语音时为空
         */
        public Optional<String> stemForFaction(String faction) {
            String f = faction == null ? "" : faction.strip().toLowerCase(Locale.ROOT);
            String chosen = null;
            if (f.contains("yuri")) {
                chosen = firstNonBlank(yuriStem, sovietStem, alliedStem);
            } else if (f.contains("soviet") || f.contains("russian")) {
                chosen = firstNonBlank(sovietStem, alliedStem, yuriStem);
            } else {
                chosen = firstNonBlank(alliedStem, sovietStem, yuriStem);
            }
            return Optional.ofNullable(chosen);
        }
    }

    /**
     * 单位或建筑在规则表中绑定的语音与生存音效键名。
     *
     * @param voiceSelect 选中语音，可为 {@code null}
     * @param voiceMove 移动指令语音，可为 {@code null}
     * @param voiceAttack 攻击指令语音，可为 {@code null}
     * @param dieSound 死亡/摧毁音效，可为 {@code null}
     * @param createSound 诞生/就绪音效，可为 {@code null}
     */
    public record UnitAudioSpec(
            String voiceSelect,
            String voiceMove,
            String voiceAttack,
            String dieSound,
            String createSound) {

        /** 返回归一化后的音效键名（空白一律归一化为 {@code null}）。 */
        public UnitAudioSpec {
            voiceSelect = normalizeOptional(voiceSelect);
            voiceMove = normalizeOptional(voiceMove);
            voiceAttack = normalizeOptional(voiceAttack);
            dieSound = normalizeOptional(dieSound);
            createSound = normalizeOptional(createSound);
        }

        /**
         * 判断是否未配置任何单位音频。
         *
         * @return 若五个槽位均为空返回 {@code true}
         */
        public boolean isEmpty() {
            return voiceSelect == null
                    && voiceMove == null
                    && voiceAttack == null
                    && dieSound == null
                    && createSound == null;
        }
    }

    /**
     * 武器在规则表中绑定的开火音效键名。
     *
     * @param reportSound 开火音效名（对应 {@code Report}），可为 {@code null}
     */
    public record WeaponAudioSpec(String reportSound) {

        /** 归一化空白键名为 {@code null}。 */
        public WeaponAudioSpec {
            reportSound = normalizeOptional(reportSound);
        }
    }

    private final Map<String, SoundSpec> soundsByLowerId;
    private final Map<String, EvaDialogSpec> evaByLowerId;
    private final Map<Integer, UnitAudioSpec> unitAudioByType;
    private final Map<Integer, WeaponAudioSpec> weaponAudioByType;
    private final Map<String, String> uiSoundsByLowerKey;

    /**
     * 构造不可变零售音频目录。
     *
     * @param sounds 按音效名称索引的定义映射，不得为 {@code null}
     * @param evaDialogs 按 EVA 对白名称索引的定义映射，不得为 {@code null}
     * @param unitAudio 按单位类型 ID 索引的单位语音表，不得为 {@code null}
     * @param weaponAudio 按武器类型 ID 索引的武器开火音表，不得为 {@code null}
     * @param uiSounds 界面交互事件键到音效 ID 的映射，不得为 {@code null}
     * @throws NullPointerException 若任一映射参数为 {@code null}
     */
    public RetailAudioCatalog(
            Map<String, SoundSpec> sounds,
            Map<String, EvaDialogSpec> evaDialogs,
            Map<Integer, UnitAudioSpec> unitAudio,
            Map<Integer, WeaponAudioSpec> weaponAudio,
            Map<String, String> uiSounds) {
        Objects.requireNonNull(sounds, "sounds");
        Objects.requireNonNull(evaDialogs, "evaDialogs");
        Objects.requireNonNull(unitAudio, "unitAudio");
        Objects.requireNonNull(weaponAudio, "weaponAudio");
        Objects.requireNonNull(uiSounds, "uiSounds");

        LinkedHashMap<String, SoundSpec> sMap = new LinkedHashMap<>();
        for (SoundSpec spec : sounds.values()) {
            if (spec != null) {
                sMap.put(spec.id().toLowerCase(Locale.ROOT), spec);
            }
        }
        LinkedHashMap<String, EvaDialogSpec> eMap = new LinkedHashMap<>();
        for (EvaDialogSpec spec : evaDialogs.values()) {
            if (spec != null) {
                eMap.put(spec.id().toLowerCase(Locale.ROOT), spec);
            }
        }
        LinkedHashMap<String, String> uMap = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : uiSounds.entrySet()) {
            String key = normalizeOptional(entry.getKey());
            String val = normalizeOptional(entry.getValue());
            if (key != null && val != null) {
                uMap.put(key.toLowerCase(Locale.ROOT), val);
            }
        }
        this.soundsByLowerId = Map.copyOf(sMap);
        this.evaByLowerId = Map.copyOf(eMap);
        this.unitAudioByType = Map.copyOf(unitAudio);
        this.weaponAudioByType = Map.copyOf(weaponAudio);
        this.uiSoundsByLowerKey = Map.copyOf(uMap);
    }

    /**
     * 按音效 ID 查找音效定义（大小写不敏感）。
     *
     * @param soundId 音效 ID，可为 {@code null}
     * @return 音效定义，找不到或为空白时返回空
     */
    public Optional<SoundSpec> sound(String soundId) {
        String key = normalizeOptional(soundId);
        return key == null
                ? Optional.empty()
                : Optional.ofNullable(soundsByLowerId.get(key.toLowerCase(Locale.ROOT)));
    }

    /**
     * 按 EVA 对白 ID 查找语音定义（大小写不敏感）。
     *
     * @param dialogId 对白 ID（例如 {@code EVA_UnitReady}），可为 {@code null}
     * @return 对白定义，找不到或为空白时返回空
     */
    public Optional<EvaDialogSpec> evaDialog(String dialogId) {
        String key = normalizeOptional(dialogId);
        return key == null
                ? Optional.empty()
                : Optional.ofNullable(evaByLowerId.get(key.toLowerCase(Locale.ROOT)));
    }

    /**
     * 按单位类型标识查询语音与生灭音效。
     *
     * @param unitTypeId 单位类型标识
     * @return 单位音频规格，未配置时为空
     */
    public Optional<UnitAudioSpec> unitAudio(int unitTypeId) {
        return Optional.ofNullable(unitAudioByType.get(unitTypeId));
    }

    /**
     * 按武器类型标识查询开火音效。
     *
     * @param weaponTypeId 武器类型标识
     * @return 武器音频规格，未配置时为空
     */
    public Optional<WeaponAudioSpec> weaponAudio(int weaponTypeId) {
        return Optional.ofNullable(weaponAudioByType.get(weaponTypeId));
    }

    /**
     * 按界面动作键名查找绑定的音效 ID（大小写不敏感）。
     *
     * @param uiKey 界面声音键名（例如 {@code PlaceBuilding}/{@code SellSound}/{@code ClickSound}）
     * @return 绑定的音效 ID，找不到时为空
     */
    public Optional<String> uiSound(String uiKey) {
        String key = normalizeOptional(uiKey);
        return key == null
                ? Optional.empty()
                : Optional.ofNullable(uiSoundsByLowerKey.get(key.toLowerCase(Locale.ROOT)));
    }

    /**
     * 返回收录的音效条目数量。
     *
     * @return 音效数量，恒为非负
     */
    public int soundCount() {
        return soundsByLowerId.size();
    }

    /**
     * 返回收录的 EVA 对白条目数量。
     *
     * @return 对白数量，恒为非负
     */
    public int evaDialogCount() {
        return evaByLowerId.size();
    }

    private static String normalizeOptional(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.strip();
        return trimmed.isEmpty() || "none".equalsIgnoreCase(trimmed) ? null : trimmed;
    }

    private static String firstNonBlank(String first, String second, String third) {
        String s = normalizeOptional(first);
        if (s != null) {
            return s;
        }
        s = normalizeOptional(second);
        if (s != null) {
            return s;
        }
        return normalizeOptional(third);
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
