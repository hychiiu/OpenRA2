package org.openra2.sim.systems;

/**
 * 一个逻辑帧内系统更新的固定阶段。
 *
 * <p>枚举声明顺序与 {@link SystemOrder#phases()} 一致，实现必须按该顺序执行，不得在运行时重排。
 */
public enum SystemPhase {

    /** 按确定性顺序应用本帧指令。 */
    APPLY_COMMANDS,

    /** 移动与寻路跟随。 */
    MOVEMENT,

    /** 攻击与武器开火判定。 */
    ATTACK,

    /** 弹道推进与伤害结算。 */
    PROJECTILES,

    /** 生产、建造与放置。 */
    PRODUCTION,

    /** 触发器与超级武器。 */
    TRIGGERS,

    /** 状态结算，包括死亡、清理和本帧校验和。 */
    SETTLEMENT
}
