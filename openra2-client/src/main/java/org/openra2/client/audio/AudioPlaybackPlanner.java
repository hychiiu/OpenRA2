package org.openra2.client.audio;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.aud.AudioSample;
import org.openra2.mod.retail.RetailAudioCatalog;

/**
 * 后端无关的多声道混音调度器：把 {@link AudioCue} 解析为 24 声道（22 个并发音效声道 + 2 个专用语音/EVA 声道）上的可执行 {@link
 * PlaybackCommand}。
 *
 * <p>本类不触碰任何 OpenAL 原生 API，完整承接 40ms 去重窗口、原版 {@code Limit} 并发限制、优先级抢占与 EVA 串行队列。
 */
public final class AudioPlaybackPlanner {

    /** 并发音效通道数量（下标 {@code [0, 21]}）。 */
    public static final int SFX_CHANNELS = 22;

    /** 专用语音通道数量（通道 22 归 EVA 串行播报，通道 23 归单位语音确认）。 */
    public static final int SPEECH_CHANNELS = 2;

    /** 总声道数（24）。 */
    public static final int TOTAL_CHANNELS = SFX_CHANNELS + SPEECH_CHANNELS;

    /** 同组音效的防连击去重窗口（40 毫秒）。 */
    public static final long DEDUP_WINDOW_NANOS = 40_000_000L;

    /** EVA 语音忙碌时允许排队等待的上限。 */
    public static final int MAX_PENDING_EVA = 4;

    private static final int EVA_CHANNEL = SFX_CHANNELS;
    private static final int VOICE_CHANNEL = SFX_CHANNELS + 1;

    /**
     * 已调度好的单条播放指令。
     *
     * @param channelIndex 目标物理音源下标，位于 {@code [0, TOTAL_CHANNELS)}
     * @param cacheKey 音频缓存键，不得为空白
     * @param sample 解码后的零售样本；缺失零售数据时为 {@code null}，回退 {@link #fallbackKind()}
     * @param fallbackKind 无零售样本时使用的合成回退提示种类，不得为 {@code null}
     * @param gain 线性播放增益（非负有限浮点数）
     * @param loop 是否循环
     * @param speech 是否占用了语音或 EVA 通道
     * @param priority 调度优先级
     * @param groupKey 用于去重与并发上限统计的逻辑组键，不得为 {@code null}
     */
    public record PlaybackCommand(
            int channelIndex,
            String cacheKey,
            AudioSample sample,
            AudioCueKind fallbackKind,
            float gain,
            boolean loop,
            boolean speech,
            int priority,
            String groupKey) {

        /**
         * 校验播放指令参数合法。
         *
         * @throws NullPointerException 若必选对象为 {@code null}
         * @throws IllegalArgumentException 若通道越界、缓存键空白或增益非法
         */
        public PlaybackCommand {
            if (channelIndex < 0 || channelIndex >= TOTAL_CHANNELS) {
                throw new IllegalArgumentException("声道下标越界: " + channelIndex);
            }
            Objects.requireNonNull(cacheKey, "cacheKey");
            Objects.requireNonNull(fallbackKind, "fallbackKind");
            Objects.requireNonNull(groupKey, "groupKey");
            if (cacheKey.isBlank()) {
                throw new IllegalArgumentException("缓存键不能为空白");
            }
            if (!Float.isFinite(gain) || gain < 0.0f) {
                throw new IllegalArgumentException("增益必须有限且非负: " + gain);
            }
        }
    }

    private final SoundBank soundBank;
    private final String faction;
    private final long[] channelEndNanos = new long[TOTAL_CHANNELS];
    private final int[] channelPriority = new int[TOTAL_CHANNELS];
    private final String[] channelGroupKeys = new String[TOTAL_CHANNELS];
    private final boolean[] channelLooping = new boolean[TOTAL_CHANNELS];
    private final Map<String, Long> lastPlayedNanosByGroup = new HashMap<>();
    private final Map<String, Integer> variantCounters = new HashMap<>();
    private final Deque<AudioCue> pendingEva = new ArrayDeque<>();

    /**
     * 构造音频调度器。
     *
     * @param soundBank 运行时声音资产库，为 {@code null} 时退回 {@link SoundBank#EMPTY}
     * @param faction 本地玩家阵营标签，为 {@code null} 时按 {@code allied} 处理
     */
    public AudioPlaybackPlanner(SoundBank soundBank, String faction) {
        this.soundBank = soundBank == null ? SoundBank.EMPTY : soundBank;
        this.faction = (faction == null || faction.isBlank()) ? "allied" : faction;
    }

