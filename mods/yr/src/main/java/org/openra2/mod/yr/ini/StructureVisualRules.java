package org.openra2.mod.yr.ini;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/** 解析地图预放建筑的主体图像、叠加动画列表、废墟与损毁状态以及条件生命阈值。 */
public final class StructureVisualRules {

    /** 规则 {@code ConditionYellow} 缺失时的缺省健康阈值（128/256）。 */
    public static final int DEFAULT_CONDITION_YELLOW = 128;

    /** 规则 {@code ConditionRed} 缺失时的缺省健康阈值（64/256）。 */
    public static final int DEFAULT_CONDITION_RED = 64;

    private static final String[] ANIM_SLOTS = {
        "IdleAnim", "SuperAnim", "ActiveAnimFour", "ActiveAnimThree", "ActiveAnimTwo", "ActiveAnim"
    };

    /** 禁止实例化。 */
    private StructureVisualRules() {}

    /**
     * 按建筑状态收集应绘制的主体图像与活动动画逻辑名。
     *
     * @param typeName 建筑类型名
     * @param rules 规则文档，可为 {@code null}
     * @param art 艺术表文档，可为 {@code null}
     * @param damaged 是否处于损坏状态
     * @param rubble 是否作为废墟绘制（废墟只画主体不叠动画）
     * @return 有序去重的逻辑图像名列表，主体在前、叠加动画在后
     */
    public static List<String> structureImages(
            String typeName, IniDocument rules, IniDocument art, boolean damaged, boolean rubble) {
        LinkedHashSet<String> images = new LinkedHashSet<>();
        images.add(typeName);
        Optional<IniSection> artSection = structureArtSection(typeName, rules, art);
        if (artSection.isEmpty()) {
            return List.copyOf(images);
        }
        IniSection section = artSection.get();
        addIfPresent(images, section.get("Image").orElse(""));
        if (rubble) {
            return List.copyOf(images);
        }
        for (int i = 0; i < ANIM_SLOTS.length; i++) {
            addStructureAnim(images, section, ANIM_SLOTS[i], damaged);
        }
        return List.copyOf(images);
    }

    /**
     * 读取建筑艺术节的地基图像 {@code BibShape}（如 {@code GAWEAPBB} 战车工厂出口坡道）。
     *
     * <p>地基只在建筑艺术节中声明，与主体共用画布中心锚点；缺少它时战车工厂等建筑的前部会露出裸地，看起来像渲染不完整。
     *
     * @param typeName 建筑类型名
     * @param rules 规则文档，可为 {@code null}
     * @param art 艺术表文档，可为 {@code null}
     * @return 地基逻辑图像名；未声明或文档缺失时为空
     */
    public static Optional<String> structureBibShape(
            String typeName, IniDocument rules, IniDocument art) {
        if (typeName == null || typeName.isBlank()) {
            return Optional.empty();
        }
        return structureArtSection(typeName, rules, art)
                .flatMap(section -> section.get("BibShape"))
                .map(String::strip)
                .filter(name -> !name.isEmpty());
    }

    /**
     * 按建筑类型名查找艺术节；类型节缺失时回退到规则节 {@code Image} 指向的艺术节。
     *
     * @param typeName 建筑类型名
     * @param rules 规则文档，可为 {@code null}
     * @param art 艺术表文档，可为 {@code null}
     * @return 艺术节；找不到时为空
     */
    private static Optional<IniSection> structureArtSection(
            String typeName, IniDocument rules, IniDocument art) {
        if (art == null) {
            return Optional.empty();
        }
        Optional<IniSection> artSection = art.section(typeName);
        if (artSection.isEmpty() && rules != null) {
            Optional<IniSection> ruleSection = rules.section(typeName);
            if (ruleSection.isPresent()) {
                String listed = ruleSection.get().get("Image").orElse("").strip();
                if (!listed.isEmpty()) {
                    artSection = art.section(listed);
                }
            }
        }
        return artSection;
    }

    /**
     * 读取建筑某叠加动画槽位的 {@code *ZAdjust}，若建筑节未声明则回退读取动画节自身的 {@code ZAdjust}。
     *
     * @param art 艺术表文档，可为 {@code null}
     * @param typeName 建筑类型名
     * @param animName 动画逻辑名
     * @return {@code ZAdjust} 值；未声明时返回 0
     */
    public static int structureAnimZAdjust(IniDocument art, String typeName, String animName) {
        if (art == null || animName == null || animName.isBlank()) {
            return 0;
        }
        Optional<IniSection> building = art.section(typeName);
        if (building.isPresent()) {
            IniSection section = building.get();
            for (int i = 0; i < ANIM_SLOTS.length; i++) {
                String listed = section.get(ANIM_SLOTS[i]).orElse("").strip();
                if (listed.equalsIgnoreCase(animName)) {
                    OptionalInt value = section.getInt(ANIM_SLOTS[i] + "ZAdjust");
                    if (value.isPresent()) {
                        return value.getAsInt();
                    }
                    break;
                }
            }
        }
        Optional<IniSection> anim = art.section(animName);
        if (anim.isPresent()) {
            OptionalInt value = anim.get().getInt("ZAdjust");
            if (value.isPresent()) {
                return value.getAsInt();
            }
        }
        return 0;
    }

