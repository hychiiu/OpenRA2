package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.FogView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.WorldView;

/**
 * 基于只读 {@link WorldView} 与 {@link FogView} 的纯视口可见性查询工具（零模拟依赖），统一供场景装配、HUD 叠加层、雷达小地图与战术拾取共用。
 *
 * <p>遵循经典 RTS 迷雾语义：己方实体始终可见；敌方或中立建筑只要任意占地格曾被探索即保持可见（无当前视野时按迷雾半暗展示）；敌方或中立可移动单位与飞行弹道仅当所在格处于当前视野时可见。
 */
public final class FogVisibility {

    /** 北向邻居（{@code cellY - 1}）边缘过渡掩码位。 */
    public static final int MASK_NORTH = 1;

    /** 东向邻居（{@code cellX + 1}）边缘过渡掩码位。 */
    public static final int MASK_EAST = 2;

    /** 南向邻居（{@code cellY + 1}）边缘过渡掩码位。 */
    public static final int MASK_SOUTH = 4;

    /** 西向邻居（{@code cellX - 1}）边缘过渡掩码位。 */
    public static final int MASK_WEST = 8;

    /** 禁止实例化。 */
    private FogVisibility() {}

    /**
     * 判断指定网格单元格对观察玩家而言是否已被探索（越界或无效玩家视为未探索）。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param viewerPlayerId 观察者玩家标识
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 若已探索返回 {@code true}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public static boolean isCellExplored(
            WorldView world, int viewerPlayerId, int cellX, int cellY) {
        Objects.requireNonNull(world, "world");
        if (viewerPlayerId < 0 || viewerPlayerId >= world.playerCount()) {
            return false;
        }
        if (!world.map().inBounds(cellX, cellY)) {
            return false;
        }
        return world.fog().isExplored(viewerPlayerId, cellX, cellY);
    }

    /**
     * 判断指定网格单元格对观察玩家而言是否处于当前直接视野内。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param viewerPlayerId 观察者玩家标识
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 若当前可见返回 {@code true}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public static boolean isCellVisible(WorldView world, int viewerPlayerId, int cellX, int cellY) {
        Objects.requireNonNull(world, "world");
        if (viewerPlayerId < 0 || viewerPlayerId >= world.playerCount()) {
            return false;
        }
        if (!world.map().inBounds(cellX, cellY)) {
            return false;
        }
        return world.fog().isVisible(viewerPlayerId, cellX, cellY);
    }

    /**
     * 判断实体对观察玩家是否可见（包括屏幕渲染、鼠标拾取与 HUD 显示）。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param viewerPlayerId 观察者玩家标识；负值表示全知旁观者
     * @param entity 实体只读快照，不得为 {@code null}
     * @param isStructure 该实体是否为建筑
     * @return 若应对观察者显示且可被拾取返回 {@code true}
     * @throws NullPointerException 若 {@code world} 或 {@code entity} 为 {@code null}
     */
    public static boolean isEntityVisible(
            WorldView world, int viewerPlayerId, EntityView entity, boolean isStructure) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(entity, "entity");
        if (!entity.isAlive()) {
            return false;
        }
        if (viewerPlayerId < 0
                || viewerPlayerId >= world.playerCount()
                || entity.ownerId() == viewerPlayerId) {
            return true;
        }
        MapView map = world.map();
        FogView fog = world.fog();
        int ox = entity.occupiedCellX();
        int oy = entity.occupiedCellY();
        int w = entity.footprintWidth();
        int h = entity.footprintHeight();
        for (int dy = 0; dy < h; dy++) {
            for (int dx = 0; dx < w; dx++) {
                int cx = ox + dx;
                int cy = oy + dy;
                if (!map.inBounds(cx, cy)) {
                    continue;
                }
                if (isStructure) {
                    if (fog.isExplored(viewerPlayerId, cx, cy)) {
                        return true;
                    }
                } else if (fog.isVisible(viewerPlayerId, cx, cy)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 判断非己方建筑当前是否因位于「已探索但不在直接视野」状态而应当套用迷雾半暗染色。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param viewerPlayerId 观察者玩家标识
     * @param entity 实体只读快照，不得为 {@code null}
     * @param isStructure 是否为建筑
     * @return 若应在迷雾下变暗绘制返回 {@code true}
     * @throws NullPointerException 若 {@code world} 或 {@code entity} 为 {@code null}
     */
    public static boolean isEntityDimmedUnderFog(
            WorldView world, int viewerPlayerId, EntityView entity, boolean isStructure) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(entity, "entity");
        if (!isStructure
                || !entity.isAlive()
                || viewerPlayerId < 0
                || viewerPlayerId >= world.playerCount()
                || entity.ownerId() == viewerPlayerId) {
            return false;
        }
        MapView map = world.map();
        FogView fog = world.fog();
        int ox = entity.occupiedCellX();
        int oy = entity.occupiedCellY();
        int w = entity.footprintWidth();
        int h = entity.footprintHeight();
        boolean anyExplored = false;
        for (int dy = 0; dy < h; dy++) {
            for (int dx = 0; dx < w; dx++) {
                int cx = ox + dx;
                int cy = oy + dy;
                if (!map.inBounds(cx, cy)) {
                    continue;
                }
                if (fog.isVisible(viewerPlayerId, cx, cy)) {
                    return false;
                }
                if (fog.isExplored(viewerPlayerId, cx, cy)) {
                    anyExplored = true;
                }
            }
        }
        return anyExplored;
    }

    /**
     * 判断飞行弹道对观察玩家是否处于当前直接视野内。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param viewerPlayerId 观察者玩家标识
     * @param worldCellX 弹道当前浮点网格 X
     * @param worldCellY 弹道当前浮点网格 Y
     * @return 若应对观察者显示返回 {@code true}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public static boolean isProjectileVisible(
            WorldView world, int viewerPlayerId, float worldCellX, float worldCellY) {
        Objects.requireNonNull(world, "world");
        if (viewerPlayerId < 0 || viewerPlayerId >= world.playerCount()) {
            return true;
        }
        int cx = Math.round(worldCellX);
        int cy = Math.round(worldCellY);
        return isCellVisible(world, viewerPlayerId, cx, cy);
    }

    /**
     * 计算指定已探索格四个正交邻居中「未探索黑幕格」的 4 位掩码（{@code N=1, E=2, S=4, W=8}）。
     *
     * @param fog 迷雾视图，不得为 {@code null}
     * @param playerId 玩家标识
     * @param width 地图宽度
     * @param height 地图高度
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 位于 {@code [0, 15]} 的 4 位边缘掩码
     * @throws NullPointerException 若 {@code fog} 为 {@code null}
     */
    public static int shroudNeighborMask(
            FogView fog, int playerId, int width, int height, int cellX, int cellY) {
        Objects.requireNonNull(fog, "fog");
        int mask = 0;
        if (cellY > 0 && !fog.isExplored(playerId, cellX, cellY - 1)) {
            mask |= MASK_NORTH;
        }
        if (cellX + 1 < width && !fog.isExplored(playerId, cellX + 1, cellY)) {
            mask |= MASK_EAST;
        }
        if (cellY + 1 < height && !fog.isExplored(playerId, cellX, cellY + 1)) {
            mask |= MASK_SOUTH;
        }
        if (cellX > 0 && !fog.isExplored(playerId, cellX - 1, cellY)) {
            mask |= MASK_WEST;
        }
        return mask;
    }

    /**
     * 计算指定当前可见格四个正交邻居中「已探索但当前失去直接视野的迷雾格」的 4 位掩码（{@code N=1, E=2, S=4, W=8}）。
     *
     * @param fog 迷雾视图，不得为 {@code null}
     * @param playerId 玩家标识
     * @param width 地图宽度
     * @param height 地图高度
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 位于 {@code [0, 15]} 的 4 位边缘掩码
     * @throws NullPointerException 若 {@code fog} 为 {@code null}
     */
    public static int fogNeighborMask(
            FogView fog, int playerId, int width, int height, int cellX, int cellY) {
        Objects.requireNonNull(fog, "fog");
        int mask = 0;
        if (cellY > 0
                && fog.isExplored(playerId, cellX, cellY - 1)
                && !fog.isVisible(playerId, cellX, cellY - 1)) {
            mask |= MASK_NORTH;
        }
        if (cellX + 1 < width
                && fog.isExplored(playerId, cellX + 1, cellY)
                && !fog.isVisible(playerId, cellX + 1, cellY)) {
            mask |= MASK_EAST;
        }
        if (cellY + 1 < height
                && fog.isExplored(playerId, cellX, cellY + 1)
                && !fog.isVisible(playerId, cellX, cellY + 1)) {
            mask |= MASK_SOUTH;
        }
        if (cellX > 0
                && fog.isExplored(playerId, cellX - 1, cellY)
                && !fog.isVisible(playerId, cellX - 1, cellY)) {
            mask |= MASK_WEST;
        }
        return mask;
    }
}