    /**
     * 根据当前墙钟时间、声道占用、去重与限流规则为给定提示生成播放指令；若被去重、排队或全通道被更高优先级占满则返回空。
     *
     * @param cue 声音或语音提示，不得为 {@code null}
     * @param nowNanos 当前单调纳秒时间戳
     * @return 调度就绪的播放指令，或为空
     * @throws NullPointerException 若 {@code cue} 为 {@code null}
     */
    public Optional<PlaybackCommand> plan(AudioCue cue, long nowNanos) {
        Objects.requireNonNull(cue, "cue");
        if (isEvaCue(cue)) {
            return planEva(cue, nowNanos);
        }
        if (isUnitVoiceCue(cue)) {
            return planUnitVoice(cue, nowNanos);
        }
        return planSfx(cue, nowNanos);
    }

    /**
     * 当 EVA 语音通道已经播完上一条对白时，弹出排队中的下一条 EVA 语音指令。
     *
     * @param nowNanos 当前单调纳秒时间戳
     * @return 待播报指令；无排队或上一条仍未播完时为空
     */
    public Optional<PlaybackCommand> pollPendingSpeech(long nowNanos) {
        if (pendingEva.isEmpty() || nowNanos < channelEndNanos[EVA_CHANNEL]) {
            return Optional.empty();
        }
        AudioCue next = pendingEva.pollFirst();
        return Optional.of(dispatchEvaOnChannel(next, nowNanos));
    }

    /**
     * 返回当前等待 EVA 通道空闲的排队对白数。
     *
     * @return 队列长度，恒为非负
     */
    public int pendingEvaCount() {
        return pendingEva.size();
    }

    private Optional<PlaybackCommand> planEva(AudioCue cue, long nowNanos) {
        String key = evaGroupKey(cue);
        Long last = lastPlayedNanosByGroup.get(key);
        if (last != null && nowNanos >= last && (nowNanos - last) < DEDUP_WINDOW_NANOS) {
            return Optional.empty();
        }
        if (nowNanos < channelEndNanos[EVA_CHANNEL]) {
            if (!isEvaQueuedOrPlaying(key, nowNanos) && pendingEva.size() < MAX_PENDING_EVA) {
                pendingEva.addLast(cue);
            }
            return Optional.empty();
        }
        return Optional.of(dispatchEvaOnChannel(cue, nowNanos));
    }

    private PlaybackCommand dispatchEvaOnChannel(AudioCue cue, long nowNanos) {
        String dialogId = resolveEvaDialogId(cue);
        String key = evaGroupKey(cue);
        Optional<RetailAudioCatalog.EvaDialogSpec> dialogOpt =
                dialogId == null ? Optional.empty() : soundBank.catalog().evaDialog(dialogId);
        AudioSample sample = null;
        String chosenStem = null;
        int priority = 50;
        if (dialogOpt.isPresent()) {
            RetailAudioCatalog.EvaDialogSpec spec = dialogOpt.get();
            priority = spec.priority();
            Optional<String> stemOpt = spec.stemForFaction(faction);
            if (stemOpt.isPresent()) {
                chosenStem = stemOpt.get();
                sample = soundBank.loadSample(chosenStem).orElse(null);
            }
        }
        String cacheKey =
                sample != null && chosenStem != null
                        ? "sample:" + chosenStem.toLowerCase(Locale.ROOT)
                        : "tone:" + cue.kind().name();
        PlaybackCommand cmd =
                new PlaybackCommand(
                        EVA_CHANNEL,
                        cacheKey,
                        sample,
                        cue.kind(),
                        cue.gainScale(),
                        false,
                        true,
                        priority,
                        key);
        recordChannelStart(EVA_CHANNEL, cmd, nowNanos);
        lastPlayedNanosByGroup.put(key, nowNanos);
        return cmd;
    }

