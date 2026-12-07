package org.openra2.client.audio;

import java.util.Objects;

/**
 * 一条将要播放或已记录的声音/语音提示。
 *
 * @param kind 提示种类，不得为 {@code null}
 * @param tick 触发该提示的逻辑帧号，必须非负
 * @param subjectId 相关实体、建筑类型或弹道标识
 * @param soundId 可选的 {@code sound(md).ini} 音效键名，无特定原版映射时为 {@code null}
 * @param evaDialogId 可选的 {@code eva(md).ini} 对白键名，非 EVA 语音时为 {@code null}
 * @param gainScale 额外缩放系数，必须有限且非负（默认 {@code 1.0f}）
 */
public record AudioCue(
        AudioCueKind kind,
        long tick,
        int subjectId,
        String soundId,
        String evaDialogId,
        float gainScale) {

    /**
     * 兼容旧版只含种类、帧号与主体标识的三参构造器（音效名置空，音量缩放固定为 {@code 1.0f}）。
     *
     * @param kind 提示种类，不得为 {@code null}
     * @param tick 触发该提示的逻辑帧号，必须非负
     * @param subjectId 相关实体或弹道标识
     */
    public AudioCue(AudioCueKind kind, long tick, int subjectId) {
        this(kind, tick, subjectId, null, null, 1.0f);
    }

    /**
     * 校验声音提示核心参数并标准化可选键值。
     *
     * @throws NullPointerException 若 {@code kind} 为 {@code null}
     * @throws IllegalArgumentException 若帧号为负或音量缩放非有限/负数
     */
    public AudioCue {
        Objects.requireNonNull(kind, "kind");
        if (tick < 0) {
            throw new IllegalArgumentException("提示帧号必须非负: " + tick);
        }
        if (!Float.isFinite(gainScale) || gainScale < 0.0f) {
            throw new IllegalArgumentException("音量缩放系数必须有限且非负: " + gainScale);
        }
        soundId = normalizeOptional(soundId);
        evaDialogId = normalizeOptional(evaDialogId);
    }

    /**
     * 构造绑定指定 {@code sound(md).ini} 逻辑键名的音效或单位语音提示。
     *
     * @param kind 提示种类，不得为 {@code null}
     * @param tick 逻辑帧号
     * @param subjectId 相关对象标识
     * @param soundId 逻辑音效键名，可为 {@code null}
     * @return 新构造的 {@link AudioCue}，永不为 {@code null}
     */
    public static AudioCue ofSound(AudioCueKind kind, long tick, int subjectId, String soundId) {
        return new AudioCue(kind, tick, subjectId, soundId, null, 1.0f);
    }

    /**
     * 构造绑定指定 {@code eva(md).ini} 副官对白键名的 EVA 语音提示。
     *
     * @param kind 提示种类，不得为 {@code null}
     * @param tick 逻辑帧号
     * @param subjectId 相关对象或玩家标识
     * @param evaDialogId EVA 对白键名，可为 {@code null}
     * @return 新构造的 {@link AudioCue}，永不为 {@code null}
     */
    public static AudioCue ofEva(AudioCueKind kind, long tick, int subjectId, String evaDialogId) {
        return new AudioCue(kind, tick, subjectId, null, evaDialogId, 1.0f);
    }

    private static String normalizeOptional(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