    /**
     * 读取建筑某叠加动画槽位的 {@code *YSort}。正值把排序点向屏幕下方推，使吊臂、雷达等头部压过近处地形。
     *
     * @param art 艺术表文档，可为 {@code null}
     * @param typeName 建筑类型名
     * @param animName 动画逻辑名
     * @return {@code YSort} 像素；未声明时返回 0
     */
    public static int structureAnimYSort(IniDocument art, String typeName, String animName) {
        if (art == null || animName == null || animName.isBlank()) {
            return 0;
        }
        Optional<IniSection> building = art.section(typeName);
        if (building.isPresent()) {
            IniSection section = building.get();
            for (int i = 0; i < ANIM_SLOTS.length; i++) {
                String listed = section.get(ANIM_SLOTS[i]).orElse("").strip();
                if (listed.equalsIgnoreCase(animName)) {
                    OptionalInt value = section.getInt(ANIM_SLOTS[i] + "YSort");
                    if (value.isPresent()) {
                        return value.getAsInt();
                    }
                    break;
                }
            }
        }
        return 0;
    }

    /**
     * 按艺术节 {@code LoopStart}/{@code LoopEnd}/{@code Shadow}/{@code PingPong} 确定活动动画的循环区间。
     *
     * <p>只播放声明的循环段。{@code LoopEnd} 是 1-based 末帧号；按闭区间多播一帧会把后面的损坏帧或空帧卷进来，加速后就像完好与损坏来回闪。
     *
     * @param animArt 动画艺术节，可为 {@code null}
     * @param frameCount SHP 总帧数
     * @return 循环区间，永不为 {@code null}
     */
    public static AnimLoop animLoop(IniSection animArt, int frameCount) {
        boolean shadow = animArt != null && animArt.getBoolean("Shadow", false);
        int bodyFrames = frameCount;
        if (shadow && frameCount >= 2 && (frameCount & 1) == 0) {
            bodyFrames = frameCount / 2;
        }
        if (bodyFrames <= 0) {
            return new AnimLoop(0, 1, false);
        }
        int loopStart = 0;
        int loopEnd = bodyFrames - 1;
        boolean pingPong = false;
        if (animArt != null) {
            loopStart = animArt.getInt("LoopStart", 0);
            int declaredEnd = animArt.getInt("LoopEnd", -1);
            if (declaredEnd > 0) {
                loopEnd = declaredEnd - 1;
            }
            pingPong = animArt.getBoolean("PingPong", false);
        }
        if (loopStart < 0) {
            loopStart = 0;
        }
        if (loopStart >= bodyFrames) {
            loopStart = bodyFrames - 1;
        }
        if (loopEnd < loopStart) {
            loopEnd = loopStart;
        }
        if (loopEnd >= bodyFrames) {
            loopEnd = bodyFrames - 1;
        }
        return new AnimLoop(loopStart, loopEnd - loopStart + 1, pingPong);
    }

    /**
     * 活动动画的循环区间。
     *
     * @param start 循环起始帧，必须非负
     * @param length 循环帧数，必须为正
     * @param pingPong 是否在区间两端折返，而不是单向回绕
     */
    public record AnimLoop(int start, int length, boolean pingPong) {

        /**
         * 校验循环区间。
         *
         * @throws IllegalArgumentException 若起始帧为负或长度非正
         */
        public AnimLoop {
            if (start < 0 || length <= 0) {
                throw new IllegalArgumentException("动画循环区间非法: " + start + "+" + length);
            }
        }
    }

    /**
     * 解析地图 {@code [Structures]} 行的 Health 字段，缺失或非法时缺省为满血 256。
     *
     * @param fields 已按逗号拆分的记录字段，可为 {@code null}
     * @return Health 值
     */
    public static int parseStructureHealth(String[] fields) {
        if (fields == null || fields.length < 3 || !isDecimal(fields[2].strip())) {
            return 256;
        }
        return Integer.parseInt(fields[2].strip());
    }

    /**
     * 读取规则 {@code [AudioVisual]} 中的百分比条件阈值并换算至 0–256 刻度。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param key {@code ConditionYellow} 或 {@code ConditionRed}
     * @param defaultValue 缺省阈值
     * @return 换算后的阈值
     */
    public static int conditionThreshold(IniDocument rules, String key, int defaultValue) {
        if (rules == null || key == null || key.isBlank()) {
            return defaultValue;
        }
        Optional<IniSection> section = rules.section("AudioVisual");
        if (section.isEmpty() || !section.get().contains(key)) {
            return defaultValue;
        }
        String raw = section.get().get(key).orElse("").strip();
        if (raw.endsWith("%")) {
            raw = raw.substring(0, raw.length() - 1).strip();
        }
        if (!isDecimal(raw)) {
            return defaultValue;
        }
        return 256 * Integer.parseInt(raw) / 100;
    }