    private Optional<PlaybackCommand> planUnitVoice(AudioCue cue, long nowNanos) {
        String soundId = cue.soundId();
        String key =
                "voice:"
                        + cue.kind().name()
                        + ":"
                        + (soundId == null ? "" : soundId.toLowerCase(Locale.ROOT));
        Long last = lastPlayedNanosByGroup.get(key);
        if (last != null && nowNanos >= last && (nowNanos - last) < DEDUP_WINDOW_NANOS) {
            return Optional.empty();
        }
        ResolvedSound resolved = resolveSound(cue, 60);
        PlaybackCommand cmd =
                new PlaybackCommand(
                        VOICE_CHANNEL,
                        resolved.cacheKey,
                        resolved.sample,
                        cue.kind(),
                        resolved.gain,
                        false,
                        true,
                        resolved.priority,
                        key);
        recordChannelStart(VOICE_CHANNEL, cmd, nowNanos);
        lastPlayedNanosByGroup.put(key, nowNanos);
        return Optional.of(cmd);
    }

    private Optional<PlaybackCommand> planSfx(AudioCue cue, long nowNanos) {
        String key = sfxGroupKey(cue);
        Long last = lastPlayedNanosByGroup.get(key);
        if (last != null && nowNanos >= last && (nowNanos - last) < DEDUP_WINDOW_NANOS) {
            return Optional.empty();
        }
        ResolvedSound resolved = resolveSound(cue, defaultPriority(cue.kind()));
        if (resolved.limit > 0 && countActiveInGroup(key, nowNanos) >= resolved.limit) {
            return Optional.empty();
        }
        int targetChannel = allocateSfxChannel(resolved.priority, nowNanos);
        if (targetChannel < 0) {
            return Optional.empty();
        }
        PlaybackCommand cmd =
                new PlaybackCommand(
                        targetChannel,
                        resolved.cacheKey,
                        resolved.sample,
                        cue.kind(),
                        resolved.gain,
                        resolved.loop,
                        false,
                        resolved.priority,
                        key);
        recordChannelStart(targetChannel, cmd, nowNanos);
        lastPlayedNanosByGroup.put(key, nowNanos);
        return Optional.of(cmd);
    }

    private ResolvedSound resolveSound(AudioCue cue, int fallbackPriority) {
        String soundId = cue.soundId();
        Optional<RetailAudioCatalog.SoundSpec> specOpt =
                soundId == null ? Optional.empty() : soundBank.catalog().sound(soundId);
        AudioSample sample = null;
        String chosenStem = null;
        int priority = fallbackPriority;
        int limit = 0;
        float gain = cue.gainScale();
        boolean loop = false;
        if (specOpt.isPresent()) {
            RetailAudioCatalog.SoundSpec spec = specOpt.get();
            priority = spec.priority();
            limit = spec.limit();
            gain = spec.gain() * cue.gainScale();
            loop = spec.loop();
            List<String> stems = spec.sampleStems();
            if (!stems.isEmpty()) {
                int index = 0;
                if (spec.random() && stems.size() > 1) {
                    String counterKey = spec.id().toLowerCase(Locale.ROOT);
                    int next = variantCounters.getOrDefault(counterKey, 0);
                    index = next % stems.size();
                    variantCounters.put(counterKey, next + 1);
                }
                chosenStem = stems.get(index);
                sample = soundBank.loadSample(chosenStem).orElse(null);
            }
        } else if (soundId != null) {
            chosenStem = soundId.toLowerCase(Locale.ROOT);
            sample = soundBank.loadSample(chosenStem).orElse(null);
        }
        String cacheKey =
                sample != null && chosenStem != null
                        ? "sample:" + chosenStem.toLowerCase(Locale.ROOT)
                        : "tone:" + cue.kind().name();
        return new ResolvedSound(sample, cacheKey, priority, limit, gain, loop);
    }

    private int allocateSfxChannel(int priority, long nowNanos) {
        for (int i = 0; i < SFX_CHANNELS; i++) {
            if (!channelLooping[i] && nowNanos >= channelEndNanos[i]) {
                return i;
            }
        }
        int bestChannel = -1;
        int lowestPriority = Integer.MAX_VALUE;
        long earliestEnd = Long.MAX_VALUE;
        for (int i = 0; i < SFX_CHANNELS; i++) {
            int p = channelPriority[i];
            long end = channelLooping[i] ? Long.MAX_VALUE : channelEndNanos[i];
            if (p < lowestPriority || (p == lowestPriority && end < earliestEnd)) {
                lowestPriority = p;
                earliestEnd = end;
                bestChannel = i;
            }
        }
        return (bestChannel >= 0 && lowestPriority < priority) ? bestChannel : -1;
    }

