package org.openra2.core.api;

import org.openra2.core.save.GameSave;

/**
 * 确定性游戏模拟的入口契约。
 *
 * <p>实现必须运行在独立的模拟线程上，按固定逻辑帧推进，并在每帧结束时发布一份只读 {@link WorldView}。系统更新顺序由 {@code openra2-simulation}
 * 中的阶段表写死，不得使用事件总线驱动逻辑。本接口不包含渲染或窗口职责。
 */
public interface Simulation {

    /**
     * 按世界规格与规则表加载一局对战，并将逻辑帧重置为 0。
     *
     * <p>加载完成后，{@link #view()} 必须立即可以提供与第 0 帧对应的只读快照。
     *
     * @param spec 世界规格，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalStateException 若当前已有进行中的对局且实现不允许覆盖
     * @throws IllegalArgumentException 若规格与规则无法组成合法对局
     */
    void load(WorldSpec spec, Rules rules);

    /**
     * 应用一批指令并推进恰好一个逻辑帧。
     *
     * <p>{@code commands} 的帧号必须等于推进前的当前帧号。实现必须按批次给出的确定性顺序应用指令。超时不得跳帧。
     *
     * @param commands 本帧指令批次，不得为 {@code null}；可以为空批次
     * @throws NullPointerException 若 {@code commands} 为 {@code null}
     * @throws IllegalStateException 若尚未加载对局
     * @throws IllegalArgumentException 若批次帧号与当前逻辑帧不一致
     */
    void step(CommandBatch commands);

    /**
     * 返回最近一次加载或步进后发布的只读快照。
     *
     * @return 只读世界快照，永不为 {@code null}
     * @throws IllegalStateException 若尚未加载对局
     */
    WorldView view();

    /**
     * 返回当前快照的确定性校验和，等价于 {@code view().checksum()}。
     *
     * @return 校验和
     * @throws IllegalStateException 若尚未加载对局
     */
    long checksum();

    /**
     * 把当前对局保存为一份可完整恢复的存档。
     *
     * <p>存档必须包含时钟、随机数状态、已有的世界状态（单位、占格、弹道、经济、生产队列等）以及校验和。
     *
     * @return 存档，永不为 {@code null}
     * @throws IllegalStateException 若尚未加载对局
     */
    GameSave save();

    /**
     * 从存档恢复一局对战，并将 {@link #view()} 发布为存档对应帧的快照。
     *
     * <p>规则表必须与存档时使用的规则在指纹上一致。恢复后继续 {@link #step(CommandBatch)}，同一指令序列应得到与未存档对局相同的校验和。
     *
     * @param save 存档，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若存档无法被本实现恢复，或规则与存档不一致
     */
    void loadSave(GameSave save, Rules rules);
}
