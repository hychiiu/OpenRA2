package org.openra2.tools.inspect;

import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.mod.yr.map.IsoCoordinates;
import org.openra2.mod.yr.map.MapSize;
import org.openra2.mod.yr.map.TheaterTilesets;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/** 封装零售地图解码后的完整通行栅格、场景放置锚点选取与高度查询辅助逻辑。 */
final class ScenarioPadSelector {

    /** 禁止实例化。 */
    private ScenarioPadSelector() {}

    /**
     * 已选取的可玩区域内场景锚点原点。
     *
     * @param originX 场景锚点左上角所在地图列坐标
     * @param originY 场景锚点左上角所在地图行坐标
     */
    record Window(int originX, int originY) {}

    /**
     * 单元格的纹理模板条目名、图块集节号、子图块编号、阻挡属性与地形高度。
     *
     * @param entryName 关联的 TMP 条目名称，缺失图块时可为 {@code null}
     * @param setIndex 所属战区图块集编号，未知图块时为 {@code -1}
     * @param subTile 模板内部线性子图块序号
     * @param blocked 是否对该格通行造成阻挡
     * @param height 单元格高度层级
     */
    record CellVisual(String entryName, int setIndex, int subTile, boolean blocked, int height) {

        /**
         * 构造缺图块占位用的默认阻塞视觉信息。
         *
         * @param height 单元格高度层级
         * @return 标记为阻塞且无模板条目的视觉信息，永不为 {@code null}
         */
        static CellVisual missing(int height) {
            return new CellVisual(null, -1, 0, true, height);
        }
    }

    /** 基于地图全尺寸矩形的逐格地形视觉与阻挡栅格。 */
    static final class TerrainGrid {

        private final MapSize size;
        private final CellVisual[][] cells;

        /**
         * 构造包含地图尺寸与逐格视觉信息的地形栅格。
         *
         * @param size 地图尺寸描述符，不可为 {@code null}
         * @param cells 按 {@code [y][x]} 索引的单元格视觉二维数组，不可为 {@code null}
         */
        TerrainGrid(MapSize size, CellVisual[][] cells) {
            this.size = size;
            this.cells = cells;
        }

        /**
         * 返回地图完整尺寸描述。
         *
         * @return 地图尺寸对象，永不为 {@code null}
         */
        MapSize size() {
            return size;
        }

        /**
         * 返回地图总列数。
         *
         * @return 地图宽度（单元格）
         */
        int width() {
            return size.width();
        }

        /**
         * 返回地图总行数。
         *
         * @return 地图高度（单元格）
         */
        int height() {
            return size.height();
        }

        /**
         * 判断给定矩形栅格坐标是否落在地图范围内。
         *
         * @param x 矩形列坐标
         * @param y 矩形行坐标
         * @return 若坐标在合法边界内则返回 {@code true}
         */
        boolean contains(int x, int y) {
            return size.contains(x, y);
        }

        /**
         * 读取指定坐标单元格的视觉与阻挡属性。
         *
         * @param x 矩形列坐标
         * @param y 矩形行坐标
         * @return 对应的单元格视觉快照，永不为 {@code null}
         */
        CellVisual visual(int x, int y) {
            return cells[y][x];
        }
    }

