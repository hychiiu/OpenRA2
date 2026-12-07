package org.openra2.client.audio;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALCCapabilities;
import org.openra2.assets.aud.AudioSample;
import org.openra2.assets.aud.AudioSamples;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 使用 OpenAL 与多声道调度器把快照差异与交互声音变成设备上的多声道原版音效/EVA 对白回放。
 *
 * <p>本类型是仓库中唯一允许调用 OpenAL 的实现。设备不可用或本地库无法加载时，{@link #tryCreate()} 返回空，调用方应改用 {@link
 * RecordingAudioEngine}。
 */
public final class OpenAlAudioEngine implements AudioEngine {

    private static final Logger LOGGER = LoggerFactory.getLogger(OpenAlAudioEngine.class);
    private static final int MAX_CACHED_BUFFERS = 256;

    private final long device;
    private final long context;
    private final Rules rules;
    private final SoundBank soundBank;
    private final int localPlayerId;
    private final String localFaction;
    private final AudioPlaybackPlanner planner;
    private final int[] sources = new int[AudioPlaybackPlanner.TOTAL_CHANNELS];
    private final int[] sourceBoundBuffers = new int[AudioPlaybackPlanner.TOTAL_CHANNELS];
    private final int[] fallbackBuffers;
    private final Map<String, Integer> sampleBufferLru = new LinkedHashMap<>(64, 0.75f, true);
    private final List<Integer> deferredDeleteBuffers = new ArrayList<>();
    private WorldView previous;
    private boolean closed;

    /**
     * 尝试打开默认 OpenAL 设备（无零售声音库时全部使用合成回退音）。失败时不抛出异常。
     *
     * @return 引擎；无法打开设备时为空
     */
    public static Optional<OpenAlAudioEngine> tryCreate() {
        return tryCreate(null, SoundBank.EMPTY, 0, "allied");
    }

    /**
     * 尝试打开默认 OpenAL 设备并绑定零售声音库与规则。失败时不抛出异常，以便无声卡环境退回记录引擎。
     *
     * @param rules 模拟规则表，可为 {@code null}
     * @param soundBank 运行时声音资产库，不得为 {@code null}
     * @param localPlayerId 本地玩家标识
     * @param localFaction 本地玩家阵营标签，可为 {@code null}
     * @return 引擎；无法打开设备或创建上下文时为空
     * @throws NullPointerException 若 {@code soundBank} 为 {@code null}
     */
    public static Optional<OpenAlAudioEngine> tryCreate(
            Rules rules, SoundBank soundBank, int localPlayerId, String localFaction) {
        Objects.requireNonNull(soundBank, "soundBank");
        try {
            long device = org.lwjgl.openal.ALC10.alcOpenDevice((ByteBuffer) null);
            if (device == 0L) {
                LOGGER.info("无法打开 OpenAL 设备，将跳过真实发声");
                return Optional.empty();
            }
            ALCCapabilities capabilities = ALC.createCapabilities(device);
            long context = org.lwjgl.openal.ALC10.alcCreateContext(device, (IntBuffer) null);
            if (context == 0L) {
                org.lwjgl.openal.ALC10.alcCloseDevice(device);
                LOGGER.info("无法创建 OpenAL 上下文，将跳过真实发声");
                return Optional.empty();
            }
            if (!org.lwjgl.openal.ALC10.alcMakeContextCurrent(context)) {
                org.lwjgl.openal.ALC10.alcDestroyContext(context);
                org.lwjgl.openal.ALC10.alcCloseDevice(device);
                LOGGER.info("无法激活 OpenAL 上下文，将跳过真实发声");
                return Optional.empty();
            }
            AL.createCapabilities(capabilities);
            return Optional.of(
                    new OpenAlAudioEngine(
                            device, context, rules, soundBank, localPlayerId, localFaction));
        } catch (UnsatisfiedLinkError | RuntimeException exception) {
            LOGGER.info("加载 OpenAL 失败，将跳过真实发声: {}", exception.toString());
            return Optional.empty();
        }
    }

    private OpenAlAudioEngine(
            long device,
            long context,
            Rules rules,
            SoundBank soundBank,
            int localPlayerId,
            String localFaction) {
        this.device = device;
        this.context = context;
        this.rules = rules;
        this.soundBank = soundBank;
        this.localPlayerId = localPlayerId;
        this.localFaction = localFaction == null ? "allied" : localFaction;
        this.planner = new AudioPlaybackPlanner(soundBank, this.localFaction);

        org.lwjgl.openal.AL10.alGenSources(sources);
        AudioCueKind[] kinds = AudioCueKind.values();
        this.fallbackBuffers = new int[kinds.length];
        org.lwjgl.openal.AL10.alGenBuffers(fallbackBuffers);
        for (int i = 0; i < kinds.length; i++) {
            short[] pcm = SyntheticTones.pcm(kinds[i]);
            uploadPcmBuffer(fallbackBuffers[i], pcm, SyntheticTones.SAMPLE_RATE, 1);
        }
    }

    @Override
    public synchronized void consume(WorldView view) {
        Objects.requireNonNull(view, "view");
        ensureOpen();
        List<AudioCue> cues =
                AudioCues.diff(
                        previous, view, rules, soundBank.catalog(), localPlayerId, localFaction);
        previous = view;
        long nowNanos = System.nanoTime();
        for (int i = 0; i < cues.size(); i++) {
            planner.plan(cues.get(i), nowNanos).ifPresent(this::playCommand);
        }
        drainPending(nowNanos);
        reclaimDeferredBuffers();
    }

