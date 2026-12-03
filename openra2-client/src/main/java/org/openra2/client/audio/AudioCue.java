package org.openra2.client.audio;

import java.util.Objects;

/**
 * 一条将要播放或已记录的声音提示。
 *
 * @param kind 种类，不得为 {@code null}
 * @param tick 触发该提示的逻辑帧号，必须非负
 * @param subjectId 相关实体或弹道标识
 */
public record AudioCue(AudioCueKind kind, long tick, int subjectId) {

    /**
     * 校验提示。
     *
     * @throws NullPointerException 若 {@code kind} 为 {@code null}
     * @throws IllegalArgumentException 若帧号为负
     */
    public AudioCue {
        Objects.requireNonNull(kind, "kind");
        if (tick < 0) {
            throw new IllegalArgumentException("提示帧号必须非负: " + tick);
        }
    }
}
