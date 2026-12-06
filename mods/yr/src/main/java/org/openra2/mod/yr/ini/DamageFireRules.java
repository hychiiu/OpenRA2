package org.openra2.mod.yr.ini;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 解析受损建筑火焰动画名单、阈值判断、锚点偏移与静态循环帧规则。
 *
 * <p>火焰动画来自 {@code [AudioVisual] DamageFireTypes}（缺省 {@code FIRE01,FIRE02,FIRE03}）。建筑上的各火焰锚点从
 * {@code DamageFireOffset0}、{@code DamageFireOffset1}… 依次读取。
 */
public final class DamageFireRules {

    /** 规则未配置 {@code DamageFireTypes} 时的缺省名单。 */
    public static final List<String> DEFAULT_FIRE_TYPES = List.of("FIRE01", "FIRE02", "FIRE03");

    /** 禁止实例化。 */
    private DamageFireRules() {}

    /**
     * 建筑艺术节里声明的单处火焰像素偏移。
     *
     * @param artX 艺术节水平偏移
     * @param artY 艺术节垂直偏移
     */
    public record Offset(int artX, int artY) {}

    /**
     * 判断建筑是否应当冒火。废墟不算；可驻守建筑以 {@code ConditionRed} 为门槛，其余建筑以 {@code ConditionYellow} 为门槛。
     *
     * @param health 当前生命，0–256
     * @param rubble 是否已画成废墟
     * @param occupied 规则 {@code CanBeOccupied}
     * @param yellow {@code ConditionYellow} 生命阈值
     * @param red {@code ConditionRed} 生命阈值
     * @return 若应绘制火焰返回 {@code true}
     */
    public static boolean isOnFire(
            int health, boolean rubble, boolean occupied, int yellow, int red) {
        if (rubble) {
            return false;
        }
        int threshold = occupied ? red : yellow;
        return health <= threshold;
    }

    /**
     * 从规则 {@code [AudioVisual] DamageFireTypes} 读取火焰动画逻辑名。
     *
     * @param rules 规则文档，可为 {@code null}
     * @return 动画逻辑名列表，永不为 {@code null} 或空
     */
    public static List<String> fireTypeNames(IniDocument rules) {
        if (rules != null) {
            Optional<IniSection> section = rules.section("AudioVisual");
            if (section.isPresent()) {
                String raw = section.get().get("DamageFireTypes").orElse("").strip();
                if (!raw.isEmpty()) {
                    String[] parts = splitCommaOrDot(raw);
                    List<String> names = new ArrayList<>();
                    for (int i = 0; i < parts.length; i++) {
                        String name = parts[i].strip();
                        if (!name.isEmpty()) {
                            names.add(name);
                        }
                    }
                    if (!names.isEmpty()) {
                        return List.copyOf(names);
                    }
                }
            }
        }
        return DEFAULT_FIRE_TYPES;
    }

    /**
     * 计算第 {@code offsetIndex} 处火焰使用的动画名，从起始下标开始轮转。
     *
     * @param fireTypes 火焰类型名单，不得为 {@code null} 或空
     * @param startIndex 整座建筑共用的起始下标
     * @param offsetIndex 第几个 {@code DamageFireOffset}
     * @return 火焰逻辑名，永不为 {@code null}
     * @throws NullPointerException 若 {@code fireTypes} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code fireTypes} 为空
     */
    public static String fireTypeAt(List<String> fireTypes, int startIndex, int offsetIndex) {
        Objects.requireNonNull(fireTypes, "fireTypes");
        if (fireTypes.isEmpty()) {
            throw new IllegalArgumentException("火焰类型名单不能为空");
        }
        int size = fireTypes.size();
        int index = Math.floorMod(startIndex + offsetIndex, size);
        return fireTypes.get(index);
    }

