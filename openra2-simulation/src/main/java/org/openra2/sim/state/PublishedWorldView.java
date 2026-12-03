package org.openra2.sim.state;

import java.util.Arrays;
import java.util.Objects;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.FogView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.PlayerEconomyView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.WorldView;
import org.openra2.sim.world.ExploredFogOfWar;

/**
 * 某一逻辑帧结束时发布的不可变世界快照。
 *
 * <p>所有集合都在构造时复制。之后对模拟状态的写入不会改变本对象；调用方即使修改 {@link #entityIds()} 的返回数组，也不会影响快照内部数据。本节点没有弹道，{@link
 * #projectileIds()} 恒为空数组。迷雾与经济是当时的真实默认状态：全图可见，资源与电力为 0。
 */
public final class PublishedWorldView implements WorldView {

    private static final int[] NO_PROJECTILES = new int[0];

    private final long tick;
    private final int playerCount;
    private final long checksum;
    private final PublishedMapView map;
    private final ExploredFogOfWar fog;
    private final int[] entityIds;
    private final PublishedEntityView[] entities;
    private final PublishedEconomyView[] economies;

    /**
     * 从当前世界状态捕获一份快照。
     *
     * @param state 世界状态，不得为 {@code null}
     * @return 快照，永不为 {@code null}
     * @throws NullPointerException 若 {@code state} 为 {@code null}
     */
    public static PublishedWorldView capture(WorldState state) {
        Objects.requireNonNull(state, "state");
        int unitCount = state.units().size();
        int[] entityIds = new int[unitCount];
        PublishedEntityView[] entities = new PublishedEntityView[unitCount];
        for (int i = 0; i < unitCount; i++) {
            MobileUnit unit = state.units().get(i);
            entityIds[i] = unit.id();
            entities[i] = new PublishedEntityView(unit);
        }
        PublishedEconomyView[] economies = new PublishedEconomyView[state.playerCount()];
        for (int playerId = 0; playerId < state.playerCount(); playerId++) {
            economies[playerId] =
                    new PublishedEconomyView(playerId, state.economy().resources(playerId));
        }
        return new PublishedWorldView(
                state.clock().tick(),
                state.playerCount(),
                state.publishedChecksum(),
                new PublishedMapView(state.map(), state.occupancy()),
                state.fog().snapshot(),
                entityIds,
                entities,
                economies);
    }

    /**
     * 保存已经复制完成的快照字段。
     *
     * @param tick 逻辑帧号
     * @param playerCount 玩家数量
     * @param checksum 校验和
     * @param map 地图快照
     * @param fog 迷雾快照
     * @param entityIds 升序实体标识
     * @param entities 与标识对应的实体快照
     * @param economies 各玩家经济快照
     */
    private PublishedWorldView(
            long tick,
            int playerCount,
            long checksum,
            PublishedMapView map,
            ExploredFogOfWar fog,
            int[] entityIds,
            PublishedEntityView[] entities,
            PublishedEconomyView[] economies) {
        this.tick = tick;
        this.playerCount = playerCount;
        this.checksum = checksum;
        this.map = map;
        this.fog = fog;
        this.entityIds = entityIds;
        this.entities = entities;
        this.economies = economies;
    }

    @Override
    public long tick() {
        return tick;
    }

    @Override
    public int playerCount() {
        return playerCount;
    }

    @Override
    public long checksum() {
        return checksum;
    }

    @Override
    public MapView map() {
        return map;
    }

    @Override
    public FogView fog() {
        return fog;
    }

    @Override
    public int[] entityIds() {
        return entityIds.clone();
    }

    @Override
    public EntityView entity(int entityId) {
        int index = Arrays.binarySearch(entityIds, entityId);
        if (index < 0) {
            throw new IllegalArgumentException("未知实体标识: " + entityId);
        }
        return entities[index];
    }

    @Override
    public int[] projectileIds() {
        return NO_PROJECTILES.clone();
    }

    @Override
    public ProjectileView projectile(int projectileId) {
        throw new IllegalArgumentException("未知弹道标识: " + projectileId);
    }

    @Override
    public PlayerEconomyView economy(int playerId) {
        if (playerId < 0 || playerId >= playerCount) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
        return economies[playerId];
    }
}
