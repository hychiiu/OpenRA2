package org.openra2.sim.economy;

/**
 * 按玩家记账的资源账本。
 *
 * <p>本节点没有采集或生产系统，账本在加载时全部为 0。{@link #trySpend(int, int)} 与 {@link #credit(int, int)}
 * 按契约正确修改余额，只是本节点的阶段表不会调用它们。电力不在本账本范围内，快照中的电力供应与消耗固定为 0。
 */
public final class PlayerLedger implements Economy {

    private final int[] resources;

    /**
     * 为指定数量的玩家构造初始余额为 0 的账本。
     *
     * @param playerCount 玩家数量，必须为正
     * @throws IllegalArgumentException 若玩家数量不是正数
     */
    public PlayerLedger(int playerCount) {
        if (playerCount <= 0) {
            throw new IllegalArgumentException("玩家数量必须为正: " + playerCount);
        }
        this.resources = new int[playerCount];
    }

    /**
     * 返回玩家数量。
     *
     * @return 玩家数量，恒为正
     */
    public int playerCount() {
        return resources.length;
    }

    @Override
    public int resources(int playerId) {
        checkPlayer(playerId);
        return resources[playerId];
    }

    @Override
    public boolean trySpend(int playerId, int amount) {
        checkPlayer(playerId);
        if (amount < 0) {
            throw new IllegalArgumentException("扣除数量必须非负: " + amount);
        }
        if (resources[playerId] < amount) {
            return false;
        }
        resources[playerId] -= amount;
        return true;
    }

    @Override
    public void credit(int playerId, int amount) {
        checkPlayer(playerId);
        if (amount < 0) {
            throw new IllegalArgumentException("增加数量必须非负: " + amount);
        }
        int next = resources[playerId] + amount;
        if (next < resources[playerId]) {
            throw new ArithmeticException("资源增加溢出: 玩家 " + playerId + " +" + amount);
        }
        resources[playerId] = next;
    }

    /**
     * 复制全部玩家的资源余额，供快照使用。
     *
     * @return 副本，永不为 {@code null}
     */
    public int[] copyResources() {
        return resources.clone();
    }

    /**
     * 校验玩家标识。
     *
     * @param playerId 玩家标识
     */
    private void checkPlayer(int playerId) {
        if (playerId < 0 || playerId >= resources.length) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
    }
}
