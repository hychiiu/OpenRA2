package org.openra2.client.app;

/**
 * 一份不可变的输入映射上下文。
 *
 * @param tick 逻辑帧号，必须非负
 * @param localPlayerId 本地玩家，必须非负
 * @param selectedEntityId 选中实体，未选中时为 {@link InputContext#NO_TARGET}
 * @param hoveredEntityId 指针下的实体，未指向时为 {@link InputContext#NO_TARGET}
 * @param hoveredCellX 指针下的单元格 X，未指向时为 {@link InputContext#NO_CELL}
 * @param hoveredCellY 指针下的单元格 Y，未指向时为 {@link InputContext#NO_CELL}
 * @param attackModifier 是否按住攻击修饰键
 * @param produceTypeId 生产快捷键使用的单位类型，未配置时为 {@link InputContext#NO_TYPE}
 */
public record SnapshotInputContext(
        int tick,
        int localPlayerId,
        int selectedEntityId,
        int hoveredEntityId,
        int hoveredCellX,
        int hoveredCellY,
        boolean attackModifier,
        int produceTypeId)
        implements InputContext {

    /**
     * 校验上下文字段。
     *
     * @throws IllegalArgumentException 若帧号或玩家标识为负
     */
    public SnapshotInputContext {
        if (tick < 0) {
            throw new IllegalArgumentException("逻辑帧号必须非负: " + tick);
        }
        if (localPlayerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + localPlayerId);
        }
    }
}
