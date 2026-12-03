package org.openra2.tools.inspect;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.yr.map.LandAutoTiling;
import org.openra2.mod.yr.map.MapSize;
import org.openra2.mod.yr.map.TheaterProfile;
import org.openra2.mod.yr.map.TheaterTilesets;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.RetailSceneAssets;

/** 在不改写地图文件的前提下，为官方图补上 LAT 过渡、空洞邻接回填所需的模板，以及高度落差处的悬崖立面。 */
final class OfficialTerrainJoins {

    /** 立面叠加在原地块之上的绘制深度。 */
    static final int FACE_Z = 1;

    /** 禁止实例化。 */
    private OfficialTerrainJoins() {}

    /**
     * 收集衔接绘制可能用到的模板名，便于提前登记到场景资源表。
     *
     * @param tilesets 图块表，不得为 {@code null}
     * @param profile 剧场，不得为 {@code null}
     * @return 条目名，永不为 {@code null}
     */
    static Set<String> requiredTemplates(TheaterTilesets tilesets, TheaterProfile profile) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        addSet(names, tilesets, tilesets.clearTile());
        addSet(names, tilesets, tilesets.roughTile());
        addSet(names, tilesets, tilesets.clearToRoughLat());
        addSet(names, tilesets, tilesets.sandTile());
        addSet(names, tilesets, tilesets.clearToSandLat());
        addSet(names, tilesets, tilesets.greenTile());
        addSet(names, tilesets, tilesets.clearToGreenLat());
        addSet(names, tilesets, tilesets.paveTile());
        addSet(names, tilesets, tilesets.clearToPaveLat());
        addSet(names, tilesets, tilesets.cliffSet());
        addSet(names, tilesets, tilesets.waterCliffs());
        addSet(names, tilesets, tilesets.rampBase());
        addSet(names, tilesets, tilesets.slopeSetPieces());
        addSet(names, tilesets, tilesets.cliffRamps());
        addSet(names, tilesets, tilesets.waterSet());
        addSet(names, tilesets, tilesets.shorePieces());
        return names;
    }

    /**
     * 把指定图块集的全部模板名加入集合。
     *
     * @param names 目标集合
     * @param tilesets 图块表
     * @param setIndex 节号
     */
    private static void addSet(Set<String> names, TheaterTilesets tilesets, int setIndex) {
        Optional<TheaterTilesets.TileSet> maybe = tilesets.set(setIndex);
        if (maybe.isEmpty() || maybe.get().tilesInSet() <= 0) {
            return;
        }
        TheaterTilesets.TileSet set = maybe.get();
        for (int i = 1; i <= set.tilesInSet(); i++) {
            tilesets.resolveSetFile(setIndex, i).ifPresent(tile -> names.add(tile.entryName()));
        }
    }

    /**
     * 按邻居选择空洞回填所用的模板名。沙滩上的空洞优先用绿地或岸线邻接的模板，而不是温带空地草皮。
     *
     * @param tilesets 图块表，不得为 {@code null}
     * @param profile 剧场，不得为 {@code null}
     * @param neighborSets 八邻图块集节号，未知为 {@code -1}
     * @param neighborEntries 八邻条目名，未知为 {@code null}
     * @return 条目名；没有任何可用邻居时为空
     */
    static Optional<String> holeFillTemplate(
            TheaterTilesets tilesets,
            TheaterProfile profile,
            int[] neighborSets,
            String[] neighborEntries) {
        int green = 0;
        int shore = 0;
        int water = 0;
        int clear = 0;
        int sand = 0;
        String greenName = null;
        String shoreName = null;
        String waterName = null;
        String clearName = null;
        String sandName = null;
        String otherName = null;
        for (int i = 0; i < neighborSets.length; i++) {
            int set = neighborSets[i];
            if (set < 0) {
                continue;
            }
            if (set == tilesets.greenTile() || set == tilesets.clearToGreenLat()) {
                green++;
                if (greenName == null) {
                    greenName = neighborEntries[i];
                }
            } else if (set == tilesets.shorePieces()) {
                shore++;
                if (shoreName == null) {
                    shoreName = neighborEntries[i];
                }
            } else if (set == tilesets.waterSet() || set == tilesets.waterCliffs()) {
                water++;
                if (waterName == null) {
                    waterName = neighborEntries[i];
                }
            } else if (set == tilesets.clearTile() || set == tilesets.clearToRoughLat()) {
                clear++;
                if (clearName == null) {
                    clearName = neighborEntries[i];
                }
            } else if (set == tilesets.sandTile() || set == tilesets.clearToSandLat()) {
                sand++;
                if (sandName == null) {
                    sandName = neighborEntries[i];
                }
            } else if (otherName == null) {
                otherName = neighborEntries[i];
            }
        }
        // 沙滩或岸线旁边的空洞不得改填成草，以免成片沙地被补成绿地。
        if (sand > 0 && sand >= water && sand >= clear && sand >= shore) {
            return firstSetFile(tilesets, tilesets.sandTile(), sandName);
        }
        if (shore > 0 && shore >= water && shore >= clear) {
            return Optional.ofNullable(shoreName)
                    .or(() -> firstSetFile(tilesets, tilesets.shorePieces(), null));
        }
        if (water > 0 && water >= clear && water >= green) {
            return waterFill(tilesets, waterName);
        }
        if (green > 0 && sand == 0 && shore == 0) {
            return firstSetFile(tilesets, tilesets.greenTile(), greenName);
        }
        if (clear > 0) {
            return firstSetFile(tilesets, tilesets.clearTile(), clearName);
        }
        if (otherName != null) {
            return Optional.of(otherName);
        }
        return Optional.empty();
    }

    /**
     * 返回图块集的第一块模板，其次才回退到邻居条目。
     *
     * @param tilesets 图块表
     * @param setIndex 节号
     * @param fallback 邻居条目
     * @return 条目名
     */
    private static Optional<String> firstSetFile(
            TheaterTilesets tilesets, int setIndex, String fallback) {
        Optional<TheaterTilesets.ResolvedTile> first = tilesets.resolveSetFile(setIndex, 1);
        if (first.isPresent()) {
            return Optional.of(first.get().entryName());
        }
        return Optional.ofNullable(fallback);
    }

    /**
     * 水域空洞优先使用 1×1 的水面模板。
     *
     * @param tilesets 图块表
     * @param fallback 邻居条目
     * @return 条目名
     */
    private static Optional<String> waterFill(TheaterTilesets tilesets, String fallback) {
        Optional<TheaterTilesets.TileSet> maybe = tilesets.set(tilesets.waterSet());
        if (maybe.isPresent()) {
            TheaterTilesets.TileSet set = maybe.get();
            for (int i = set.tilesInSet(); i >= 1; i--) {
                Optional<TheaterTilesets.ResolvedTile> tile =
                        tilesets.resolveSetFile(tilesets.waterSet(), i);
                if (tile.isPresent()) {
                    return Optional.of(tile.get().entryName());
                }
            }
        }
        return Optional.ofNullable(fallback);
    }

    /**
     * 按官方 LAT 规则重算过渡：先把连接块还原成底图块，再只对底图块按四个对角邻格改画过渡模板，且不改写节号。
     *
     * @param placements 主放置栅格
     * @param setIndex 与栅格对齐的图块集节号，空洞为 {@code -1}
     * @param tilesets 图块表
     * @param templates 已登记模板
     * @param width 宽
     * @param height 高
     */
    /** 显示网格上的一格地形，包含整数格和等距奇偶半格。 */
    static final class LatCell {
        /** 世界 X，可落在半格。 */
        final float worldX;

        /** 世界 Y，可落在半格。 */
        final float worldY;

        /** 图块集节号。 */
        int setIndex;

        /** 模板条目名，空洞为 {@code null}。 */
        String entryName;

        /** 子图块编号。 */
        int subTile;

        /** 高度。 */
        int height;

        /** 模板列。 */
        int column;

        /** 模板行。 */
        int row;

        /**
         * 构造一格。
         *
         * @param worldX 世界 X
         * @param worldY 世界 Y
         * @param setIndex 节号
         * @param entryName 条目名
         * @param subTile 子图块
         * @param height 高度
         * @param column 列
         * @param row 行
         */
        LatCell(
                float worldX,
                float worldY,
                int setIndex,
                String entryName,
                int subTile,
                int height,
                int column,
                int row) {
            this.worldX = worldX;
            this.worldY = worldY;
            this.setIndex = setIndex;
            this.entryName = entryName;
            this.subTile = subTile;
            this.height = height;
            this.column = column;
            this.row = row;
        }
    }

    /**
     * 按官方 LAT 规则在完整显示网格上重算过渡：先把连接块还原成底图块，再只对底图块按四个对角邻格改画过渡模板，且不改写节号。
     *
     * @param fine 以原始显示坐标索引的网格，空洞为 {@code null}
     * @param tilesets 图块表
     * @param templates 已登记模板
     */
    static void applyLat(
            LatCell[][] fine, TheaterTilesets tilesets, Map<String, TmpFile> templates) {
        int height = fine.length;
        int width = height == 0 ? 0 : fine[0].length;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                LatCell cell = fine[y][x];
                if (cell == null || !LandAutoTiling.isClat(tilesets, cell.setIndex)) {
                    continue;
                }
                int lat = LandAutoTiling.latSet(tilesets, cell.setIndex);
                replaceLatCell(cell, templates, tilesets, lat, 1, true);
            }
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                LatCell cell = fine[y][x];
                if (cell == null || !LandAutoTiling.isBase(tilesets, cell.setIndex)) {
                    continue;
                }
                Optional<LandAutoTiling.Choice> choice =
                        LandAutoTiling.transition(
                                tilesets,
                                cell.setIndex,
                                neighborSet(fine, width, height, x + 1, y - 1),
                                neighborSet(fine, width, height, x + 1, y + 1),
                                neighborSet(fine, width, height, x - 1, y + 1),
                                neighborSet(fine, width, height, x - 1, y - 1));
                if (choice.isEmpty()) {
                    continue;
                }
                replaceLatCell(
                        cell,
                        templates,
                        tilesets,
                        choice.get().setIndex(),
                        choice.get().fileIndex(),
                        false);
            }
        }
    }

    /**
     * 读取显示网格中一格的图块集节号。
     *
     * @param fine 网格
     * @param width 宽
     * @param height 高
     * @param x 列
     * @param y 行
     * @return 节号；越界或空洞为 {@code -1}
     */
    private static int neighborSet(LatCell[][] fine, int width, int height, int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height || fine[y][x] == null) {
            return -1;
        }
        return fine[y][x].setIndex;
    }

    /**
     * 改画一格的模板，并可选择是否同步改写节号。
     *
     * @param cell 格子
     * @param templates 模板
     * @param tilesets 图块表
     * @param set 目标节号
     * @param fileIndex 从 1 起的模板序号
     * @param updateSet 是否改写节号
     */
    private static void replaceLatCell(
            LatCell cell,
            Map<String, TmpFile> templates,
            TheaterTilesets tilesets,
            int set,
            int fileIndex,
            boolean updateSet) {
        Optional<TheaterTilesets.ResolvedTile> resolved = tilesets.resolveSetFile(set, fileIndex);
        if (resolved.isEmpty()) {
            return;
        }
        String name = resolved.get().entryName();
        TmpFile tmp = templates.get(name);
        if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
            return;
        }
        cell.entryName = name;
        cell.subTile = 0;
        cell.column = 0;
        cell.row = 0;
        if (updateSet) {
            cell.setIndex = set;
        }
    }

    /**
     * 在高度落差处补全官方悬崖或坡道模板里缺失的立面子图块，使图块自带的附加图形能画在正确的低格上。邻格在地图外时同样补上附加图形。不再把低格加贴 1×1 侧面当作主要做法。
     *
     * @param placements 主放置栅格
     * @param entryName 条目名栅格，空洞为 {@code null}
     * @param subTile 子图块编号栅格
     * @param heightLevel 高度栅格
     * @param templates 已登记模板
     * @param size 地图尺寸
     * @return 额外立面放置
     */
    static List<CellPlacement> cliffFaces(
            CellPlacement[][] placements,
            String[][] entryName,
            int[][] subTile,
            int[][] heightLevel,
            Map<String, TmpFile> templates,
            MapSize size) {
        int width = size.width();
        int height = size.height();
        boolean[][] covered = new boolean[height][width];
        markExistingFaces(placements, templates, covered);
        List<CellPlacement> extras = new ArrayList<>();
        Set<Long> occupied = new HashSet<>();
        completeTemplates(
                entryName, subTile, heightLevel, templates, size, covered, occupied, extras);
        // 悬崖立面以图块自带的附加图形为主，不再在低格普遍加贴 1×1 侧面。
        return List.copyOf(extras);
    }

    /**
     * 把已经带有足够立面附加图形的格子记为已覆盖。
     *
     * @param placements 主放置
     * @param templates 模板
     * @param covered 覆盖标记
     */
    private static void markExistingFaces(
            CellPlacement[][] placements, Map<String, TmpFile> templates, boolean[][] covered) {
        for (int y = 0; y < placements.length; y++) {
            for (int x = 0; x < placements[y].length; x++) {
                CellPlacement placement = placements[y][x];
                if (placement == null) {
                    continue;
                }
                TmpFile tmp = templates.get(placement.tileset().name());
                if (tmp == null) {
                    continue;
                }
                if (placement.tileColumn() >= tmp.tilesX() || placement.tileRow() >= tmp.tilesY()) {
                    continue;
                }
                Optional<TmpTile> tile = tmp.tileAt(placement.tileColumn(), placement.tileRow());
                if (tile.isPresent() && hasFace(tile.get())) {
                    covered[y][x] = true;
                }
            }
        }
    }

    /**
     * 补全已放置的多格悬崖或坡道模板中，落在较低邻格（含地图外的虚空格）上的立面子图块。
     *
     * @param entryName 条目名
     * @param subTile 子图块
     * @param heightLevel 高度
     * @param templates 模板
     * @param size 尺寸
     * @param covered 已有立面
     * @param occupied 本方法新补的立面键
     * @param extras 输出
     */
    private static void completeTemplates(
            String[][] entryName,
            int[][] subTile,
            int[][] heightLevel,
            Map<String, TmpFile> templates,
            MapSize size,
            boolean[][] covered,
            Set<Long> occupied,
            List<CellPlacement> extras) {
        int width = size.width();
        int height = size.height();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                String name = entryName[y][x];
                if (name == null || !isJoinTemplate(name)) {
                    continue;
                }
                TmpFile tmp = templates.get(name);
                if (tmp == null || tmp.tilesX() <= 0 || tmp.tilesY() <= 0) {
                    continue;
                }
                int column = subTile[y][x] % tmp.tilesX();
                int row = subTile[y][x] / tmp.tilesX();
                if (column < 0
                        || row < 0
                        || column >= tmp.tilesX()
                        || row >= tmp.tilesY()
                        || tmp.tileAt(column, row).isEmpty()) {
                    continue;
                }
                for (TmpTile tile : tmp.tiles()) {
                    if (!hasFace(tile)) {
                        continue;
                    }
                    int tx = x + (tile.column() - column);
                    int ty = y + (tile.row() - row);
                    boolean offMap = tx < 0 || ty < 0 || tx >= width || ty >= height;
                    int elev;
                    if (offMap) {
                        elev = Math.max(0, heightLevel[y][x] - 4);
                    } else {
                        if (covered[ty][tx]) {
                            continue;
                        }
                        if (heightLevel[ty][tx] >= heightLevel[y][x]) {
                            continue;
                        }
                        elev = heightLevel[ty][tx];
                    }
                    if (occupied.contains(occupyKey(tx, ty, elev))) {
                        continue;
                    }
                    extras.add(
                            new CellPlacement(
                                    tx,
                                    ty,
                                    AssetId.of(AssetKind.TMP, name),
                                    tile.column(),
                                    tile.row(),
                                    FACE_Z,
                                    RetailSceneAssets.TERRAIN_PALETTE_ID,
                                    elev,
                                    offMap));
                    occupied.add(occupyKey(tx, ty, elev));
                }
            }
        }
    }

    /**
     * 判断模板名是否属于悬崖、水崖、坡道或瀑布立面。
     *
     * @param name 条目名
     * @return 若属于衔接模板返回 {@code true}
     */
    private static boolean isJoinTemplate(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.startsWith("cliff")
                || lower.startsWith("wcliff")
                || lower.startsWith("slope")
                || lower.startsWith("ramp")
                || lower.startsWith("w-a")
                || lower.startsWith("w-b")
                || lower.startsWith("w-c")
                || lower.startsWith("w-d")
                || lower.startsWith("wcave");
    }

    /**
     * 判断图块是否带有向上的立面附加图形。
     *
     * @param tile 图块
     * @return 若有足够高的附加图形返回 {@code true}
     */
    private static boolean hasFace(TmpTile tile) {
        return tile.extraHeight() >= 60 && tile.extraY() < 0;
    }

    /**
     * 把格子坐标与高度收成去重键，允许地图外的负坐标。
     *
     * @param cellX 格子 X
     * @param cellY 格子 Y
     * @param elevation 高度
     * @return 键
     */
    private static long occupyKey(int cellX, int cellY, int elevation) {
        return ((cellX + 0x8000L) << 32) | ((cellY + 0x8000L) << 16) | (elevation & 0xFFFF);
    }
}
