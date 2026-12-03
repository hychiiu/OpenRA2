package org.openra2.client.audio;

/** 由两份只读快照之差推断出的声音提示种类。 */
public enum AudioCueKind {

    /** 出现了新的弹道，表示一次开火。 */
    FIRE,

    /** 先前存活的实体在新快照中已经死亡或消失。 */
    DEATH,

    /** 出现了新的存活实体，表示生产或其他生成已经完成。 */
    PRODUCED
}
