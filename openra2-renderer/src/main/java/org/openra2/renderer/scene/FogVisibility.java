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

    /**
     * 在世界空间判断指定菱形位置（含零售图奇数半格）对观察玩家是否已探索；半格位置对四周邻格对称采样（半数以上已探索视为已探索），避免锯齿偏置。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param terrain 可选逐格地形外观；为 {@code null} 时按合成整数网查询
     * @param viewerId 观察者玩家标识
     * @param worldX 世界 X 坐标
     * @param worldY 世界 Y 坐标
     * @return 若已探索返回 {@code true}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public static boolean isWorldExplored(
            WorldView world,
            CellTerrainAppearance terrain,
            int viewerId,
            float worldX,
            float worldY) {
        Objects.requireNonNull(world, "world");
        return evaluateWorldCellState(world, terrain, viewerId, worldX, worldY, true);
    }

    /**
     * 在世界空间判断指定菱形位置（含零售图奇数半格）对观察玩家是否处于直接视野内。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param terrain 可选逐格地形外观；为 {@code null} 时按合成整数网查询
     * @param viewerId 观察者玩家标识
     * @param worldX 世界 X 坐标
     * @param worldY 世界 Y 坐标
     * @return 若处于当前视野返回 {@code true}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public static boolean isWorldVisible(
            WorldView world,
            CellTerrainAppearance terrain,
            int viewerId,
            float worldX,
            float worldY) {
        Objects.requireNonNull(world, "world");
        return evaluateWorldCellState(world, terrain, viewerId, worldX, worldY, false);
    }

    /**
     * 判断静态物件是否碰到已探索格。
     *
     * <p>整数格只查该格。木桥等覆层常落在两格之间的半格上，四舍五入会把它算进未探索的水面格，整段桥面被裁掉。半格只要四周任一界内格已探索就保留。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param terrain 可选逐格地形外观；为 {@code null} 时把世界坐标当作矩形格坐标
     * @param viewerId 观察者玩家标识
     * @param worldX 物件世界 X
     * @param worldY 物件世界 Y
     * @return 若应画出该物件返回 {@code true}；完全落在图外时也返回 {@code true}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public static boolean touchesExplored(
            WorldView world,
            CellTerrainAppearance terrain,
            int viewerId,
            float worldX,
            float worldY) {
        return touchesCellState(world, terrain, viewerId, worldX, worldY, true);
    }

    /**
     * 判断静态物件是否碰到当前直接视野。
     *
     * <p>采样规则与 {@link #touchesExplored} 相同。半格桥面只要有一格仍在视野内就不按迷雾半暗处理。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param terrain 可选逐格地形外观；为 {@code null} 时把世界坐标当作矩形格坐标
     * @param viewerId 观察者玩家标识
     * @param worldX 物件世界 X
     * @param worldY 物件世界 Y
     * @return 若物件所碰的任一格当前可见返回 {@code true}
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public static boolean touchesVisible(
            WorldView world,
            CellTerrainAppearance terrain,
            int viewerId,
            float worldX,
            float worldY) {
        return touchesCellState(world, terrain, viewerId, worldX, worldY, false);
    }

    /**
     * 在世界空间计算指定菱形四周 8 个邻位中处于界内且未探索的 8 位掩码（边位 0..3，角位 4..7）。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param terrain 可选逐格地形外观；为 {@code null} 时按合成整数网查询
     * @param viewerId 观察者玩家标识
     * @param worldX 世界 X 坐标
     * @param worldY 世界 Y 坐标
     * @return 位于 {@code [0, 255]} 的 8 位世界邻域掩码
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public static int shroudWorldMask(
            WorldView world,
            CellTerrainAppearance terrain,
            int viewerId,
            float worldX,
            float worldY) {
        Objects.requireNonNull(world, "world");
        return computeWorldNeighborMask(world, terrain, viewerId, worldX, worldY, true);
    }

    /**
     * 在世界空间计算指定菱形四周 8 个邻位中处于界内、已探索但不在直接视野内的 8 位掩码（边位 0..3，角位 4..7）。
     *
     * @param world 世界只读快照，不得为 {@code null}
     * @param terrain 可选逐格地形外观；为 {@code null} 时按合成整数网查询
     * @param viewerId 观察者玩家标识
     * @param worldX 世界 X 坐标
     * @param worldY 世界 Y 坐标
     * @return 位于 {@code [0, 255]} 的 8 位世界邻域掩码
     * @throws NullPointerException 若 {@code world} 为 {@code null}
     */
    public static int fogWorldMask(
            WorldView world,
            CellTerrainAppearance terrain,
            int viewerId,
            float worldX,
            float worldY) {
        Objects.requireNonNull(world, "world");
        return computeWorldNeighborMask(world, terrain, viewerId, worldX, worldY, false);
    }

    private static int computeWorldNeighborMask(
            WorldView world,
            CellTerrainAppearance terrain,
            int viewerId,
            float worldX,
            float worldY,
            boolean checkShroud) {
        if (viewerId < 0 || viewerId >= world.playerCount()) {
            return 0;
        }
        int[] dxs = {0, 1, 0, -1, -1, 1, 1, -1};
        int[] dys = {-1, 0, 1, 0, -1, -1, 1, 1};
        int[] bits = {
            ShroudOverlayAssets.EDGE_TR,
            ShroudOverlayAssets.EDGE_BR,
            ShroudOverlayAssets.EDGE_BL,
            ShroudOverlayAssets.EDGE_TL,
            ShroudOverlayAssets.CORNER_T,
            ShroudOverlayAssets.CORNER_R,
            ShroudOverlayAssets.CORNER_B,
            ShroudOverlayAssets.CORNER_L
        };
        int mask = 0;
        for (int i = 0; i < 8; i++) {
            float nwx = worldX + dxs[i];
            float nwy = worldY + dys[i];
            if (!isWorldInBounds(world, terrain, nwx, nwy)) {
                continue;
            }
            if (checkShroud) {
                if (!isWorldExplored(world, terrain, viewerId, nwx, nwy)) {
                    mask |= bits[i];
                }
            } else {
                if (isWorldExplored(world, terrain, viewerId, nwx, nwy)
                        && !isWorldVisible(world, terrain, viewerId, nwx, nwy)) {
                    mask |= bits[i];
                }
            }
        }
        return mask;
    }

    private static boolean isWorldInBounds(
            WorldView world, CellTerrainAppearance terrain, float worldX, float worldY) {
        MapView map = world.map();
        if (terrain == null) {
            return map.inBounds(Math.round(worldX), Math.round(worldY));
        }
        float fx = terrain.cellXFromWorld(worldX, worldY);
        float fy = terrain.cellYFromWorld(worldX, worldY);
        if (isNearInteger(fx) && isNearInteger(fy)) {
            return map.inBounds(Math.round(fx), Math.round(fy));
        }
        int x0 = (int) Math.floor(fx);
        int y0 = (int) Math.floor(fy);
        int inCount = 0;
        for (int dy = 0; dy <= 1; dy++) {
            for (int dx = 0; dx <= 1; dx++) {
                if (map.inBounds(x0 + dx, y0 + dy)) {
                    inCount++;
                }
            }
        }
        return inCount >= 2;
    }

    private static boolean evaluateWorldCellState(
            WorldView world,
            CellTerrainAppearance terrain,
            int viewerId,
            float worldX,
            float worldY,
            boolean checkExplored) {
        if (viewerId < 0 || viewerId >= world.playerCount()) {
            return false;
        }
        MapView map = world.map();
        if (terrain == null) {
            int cx = Math.round(worldX);
            int cy = Math.round(worldY);
            return checkExplored
                    ? isCellExplored(world, viewerId, cx, cy)
                    : isCellVisible(world, viewerId, cx, cy);
        }
        float fx = terrain.cellXFromWorld(worldX, worldY);
        float fy = terrain.cellYFromWorld(worldX, worldY);
        if (isNearInteger(fx) && isNearInteger(fy)) {
            int cx = Math.round(fx);
            int cy = Math.round(fy);
            return checkExplored
                    ? isCellExplored(world, viewerId, cx, cy)
                    : isCellVisible(world, viewerId, cx, cy);
        }
        int x0 = (int) Math.floor(fx);
        int y0 = (int) Math.floor(fy);
        int inBounds = 0;
        int matched = 0;
        for (int dy = 0; dy <= 1; dy++) {
            for (int dx = 0; dx <= 1; dx++) {
                int cx = x0 + dx;
                int cy = y0 + dy;
                if (!map.inBounds(cx, cy)) {
                    continue;
                }
                inBounds++;
                boolean ok =
                        checkExplored
                                ? isCellExplored(world, viewerId, cx, cy)
                                : isCellVisible(world, viewerId, cx, cy);
                if (ok) {
                    matched++;
                }
            }
        }
        if (inBounds == 0) {
            return false;
        }
        return matched >= Math.min(2, inBounds);
    }

    private static boolean isNearInteger(float value) {
        return Math.abs(value - Math.round(value)) < 0.25f;
    }

    private static boolean touchesCellState(
            WorldView world,
            CellTerrainAppearance terrain,
            int viewerId,
            float worldX,
            float worldY,
            boolean checkExplored) {
        Objects.requireNonNull(world, "world");
        MapView map = world.map();
        float fx = terrain == null ? worldX : terrain.cellXFromWorld(worldX, worldY);
        float fy = terrain == null ? worldY : terrain.cellYFromWorld(worldX, worldY);
        if (isNearInteger(fx) && isNearInteger(fy)) {
            int cx = Math.round(fx);
            int cy = Math.round(fy);
            if (!map.inBounds(cx, cy)) {
                return true;
            }
            return checkExplored
                    ? isCellExplored(world, viewerId, cx, cy)
                    : isCellVisible(world, viewerId, cx, cy);
        }
        int x0 = (int) Math.floor(fx);
        int y0 = (int) Math.floor(fy);
        boolean anyInBounds = false;
        for (int dy = 0; dy <= 1; dy++) {
            for (int dx = 0; dx <= 1; dx++) {
                int cx = x0 + dx;
                int cy = y0 + dy;
                if (!map.inBounds(cx, cy)) {
                    continue;
                }
                anyInBounds = true;
                boolean ok =
                        checkExplored
                                ? isCellExplored(world, viewerId, cx, cy)
                                : isCellVisible(world, viewerId, cx, cy);
                if (ok) {
                    return true;
                }
            }
        }
        return !anyInBounds;
    }
}
