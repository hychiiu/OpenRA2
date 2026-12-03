package org.openra2.sim.systems;

import org.openra2.core.api.CommandBatch;

/**
 * 在固定阶段执行的模拟系统。
 *
 * <p>实现不得自行调度其他系统，也不得在阶段之外修改世界。并行计算若存在，必须在本系统内部按分区计算、再按标识稳定归约。
 */
public interface SimulationSystem {

    /**
     * 返回本系统所属的阶段。
     *
     * @return 阶段，永不为 {@code null}
     */
    SystemPhase phase();

    /**
     * 在当前逻辑帧的对应阶段执行一次更新。
     *
     * @param context 本帧上下文，不得为 {@code null}
     * @param commands 本帧指令批次，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    void step(SimulationContext context, CommandBatch commands);
}