    /**
     * 在可玩区域内筛选风景最丰富且满足起始开阔度要求的场景放置窗口。
     *
     * @param grid 零售地图地形栅格，不可为 {@code null}
     * @param local 可玩子区域边界，不可为 {@code null}
     * @param spec 合成世界嵌入规格，不可为 {@code null}
     * @return 得分最高的可行场景放置窗口，永不为 {@code null}
     * @throws IllegalStateException 当可玩区域小于需求尺寸或找不到合法可通行锚点时抛出
     */
    static Window choosePad(TerrainGrid grid, MapSize local, SyntheticWorldSpec spec) {
        int width = spec.width();
        int height = spec.height();
        if (local.width() < width || local.height() < height) {
            throw new IllegalStateException(
                    "零售地图可玩区域 "
                            + local.width()
                            + "x"
                            + local.height()
                            + " 小于场景所需的 "
                            + width
                            + "x"
                            + height);
        }
        int minX = local.originX();
        int minY = local.originY();
        int maxX = local.originX() + local.width() - width;
        int maxY = local.originY() + local.height() - height;
        Window best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int originY = minY; originY <= maxY; originY++) {
            for (int originX = minX; originX <= maxX; originX++) {
                if (!padFits(grid, spec, originX, originY)) {
                    continue;
                }
                int score = scorePad(grid, originX, originY, width, height);
                if (score > bestScore) {
                    bestScore = score;
                    best = new Window(originX, originY);
                }
            }
        }
        if (best == null) {
            throw new IllegalStateException("零售地图中找不到可容纳当前场景（" + width + "x" + height + "）的可通行锚点");
        }
        return best;
    }

    /**
     * 检查合成世界局部单元格坐标是否在规格中被标记为强制阻挡。
     *
     * @param spec 合成世界嵌入规格，不可为 {@code null}
     * @param cellX 合成世界局部列坐标
     * @param cellY 合成世界局部行坐标
     * @return 若该位置在阻挡列表中则返回 {@code true}
     */
    static boolean isForcedBlocked(SyntheticWorldSpec spec, int cellX, int cellY) {
        int[] xs = spec.blockedXs();
        int[] ys = spec.blockedYs();
        for (int i = 0; i < xs.length; i++) {
            if (xs[i] == cellX && ys[i] == cellY) {
                return true;
            }
        }
        return false;
    }

    /**
     * 将合成世界的玩家起始点与阻挡格坐标整体平移到零售地图的选定窗口内。
     *
     * @param spec 原始合成世界规格，不可为 {@code null}
     * @param mapId 目标零售地图资产标识，不可为 {@code null}
     * @param width 零售地图总宽度（单元格）
     * @param height 零售地图总高度（单元格）
     * @param pad 选定的场景放置窗口，不可为 {@code null}
     * @return 对齐到零售地图坐标系的新合成世界规格，永不为 {@code null}
     */
    static SyntheticWorldSpec embedSpec(
            SyntheticWorldSpec spec, AssetId mapId, int width, int height, Window pad) {
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(mapId, "mapId");
        Objects.requireNonNull(pad, "pad");
        int players = spec.playerCount();
        int[] factions = new int[players];
        int[] startsX = new int[players];
        int[] startsY = new int[players];
        for (int i = 0; i < players; i++) {
            factions[i] = spec.factionId(i);
            startsX[i] = spec.startingCellX(i) + pad.originX();
            startsY[i] = spec.startingCellY(i) + pad.originY();
        }
        int[] blockedX = spec.blockedXs();
        int[] blockedY = spec.blockedYs();
        int[] movedX = new int[blockedX.length];
        int[] movedY = new int[blockedY.length];
        for (int i = 0; i < blockedX.length; i++) {
            movedX[i] = blockedX[i] + pad.originX();
            movedY[i] = blockedY[i] + pad.originY();
        }
        return new SyntheticWorldSpec(
                mapId,
                width,
                height,
                factions,
                startsX,
                startsY,
                spec.randomSeed(),
                spec.startingResources(),
                movedX,
                movedY);
    }

    /**
     * 根据连续世界坐标查询零售地图最近矩形单元格的高度层级。
     *
     * @param grid 零售地图地形栅格，不可为 {@code null}
     * @param worldX 连续世界 X 坐标
     * @param worldY 连续世界 Y 坐标
     * @return 对应单元格高度层级；超出地图范围时返回 {@code 0}
     */
    static int elevationAt(TerrainGrid grid, float worldX, float worldY) {
        var cell = IsoCoordinates.nearestRectFromWorld(worldX, worldY, grid.size());
        if (cell.isEmpty()) {
            return 0;
        }
        return grid.visual(cell.get().cellX(), cell.get().cellY()).height();
    }

    /**
     * 构造高度与子图块编号均为 {@code 0} 的默认空地单元格视觉描述。
     *
     * @param tilesets 战区图块集定义，不可为 {@code null}
     * @return 默认空地单元格视觉信息，永不为 {@code null}
     */
    static CellVisual defaultClearVisual(TheaterTilesets tilesets) {
        return clearVisual(tilesets, 0, 0);
    }

    /**
     * 构造指定高度与子图块序号的默认空地单元格视觉描述。
     *
     * @param tilesets 战区图块集定义，不可为 {@code null}
     * @param height 单元格高度层级
     * @param subTile 子图块编号（负数会钳位为 {@code 0}）
     * @return 对应的空地单元格视觉信息，永不为 {@code null}
     * @throws IllegalStateException 当战区图块表缺少默认空地图块时抛出
     */
    static CellVisual clearVisual(TheaterTilesets tilesets, int height, int subTile) {
        TheaterTilesets.ResolvedTile tile =
                tilesets.defaultClearTile()
                        .orElseThrow(() -> new IllegalStateException("剧场图块表缺少线性编号 0 的缺省空地图块"));
        int useSubTile = Math.max(0, subTile);
        return new CellVisual(
                tile.entryName(), tile.setIndex(), useSubTile, tile.blocked(), height);
    }

    /**
     * 验证给定候选窗口是否满足全部玩家初始点与核心可通行区域要求。
     *
     * @param grid 零售地图地形栅格，不可为 {@code null}
     * @param spec 合成世界嵌入规格，不可为 {@code null}
     * @param originX 候选窗口左上角列坐标
     * @param originY 候选窗口左上角行坐标
     * @return 若候选区域可用作场景锚点则返回 {@code true}
     */
    private static boolean padFits(
            TerrainGrid grid, SyntheticWorldSpec spec, int originX, int originY) {
        for (int playerId = 0; playerId < spec.playerCount(); playerId++) {
            int cellX = originX + spec.startingCellX(playerId);
            int cellY = originY + spec.startingCellY(playerId);
            if (!grid.contains(cellX, cellY) || grid.visual(cellX, cellY).blocked()) {
                return false;
            }
        }
        int padRight = Math.min(spec.width() - 1, 8);
        int padBottom = Math.min(spec.height() - 1, 5);
        for (int y = 1; y <= padBottom; y++) {
            for (int x = 1; x <= padRight; x++) {
                if (isForcedBlocked(spec, x, y) || x >= spec.width() || y >= spec.height()) {
                    continue;
                }
                int cellX = originX + x;
                int cellY = originY + y;
                if (!grid.contains(cellX, cellY) || grid.visual(cellX, cellY).blocked()) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * 按地形多样性、海陆兼顾奖励及与地图中心的接近度对候选窗口评分。
     *
     * @param grid 零售地图地形栅格，不可为 {@code null}
     * @param originX 候选窗口左上角列坐标
     * @param originY 候选窗口左上角行坐标
     * @param width 候选窗口宽度（单元格）
     * @param height 候选窗口高度（单元格）
     * @return 窗口综合评分，分值越高越优先选用
     */
    private static int scorePad(TerrainGrid grid, int originX, int originY, int width, int height) {
        java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
        int water = 0;
        int land = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                CellVisual visual = grid.visual(originX + x, originY + y);
                if (visual.entryName() != null) {
                    names.add(visual.entryName());
                }
                if (visual.blocked()) {
                    water++;
                } else {
                    land++;
                }
            }
        }
        int variety = names.size() * 16;
        int mixed = water > 0 && land > 0 ? 80 : 0;
        int centerX = (grid.width() - width) / 2;
        int centerY = (grid.height() - height) / 2;
        int dx = Math.abs(originX - centerX);
        int dy = Math.abs(originY - centerY);
        return variety + mixed - (dx + dy);
    }
}
