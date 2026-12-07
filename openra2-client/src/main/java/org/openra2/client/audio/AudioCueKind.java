package org.openra2.client.audio;

/** 客户端事件与快照之差触发的声音提示种类。 */
public enum AudioCueKind {

    /** 出现了新的弹道，表示一次开火。 */
    FIRE,

    /** 先前存活的实体在新快照中已经死亡或消失。 */
    DEATH,

    /** 出现了新的存活实体，表示生产或其他生成已经完成。 */
    PRODUCED,

    /** 本地玩家选中单位触发的选中语音。 */
    VOICE_SELECT,

    /** 本地玩家向选中单位下达移动或戒备命令触发的回应语音。 */
    VOICE_MOVE,

    /** 本地玩家向选中单位下达攻击或攻击移动命令触发的回应语音。 */
    VOICE_ATTACK,

    /** 侧边栏页签、按钮或生产列表常规点击音。 */
    UI_CLICK,

    /** 在地图上落成已建造完成建筑的放置音。 */
    UI_PLACE,

    /** 选中出售模式或出售建筑时的变现音效。 */
    UI_SELL,

    /** 开启维修或修复建筑时的扳手维修音效。 */
    UI_REPAIR,

    /** 右键退订生产队列或取消放置的取消音。 */
    UI_CANCEL,

    /** 开始制造项目时由 EVA 播报“Building”。 */
    EVA_BUILDING,

    /** 作战单位制造完成并部署进场时由 EVA 播报“Unit ready”。 */
    EVA_UNIT_READY,

    /** 建筑建造完成进入待放置栏时由 EVA 播报“Construction complete”。 */
    EVA_CONSTRUCTION_COMPLETE,

    /** 本地玩家总供电低于总耗电时由 EVA 播报“Low power”。 */
    EVA_LOW_POWER,

    /** 资金不足无法启动或推进建造时的 EVA 播报“Insufficient funds”。 */
    EVA_INSUFFICIENT_FUNDS,

    /** 任务达成胜利时的 EVA 播报。 */
    EVA_VICTORY,

    /** 任务失败时的 EVA 播报。 */
    EVA_DEFEAT
}
