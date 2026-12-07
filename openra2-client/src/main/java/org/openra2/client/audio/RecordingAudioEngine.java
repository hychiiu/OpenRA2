package org.openra2.client.audio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.LongSupplier;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 纯软件音频引擎：记录将要播放的提示与 {@link AudioPlaybackPlanner.PlaybackCommand}，不向任何音频设备发声。
 *
 * <p>用于没有声卡的测试与工具验收。提示只由连续两份 {@link WorldView} 的可观察差异与外部主动触发决定。
 */
public final class RecordingAudioEngine implements AudioEngine {

    private static final Logger LOGGER = LoggerFactory.getLogger(RecordingAudioEngine.class);

    private final Rules rules;
    private final SoundBank soundBank;
    private final int localPlayerId;
    private final String localFaction;
    private final boolean retailDiff;
    private final AudioPlaybackPlanner planner;
    private final LongSupplier nanoClock;
    private final List<AudioCue> cues = new ArrayList<>();
    private final List<AudioPlaybackPlanner.PlaybackCommand> plannedCommands = new ArrayList<>();
    private WorldView previous;
    private boolean closed;

    /** 构造默认兼容模式的空记录引擎（仅通过两参数 {@link AudioCues#diff} 收集基础差异）。 */
    public RecordingAudioEngine() {
        this.rules = null;
        this.soundBank = SoundBank.EMPTY;
        this.localPlayerId = 0;
        this.localFaction = "allied";
        this.retailDiff = false;
        this.planner = new AudioPlaybackPlanner(SoundBank.EMPTY, "allied");
        this.nanoClock = System::nanoTime;
    }

    /**
     * 构造启用零售目录匹配与多声道调度记录的软件音频引擎。
     *
     * @param rules 模拟规则表，可为 {@code null}
     * @param soundBank 运行时声音资产库，不得为 {@code null}
     * @param localPlayerId 本地玩家标识
     * @param localFaction 本地玩家阵营标签，可为 {@code null}
     * @throws NullPointerException 若 {@code soundBank} 为 {@code null}
     */
    public RecordingAudioEngine(
            Rules rules, SoundBank soundBank, int localPlayerId, String localFaction) {
        this(rules, soundBank, localPlayerId, localFaction, System::nanoTime);
    }

    /**
     * 构造使用自定义单调时钟的零售音频记录引擎，便于确定性测试去重与 EVA 串行调度。
     *
     * @param rules 模拟规则表，可为 {@code null}
     * @param soundBank 运行时声音资产库，不得为 {@code null}
     * @param localPlayerId 本地玩家标识
     * @param localFaction 本地玩家阵营标签，可为 {@code null}
     * @param nanoClock 单调纳秒时钟源，不得为 {@code null}
     * @throws NullPointerException 若 {@code soundBank} 或 {@code nanoClock} 为 {@code null}
     */
    public RecordingAudioEngine(
            Rules rules,
            SoundBank soundBank,
            int localPlayerId,
            String localFaction,
            LongSupplier nanoClock) {
        this.rules = rules;
        this.soundBank = Objects.requireNonNull(soundBank, "soundBank");
        this.localPlayerId = localPlayerId;
        this.localFaction = localFaction == null ? "allied" : localFaction;
        this.retailDiff = true;
        this.planner = new AudioPlaybackPlanner(soundBank, this.localFaction);
        this.nanoClock = Objects.requireNonNull(nanoClock, "nanoClock");
    }

    @Override
    public synchronized void consume(WorldView view) {
        Objects.requireNonNull(view, "view");
        ensureOpen();
        List<AudioCue> fresh =
                retailDiff
                        ? AudioCues.diff(
                                previous,
                                view,
                                rules,
                                soundBank.catalog(),
                                localPlayerId,
                                localFaction)
                        : AudioCues.diff(previous, view);
        previous = view;
        long nowNanos = nanoClock.getAsLong();
        for (int i = 0; i < fresh.size(); i++) {
            AudioCue cue = fresh.get(i);
            cues.add(cue);
            planner.plan(cue, nowNanos).ifPresent(plannedCommands::add);
        }
        drainPending(nowNanos);
        if (!fresh.isEmpty() && LOGGER.isDebugEnabled()) {
            LOGGER.debug("记录 {} 条声音提示，帧 {}", fresh.size(), view.tick());
        }
    }

    @Override
    public synchronized void trigger(AudioCue cue) {
        Objects.requireNonNull(cue, "cue");
        ensureOpen();
        long nowNanos = nanoClock.getAsLong();
        cues.add(cue);
        planner.plan(cue, nowNanos).ifPresent(plannedCommands::add);
        drainPending(nowNanos);
    }

    @Override
    public synchronized void poll(long nowNanos) {
        ensureOpen();
        drainPending(nowNanos);
    }

    /**
     * 返回已经记录的全部提示，按发现或触发顺序排列。
     *
     * @return 不可变视图，永不为 {@code null}
     */
    public synchronized List<AudioCue> cues() {
        return Collections.unmodifiableList(new ArrayList<>(cues));
    }

    /**
     * 返回通过 {@link AudioPlaybackPlanner} 实际排程的播放指令序列。
     *
     * @return 不可变播放指令列表，永不为 {@code null}
     */
    public synchronized List<AudioPlaybackPlanner.PlaybackCommand> plannedCommands() {
        return Collections.unmodifiableList(new ArrayList<>(plannedCommands));
    }

    /**
     * 统计指定种类的提示数量。
     *
     * @param kind 种类，不得为 {@code null}
     * @return 数量，恒为非负
     * @throws NullPointerException 若 {@code kind} 为 {@code null}
     */
    public synchronized int count(AudioCueKind kind) {
        Objects.requireNonNull(kind, "kind");
        int total = 0;
        for (int i = 0; i < cues.size(); i++) {
            if (cues.get(i).kind() == kind) {
                total++;
            }
        }
        return total;
    }

    @Override
    public synchronized boolean isClosed() {
        return closed;
    }

    @Override
    public synchronized void close() {
        closed = true;
    }

    private void drainPending(long nowNanos) {
        Optional<AudioPlaybackPlanner.PlaybackCommand> pending =
                planner.pollPendingSpeech(nowNanos);
        while (pending.isPresent()) {
            plannedCommands.add(pending.get());
            pending = planner.pollPendingSpeech(nowNanos);
        }
    }

    /** 关闭后拒绝再消费快照或触发声音。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("音频引擎已经关闭");
        }
    }
}