    /**
     * 在火焰动画循环区间里选定确定性代表帧，供静态场景使用。
     *
     * <p>若未配置或配置非正 {@code LoopEnd}，按动画阶段约定依次回退至 {@code End} 与主体帧数，再取循环区间中点。若艺术节包含 {@code
     * Shadow=yes} 且总帧数为偶数，只在前一半主体帧范围内选取。
     *
     * @param fireArt 火焰艺术节，可为 {@code null}
     * @param frameCount SHP 总帧数
     * @return 帧号，永不为负
     */
    public static int loopFrame(IniSection fireArt, int frameCount) {
        int loopStart = 0;
        int loopEnd = 0;
        int end = 0;
        boolean shadow = false;
        if (fireArt != null) {
            loopStart = fireArt.getInt("LoopStart", 0);
            loopEnd = fireArt.getInt("LoopEnd", 0);
            end = fireArt.getInt("End", 0);
            shadow = fireArt.getBoolean("Shadow", false);
        }
        int bodyFrames = frameCount;
        if (shadow && frameCount >= 2 && (frameCount & 1) == 0) {
            bodyFrames = frameCount / 2;
        }
        if (bodyFrames <= 0) {
            return 0;
        }
        if (end <= 0) {
            end = bodyFrames;
        }
        if (loopEnd <= 0) {
            loopEnd = end;
        }
        int lo = Math.min(loopStart, loopEnd);
        int span = Math.abs(loopEnd - loopStart);
        int frame = span <= 0 ? lo : lo + span / 2;
        if (frame < 0) {
            return 0;
        }
        if (frame >= bodyFrames) {
            return bodyFrames - 1;
        }
        return frame;
    }

    /**
     * 读取建筑艺术节里连续声明的 {@code DamageFireOffset0}、{@code DamageFireOffset1}…，遇到缺项为止。
     *
     * @param art 建筑艺术节，可为 {@code null}
     * @return 火焰偏移列表，永不为 {@code null}
     */
    public static List<Offset> offsets(IniSection art) {
        if (art == null) {
            return List.of();
        }
        List<Offset> offsets = new ArrayList<>();
        for (int index = 0; ; index++) {
            String raw = art.get("DamageFireOffset" + index).orElse("").strip();
            if (raw.isEmpty()) {
                break;
            }
            int[] pair = parsePair(raw);
            if (pair == null) {
                break;
            }
            offsets.add(new Offset(pair[0], pair[1]));
        }
        return List.copyOf(offsets);
    }

    /**
     * 解析 {@code Foundation=WxH} 或 {@code W,H}；无效或缺失时返回 {@code {1, 1}}。
     *
     * @param raw 占地文本，可为 {@code null}
     * @return 长度为 2 的 {@code {width, height}} 数组，永不为 {@code null}
     */
    public static int[] parseFoundation(String raw) {
        if (raw == null || raw.isBlank()) {
            return new int[] {1, 1};
        }
        String normalized = raw.strip().replace(',', 'x');
        int[] parsed = IniValueParser.parseFoundation(normalized);
        return parsed.length == 2 ? parsed : new int[] {1, 1};
    }

    /**
     * 按逗号或小数点拆分原始文本片段。
     *
     * @param raw 待拆分的原始字符串，不可为 {@code null}
     * @return 拆分后的字符串数组，永不为 {@code null}
     */
    private static String[] splitCommaOrDot(String raw) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch == ',' || ch == '.') {
                parts.add(raw.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(raw.substring(start));
        return parts.toArray(new String[0]);
    }

    /**
     * 从文本中解析前两个整数构成的二维像素坐标对。
     *
     * @param raw 原始像素偏移文本，不可为 {@code null}
     * @return 长度为 2 的整数数组；格式不足两项或解析失败时返回 {@code null}
     */
    private static int[] parsePair(String raw) {
        String[] parts = splitCommaOrDot(raw);
        List<String> numbers = new ArrayList<>();
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i].strip();
            if (!part.isEmpty()) {
                numbers.add(part);
            }
        }
        if (numbers.size() < 2) {
            return null;
        }
        try {
            return new int[] {Integer.parseInt(numbers.get(0)), Integer.parseInt(numbers.get(1))};
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
