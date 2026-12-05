package org.openra2.sim.state;

import java.util.Arrays;
import java.util.Objects;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.FogView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.MissionView;
import org.openra2.core.api.PlacementQueueView;
import org.openra2.core.api.PlayerEconomyView;
import org.openra2.core.api.ProductionQueueView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.WorldView;
import org.openra2.sim.world.ExploredFogOfWar;

/**
 * 某一逻辑帧结束时发布的不可变世界快照。
 *
 * <p>所有集合都在构造时复制。之后对模拟状态的写入不会改变本对象；调用方即使修改 {@link #entityIds()}
 * 的返回数组，也不会影响快照内部数据。弹道、生命值、存活状态、占地、资源余额与电力都来自当时的真实世界状态。
 */
public final class PublishedWorldView implements WorldView {

    private final long tick;
    private final int playerCount;
    private final long checksum;
    private final PublishedMapView map;
    private final ExploredFogOfWar fog;
    private final int[] entityIds;
    private final PublishedEntityView[] entities;
    private final int[] projectileIds;
    private final PublishedProjectileView[] projectiles;
    private final PublishedEconomyView[] economies;
    private final PublishedProductionQueueView[] productions;
    private final PublishedPlacementQueueView[] placements;
    private final PublishedMissionView mission;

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
        int playerCount = state.playerCount();
        int[] supplied = new int[playerCount];
        int[] consumed = new int[playerCount];
        state.accumulatePower(supplied, consumed);
        PublishedEconomyView[] economies = new PublishedEconomyView[playerCount];
        PublishedProductionQueueView[] productions = new PublishedProductionQueueView[playerCount];
        PublishedPlacementQueueView[] placements = new PublishedPlacementQueueView[playerCount];
        for (int playerId = 0; playerId < playerCount; playerId++) {
            economies[playerId] =
                    new PublishedEconomyView(
                            playerId,
                            state.economy().resources(playerId),
                            supplied[playerId],
                            consumed[playerId]);
            productions[playerId] =
                    new PublishedProductionQueueView(playerId, state.productionQueue(playerId));
            placements[playerId] =
                    new PublishedPlacementQueueView(playerId, state.placementQueue(playerId));
        }
        int projectileCount = state.projectiles().size();
        int[] projectileIds = new int[projectileCount];
        PublishedProjectileView[] projectiles = new PublishedProjectileView[projectileCount];
        for (int i = 0; i < projectileCount; i++) {
            FlightProjectile projectile = state.projectiles().get(i);
            projectileIds[i] = projectile.id();
            projectiles[i] = new PublishedProjectileView(projectile);
        }
        return new PublishedWorldView(
                state.clock().tick(),
                playerCount,
                state.publishedChecksum(),
                state.captureMapView(),
                state.captureFogView(),
                entityIds,
                entities,
                projectileIds,
                projectiles,
                economies,
                productions,
                placements,
                state.captureMission());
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
     * @param projectileIds 升序弹道标识
     * @param projectiles 与标识对应的弹道快照
     * @param economies 各玩家经济快照
     * @param productions 各玩家生产队列快照
     * @param placements 各玩家待放置队列快照
     * @param mission 任务快照
     */
    private PublishedWorldView(
            long tick,
            int playerCount,
            long checksum,
            PublishedMapView map,
            ExploredFogOfWar fog,
            int[] entityIds,
            PublishedEntityView[] entities,
            int[] projectileIds,
            PublishedProjectileView[] projectiles,
            PublishedEconomyView[] economies,
            PublishedProductionQueueView[] productions,
            PublishedPlacementQueueView[] placements,
            PublishedMissionView mission) {
        this.tick = tick;
        this.playerCount = playerCount;
        this.checksum = checksum;
        this.map = map;
        this.fog = fog;
        this.entityIds = entityIds;
        this.entities = entities;
        this.projectileIds = projectileIds;
        this.projectiles = projectiles;
        this.economies = economies;
        this.productions = productions;
        this.placements = placements;
        this.mission = mission;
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
        return projectileIds.clone();
    }

    @Override
    public ProjectileView projectile(int projectileId) {
        int index = Arrays.binarySearch(projectileIds, projectileId);
        if (index < 0) {
            throw new IllegalArgumentException("未知弹道标识: " + projectileId);
        }
        return projectiles[index];
    }

    @Override
    public PlayerEconomyView economy(int playerId) {
        if (playerId < 0 || playerId >= playerCount) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
        return economies[playerId];
    }

    @Override
    public ProductionQueueView production(int playerId) {
        if (playerId < 0 || playerId >= playerCount) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
        return productions[playerId];
    }

    @Override
    public PlacementQueueView placement(int playerId) {
        if (playerId < 0 || playerId >= playerCount) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
        return placements[playerId];
    }

    @Override
    public MissionView mission() {
        return mission;
    }
}
