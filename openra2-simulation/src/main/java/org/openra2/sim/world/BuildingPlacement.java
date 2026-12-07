package org.openra2.sim.world;

import java.util.Objects;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WorldView;

/**
 * 合成建筑放置的几何与占格规则。
 *
 * <p>PLACE 以指令给出的单元格为占地矩形的西北角（最小 X、最小 Y）。矩形内每一格都必须同时满足：
 *
 * <ul>
 *   <li>位于地图边界内；
 *   <li>地形可放置（既不是 {@link GridGameMap#BLOCKED_TERRAIN_ID}，也不是 {@link GridGameMap#ORE_TERRAIN_ID}）；
 *   <li>当前没有被任何实体占用。
 * </ul>
 *
 * <p>此外，占地矩形必须与己方一座存活建筑的占地正交相邻（共享一条边，不含仅对角相接）。若该玩家尚无存活建筑，则必须与己方一座存活单位的占地正交相邻，以便落下第一座建筑。
 *
 * <p>本类只提供纯几何与占格辅助；待放置队列与玩家归属由 {@code WorldState} 检查。
 */
public final class BuildingPlacement {

    /** 禁止实例化。 */
    private BuildingPlacement() {}

    /**
     * 判断以 {@code originX, originY} 为西北角、宽 {@code width} 高 {@code height} 的矩形是否完全落在地图内。
     *
     * @param map 地图，不得为 {@code null}
     * @param originX 西北角 X
     * @param originY 西北角 Y
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @return 若完全在界内返回 {@code true}
     * @throws NullPointerException 若 {@code map} 为 {@code null}
     * @throws IllegalArgumentException 若宽或高不是正数
     */
    public static boolean footprintInBounds(
            GameMap map, int originX, int originY, int width, int height) {
        Objects.requireNonNull(map, "map");
        requirePositiveFootprint(width, height);
        if (originX < 0 || originY < 0) {
            return false;
        }
        if (originX > map.width() - width) {
            return false;
        }
        if (originY > map.height() - height) {
            return false;
        }
        return true;
    }

