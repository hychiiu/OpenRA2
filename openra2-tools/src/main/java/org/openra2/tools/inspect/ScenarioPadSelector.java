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

    /** 已选取的可玩区域内场景锚点原点。 */
    record Window(int originX, int originY) {}

    /** 单元格的纹理模板条目名、图块集节号、子图块编号、阻挡属性与地形高度。 */
    record CellVisual(String entryName, int setIndex, int subTile, boolean blocked, int height) {

        static CellVisual missing(int height) {
            return new CellVisual(null, -1, 0, true, height);
        }
    }

    /** 基于地图全尺寸矩形的逐格地形视觉与阻挡栅格。 */
    static final class TerrainGrid {

        private final MapSize size;
        private final CellVisual[][] cells;

        TerrainGrid(MapSize size, CellVisual[][] cells) {
            this.size = size;
            this.cells = cells;
        }

        MapSize size() {
            return size;
        }

        int width() {
            return size.width();
        }

        int height() {
            return size.height();
        }

        boolean contains(int x, int y) {
            return size.contains(x, y);
        }

        CellVisual visual(int x, int y) {
            return cells[y][x];
        }
    }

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

    static int elevationAt(TerrainGrid grid, float worldX, float worldY) {
        var cell = IsoCoordinates.nearestRectFromWorld(worldX, worldY, grid.size());
        if (cell.isEmpty()) {
            return 0;
        }
        return grid.visual(cell.get().cellX(), cell.get().cellY()).height();
    }

    static CellVisual defaultClearVisual(TheaterTilesets tilesets) {
        return clearVisual(tilesets, 0, 0);
    }

    static CellVisual clearVisual(TheaterTilesets tilesets, int height, int subTile) {
        TheaterTilesets.ResolvedTile tile =
                tilesets.defaultClearTile()
                        .orElseThrow(() -> new IllegalStateException("剧场图块表缺少线性编号 0 的缺省空地图块"));
        int useSubTile = Math.max(0, subTile);
        return new CellVisual(
                tile.entryName(), tile.setIndex(), useSubTile, tile.blocked(), height);
    }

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