    /**
     * 判断建筑生命是否已降为废墟状态。
     *
     * @param health 建筑当前生命
     * @return 若生命为 0 返回 {@code true}
     */
    public static boolean isStructureRubble(int health) {
        return health == 0;
    }

    /**
     * 判断建筑主体 SHP 是否具备完整废墟帧并应按废墟形态绘制（{@code Health == 0 && frameCount >= 8}）。
     *
     * @param health 建筑生命
     * @param frameCount SHP 总帧数（含阴影半段）
     * @return 若应以废墟帧及地形盘绘制返回 {@code true}
     */
    public static boolean isRubbleSprite(int health, int frameCount) {
        return isStructureRubble(health) && frameCount >= 8;
    }

    /**
     * 判断废墟建筑是否跳过 {@code DamageFireOffset} 火焰绘制（仅当主体本身至少有 8 个方向/状态帧时跳过）。
     *
     * @param health 建筑生命
     * @param frameCount SHP 总帧数（含阴影半段）
     * @return 若应跳过火焰返回 {@code true}
     */
    public static boolean skipsDamageFires(int health, int frameCount) {
        return isStructureRubble(health) && structureBodyFrameCount(frameCount) >= 8;
    }

    /**
     * 计算建筑 SHP 的主体帧数：偶数帧资源后半段为阴影帧。
     *
     * @param frameCount SHP 总帧数
     * @return 主体帧数
     */
    public static int structureBodyFrameCount(int frameCount) {
        if (frameCount >= 2 && (frameCount & 1) == 0) {
            return frameCount / 2;
        }
        return Math.max(0, frameCount);
    }

    /**
     * 判断建筑主体是否应切换为损坏帧。
     *
     * @param health 建筑当前生命
     * @param yellow {@code ConditionYellow} 阈值
     * @param red {@code ConditionRed} 阈值
     * @param occupied 规则 {@code CanBeOccupied}
     * @param techLevel 规则 {@code TechLevel}
     * @return 若应绘制损坏帧返回 {@code true}
     */
    public static boolean isStructureDamaged(
            int health, int yellow, int red, boolean occupied, int techLevel) {
        if (health > yellow) {
            return false;
        }
        if (health > red && occupied && techLevel < 1) {
            return false;
        }
        return true;
    }

    /**
     * 返回正常或受损状态下的建筑主体帧号。
     *
     * @param frameCount SHP 总帧数
     * @param damaged 是否受损
     * @return 主体帧号
     */
    public static int structureBodyFrame(int frameCount, boolean damaged) {
        if (damaged && frameCount > 1) {
            return 1;
        }
        return 0;
    }

    /**
     * 返回建筑废墟主体帧号 {@code (frameCount / 2) - 1}。
     *
     * @param frameCount SHP 总帧数，应不少于 8
     * @return 废墟帧号
     */
    public static int structureRubbleFrame(int frameCount) {
        return (frameCount / 2) - 1;
    }

    /**
     * 读取指定类型规则节中的整数键值，缺失时返回缺省值。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param typeName 类型名，可为 {@code null}
     * @param key 键名，不得为 {@code null}
     * @param defaultValue 缺省值
     * @return 读出的整数或 {@code defaultValue}
     */
    public static int rulesInt(IniDocument rules, String typeName, String key, int defaultValue) {
        if (rules == null || typeName == null || typeName.isBlank()) {
            return defaultValue;
        }
        Optional<IniSection> section = rules.section(typeName);
        if (section.isEmpty()) {
            return defaultValue;
        }
        return section.get().getInt(key, defaultValue);
    }

    /**
     * 根据建筑受损状态收集指定动画槽位的图像名称。
     *
     * @param images 用于收集结果图像名的集合，不可为 {@code null}
     * @param section 美术配置节，不可为 {@code null}
     * @param slot 动画槽位键名前缀
     * @param damaged 是否处于黄血以下受损状态
     */
    private static void addStructureAnim(
            Set<String> images, IniSection section, String slot, boolean damaged) {
        if (damaged) {
            String damagedName = section.get(slot + "Damaged").orElse("").strip();
            if (!damagedName.isEmpty()) {
                images.add(damagedName);
                return;
            }
        }
        addIfPresent(images, section.get(slot).orElse(""));
    }

    /**
     * 在原始名称非空白时将其写入目标集合。
     *
     * @param images 目标图像名集合，不可为 {@code null}
     * @param raw 待修剪的原始名称，不可为 {@code null}
     */
    private static void addIfPresent(Set<String> images, String raw) {
        String name = raw.strip();
        if (!name.isEmpty()) {
            images.add(name);
        }
    }

    /**
     * 判断字符串是否为可带前导负号的十进制整数文本。
     *
     * @param raw 待检查的字符串，不可为 {@code null}
     * @return 若为合法十进制整数格式则返回 {@code true}
     */
    private static boolean isDecimal(String raw) {
        if (raw.isEmpty()) {
            return false;
        }
        int i = 0;
        if (raw.charAt(0) == '-' && raw.length() > 1) {
            i = 1;
        }
        for (; i < raw.length(); i++) {
            if (raw.charAt(i) < '0' || raw.charAt(i) > '9') {
                return false;
            }
        }
        return true;
    }
}
