package org.openra2.tools.replay;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.CommandBatch;

/**
 * 一份按逻辑帧排列的输入回放记录。
 *
 * <p>记录必须来自本引擎自己采集的输入，不得复制其他项目的测试向量。相邻批次的帧号必须严格递增。
 *
 * @param randomSeed 本局随机种子
 * @param batches 按帧号严格递增的指令批次，不得为 {@code null}
 */
public record ReplayRecord(long randomSeed, List<CommandBatch> batches) {

    /**
     * 复制并校验回放记录。
     *
     * @throws NullPointerException 若批次列表或其元素为 {@code null}
     * @throws IllegalArgumentException 若帧号不是严格递增的非负值
     */
    public ReplayRecord {
        Objects.requireNonNull(batches, "batches");
        List<CommandBatch> copy = new ArrayList<>(batches.size());
        int previousTick = -1;
        for (CommandBatch batch : batches) {
            Objects.requireNonNull(batch, "batch");
            if (batch.tick() <= previousTick) {
                throw new IllegalArgumentException(
                        "回放批次帧号必须严格递增: previous=" + previousTick + ", current=" + batch.tick());
            }
            previousTick = batch.tick();
            copy.add(batch);
        }
        batches = Collections.unmodifiableList(copy);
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
