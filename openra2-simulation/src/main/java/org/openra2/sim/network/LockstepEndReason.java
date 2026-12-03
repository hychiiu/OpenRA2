package org.openra2.sim.network;

/** 锁步会话结束原因。 */
public enum LockstepEndReason {

    /** 会话仍在进行。 */
    OPEN,

    /** 调用方在指令未到齐时按文档化规则结束等待。 */
    TIMED_OUT,

    /** 各参与者报告的校验和不一致。 */
    DESYNC,

    /** 会话被主动关闭。 */
    CLOSED
}
