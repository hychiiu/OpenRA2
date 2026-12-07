package org.openra2.sim.world;

import java.util.Arrays;
import java.util.Objects;
import org.openra2.core.api.AssetId;

/**
 * 以规则网格保存地形的合成地图。
 *
 * <p>地形在加载时确定，本节点不会在模拟过程中改写地形标识。默认合成地图使用棋盘交错的两种地形（0 与 1），以便等距渲染复用已有的浅色/深色图块。
 */
public final class GridGameMap implements GameMap {

    /** 不可通行的障碍地形标识。棋盘上的 0 与 1 仍是可走的地表。 */
    public static final int BLOCKED_TERRAIN_ID = 2;

    /** 可采集矿区地形标识。允许地面单位通行与采集，但默认不允许直接建造。 */
    public static final int ORE_TERRAIN_ID = 3;

    private final AssetId id;
    private final int width;
    private final int height;
    private final int[] terrainIds;

    /**
     * 用已有的地形数组构造地图。
     *
     * @param id 地图逻辑标识，不得为 {@code null}
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param terrainIds 行优先的地形标识，长度必须等于 {@code width * height}，不得为 {@code null}
     * @throws NullPointerException 若标识或数组为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数或数组长度不匹配
     */
    public GridGameMap(AssetId id, int width, int height, int[] terrainIds) {
        this.id = Objects.requireNonNull(id, "id");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图尺寸必须为正: " + width + "x" + height);
        }
        Objects.requireNonNull(terrainIds, "terrainIds");
        int expected = width * height;
        if (terrainIds.length != expected) {
            throw new IllegalArgumentException(
                    "地形数组长度必须为 " + expected + "，实际为 " + terrainIds.length);
        }
        this.width = width;
        this.height = height;
        this.terrainIds = Arrays.copyOf(terrainIds, terrainIds.length);
    }

    /**
     * 构造棋盘交错地形的合成地图。
     *
     * @param id 地图逻辑标识，不得为 {@code null}
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @return 地图，永不为 {@code null}
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数
     */
    public static GridGameMap checkerboard(AssetId id, int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图尺寸必须为正: " + width + "x" + height);
        }
        int[] terrainIds = new int[width * height];
        for (int cellY = 0; cellY < height; cellY++) {
            for (int cellX = 0; cellX < width; cellX++) {
                terrainIds[cellY * width + cellX] = (cellX + cellY) & 1;
            }
        }
        return new GridGameMap(id, width, height, terrainIds);
    }

    /**
     * 判断该地形是否允许地面单位进入。
     *
     * @param terrainId 地形标识
     * @return 若不是障碍地形返回 {@code true}
     */
    public static boolean isWalkableTerrain(int terrainId) {
        return terrainId != BLOCKED_TERRAIN_ID;
    }

    /**
     * 判断该地形是否为可采集矿区。
     *
     * @param terrainId 地形标识
     * @return 若为矿区返回 {@code true}
     */
    public static boolean isOreTerrain(int terrainId) {
        return terrainId == ORE_TERRAIN_ID;
    }

    /**
     * 判断该地形是否允许放置建筑。
     *
     * @param terrainId 地形标识
     * @return 若既非障碍也非矿区则返回 {@code true}
     */
    public static boolean isBuildableTerrain(int terrainId) {
        return terrainId != BLOCKED_TERRAIN_ID && terrainId != ORE_TERRAIN_ID;
    }

    /**
     * 基于当前地图生成一份将指定单元格标记为矿区的新地图（保留障碍与海洋等不可通行地形）。
     *
     * @param oreXs 矿区格 X 坐标，不得为 {@code null}
     * @param oreYs 矿区格 Y 坐标，不得为 {@code null}，长度必须与 {@code oreXs} 一致
     * @return 新地图（若输入为空则返回当前实例），永不为 {@code null}
     * @throws NullPointerException 若任一数组为 {@code null}
     * @throws IllegalArgumentException 若数组长度不一致或坐标越界
     */
    public GridGameMap withOreCells(int[] oreXs, int[] oreYs) {
        Objects.requireNonNull(oreXs, "oreXs");
        Objects.requireNonNull(oreYs, "oreYs");
        if (oreXs.length != oreYs.length) {
            throw new IllegalArgumentException("矿区坐标数组长度必须一致");
        }
        if (oreXs.length == 0) {
            return this;
        }
        int[] next = copyTerrainIds();
        for (int i = 0; i < oreXs.length; i++) {
            int cellX = oreXs[i];
            int cellY = oreYs[i];
            if (!inBounds(cellX, cellY)) {
                throw new IllegalArgumentException("矿区格越界: " + cellX + "," + cellY);
            }
            int linearIndex = cellY * width + cellX;
            if (isWalkableTerrain(next[linearIndex])) {
                next[linearIndex] = ORE_TERRAIN_ID;
            }
        }
        return new GridGameMap(id, width, height, next);
    }

    /**
     * 构造带有障碍格的棋盘地图。
     *
     * @param id 地图逻辑标识，不得为 {@code null}
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param blockedXs 障碍格 X 坐标，不得为 {@code null}
     * @param blockedYs 障碍格 Y 坐标，不得为 {@code null}，长度必须与 {@code blockedXs} 一致
     * @return 地图，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若尺寸、数组长度或障碍坐标不合法
     */
    public static GridGameMap checkerboardWithBlocked(
            AssetId id, int width, int height, int[] blockedXs, int[] blockedYs) {
        Objects.requireNonNull(blockedXs, "blockedXs");
        Objects.requireNonNull(blockedYs, "blockedYs");
        if (blockedXs.length != blockedYs.length) {
            throw new IllegalArgumentException("障碍坐标数组长度必须一致");
        }
        GridGameMap base = checkerboard(id, width, height);
        int[] terrainIds = base.copyTerrainIds();
        for (int i = 0; i < blockedXs.length; i++) {
            int cellX = blockedXs[i];
            int cellY = blockedYs[i];
            if (cellX < 0 || cellX >= width || cellY < 0 || cellY >= height) {
                throw new IllegalArgumentException("障碍格越界: " + cellX + "," + cellY);
            }
            terrainIds[cellY * width + cellX] = BLOCKED_TERRAIN_ID;
        }
        return new GridGameMap(id, width, height, terrainIds);
    }

    @Override
    public AssetId id() {
        return id;
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public boolean inBounds(int cellX, int cellY) {
        return cellX >= 0 && cellX < width && cellY >= 0 && cellY < height;
    }

    @Override
    public int terrainId(int cellX, int cellY) {
        return terrainIds[index(cellX, cellY)];
    }

    /**
     * 返回单元格总数。
     *
     * @return 总格数，等于 {@code width * height}
     */
    public int cellCount() {
        return terrainIds.length;
    }

    /**
     * 按行优先下标直接读取地形标识，供内部校验和遍历避免分配副本数组。
     *
     * @param linearIndex 行优先下标，必须位于 {@code [0, cellCount())}
     * @return 地形标识
     * @throws IllegalArgumentException 若下标越界
     */
    public int terrainIdAtIndex(int linearIndex) {
        if (linearIndex < 0 || linearIndex >= terrainIds.length) {
            throw new IllegalArgumentException("地形下标越界: " + linearIndex);
        }
        return terrainIds[linearIndex];
    }

    /**
     * 复制地形数组，供快照使用。
     *
     * @return 行优先副本，永不为 {@code null}
     */
    public int[] copyTerrainIds() {
        return Arrays.copyOf(terrainIds, terrainIds.length);
    }

    /**
     * 把坐标转换为行优先下标。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 下标
     */
    private int index(int cellX, int cellY) {
        if (!inBounds(cellX, cellY)) {
            throw new IllegalArgumentException("单元格越界: " + cellX + "," + cellY);
        }
        return cellY * width + cellX;
    }
}
