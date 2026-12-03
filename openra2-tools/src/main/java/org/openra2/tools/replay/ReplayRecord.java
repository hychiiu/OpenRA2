package org.openra2.tools.replay;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.CommandBatch;

/**
 * 一份按逻辑帧排列的输入回放记录。
 *
 * <p>记录必须来自本引擎自己采集的输入，不得复制其他项目的测试向量。相邻批次的帧号必须严格递增。可选的校验和标记用于在指定帧结束时比对 {@code
 * WorldView#checksum()}，这不是锁步联机。
 *
 * @param randomSeed 本局随机种子
 * @param batches 按帧号严格递增的指令批次，不得为 {@code null}
 * @param checksums 按帧号严格递增的校验和标记，不得为 {@code null}，可以为空
 */
public record ReplayRecord(
        long randomSeed, List<CommandBatch> batches, List<ReplayChecksum> checksums) {

    /**
     * 复制并校验回放记录。
     *
     * @throws NullPointerException 若任一列表或其元素为 {@code null}
     * @throws IllegalArgumentException 若批次或校验和的帧号不是严格递增的非负值
     */
    public ReplayRecord {
        Objects.requireNonNull(batches, "batches");
        Objects.requireNonNull(checksums, "checksums");
        List<CommandBatch> batchCopy = new ArrayList<>(batches.size());
        int previousTick = -1;
        for (CommandBatch batch : batches) {
            Objects.requireNonNull(batch, "batch");
            if (batch.tick() <= previousTick) {
                throw new IllegalArgumentException(
                        "回放批次帧号必须严格递增: previous=" + previousTick + ", current=" + batch.tick());
            }
            previousTick = batch.tick();
            batchCopy.add(batch);
        }
        batches = Collections.unmodifiableList(batchCopy);
        List<ReplayChecksum> markCopy = new ArrayList<>(checksums.size());
        long previousMark = -1L;
        for (ReplayChecksum mark : checksums) {
            Objects.requireNonNull(mark, "checksum");
            if (mark.tick() <= previousMark) {
                throw new IllegalArgumentException(
                        "回放校验和帧号必须严格递增: previous=" + previousMark + ", current=" + mark.tick());
            }
            previousMark = mark.tick();
            markCopy.add(mark);
        }
        checksums = Collections.unmodifiableList(markCopy);
    }

    /**
     * 构造不含校验和标记的回放记录。
     *
     * @param randomSeed 随机种子
     * @param batches 指令批次，不得为 {@code null}
     */
    public ReplayRecord(long randomSeed, List<CommandBatch> batches) {
        this(randomSeed, batches, List.of());
    }

    /**
     * 返回记录中的批次数量。
     *
     * @return 批次数量，恒为非负
     */
    public int size() {
        return batches.size();
    }
}
