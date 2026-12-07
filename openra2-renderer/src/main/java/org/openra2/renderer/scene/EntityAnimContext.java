package org.openra2.renderer.scene;

/**
 * 渲染侧实体视觉时间线查询接口，提供建筑部署展开进度与单位局部动作持续时间。
 *
 * <p>由客户端维护实体的出现时刻，并在无状态场景装配期只读查询，避免污染核心模拟快照的确定性。
 */
public interface EntityAnimContext {

    /** 空时间线上下文：始终无建造进度且无位移计时。 */
    EntityAnimContext EMPTY = new EntityAnimContext() {};

    /**
     * 查询实体当前仍处于建造展开动画时的已播放秒数。
     *
     * @param entityId 实体 ID
     * @param durationSeconds 建造动画总时长（秒）
     * @return 若处于建造阶段则返回值位于 {@code [0, durationSeconds)}，否则返回负数（例如 {@code -1.0}）
     */
    default double buildupElapsedSeconds(int entityId, double durationSeconds) {
        return -1.0;
    }

    /**
     * 返回用于驱动移动步态或本地循环动画的秒级时钟值。
     *
     * @param entityId 实体 ID
     * @param moving 当前是否处于移动状态
     * @return 连续动画时间（秒），非负
     */
    default double unitAnimSeconds(int entityId, boolean moving) {
        return 0.0;
    }
}
