package org.openra2.client.app;

/**
 * 输入映射时所依赖的只读上下文。
 *
 * <p>实现通常把当前逻辑帧、本地玩家和指针下的世界目标提供给 {@link InputMapper}。
 */
public interface InputContext {

    /**
     * 返回应当写入指令的逻辑帧号。
     *
     * @return 逻辑帧号，恒为非负
     */
    int tick();

    /**
     * 返回本地玩家标识。
     *
     * @return 玩家标识，恒为非负
     */
    int localPlayerId();

    /**
     * 返回指针当前指向的实体标识；未指向实体时为 {@link #NO_TARGET}。
     *
     * @return 实体标识，或 {@link #NO_TARGET}
     */
    int hoveredEntityId();

    /**
     * 返回指针当前指向的单元格 X 坐标；未指向地图时为 {@link #NO_CELL}。
     *
     * @return 单元格 X 坐标，或 {@link #NO_CELL}
     */
    int hoveredCellX();

    /**
     * 返回指针当前指向的单元格 Y 坐标；未指向地图时为 {@link #NO_CELL}。
     *
     * @return 单元格 Y 坐标，或 {@link #NO_CELL}
     */
    int hoveredCellY();

    /** 表示指针下没有实体。 */
    int NO_TARGET = -1;

    /** 表示指针下没有单元格。 */
    int NO_CELL = Integer.MIN_VALUE;
}
