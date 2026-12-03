package org.openra2.core.api;

/** 单个玩家在快照中的只读经济状态。 */
public interface PlayerEconomyView {

    /**
     * 返回玩家标识。
     *
     * @return 玩家标识，恒为非负
     */
    int playerId();

    /**
     * 返回当前可用资源数量。
     *
     * @return 资源数量，必须为非负
     */
    int resources();

    /**
     * 返回电力供应。
     *
     * @return 电力供应，必须为非负
     */
    int powerSupplied();

    /**
     * 返回电力消耗。
     *
     * @return 电力消耗，必须为非负
     */
    int powerConsumed();
}
