package org.openra2.client.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import java.util.function.LongSupplier;
import org.openra2.client.audio.AudioCue;
import org.openra2.client.audio.AudioEngine;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.WorldView;
import org.openra2.core.clock.GameClock;
import org.openra2.core.snapshot.SnapshotBuffer;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 解耦客户端实时会话：在独立 30Hz 模拟线程按固定逻辑帧推进 {@link DeterministicSimulation}，通过无锁三缓冲 {@link SnapshotBuffer}
 * 向主渲染线程发布相邻两帧只读快照对与时间戳以支持平滑插值，并由专用音频线程消费快照事件。
 *
 * <p>超时的逻辑帧绝不跳帧或追帧，输入经线程安全指令工厂队列在真正执行该帧时填入确切帧号，避免跨线程帧号错位。本类型不依赖 GLFW，可在无头环境全量测试。
 */
public final class RealtimeGameSession implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(RealtimeGameSession.class);
    private static final long IDLE_PARK_MAX_NANOS = 1_000_000L;

    /** 在模拟线程消费指令那一刻按确切当前帧号创建 {@link Command} 的延迟工厂，确保跨线程入队永远对齐真实逻辑帧。 */
    @FunctionalInterface
    public interface CommandFactory {

        /**
         * 使用当前待执行的模拟逻辑帧号生成指令。
         *
         * @param tick 模拟即将执行的逻辑帧号
         * @return 指令实例，不得为 {@code null}
         */
        Command create(int tick);
    }

    /**
     * 主渲染线程从三缓冲采样得到的帧间插值快照对。
     *
     * @param previous 上一逻辑帧只读快照，不得为 {@code null}
     * @param current 当前最新逻辑帧只读快照，不得为 {@code null}
     * @param alpha 渲染插值系数，恒位于 {@code [0.0, 1.0]}
     */
    public record RenderFrameState(WorldView previous, WorldView current, float alpha) {

        /**
         * 校验快照对非空且插值系数合法。
         *
         * @throws NullPointerException 若任一快照为 {@code null}
         * @throws IllegalArgumentException 若 {@code alpha} 不在闭区间 {@code [0, 1]}
         */
        public RenderFrameState {
            Objects.requireNonNull(previous, "previous");
            Objects.requireNonNull(current, "current");
            if (!Float.isFinite(alpha) || alpha < 0.0f || alpha > 1.0f) {
                throw new IllegalArgumentException("插值系数必须位于 [0, 1]: " + alpha);
            }
        }
    }

    private sealed interface AudioWork permits SnapshotWork, CueWork {}

    private record SnapshotWork(WorldView view) implements AudioWork {}

    private record CueWork(AudioCue cue) implements AudioWork {}

    private final DeterministicSimulation simulation;
    private final AudioEngine audio;
    private final boolean closeAudio;
    private final LongSupplier nanoTimeSource;
    private final long stepNanos;
    private final SnapshotBuffer<FramePairSlot> snapshots =
            new SnapshotBuffer<>(new FramePairSlot(), new FramePairSlot(), new FramePairSlot());
    private final ConcurrentLinkedQueue<CommandFactory> pendingCommands =
            new ConcurrentLinkedQueue<>();
    private final LinkedBlockingQueue<AudioWork> audioQueue = new LinkedBlockingQueue<>();
    private final AtomicBoolean stopRequested = new AtomicBoolean(false);

    private Thread simulationThread;
    private Thread audioThread;
    private boolean started;
    private boolean closed;

    /**
     * 以默认 30Hz 固定步长与系统单调时钟加载场景构造实时游戏会话。
     *
     * @param scenario 已装配的可玩场景，不得为 {@code null}
     * @param audio 音频引擎，不得为 {@code null}
     * @param closeAudio 关闭会话时是否一并关闭音频引擎
     * @throws NullPointerException 若任一对象参数为 {@code null}
     */
    public RealtimeGameSession(PlayableScenario scenario, AudioEngine audio, boolean closeAudio) {
        this(scenario, audio, closeAudio, GameClock.DEFAULT_TICKS_PER_SECOND, System::nanoTime);
    }

    /**
     * 以指定逻辑频率和时钟源构造实时游戏会话，便于确定性单元测试。
     *
     * @param scenario 已装配的可玩场景，不得为 {@code null}
     * @param audio 音频引擎，不得为 {@code null}
     * @param closeAudio 关闭会话时是否一并关闭音频引擎
     * @param ticksPerSecond 逻辑帧率（Hz），必须为正
     * @param nanoTimeSource 纳秒单调时钟源，不得为 {@code null}
     * @throws NullPointerException 若任一对象参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code ticksPerSecond} 不是正数或场景携带地图但世界规格不是 {@link
     *     SyntheticWorldSpec}
     */
    public RealtimeGameSession(
            PlayableScenario scenario,
            AudioEngine audio,
            boolean closeAudio,
            int ticksPerSecond,
            LongSupplier nanoTimeSource) {
        Objects.requireNonNull(scenario, "scenario");
        this.audio = Objects.requireNonNull(audio, "audio");
        this.closeAudio = closeAudio;
        this.nanoTimeSource = Objects.requireNonNull(nanoTimeSource, "nanoTimeSource");
        if (ticksPerSecond <= 0) {
            throw new IllegalArgumentException("逻辑帧率必须为正: " + ticksPerSecond);
        }
        this.stepNanos = 1_000_000_000L / ticksPerSecond;
        this.simulation = new DeterministicSimulation();
        if (scenario.map() != null) {
            if (!(scenario.worldSpec() instanceof SyntheticWorldSpec synthetic)) {
                throw new IllegalArgumentException(
                        "自定义网格地图仅支持 SyntheticWorldSpec，收到: "
                                + scenario.worldSpec().getClass().getName());
            }
            this.simulation.load(synthetic, scenario.rules(), scenario.map());
        } else {
            this.simulation.load(scenario.worldSpec(), scenario.rules());
        }
        if (scenario.mission() != null) {
            this.simulation.attachMission(scenario.mission());
        }
        WorldView initial = this.simulation.view();
        FramePairSlot writable = snapshots.writable();
        writable.previous = initial;
        writable.current = initial;
        writable.publishedNanos = nanoTimeSource.getAsLong();
        snapshots.publish();
        this.audio.consume(initial);
    }

    /**
     * 启动独立模拟守护线程与音频消费守护线程。
     *
     * @throws IllegalStateException 若已经启动或会话已关闭
     */
    public synchronized void start() {
        ensureOpen();
        if (started) {
            throw new IllegalStateException("实时游戏会话已经启动");
        }
        started = true;
        simulationThread = new Thread(this::runSimulationLoop, "openra2-sim-loop");
        simulationThread.setDaemon(true);
        audioThread = new Thread(this::runAudioLoop, "openra2-audio-loop");
        audioThread.setDaemon(true);
        audioThread.start();
        simulationThread.start();
    }

    /**
     * 从任意线程提交一条将在模拟线程下一待执行逻辑帧生效的延迟指令。
     *
     * @param factory 接收真实逻辑帧号并返回 {@link Command} 的工厂，不得为 {@code null}
     * @throws NullPointerException 若 {@code factory} 为 {@code null}
     * @throws IllegalStateException 若会话已经关闭
     */
    public void submitCommand(CommandFactory factory) {
        Objects.requireNonNull(factory, "factory");
        ensureOpen();
        pendingCommands.add(factory);
    }

    /**
     * 触发一条由本地键鼠或侧边栏交互产生的单次声音/语音提示；若后台音频线程尚未启动则同步投递至音频引擎。
     *
     * @param cue 声音提示，不得为 {@code null}
     * @throws NullPointerException 若 {@code cue} 为 {@code null}
     * @throws IllegalStateException 若会话已经关闭
     */
    public void triggerAudio(AudioCue cue) {
        Objects.requireNonNull(cue, "cue");
        boolean running;
        synchronized (this) {
            ensureOpen();
            running = started;
        }
        if (running) {
            audioQueue.offer(new CueWork(cue));
        } else {
            audio.trigger(cue);
        }
    }

    /**
     * 由主渲染线程调用的无锁采样方法：获取最新已发布快照对并根据当前墙钟时间计算钳制在 {@code [0, 1]} 内的插值系数。
     *
     * @param nowNanos 当前渲染帧纳秒时间戳
     * @return 插值快照状态，永不为 {@code null}
     * @throws IllegalStateException 若会话已经关闭
     */
    public RenderFrameState sampleRenderState(long nowNanos) {
        ensureOpen();
        FramePairSlot slot = snapshots.acquireLatest().orElseThrow();
        long elapsed = nowNanos - slot.publishedNanos;
        float alpha;
        if (elapsed <= 0L) {
            alpha = 0.0f;
        } else if (elapsed >= stepNanos) {
            alpha = 1.0f;
        } else {
            alpha = (float) ((double) elapsed / (double) stepNanos);
        }
        return new RenderFrameState(slot.previous, slot.current, alpha);
    }

    /**
     * 返回每逻辑帧的目标时长（纳秒）。
     *
     * @return 步长（纳秒），恒为正
     */
    public long stepNanos() {
        return stepNanos;
    }

    /**
     * 判断后台模拟线程是否已启动且尚未进入关闭状态。
     *
     * @return 若正在运行返回 {@code true}
     */
    public synchronized boolean isRunning() {
        return started && !closed;
    }

    /**
     * 在未启动后台线程的单元测试模式下同步推进一步模拟并立即消费音频差异。
     *
     * @throws IllegalStateException 若后台线程已经启动或会话已关闭
     */
    public synchronized void stepOnceForTesting() {
        ensureOpen();
        if (started) {
            throw new IllegalStateException("后台线程已启动，不能直接同步步进");
        }
        WorldView next = stepSimulationOnce(nanoTimeSource.getAsLong());
        audio.consume(next);
    }

    @Override
    public void close() {
        Thread simToJoin;
        Thread audioToJoin;
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            stopRequested.set(true);
            simToJoin = simulationThread;
            audioToJoin = audioThread;
        }
        if (simToJoin != null) {
            LockSupport.unpark(simToJoin);
            joinQuietly(simToJoin);
        }
        if (audioToJoin != null) {
            audioToJoin.interrupt();
            joinQuietly(audioToJoin);
        }
        if (closeAudio) {
            audio.close();
        }
    }

    /** 固定频率模拟主循环。发布时间对齐计划截止点，不把步进耗时写进视觉时钟。 */
    private void runSimulationLoop() {
        long nextDeadline = nanoTimeSource.getAsLong() + stepNanos;
        while (!stopRequested.get()) {
            long now = nanoTimeSource.getAsLong();
            long remaining = nextDeadline - now;
            if (remaining > 0L) {
                LockSupport.parkNanos(
                        remaining <= IDLE_PARK_MAX_NANOS
                                ? Math.min(remaining, 250_000L)
                                : IDLE_PARK_MAX_NANOS);
                continue;
            }
            long scheduled = nextDeadline;
            WorldView next = stepSimulationOnce(scheduled);
            audioQueue.offer(new SnapshotWork(next));
            nextDeadline += stepNanos;
            long after = nanoTimeSource.getAsLong();
            if (nextDeadline <= after) {
                nextDeadline = after + stepNanos;
            }
        }
    }

    /** 专用音频线程主循环，按发布顺序消费快照差异、单次交互提示并推进排队 EVA 语音。 */
    private void runAudioLoop() {
        while (!stopRequested.get()) {
            try {
                AudioWork work = audioQueue.poll(50L, TimeUnit.MILLISECONDS);
                while (work != null && !stopRequested.get()) {
                    switch (work) {
                        case SnapshotWork snapshot -> audio.consume(snapshot.view());
                        case CueWork cueWork -> audio.trigger(cueWork.cue());
                    }
                    work = audioQueue.poll();
                }
                if (!stopRequested.get()) {
                    audio.poll(nanoTimeSource.getAsLong());
                }
            } catch (InterruptedException interrupted) {
                if (stopRequested.get()) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    /**
     * 在模拟线程独占执行：取出当前所有排队指令并推进一帧，同时发布三缓冲快照对。
     *
     * @param stepTimestampNanos 该逻辑帧计划呈现的单调时钟纳秒值，而不是步进完成时刻
     * @return 最新发布的只读世界快照
     */
    private WorldView stepSimulationOnce(long stepTimestampNanos) {
        WorldView previous = simulation.view();
        int tick = Math.toIntExact(previous.tick());
        List<Command> batchCommands = drainPendingCommands(tick);
        CommandBatch batch =
                batchCommands.isEmpty()
                        ? CommandBatch.empty(tick)
                        : CommandBatch.of(tick, batchCommands);
        simulation.step(batch);
        WorldView current = simulation.view();
        FramePairSlot writable = snapshots.writable();
        writable.previous = previous;
        writable.current = current;
        writable.publishedNanos = stepTimestampNanos;
        snapshots.publish();
        if (LOGGER.isTraceEnabled()) {
            LOGGER.trace("模拟推进至逻辑帧 {}，校验和={}", current.tick(), current.checksum());
        }
        return current;
    }

    /**
     * 排空当前线程安全队列，并用精确逻辑帧号实例化指令。
     *
     * @param tick 当前待执行帧号
     * @return 指令列表
     */
    private List<Command> drainPendingCommands(int tick) {
        CommandFactory first = pendingCommands.poll();
        if (first == null) {
            return List.of();
        }
        List<Command> drained = new ArrayList<>();
        CommandFactory cursor = first;
        while (cursor != null) {
            drained.add(Objects.requireNonNull(cursor.create(tick), "command"));
            cursor = pendingCommands.poll();
        }
        return drained;
    }

    /**
     * 温和等待后台线程结束，不永久挂死也不吞掉异常语义。
     *
     * @param thread 后台线程
     */
    private static void joinQuietly(Thread thread) {
        boolean interrupted = false;
        try {
            thread.join(2_000L);
        } catch (InterruptedException exception) {
            interrupted = true;
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** 关闭后拒绝操作。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("实时游戏会话已经关闭");
        }
    }

    /** 三缓冲中承载一对相邻逻辑帧快照及发布时间的预分配槽位。 */
    private static final class FramePairSlot {

        private WorldView previous;
        private WorldView current;
        private long publishedNanos;
    }
}