    /**
     * 判断占地矩形内每一格都在界内、地形可放置且当前未被占用。
     *
     * @param map 地图，不得为 {@code null}
     * @param occupancy 占用表，不得为 {@code null}
     * @param originX 西北角 X
     * @param originY 西北角 Y
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @return 若可以占用整块矩形返回 {@code true}
     * @throws NullPointerException 若地图或占用表为 {@code null}
     * @throws IllegalArgumentException 若宽或高不是正数
     */
    public static boolean footprintClearAndBuildable(
            GameMap map, Occupancy occupancy, int originX, int originY, int width, int height) {
        Objects.requireNonNull(occupancy, "occupancy");
        if (!footprintInBounds(map, originX, originY, width, height)) {
            return false;
        }
        for (int cellY = originY; cellY < originY + height; cellY++) {
            for (int cellX = originX; cellX < originX + width; cellX++) {
                if (!GridGameMap.isBuildableTerrain(map.terrainId(cellX, cellY))) {
                    return false;
                }
                if (occupancy.isOccupied(cellX, cellY)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * 基于只读 {@link MapView} 判断单个单元格是否可供建筑放置（在界内、地形可建造且未被占用）。
     *
     * @param map 地图视图，不得为 {@code null}
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 若可放置返回 {@code true}
     * @throws NullPointerException 若 {@code map} 为 {@code null}
     */
    public static boolean isCellBuildable(MapView map, int cellX, int cellY) {
        Objects.requireNonNull(map, "map");
        return map.inBounds(cellX, cellY)
                && GridGameMap.isBuildableTerrain(map.terrainId(cellX, cellY))
                && !map.isOccupied(cellX, cellY);
    }

    /**
     * 基于只读 {@link MapView} 判断占地矩形内每一格是否都在界内、地形可放置且未被占用。
     *
     * @param map 地图视图，不得为 {@code null}
     * @param originX 西北角 X
     * @param originY 西北角 Y
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @return 若整块矩形可建造返回 {@code true}
     * @throws NullPointerException 若 {@code map} 为 {@code null}
     * @throws IllegalArgumentException 若宽或高不是正数
     */
    public static boolean footprintClearAndBuildable(
            MapView map, int originX, int originY, int width, int height) {
        Objects.requireNonNull(map, "map");
        requirePositiveFootprint(width, height);
        if (originX < 0
                || originY < 0
                || originX > map.width() - width
                || originY > map.height() - height) {
            return false;
        }
        for (int cellY = originY; cellY < originY + height; cellY++) {
            for (int cellX = originX; cellX < originX + width; cellX++) {
                if (!isCellBuildable(map, cellX, cellY)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** 玩家己方建筑建造辐射间距默认上限（契合原版 RA2/YR 建筑半径）。 */
    public static final int DEFAULT_BUILD_GAP = 3;

    /**
     * 校验己方基地扩张范围（已存在建筑须与至少一座己方建筑间距在 3 格内；尚无建筑时与己方单位邻接即可）。
     *
     * @param world 世界快照，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @param playerId 玩家标识
     * @param originX 西北角 X
     * @param originY 西北角 Y
     * @param width 占地宽度，必须为正
     * @param height 占地高度，必须为正
     * @return 若满足基地建造间距规则返回 {@code true}
     * @throws NullPointerException 若 {@code world} 或 {@code rules} 为 {@code null}
     * @throws IllegalArgumentException 若宽或高不是正数
     */
    public static boolean hasPlacementAdjacency(
            WorldView world,
            Rules rules,
            int playerId,
            int originX,
            int originY,
            int width,
            int height) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(rules, "rules");
        requirePositiveFootprint(width, height);
        if (playerId < 0 || playerId >= world.playerCount()) {
            return false;
        }
        int[] entityIds = world.entityIds();
        boolean hasStructure = false;
        for (int i = 0; i < entityIds.length; i++) {
            EntityView entity = world.entity(entityIds[i]);
            if (!entity.isAlive() || entity.ownerId() != playerId) {
                continue;
            }
            if (rules.unit(entity.typeId()).isStructure()) {
                hasStructure = true;
                if (withinBuildGap(
                        originX,
                        originY,
                        width,
                        height,
                        entity.occupiedCellX(),
                        entity.occupiedCellY(),
                        entity.footprintWidth(),
                        entity.footprintHeight(),
                        DEFAULT_BUILD_GAP)) {
                    return true;
                }
            }
        }
        if (hasStructure) {
            return false;
        }
        for (int i = 0; i < entityIds.length; i++) {
            EntityView entity = world.entity(entityIds[i]);
            if (!entity.isAlive() || entity.ownerId() != playerId) {
                continue;
            }
            if (withinBuildGap(
                    originX,
                    originY,
                    width,
                    height,
                    entity.occupiedCellX(),
                    entity.occupiedCellY(),
                    entity.footprintWidth(),
                    entity.footprintHeight(),
                    DEFAULT_BUILD_GAP)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 基于只读 {@link WorldView} 判断玩家是否可以在指定位置放置某类型建筑（综合地形、占格与邻接校验）。
     *
     * @param world 世界快照，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @param playerId 玩家标识
     * @param typeId 建筑类型标识
     * @param originX 西北角 X
     * @param originY 西北角 Y
     * @return 若合法可放返回 {@code true}
     * @throws NullPointerException 若 {@code world} 或 {@code rules} 为 {@code null}
     */
    public static boolean canPlaceStructure(
            WorldView world, Rules rules, int playerId, int typeId, int originX, int originY) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(rules, "rules");
        if (playerId < 0 || playerId >= world.playerCount() || !rules.hasUnit(typeId)) {
            return false;
        }
        UnitRules unitRules = rules.unit(typeId);
        if (!unitRules.isStructure()) {
            return false;
        }
        int width = unitRules.footprintWidth();
        int height = unitRules.footprintHeight();
        return footprintClearAndBuildable(world.map(), originX, originY, width, height)
                && hasPlacementAdjacency(world, rules, playerId, originX, originY, width, height);
    }

    /**
     * 判断两个不重叠的轴对齐矩形之间的切比雪夫间距是否不超过 {@code maxGap} 格。
     *
     * @param ax 矩形 A 的西北角 X
     * @param ay 矩形 A 的西北角 Y
     * @param aw 矩形 A 的宽度，必须为正
     * @param ah 矩形 A 的高度，必须为正
     * @param bx 矩形 B 的西北角 X
     * @param by 矩形 B 的西北角 Y
     * @param bw 矩形 B 的宽度，必须为正
     * @param bh 矩形 B 的高度，必须为正
     * @param maxGap 允许的最大空格距离，必须非负
     * @return 若两者不重叠且距离在 {@code maxGap} 格内返回 {@code true}
     * @throws IllegalArgumentException 若任一宽或高不是正数或 {@code maxGap} 为负
     */
    public static boolean withinBuildGap(
            int ax, int ay, int aw, int ah, int bx, int by, int bw, int bh, int maxGap) {
        requirePositiveFootprint(aw, ah);
        requirePositiveFootprint(bw, bh);
        if (maxGap < 0) {
            throw new IllegalArgumentException("建造最大间距不能为负: " + maxGap);
        }
        if (rangesOverlap(ax, aw, bx, bw) && rangesOverlap(ay, ah, by, bh)) {
            return false;
        }
        int gapX = 0;
        if (ax > bx + bw) {
            gapX = ax - (bx + bw);
        } else if (bx > ax + aw) {
            gapX = bx - (ax + aw);
        }
        int gapY = 0;
        if (ay > by + bh) {
            gapY = ay - (by + bh);
        } else if (by > ay + ah) {
            gapY = by - (ay + ah);
        }
        int maxAxisGap = gapX >= gapY ? gapX : gapY;
        return maxAxisGap <= maxGap;
    }

    /**
     * 判断两个轴对齐矩形是否正交相邻（共享一条边且内部不相交）。
     *
     * @param ax 矩形 A 的西北角 X
     * @param ay 矩形 A 的西北角 Y
     * @param aw 矩形 A 的宽度，必须为正
     * @param ah 矩形 A 的高度，必须为正
     * @param bx 矩形 B 的西北角 X
     * @param by 矩形 B 的西北角 Y
     * @param bw 矩形 B 的宽度，必须为正
     * @param bh 矩形 B 的高度，必须为正
     * @return 若正交相邻返回 {@code true}
     * @throws IllegalArgumentException 若任一宽或高不是正数
     */
    public static boolean orthogonallyAdjacent(
            int ax, int ay, int aw, int ah, int bx, int by, int bw, int bh) {
        requirePositiveFootprint(aw, ah);
        requirePositiveFootprint(bw, bh);
        if (rangesOverlap(ax, aw, bx, bw) && rangesOverlap(ay, ah, by, bh)) {
            return false;
        }
        boolean horizontalTouch = (ax + aw == bx || bx + bw == ax) && rangesOverlap(ay, ah, by, bh);
        boolean verticalTouch = (ay + ah == by || by + bh == ay) && rangesOverlap(ax, aw, bx, bw);
        return horizontalTouch || verticalTouch;
    }

    /**
     * 将占地矩形内的全部单元格标记为被 {@code entityId} 占用。调用前必须已经通过 {@link #footprintClearAndBuildable}。
     *
     * @param occupancy 占用表，不得为 {@code null}
     * @param originX 西北角 X
     * @param originY 西北角 Y
     * @param rules 单位规则，不得为 {@code null}
     * @param entityId 实体标识，必须非负
     * @throws NullPointerException 若占用表或规则为 {@code null}
     */
    public static void occupyFootprint(
            Occupancy occupancy, int originX, int originY, UnitRules rules, int entityId) {
        Objects.requireNonNull(occupancy, "occupancy");
        Objects.requireNonNull(rules, "rules");
        int width = rules.footprintWidth();
        int height = rules.footprintHeight();
        for (int cellY = originY; cellY < originY + height; cellY++) {
            for (int cellX = originX; cellX < originX + width; cellX++) {
                occupancy.occupy(cellX, cellY, entityId);
            }
        }
    }

    /**
     * 释放占地矩形内仍由 {@code entityId} 持有的全部单元格。
     *
     * @param occupancy 占用表，不得为 {@code null}
     * @param originX 西北角 X
     * @param originY 西北角 Y
     * @param rules 单位规则，不得为 {@code null}
     * @param entityId 实体标识，必须非负
     * @throws NullPointerException 若占用表或规则为 {@code null}
     */
    public static void releaseFootprint(
            Occupancy occupancy, int originX, int originY, UnitRules rules, int entityId) {
        Objects.requireNonNull(occupancy, "occupancy");
        Objects.requireNonNull(rules, "rules");
        int width = rules.footprintWidth();
        int height = rules.footprintHeight();
        for (int cellY = originY; cellY < originY + height; cellY++) {
            for (int cellX = originX; cellX < originX + width; cellX++) {
                if (occupancy.occupantId(cellX, cellY) == entityId) {
                    occupancy.release(cellX, cellY, entityId);
                }
            }
        }
    }

    /**
     * 判断两个半开区间 {@code [start, start + length)} 是否相交。
     *
     * @param startA 区间 A 起点
     * @param lengthA 区间 A 长度，必须为正
     * @param startB 区间 B 起点
     * @param lengthB 区间 B 长度，必须为正
     * @return 若相交返回 {@code true}
     */
    private static boolean rangesOverlap(int startA, int lengthA, int startB, int lengthB) {
        return startA < startB + lengthB && startB < startA + lengthA;
    }

    /**
     * 校验占地尺寸为正。
     *
     * @param width 宽
     * @param height 高
     */
    private static void requirePositiveFootprint(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("占地必须为正: " + width + "x" + height);
        }
    }
}
