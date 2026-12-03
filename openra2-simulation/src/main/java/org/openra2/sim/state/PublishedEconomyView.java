package org.openra2.sim.state;

import org.openra2.core.api.PlayerEconomyView;

/**
 * 一份发布后不再改变的玩家经济快照。
 *
 * <p>资源余额来自账本在发布瞬间的真实值。电力供应与消耗来自当时存活单位规则的合计，不会在界面层编造。
 *
 * @param playerId 玩家标识，必须非负
 * @param resources 资源数量，必须非负
 * @param powerSupplied 电力供应，必须非负
 * @param powerConsumed 电力消耗，必须非负
 */
public record PublishedEconomyView(
        int playerId, int resources, int powerSupplied, int powerConsumed)
        implements PlayerEconomyView {

    /**
     * 校验字段。
     *
     * @throws IllegalArgumentException 若玩家标识、资源或电力为负
     */
    public PublishedEconomyView {
        if (playerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + playerId);
        }
        if (resources < 0) {
            throw new IllegalArgumentException("资源数量必须非负: " + resources);
        }
        if (powerSupplied < 0) {
            throw new IllegalArgumentException("电力供应必须非负: " + powerSupplied);
        }
        if (powerConsumed < 0) {
            throw new IllegalArgumentException("电力消耗必须非负: " + powerConsumed);
        }
    }

    @Override
    public int playerId() {
        return playerId;
    }

    @Override
    public int resources() {
        return resources;
    }

    @Override
    public int powerSupplied() {
        return powerSupplied;
    }

    @Override
    public int powerConsumed() {
        return powerConsumed;
    }
}
