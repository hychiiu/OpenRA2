package org.openra2.client.audio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.WorldView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 纯软件音频引擎：记录将要播放的提示，但不向任何音频设备发声。
 *
 * <p>用于没有声卡的测试与工具验收。提示只由连续两份 {@link WorldView} 的可观察差异决定。
 */
public final class RecordingAudioEngine implements AudioEngine {

    private static final Logger LOGGER = LoggerFactory.getLogger(RecordingAudioEngine.class);

    private final List<AudioCue> cues = new ArrayList<>();
    private WorldView previous;
    private boolean closed;

    /** 构造空的记录引擎。 */
    public RecordingAudioEngine() {}

    @Override
    public void consume(WorldView view) {
        Objects.requireNonNull(view, "view");
        ensureOpen();
        List<AudioCue> fresh = AudioCues.diff(previous, view);
        cues.addAll(fresh);
        previous = view;
        if (!fresh.isEmpty() && LOGGER.isDebugEnabled()) {
            LOGGER.debug("记录 {} 条声音提示，帧 {}", fresh.size(), view.tick());
        }
    }

    /**
     * 返回已经记录的全部提示，按发现顺序排列。
     *
     * @return 不可变视图，永不为 {@code null}
     */
    public List<AudioCue> cues() {
        return Collections.unmodifiableList(cues);
    }

    /**
     * 统计指定种类的提示数量。
     *
     * @param kind 种类，不得为 {@code null}
     * @return 数量，恒为非负
     * @throws NullPointerException 若 {@code kind} 为 {@code null}
     */
    public int count(AudioCueKind kind) {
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
    public boolean isClosed() {
        return closed;
    }

    @Override
    public void close() {
        closed = true;
    }

    /**
     * 关闭后拒绝再消费快照。
     *
     * @throws IllegalStateException 若已经关闭
     */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("音频引擎已经关闭");
        }
    }
}
