package org.openra2.sim.state;

import org.openra2.core.api.PlayerEconomyView;

/**
 * 一份发布后不再改变的玩家经济快照。
 *
 * <p>本节点不模拟电力，因此 {@link #powerSupplied()} 与 {@link #powerConsumed()} 恒为 0。资源余额来自账本在发布瞬间的真实值。
 *
 * @param playerId 玩家标识，必须非负
 * @param resources 资源数量，必须非负
 */
public record PublishedEconomyView(int playerId, int resources) implements PlayerEconomyView {

    /**
     * 校验字段。
     *
     * @throws IllegalArgumentException 若玩家标识或资源为负
     */
    public PublishedEconomyView {
        if (playerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + playerId);
        }
        if (resources < 0) {
            throw new IllegalArgumentException("资源数量必须非负: " + resources);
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
        return 0;
    }

    @Override
    public int powerConsumed() {
        return 0;
    }
}
