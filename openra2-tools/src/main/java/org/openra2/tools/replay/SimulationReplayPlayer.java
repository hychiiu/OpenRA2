package org.openra2.tools.replay;

import java.util.List;
import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldView;

/**
 * 把回放记录中的指令批次依次交给已经加载的模拟，并在约定帧上比对校验和。
 *
 * <p>本实现只是单机工具回放，不是锁步联机。调用方必须事先用与记录相符的规格和规则加载模拟。
 */
public final class SimulationReplayPlayer implements ReplayPlayer {

    private final Simulation simulation;

    /**
     * 构造播放器。
     *
     * @param simulation 已加载的模拟，不得为 {@code null}
     * @throws NullPointerException 若 {@code simulation} 为 {@code null}
     */
    public SimulationReplayPlayer(Simulation simulation) {
        this.simulation = Objects.requireNonNull(simulation, "simulation");
    }

    @Override
    public void play(ReplayRecord record) {
        Objects.requireNonNull(record, "record");
        List<CommandBatch> batches = record.batches();
        List<ReplayChecksum> marks = record.checksums();
        WorldView view = simulation.view();
        int batchIndex = 0;
        verify(view, marks);
        long target = targetTick(view.tick(), record);
        while (view.tick() < target) {
            int tick = Math.toIntExact(view.tick());
            CommandBatch batch;
            if (batchIndex < batches.size() && batches.get(batchIndex).tick() == tick) {
                batch = batches.get(batchIndex);
                batchIndex++;
            } else {
                if (batchIndex < batches.size() && batches.get(batchIndex).tick() < tick) {
                    throw new IllegalStateException(
                            "回放批次帧号已落后于模拟时钟: batch="
                                    + batches.get(batchIndex).tick()
                                    + ", tick="
                                    + tick);
                }
                batch = CommandBatch.empty(tick);
            }
            simulation.step(batch);
            view = simulation.view();
            verify(view, marks);
        }
        if (batchIndex != batches.size()) {
            throw new IllegalStateException("回放结束时仍有未应用的指令批次: " + (batches.size() - batchIndex));
        }
    }

    /**
     * 若当前快照帧有对应标记，则比对校验和。
     *
     * @param view 快照
     * @param marks 标记
     */
    private static void verify(WorldView view, List<ReplayChecksum> marks) {
        for (int i = 0; i < marks.size(); i++) {
            ReplayChecksum mark = marks.get(i);
            if (mark.tick() == view.tick() && mark.checksum() != view.checksum()) {
                throw new IllegalStateException(
                        "回放校验和不一致: tick="
                                + view.tick()
                                + " 期望="
                                + Long.toUnsignedString(mark.checksum(), 16)
                                + " 实际="
                                + Long.toUnsignedString(view.checksum(), 16));
            }
        }
    }

    /**
     * 计算需要到达的目标时钟：必须应用完全部批次（批次帧 T 使时钟走到 T+1），并至少到达最晚的校验和帧。
     *
     * @param current 当前时钟
     * @param record 记录
     * @return 目标帧
     */
    private static long targetTick(long current, ReplayRecord record) {
        long target = current;
        List<CommandBatch> batches = record.batches();
        if (!batches.isEmpty()) {
            target = Math.max(target, (long) batches.get(batches.size() - 1).tick() + 1L);
        }
        List<ReplayChecksum> marks = record.checksums();
        if (!marks.isEmpty()) {
            target = Math.max(target, marks.get(marks.size() - 1).tick());
        }
        return target;
    }
}
