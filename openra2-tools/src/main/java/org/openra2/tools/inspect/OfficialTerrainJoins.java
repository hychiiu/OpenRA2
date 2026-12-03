package org.openra2.tools.inspect;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.openra2.assets.tmp.IsoDiamondLayout;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.yr.map.IsoCoordinates;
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

    /** 不完整钻石下方垫底图块的绘制深度，保证先于主地形画出。 */
    static final int UNDERLAY_Z = -1;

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
        // 沙滩或岸线旁边的空洞不得改填成草，以免成片沙地被补成绿地。只要有陆地邻格，就不要填水面，以免平台或内陆出现水坑。
        if (sand > 0 && sand >= clear && sand >= shore) {
            return firstSetFile(tilesets, tilesets.sandTile(), sandName);
        }
        if (shore > 0 && shore >= clear) {
            return Optional.ofNullable(shoreName)
                    .or(() -> firstSetFile(tilesets, tilesets.shorePieces(), null));
        }
        if (green > 0 && sand == 0 && shore == 0) {
            // 黄绿斑里的空洞要继续用邻格的 glat 画面，不能改填 green01 沙地或水面。
            if (greenName != null) {
                return Optional.of(greenName);
            }
            return firstSetFile(tilesets, tilesets.greenTile(), null);
        }
        if (clear > 0) {
            if (clearName != null) {
                return Optional.of(clearName);
            }
            return firstSetFile(tilesets, tilesets.clearTile(), null);
        }
        if (otherName != null) {
            return Optional.of(otherName);
        }
        if (water > 0) {
            return waterFill(tilesets, waterName);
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
     * 按官方 LAT 规则在完整显示网格上重算过渡：先把连接块的节号还原成对应底图块，以便邻格判断连接关系，但保留格子上已经写下的连接块画面（例如温带 {@code glat}
     * 的黄绿斑）。再只对底图块按四个对角邻格改画过渡模板，且不改写节号。没有对上过渡的格子继续画原来的连接块，避免把岛上成片的斑块抹成单一底图。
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
                // 只改节号：邻格仍把本格当成底图，但画面保留地图写下的连接块（黄绿斑等）。
                cell.setIndex = LandAutoTiling.latSet(tilesets, cell.setIndex);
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
                    int dCol = tile.column() - column;
                    int dRow = tile.row() - row;
                    int baseRawX = (x - size.originX()) * 2;
                    int baseRawY = (y - size.originY()) * 2;
                    int newRawX = baseRawX + dCol - dRow;
                    int newRawY = baseRawY + dCol + dRow;
                    boolean integerCell = (newRawX & 1) == 0 && (newRawY & 1) == 0;
                    int tx = integerCell ? newRawX / 2 + size.originX() : 0;
                    int ty = integerCell ? newRawY / 2 + size.originY() : 0;
                    boolean onMapInteger =
                            integerCell && tx >= 0 && ty >= 0 && tx < width && ty < height;
                    boolean offMap = !onMapInteger;
                    int elev;
                    if (onMapInteger) {
                        if (covered[ty][tx]) {
                            continue;
                        }
                        if (heightLevel[ty][tx] >= heightLevel[y][x]) {
                            continue;
                        }
                        elev = heightLevel[ty][tx];
                    } else {
                        elev = Math.max(0, heightLevel[y][x] - 4);
                    }
                    if (occupied.contains(occupyKey(newRawX, newRawY, elev))) {
                        continue;
                    }
                    extras.add(
                            new CellPlacement(
                                    IsoCoordinates.worldXFromRaw(newRawX, newRawY),
                                    IsoCoordinates.worldYFromRaw(newRawX, newRawY),
                                    AssetId.of(AssetKind.TMP, name),
                                    tile.column(),
                                    tile.row(),
                                    FACE_Z,
                                    RetailSceneAssets.TERRAIN_PALETTE_ID,
                                    elev,
                                    offMap));
                    occupied.add(occupyKey(newRawX, newRawY, elev));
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
     * 判断图块是否带有立面附加图形。只要模板里有附加像素就补上，不按高度或 {@code extraY} 方向丢掉较短的立面，以免岩壁出现柱状缺口。
     *
     * @param tile 图块
     * @return 若有附加图形返回 {@code true}
     */
    private static boolean hasFace(TmpTile tile) {
        return tile.hasExtraGraphics();
    }

    /**
     * 为坡道、斜坡等钻石未铺满的图块垫上邻格的底图，并为一级落差在更高高度再垫一块陆地底图，避免官方间距下露出画布底色。
     *
     * <p>这些模板本来就靠透明区露出邻接的空地或草地；半格叠在整数格上时透明区会被挡住，官方落点把钻石拉开后就会留下规则黑洞。高度差 1 的陆地格会按官方
     * screenY=(Dy-高度)×15 落在上层拼缝下方，也要在同一坐标的更高高度补一块邻格底图。岸线和水面的透明切割仍留给水体，不在这里垫陆块。
     *
     * @param placements 整数格放置
     * @param halves 半格放置
     * @param templates 已登记模板
     * @param tilesets 图块表
     * @param profile 剧场
     * @param size 地图尺寸
     * @return 垫底放置
     */
    static List<CellPlacement> underlays(
            CellPlacement[][] placements,
            List<CellPlacement> halves,
            Map<String, TmpFile> templates,
            TheaterTilesets tilesets,
            TheaterProfile profile,
            MapSize size) {
        int rawWidth = IsoCoordinates.rawWidth(size);
        int rawHeight = IsoCoordinates.rawHeight(size);
        CellPlacement[][] fine = new CellPlacement[rawHeight][rawWidth];
        List<CellPlacement> all = new ArrayList<>();
        for (int y = 0; y < placements.length; y++) {
            for (int x = 0; x < placements[y].length; x++) {
                if (placements[y][x] != null) {
                    all.add(placements[y][x]);
                }
            }
        }
        all.addAll(halves);
        for (int i = 0; i < all.size(); i++) {
            putFine(fine, all.get(i), rawWidth, rawHeight);
        }
        int[] dx = {1, 1, -1, -1, 2, -2, 0, 0};
        int[] dy = {1, -1, 1, -1, 0, 0, 2, -2};
        List<CellPlacement> extras = new ArrayList<>();
        Set<Long> occupied = new HashSet<>();
        for (int i = 0; i < all.size(); i++) {
            CellPlacement cell = all.get(i);
            if (cell.z() != 0 || !needsUnderlay(cell, templates)) {
                continue;
            }
            int rawX = Math.round(cell.cellX() - cell.cellY());
            int rawY = Math.round(cell.cellX() + cell.cellY());
            int[] neighborSets = new int[8];
            String[] neighborEntries = new String[8];
            for (int n = 0; n < 8; n++) {
                int nx = rawX + dx[n];
                int ny = rawY + dy[n];
                CellPlacement neighbor =
                        (ny < 0 || nx < 0 || ny >= rawHeight || nx >= rawWidth)
                                ? null
                                : fine[ny][nx];
                if (neighbor == null || !isLandBase(neighbor.tileset().name())) {
                    neighborSets[n] = -1;
                    neighborEntries[n] = null;
                } else {
                    neighborSets[n] = -1;
                    neighborEntries[n] = neighbor.tileset().name();
                }
            }
            Optional<String> maybe =
                    landUnderlayName(tilesets, profile, neighborSets, neighborEntries, templates);
            if (maybe.isEmpty()) {
                continue;
            }
            String name = maybe.get();
            TmpFile tmp = templates.get(name);
            if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                continue;
            }
            long key = occupyKey(rawX, rawY, cell.elevation());
            if (!occupied.add(key)) {
                continue;
            }
            extras.add(
                    new CellPlacement(
                            cell.cellX(),
                            cell.cellY(),
                            AssetId.of(AssetKind.TMP, name),
                            0,
                            0,
                            UNDERLAY_Z,
                            RetailSceneAssets.TERRAIN_PALETTE_ID,
                            cell.elevation()));
        }
        for (int i = 0; i < all.size(); i++) {
            CellPlacement cell = all.get(i);
            if (cell.z() != 0) {
                continue;
            }
            int rawX = Math.round(cell.cellX() - cell.cellY());
            int rawY = Math.round(cell.cellX() + cell.cellY());
            int height = cell.elevation();
            for (int n = 0; n < 8; n++) {
                int nx = rawX + dx[n];
                int ny = rawY + dy[n];
                CellPlacement neighbor =
                        (ny < 0 || nx < 0 || ny >= rawHeight || nx >= rawWidth)
                                ? null
                                : fine[ny][nx];
                if (neighbor == null
                        || neighbor.elevation() <= height
                        || !isLandBase(neighbor.tileset().name())
                        || !canLiftUnderlay(cell, fine, rawWidth, rawHeight, dx, dy)) {
                    continue;
                }
                String name = landBaseEntry(neighbor.tileset().name(), profile);
                TmpFile tmp = templates.get(name);
                if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                    name = neighbor.tileset().name();
                    tmp = templates.get(name);
                    if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                        continue;
                    }
                }
                int high = neighbor.elevation();
                long key = occupyKey(rawX, rawY, high);
                if (!occupied.add(key)) {
                    continue;
                }
                extras.add(
                        new CellPlacement(
                                cell.cellX(),
                                cell.cellY(),
                                AssetId.of(AssetKind.TMP, name),
                                0,
                                0,
                                UNDERLAY_Z,
                                RetailSceneAssets.TERRAIN_PALETTE_ID,
                                high));
            }
        }
        return List.copyOf(extras);
    }

    /**
     * 把放置记入显示网格。
     *
     * @param fine 网格
     * @param cell 放置
     * @param rawWidth 宽
     * @param rawHeight 高
     */
    private static void putFine(
            CellPlacement[][] fine, CellPlacement cell, int rawWidth, int rawHeight) {
        int rawX = Math.round(cell.cellX() - cell.cellY());
        int rawY = Math.round(cell.cellX() + cell.cellY());
        if (rawY >= 0 && rawY < rawHeight && rawX >= 0 && rawX < rawWidth && cell.z() == 0) {
            fine[rawY][rawX] = cell;
        }
    }

    /**
     * 判断坡道或斜坡图块的钻石是否未铺满，需要垫底。
     *
     * @param cell 放置
     * @param templates 模板
     * @return 若需要垫底返回 {@code true}
     */
    private static boolean needsUnderlay(CellPlacement cell, Map<String, TmpFile> templates) {
        if (!isSlopeOrRamp(cell.tileset().name())) {
            return false;
        }
        TmpFile tmp = templates.get(cell.tileset().name());
        if (tmp == null) {
            return false;
        }
        Optional<TmpTile> tile = tmp.tileAt(cell.tileColumn(), cell.tileRow());
        return tile.isPresent() && isPartialDiamond(tile.get());
    }

    /**
     * 判断模板是否为坡道、斜坡或坡道特效。
     *
     * @param name 条目名
     * @return 若属于这类模板返回 {@code true}
     */
    private static boolean isSlopeOrRamp(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.startsWith("slope") || lower.startsWith("ramp") || lower.startsWith("rmpfx");
    }

    /**
     * 判断当前格是否可以在更高高度再垫一块陆地底图。水面本身不抬升；岸线只在邻格没有水体时抬升，以免切透露出的水面被垫死。
     *
     * @param cell 当前放置
     * @param fine 显示网格
     * @param rawWidth 宽
     * @param rawHeight 高
     * @param dx 邻格 X 偏移
     * @param dy 邻格 Y 偏移
     * @return 若可垫底返回 {@code true}
     */
    private static boolean canLiftUnderlay(
            CellPlacement cell,
            CellPlacement[][] fine,
            int rawWidth,
            int rawHeight,
            int[] dx,
            int[] dy) {
        String name = cell.tileset().name();
        String lower = name.toLowerCase(Locale.ROOT);
        if (isWater(name)) {
            return false;
        }
        if (isShore(name) && touchesWater(cell, fine, rawWidth, rawHeight, dx, dy)) {
            return false;
        }
        return isLandBase(name)
                || isShore(name)
                || isSlopeOrRamp(name)
                || lower.startsWith("cliff")
                || lower.startsWith("wcliff");
    }

    /**
     * 判断条目是否为水面图块。
     *
     * @param name 条目名
     * @return 若是水面返回 {@code true}
     */
    private static boolean isWater(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.startsWith("water");
    }

    /**
     * 判断条目是否为岸线图块。
     *
     * @param name 条目名
     * @return 若是岸线返回 {@code true}
     */
    private static boolean isShore(String name) {
        return name.toLowerCase(Locale.ROOT).startsWith("shore");
    }

    /**
     * 判断当前格的官方邻格是否包含水面。
     *
     * @param cell 当前放置
     * @param fine 显示网格
     * @param rawWidth 宽
     * @param rawHeight 高
     * @param dx 邻格 X 偏移
     * @param dy 邻格 Y 偏移
     * @return 若邻接水面返回 {@code true}
     */
    private static boolean touchesWater(
            CellPlacement cell,
            CellPlacement[][] fine,
            int rawWidth,
            int rawHeight,
            int[] dx,
            int[] dy) {
        int rawX = Math.round(cell.cellX() - cell.cellY());
        int rawY = Math.round(cell.cellX() + cell.cellY());
        for (int n = 0; n < 8; n++) {
            int nx = rawX + dx[n];
            int ny = rawY + dy[n];
            if (ny < 0 || nx < 0 || ny >= rawHeight || nx >= rawWidth) {
                continue;
            }
            CellPlacement neighbor = fine[ny][nx];
            if (neighbor != null && isWater(neighbor.tileset().name())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断条目是否可作为陆地底图。
     *
     * @param name 条目名
     * @return 若是空地、绿地、沙地或粗糙地及其 LAT 过渡返回 {@code true}
     */
    private static boolean isLandBase(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.startsWith("clear")
                || lower.startsWith("green")
                || lower.startsWith("sand")
                || lower.startsWith("ruff")
                || lower.startsWith("clat")
                || lower.startsWith("glat")
                || lower.startsWith("dlat");
    }

    /**
     * 判断钻石内是否存在透明像素。
     *
     * @param tile 图块
     * @return 若未铺满返回 {@code true}
     */
    private static boolean isPartialDiamond(TmpTile tile) {
        int width = tile.width();
        int height = tile.height();
        for (int row = 0; row < height; row++) {
            int span = IsoDiamondLayout.rowWidth(row, width, height);
            int startX = IsoDiamondLayout.rowStartX(row, width, height);
            for (int x = 0; x < span; x++) {
                if (tile.colorIndex(startX + x, row) == 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 按邻格为垫底挑选一块陆地底图，优先用邻格已有的完整底图条目。
     *
     * @param tilesets 图块表
     * @param profile 剧场
     * @param neighborSets 邻格节号
     * @param neighborEntries 邻格条目名
     * @param templates 已登记模板
     * @return 底图条目名
     */
    private static Optional<String> landUnderlayName(
            TheaterTilesets tilesets,
            TheaterProfile profile,
            int[] neighborSets,
            String[] neighborEntries,
            Map<String, TmpFile> templates) {
        String bestExact = null;
        int bestCount = 0;
        String[] unique = new String[neighborEntries.length];
        int[] counts = new int[neighborEntries.length];
        int uniqueCount = 0;
        for (int i = 0; i < neighborEntries.length; i++) {
            String entry = neighborEntries[i];
            if (entry == null) {
                continue;
            }
            String base = landBaseEntry(entry, profile);
            TmpFile tmp = templates.get(base);
            if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                tmp = templates.get(entry);
                if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                    continue;
                }
                base = entry;
            }
            int found = -1;
            for (int u = 0; u < uniqueCount; u++) {
                if (unique[u].equals(base)) {
                    found = u;
                    break;
                }
            }
            if (found < 0) {
                unique[uniqueCount] = base;
                counts[uniqueCount] = 1;
                uniqueCount++;
            } else {
                counts[found]++;
            }
        }
        for (int u = 0; u < uniqueCount; u++) {
            if (counts[u] > bestCount) {
                bestCount = counts[u];
                bestExact = unique[u];
            }
        }
        if (bestExact != null) {
            return Optional.of(bestExact);
        }
        return holeFillTemplate(tilesets, profile, neighborSets, neighborEntries)
                .filter(name -> isLandBase(name) && templates.containsKey(name));
    }

    /**
     * 把邻格条目收成对应的 1×1 底图名。
     *
     * @param entry 邻格条目
     * @param profile 剧场
     * @return 底图名
     */
    private static String landBaseEntry(String entry, TheaterProfile profile) {
        String suffix = profile.tileSuffix();
        String lower = entry.toLowerCase(Locale.ROOT);
        if (lower.startsWith("green") || lower.startsWith("glat")) {
            return "green01" + suffix;
        }
        if (lower.startsWith("sand") || lower.startsWith("dlat")) {
            return "sandy01" + suffix;
        }
        if (lower.startsWith("ruff")) {
            return "ruff01" + suffix;
        }
        return "clear01" + suffix;
    }

    private static long occupyKey(int cellX, int cellY, int elevation) {
        return ((cellX + 0x8000L) << 32) | ((cellY + 0x8000L) << 16) | (elevation & 0xFFFF);
    }
}