    @Override
    public synchronized void trigger(AudioCue cue) {
        Objects.requireNonNull(cue, "cue");
        ensureOpen();
        long nowNanos = System.nanoTime();
        planner.plan(cue, nowNanos).ifPresent(this::playCommand);
        drainPending(nowNanos);
        reclaimDeferredBuffers();
    }

    @Override
    public synchronized void poll(long nowNanos) {
        ensureOpen();
        drainPending(nowNanos);
        reclaimDeferredBuffers();
    }

    @Override
    public synchronized boolean isClosed() {
        return closed;
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        for (int i = 0; i < sources.length; i++) {
            org.lwjgl.openal.AL10.alSourceStop(sources[i]);
            org.lwjgl.openal.AL10.alSourcei(sources[i], org.lwjgl.openal.AL10.AL_BUFFER, 0);
        }
        org.lwjgl.openal.AL10.alDeleteSources(sources);
        org.lwjgl.openal.AL10.alDeleteBuffers(fallbackBuffers);
        for (Integer bufferId : sampleBufferLru.values()) {
            org.lwjgl.openal.AL10.alDeleteBuffers(bufferId);
        }
        sampleBufferLru.clear();
        for (int i = 0; i < deferredDeleteBuffers.size(); i++) {
            org.lwjgl.openal.AL10.alDeleteBuffers(deferredDeleteBuffers.get(i));
        }
        deferredDeleteBuffers.clear();
        org.lwjgl.openal.ALC10.alcMakeContextCurrent(0L);
        org.lwjgl.openal.ALC10.alcDestroyContext(context);
        org.lwjgl.openal.ALC10.alcCloseDevice(device);
    }

    private void drainPending(long nowNanos) {
        Optional<AudioPlaybackPlanner.PlaybackCommand> pending =
                planner.pollPendingSpeech(nowNanos);
        while (pending.isPresent()) {
            playCommand(pending.get());
            pending = planner.pollPendingSpeech(nowNanos);
        }
    }

    private void playCommand(AudioPlaybackPlanner.PlaybackCommand cmd) {
        int bufferId = resolveBuffer(cmd);
        int source = sources[cmd.channelIndex()];
        org.lwjgl.openal.AL10.alSourceStop(source);
        org.lwjgl.openal.AL10.alSourcei(source, org.lwjgl.openal.AL10.AL_BUFFER, bufferId);
        sourceBoundBuffers[cmd.channelIndex()] = bufferId;
        org.lwjgl.openal.AL10.alSourcef(source, org.lwjgl.openal.AL10.AL_GAIN, cmd.gain());
        org.lwjgl.openal.AL10.alSourcei(
                source,
                org.lwjgl.openal.AL10.AL_LOOPING,
                cmd.loop() ? org.lwjgl.openal.AL10.AL_TRUE : org.lwjgl.openal.AL10.AL_FALSE);
        org.lwjgl.openal.AL10.alSourcePlay(source);
    }

    private int resolveBuffer(AudioPlaybackPlanner.PlaybackCommand cmd) {
        AudioSample sample = cmd.sample();
        if (sample == null || sample.frameCount() <= 0) {
            return fallbackBuffers[indexOf(cmd.fallbackKind())];
        }
        Integer cached = sampleBufferLru.get(cmd.cacheKey());
        if (cached != null) {
            return cached;
        }
        if (sampleBufferLru.size() >= MAX_CACHED_BUFFERS) {
            Iterator<Map.Entry<String, Integer>> it = sampleBufferLru.entrySet().iterator();
            if (it.hasNext()) {
                int evicted = it.next().getValue();
                it.remove();
                if (isBoundToAnySource(evicted)) {
                    deferredDeleteBuffers.add(evicted);
                } else {
                    org.lwjgl.openal.AL10.alDeleteBuffers(evicted);
                }
            }
        }
        int bufferId = org.lwjgl.openal.AL10.alGenBuffers();
        short[] interleaved = AudioSamples.toInterleavedPcm(sample);
        uploadPcmBuffer(bufferId, interleaved, sample.sampleRate(), sample.channelCount());
        sampleBufferLru.put(cmd.cacheKey(), bufferId);
        return bufferId;
    }

    private void reclaimDeferredBuffers() {
        for (int i = deferredDeleteBuffers.size() - 1; i >= 0; i--) {
            int bufferId = deferredDeleteBuffers.get(i);
            if (!isBoundToAnySource(bufferId)) {
                org.lwjgl.openal.AL10.alDeleteBuffers(bufferId);
                deferredDeleteBuffers.remove(i);
            }
        }
    }

    private boolean isBoundToAnySource(int bufferId) {
        for (int i = 0; i < sourceBoundBuffers.length; i++) {
            if (sourceBoundBuffers[i] == bufferId) {
                return true;
            }
        }
        return false;
    }

    private static void uploadPcmBuffer(int bufferId, short[] pcm, int sampleRate, int channels) {
        int format =
                channels == 2
                        ? org.lwjgl.openal.AL10.AL_FORMAT_STEREO16
                        : org.lwjgl.openal.AL10.AL_FORMAT_MONO16;
        ShortBuffer data = org.lwjgl.system.MemoryUtil.memAllocShort(pcm.length);
        data.put(pcm).flip();
        try {
            org.lwjgl.openal.AL10.alBufferData(bufferId, format, data, sampleRate);
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(data);
        }
    }

    /** 返回提示种类在缓冲数组中的下标，不使用 {@code Enum.ordinal()}。 */
    private static int indexOf(AudioCueKind kind) {
        AudioCueKind[] kinds = AudioCueKind.values();
        for (int i = 0; i < kinds.length; i++) {
            if (kinds[i] == kind) {
                return i;
            }
        }
        throw new IllegalArgumentException("未知声音提示: " + kind);
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("音频引擎已经关闭");
        }
    }
}
