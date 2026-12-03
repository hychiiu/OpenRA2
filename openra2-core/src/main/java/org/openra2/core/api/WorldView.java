package org.openra2.core.api;

/**
 * 某一逻辑帧结束时对外发布的只读世界快照。
 *
 * <p>渲染、界面和音频只能通过本接口观察世界，不得写回模拟。实现必须保证：在快照被发布之后，所有只读访问都是稳定的；实体与弹道标识数组按升序提供，以保证遍历确定。
 */
public interface WorldView {

    /**
     * 返回本快照对应的逻辑帧号。
     *
     * @return 逻辑帧号，恒为非负
     */
    long tick();

    /**
     * 返回本局玩家数量。
     *
     * @return 玩家数量，至少为 1
     */
    int playerCount();

    /**
     * 返回本快照的确定性校验和。
     *
     * @return 校验和
     */
    long checksum();

    /**
     * 返回地图的只读视图。
     *
     * @return 地图视图，永不为 {@code null}
     */
    MapView map();

    /**
     * 返回战争迷雾的只读视图。
     *
     * @return 迷雾视图，永不为 {@code null}
     */
    FogView fog();

    /**
     * 返回全部实体标识，按升序排列。
     *
     * @return 升序标识数组，永不为 {@code null}；可能为空数组
     */
    int[] entityIds();

    /**
     * 返回指定实体的只读视图。
     *
     * @param entityId 实体标识
     * @return 实体视图，永不为 {@code null}
     * @throws IllegalArgumentException 若该标识不在 {@link #entityIds()} 中
     */
    EntityView entity(int entityId);

    /**
     * 返回全部弹道标识，按升序排列。
     *
     * @return 升序标识数组，永不为 {@code null}；可能为空数组
     */
    int[] projectileIds();

    /**
     * 返回指定弹道的只读视图。
     *
     * @param projectileId 弹道标识
     * @return 弹道视图，永不为 {@code null}
     * @throws IllegalArgumentException 若该标识不在 {@link #projectileIds()} 中
     */
    ProjectileView projectile(int projectileId);

    /**
     * 返回指定玩家的经济视图。
     *
     * @param playerId 玩家标识，必须位于 {@code [0, playerCount())}
     * @return 经济视图，永不为 {@code null}
     * @throws IllegalArgumentException 若玩家标识越界
     */
    PlayerEconomyView economy(int playerId);

    /**
     * 返回指定玩家的生产队列视图。
     *
     * @param playerId 玩家标识，必须位于 {@code [0, playerCount())}
     * @return 队列视图，永不为 {@code null}
     * @throws IllegalArgumentException 若玩家标识越界
     */
    ProductionQueueView production(int playerId);

    /**
     * 返回指定玩家已完成、等待放置的建筑队列视图。
     *
     * @param playerId 玩家标识，必须位于 {@code [0, playerCount())}
     * @return 待放置队列视图，永不为 {@code null}
     * @throws IllegalArgumentException 若玩家标识越界
     */
    PlacementQueueView placement(int playerId);

    /**
     * 返回本局任务的只读视图。
     *
     * <p>没有绑定任务时，返回的视图 {@link MissionView#present()} 为 {@code false}。
     *
     * @return 任务视图，永不为 {@code null}
     */
    MissionView mission();
}