    private int countActiveInGroup(String groupKey, long nowNanos) {
        int active = 0;
        for (int i = 0; i < SFX_CHANNELS; i++) {
            if (groupKey.equals(channelGroupKeys[i])
                    && (channelLooping[i] || nowNanos < channelEndNanos[i])) {
                active++;
            }
        }
        return active;
    }

    private boolean isEvaQueuedOrPlaying(String groupKey, long nowNanos) {
        if (nowNanos < channelEndNanos[EVA_CHANNEL]
                && groupKey.equals(channelGroupKeys[EVA_CHANNEL])) {
            return true;
        }
        for (AudioCue queued : pendingEva) {
            if (groupKey.equals(evaGroupKey(queued))) {
                return true;
            }
        }
        return false;
    }

    private void recordChannelStart(int channelIndex, PlaybackCommand cmd, long nowNanos) {
        channelGroupKeys[channelIndex] = cmd.groupKey();
        channelPriority[channelIndex] = cmd.priority();
        channelLooping[channelIndex] = cmd.loop();
        channelEndNanos[channelIndex] = nowNanos + durationNanos(cmd.sample(), cmd.fallbackKind());
    }

    private static long durationNanos(AudioSample sample, AudioCueKind fallbackKind) {
        if (sample != null) {
            int frames = Math.max(1, sample.frameCount());
            int rate = Math.max(1, sample.sampleRate());
            return Math.max(1_000_000L, (long) ((frames * 1_000_000_000.0) / rate));
        }
        short[] pcm = SyntheticTones.pcm(fallbackKind);
        return Math.max(
                1_000_000L, (long) ((pcm.length * 1_000_000_000.0) / SyntheticTones.SAMPLE_RATE));
    }

    private static boolean isEvaCue(AudioCue cue) {
        if (cue.evaDialogId() != null) {
            return true;
        }
        return switch (cue.kind()) {
            case EVA_BUILDING,
                    EVA_UNIT_READY,
                    EVA_CONSTRUCTION_COMPLETE,
                    EVA_LOW_POWER,
                    EVA_INSUFFICIENT_FUNDS,
                    EVA_VICTORY,
                    EVA_DEFEAT ->
                    true;
            default -> false;
        };
    }

    private static boolean isUnitVoiceCue(AudioCue cue) {
        return cue.kind() == AudioCueKind.VOICE_SELECT
                || cue.kind() == AudioCueKind.VOICE_MOVE
                || cue.kind() == AudioCueKind.VOICE_ATTACK;
    }

    private static String resolveEvaDialogId(AudioCue cue) {
        if (cue.evaDialogId() != null) {
            return cue.evaDialogId();
        }
        return switch (cue.kind()) {
            case EVA_BUILDING -> "EVA_Building";
            case EVA_UNIT_READY -> "EVA_UnitReady";
            case EVA_CONSTRUCTION_COMPLETE -> "EVA_ConstructionComplete";
            case EVA_LOW_POWER -> "EVA_LowPower";
            case EVA_INSUFFICIENT_FUNDS -> "EVA_InsufficientFunds";
            case EVA_VICTORY -> "EVA_MissionAccomplished";
            case EVA_DEFEAT -> "EVA_YouHaveLost";
            default -> null;
        };
    }

    private static String evaGroupKey(AudioCue cue) {
        String id = resolveEvaDialogId(cue);
        return id == null ? "eva:" + cue.kind().name() : "eva:" + id.toLowerCase(Locale.ROOT);
    }

    private static String sfxGroupKey(AudioCue cue) {
        return cue.soundId() != null
                ? "sfx:" + cue.soundId().toLowerCase(Locale.ROOT)
                : "kind:" + cue.kind().name();
    }

    private static int defaultPriority(AudioCueKind kind) {
        return switch (kind) {
            case DEATH -> 25;
            case FIRE -> 15;
            case PRODUCED -> 30;
            case UI_PLACE, UI_SELL, UI_REPAIR, UI_CANCEL, UI_CLICK -> 70;
            default -> 20;
        };
    }

    private record ResolvedSound(
            AudioSample sample,
            String cacheKey,
            int priority,
            int limit,
            float gain,
            boolean loop) {}
}
