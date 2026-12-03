package org.openra2.sim.world;

import java.util.Objects;
import org.openra2.core.api.Rules;

/**
 * 基于地形边界、规则表和当前占用的通过性查询。
 *
 * <p>地形标识为 {@link GridGameMap#BLOCKED_TERRAIN_ID} 的格子不可通行。其他界内地形可走。若单元格已被其他实体占用，则 {@link
 * #isPassable(int, int, int)} 返回不可进入；自己已经占用的格子在 {@link #canEnter(int, int, int, int)}
 * 中视为可停留。未知单位类型会失败，而不是被当成不可通过。
 */
public final class GridPassability implements Passability {

    private final GameMap map;
    private final Occupancy occupancy;
    private final Rules rules;

    /**
     * 绑定地图、占用表和规则。
     *
     * @param map 地图，不得为 {@code null}
     * @param occupancy 占用表，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public GridPassability(GameMap map, Occupancy occupancy, Rules rules) {
        this.map = Objects.requireNonNull(map, "map");
        this.occupancy = Objects.requireNonNull(occupancy, "occupancy");
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    @Override
    public boolean isPassable(int cellX, int cellY, int unitTypeId) {
        if (!map.inBounds(cellX, cellY)) {
            throw new IllegalArgumentException("单元格越界: " + cellX + "," + cellY);
        }
        if (!rules.hasUnit(unitTypeId)) {
            throw new IllegalArgumentException("未知单位类型: " + unitTypeId);
        }
        if (!GridGameMap.isWalkableTerrain(map.terrainId(cellX, cellY))) {
            return false;
        }
        int occupant = occupancy.occupantId(cellX, cellY);
        return occupant == Occupancy.NO_ENTITY;
    }

    /**
     * 判断指定实体是否可以进入该单元格。
     *
     * <p>自己已经占用的格子返回 {@code true}，以便单位在已预定的下一格上继续移动。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @param unitTypeId 单位类型标识
     * @param entityId 申请进入的实体标识，必须非负
     * @return 若可进入返回 {@code true}
     * @throws IllegalArgumentException 若坐标越界、单位类型未知，或实体标识为负
     */
    public boolean canEnter(int cellX, int cellY, int unitTypeId, int entityId) {
        if (entityId < 0) {
            throw new IllegalArgumentException("实体标识必须非负: " + entityId);
        }
        if (!map.inBounds(cellX, cellY)) {
            throw new IllegalArgumentException("单元格越界: " + cellX + "," + cellY);
        }
        if (!rules.hasUnit(unitTypeId)) {
            throw new IllegalArgumentException("未知单位类型: " + unitTypeId);
        }
        if (!GridGameMap.isWalkableTerrain(map.terrainId(cellX, cellY))) {
            return false;
        }
        int occupant = occupancy.occupantId(cellX, cellY);
        return occupant == Occupancy.NO_ENTITY || occupant == entityId;
    }
}
