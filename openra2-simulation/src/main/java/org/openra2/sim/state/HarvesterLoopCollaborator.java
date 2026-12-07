package org.openra2.sim.state;

import java.util.List;
import java.util.Objects;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.sim.world.CellOccupancy;
import org.openra2.sim.world.GridGameMap;

/**
 * 矿车自动采集、满载回矿场、卸矿入账与再出发的确定性经济闭环协作者。
 *
 * <p>在生产与状态推进阶段按实体升序遍历全部存活矿车，不修改只读地图地形，也不引入任何浮点或非确定容器。
 */
final class HarvesterLoopCollaborator {

    /** 矿车单次满载容量。 */
    static final int HARVEST_CAPACITY = 500;

    /** 矿车停在矿区格上时每逻辑帧采集的矿量。 */
    static final int HARVEST_RATE_PER_TICK = 10;

    /** 禁止实例化。 */
    private HarvesterLoopCollaborator() {}

    /**
     * 推进一帧全部存活矿车的采集与交矿行为。
     *
     * @param world 世界状态，不得为 {@code null}
     */
    static void step(WorldState world) {
        Objects.requireNonNull(world, "world");
        Rules rules = world.rules();
        GridGameMap map = world.map();
        CellOccupancy occupancy = world.occupancy();
        List<MobileUnit> units = world.units();
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (!unit.isAlive() || unit.health() <= 0) {
                continue;
            }
            UnitRules unitRules = rules.unit(unit.typeId());
            if (!SkirmishUnitRoles.isHarvester(unitRules)) {
                continue;
            }
            stepHarvester(world, map, occupancy, rules, units, unit);
        }
    }

    /**
     * 推进单台矿车的采集/回矿决策。
     *
     * @param world 世界状态
     * @param map 地图
     * @param occupancy 占格表
     * @param rules 规则表
     * @param units 全部单位列表
     * @param unit 当前矿车
     */
    private static void stepHarvester(
            WorldState world,
            GridGameMap map,
            CellOccupancy occupancy,
            Rules rules,
            List<MobileUnit> units,
            MobileUnit unit) {
        if (unit.oreLoad() >= HARVEST_CAPACITY) {
            returnToRefinery(world, map, occupancy, rules, units, unit);
            return;
        }
        if (unit.hasDestination() || unit.hasReservedCell()) {
            return;
        }
        int cellX = unit.occupiedX();
        int cellY = unit.occupiedY();
        if (map.inBounds(cellX, cellY) && GridGameMap.isOreTerrain(map.terrainId(cellX, cellY))) {
            int nextLoad = unit.oreLoad() + HARVEST_RATE_PER_TICK;
            unit.setOreLoad(nextLoad > HARVEST_CAPACITY ? HARVEST_CAPACITY : nextLoad);
            return;
        }
        int[] nearestOre = findNearestOreCell(map, occupancy, cellX, cellY);
        if (nearestOre != null) {
            unit.setDestination(nearestOre[0], nearestOre[1]);
        } else if (unit.oreLoad() > 0) {
            returnToRefinery(world, map, occupancy, rules, units, unit);
        }
    }

    /**
     * 令矿车前往最近矿场或直接卸矿入账。
     *
     * @param world 世界状态
     * @param map 地图
     * @param occupancy 占格表
     * @param rules 规则表
     * @param units 全部单位列表
     * @param unit 矿车
     */
    private static void returnToRefinery(
            WorldState world,
            GridGameMap map,
            CellOccupancy occupancy,
            Rules rules,
            List<MobileUnit> units,
            MobileUnit unit) {
        MobileUnit refinery = findNearestOwnedRefinery(rules, units, unit);
        if (refinery == null) {
            return;
        }
        if (!unit.hasReservedCell()
                && distanceToFootprint(unit.occupiedX(), unit.occupiedY(), refinery) <= 1) {
            int deposit = unit.oreLoad();
            if (deposit > 0) {
                world.economy().credit(unit.ownerId(), deposit);
                unit.setOreLoad(0);
            }
            unit.clearDestination();
            return;
        }
        if (unit.hasDestination() || unit.hasReservedCell()) {
            return;
        }
        int[] approachCell = findNearestApproachCell(map, occupancy, refinery, unit);
        if (approachCell != null) {
            unit.setDestination(approachCell[0], approachCell[1]);
        } else {
            unit.setDestination(refinery.occupiedX(), refinery.occupiedY());
        }
    }

    /**
     * 查找同一玩家存活的最近精炼厂。
     *
     * @param rules 规则表
     * @param units 全部单位
     * @param unit 矿车
     * @return 最近精炼厂；若没有则返回 {@code null}
     */
    private static MobileUnit findNearestOwnedRefinery(
            Rules rules, List<MobileUnit> units, MobileUnit unit) {
        MobileUnit best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < units.size(); i++) {
            MobileUnit candidate = units.get(i);
            if (!candidate.isAlive()
                    || candidate.health() <= 0
                    || candidate.ownerId() != unit.ownerId()) {
                continue;
            }
            if (!SkirmishUnitRoles.isRefinery(rules.unit(candidate.typeId()))) {
                continue;
            }
            int distance = distanceToFootprint(unit.occupiedX(), unit.occupiedY(), candidate);
            if (best == null || distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best;
    }

    /**
     * 查找距离矿场最近的可通行且未被占用的矿区格。
     *
     * @param map 地图
     * @param occupancy 占格表
     * @param originX 起点 X
     * @param originY 起点 Y
     * @return 矿区坐标 {@code {x, y}}；不存在时返回 {@code null}
     */
    private static int[] findNearestOreCell(
            GridGameMap map, CellOccupancy occupancy, int originX, int originY) {
        int bestX = -1;
        int bestY = -1;
        int bestChebyshev = Integer.MAX_VALUE;
        int bestManhattan = Integer.MAX_VALUE;
        for (int cellY = 0; cellY < map.height(); cellY++) {
            for (int cellX = 0; cellX < map.width(); cellX++) {
                if (!GridGameMap.isOreTerrain(map.terrainId(cellX, cellY))) {
                    continue;
                }
                if (occupancy.isOccupied(cellX, cellY)) {
                    continue;
                }
                int dx = abs(cellX - originX);
                int dy = abs(cellY - originY);
                int chebyshev = dx >= dy ? dx : dy;
                int manhattan = dx + dy;
                if (chebyshev < bestChebyshev
                        || (chebyshev == bestChebyshev && manhattan < bestManhattan)) {
                    bestX = cellX;
                    bestY = cellY;
                    bestChebyshev = chebyshev;
                    bestManhattan = manhattan;
                }
            }
        }
        return bestX >= 0 ? new int[] {bestX, bestY} : null;
    }

    /**
     * 在矿场占地外围一圈寻找最适合矿车停靠交矿的可通行格。
     *
     * @param map 地图
     * @param occupancy 占格表
     * @param refinery 矿场
     * @param unit 矿车
     * @return 目标单元格 {@code {x, y}}；找不到空闲邻格时为 {@code null}
     */
    private static int[] findNearestApproachCell(
            GridGameMap map, CellOccupancy occupancy, MobileUnit refinery, MobileUnit unit) {
        int rx = refinery.occupiedX();
        int ry = refinery.occupiedY();
        int maxX = rx + refinery.footprintWidth();
        int maxY = ry + refinery.footprintHeight();
        int bestX = -1;
        int bestY = -1;
        int bestDistance = Integer.MAX_VALUE;
        for (int cellY = ry - 1; cellY <= maxY; cellY++) {
            for (int cellX = rx - 1; cellX <= maxX; cellX++) {
                if (!map.inBounds(cellX, cellY)) {
                    continue;
                }
                if (!GridGameMap.isWalkableTerrain(map.terrainId(cellX, cellY))) {
                    continue;
                }
                if (occupancy.isOccupied(cellX, cellY)
                        && occupancy.occupantId(cellX, cellY) != unit.id()) {
                    continue;
                }
                int dx = abs(cellX - unit.occupiedX());
                int dy = abs(cellY - unit.occupiedY());
                int distance = dx >= dy ? dx : dy;
                if (distance < bestDistance) {
                    bestX = cellX;
                    bestY = cellY;
                    bestDistance = distance;
                }
            }
        }
        return bestX >= 0 ? new int[] {bestX, bestY} : null;
    }

    /**
     * 计算指定单元格到建筑占地矩形的最小切比雪夫距离。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @param structure 目标建筑
     * @return 距离，相邻为 1，重叠为 0
     */
    private static int distanceToFootprint(int cellX, int cellY, MobileUnit structure) {
        int rx = structure.occupiedX();
        int ry = structure.occupiedY();
        int maxX = rx + structure.footprintWidth() - 1;
        int maxY = ry + structure.footprintHeight() - 1;
        int dx = cellX < rx ? rx - cellX : (cellX > maxX ? cellX - maxX : 0);
        int dy = cellY < ry ? ry - cellY : (cellY > maxY ? cellY - maxY : 0);
        return dx >= dy ? dx : dy;
    }

    /**
     * 计算整数绝对值。
     *
     * @param value 输入值
     * @return 绝对值
     */
    private static int abs(int value) {
        return value < 0 ? -value : value;
    }
}
