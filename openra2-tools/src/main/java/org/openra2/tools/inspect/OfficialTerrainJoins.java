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
import org.openra2.mod.yr.map.TileVariantLattice;
import org.openra2.renderer.scene.CellPlacement;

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
     * 按官方 LAT 规则在完整显示网格上重算过渡。
     *
     * <p>与游戏加载以及 ccmaps-net {@code FixTiles} 相同，分两步。先把所有连接块（CLAT）的节号还原成对应底图块，并把画面换成该底图集的第一块模板（例如温带
     * {@code green01}）。地图里预写的 {@code glat}
     * 等连接块只是编辑器留下的过渡，不能当作最终画面保留，否则草皮边缘会留下方块状色块。再对每个底图块查看显示网格上的四个对角邻格（右上、右下、左下、左上，掩码
     * 1、2、4、8）；若需要连接，则只改画对应的 CLAT 过渡模板（文件序号为 {@code mask + 1}，与游戏 {@code GetTileNumFromSet}
     * 一致），不改写节号，以免邻格把过渡块当成另一种地面而连锁。掩码为 0 的格子保持刚还原的底图画面。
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
                int baseSet = LandAutoTiling.latSet(tilesets, cell.setIndex);
                // 节号与画面一并还原成底图，与官方先拆掉 CLAT 再重算过渡一致。
                replaceLatCell(cell, templates, tilesets, baseSet, 1, true);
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
     * 按官方变体格网改写显示网格上每一格的模板文件名。同一条目若有字母后缀变体（例如 {@code
     * clear01a.tem}），则按该格等距坐标挑选，避免整片草皮都盖同一张底图而显出方块接缝。应在 {@link #applyLat} 之后调用，以便过渡块与底图都使用对应变体。
     *
     * @param fine 显示网格
     * @param templates 已登记模板，须包含已加载的字母后缀变体
     * @param mapWidth 地图 {@code Size} 宽度，用于把显示坐标还原为等距坐标
     */
    static void applyTileVariants(LatCell[][] fine, Map<String, TmpFile> templates, int mapWidth) {
        int height = fine.length;
        int width = height == 0 ? 0 : fine[0].length;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                LatCell cell = fine[y][x];
                if (cell == null || cell.entryName == null) {
                    continue;
                }
                String base = TileVariantLattice.unsuffixed(cell.entryName);
                int isoX = (x + y) / 2 + 1;
                int isoY = y - isoX + mapWidth + 1;
                TmpFile tmp = templates.get(base);
                if (tmp != null && tmp.tilesX() > 0 && tmp.tilesY() > 0 && cell.subTile != 0) {
                    int originX =
                            TileVariantLattice.originIsoX(
                                    isoX, isoY, cell.subTile, tmp.tilesX(), tmp.tilesY());
                    int originY =
                            TileVariantLattice.originIsoY(
                                    isoX, isoY, cell.subTile, tmp.tilesX(), tmp.tilesY());
                    isoX = originX;
                    isoY = originY;
                }
                String chosen = TileVariantLattice.choose(base, isoX, isoY, templates);
                if (chosen.equals(cell.entryName)) {
                    continue;
                }
                TmpFile chosenTmp = templates.get(chosen);
                if (chosenTmp == null || chosenTmp.tileAt(cell.column, cell.row).isEmpty()) {
                    continue;
                }
                cell.entryName = chosen;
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
     * @param halves 半格放置（显示网格奇偶格），不得为 {@code null}
     * @param entryName 条目名栅格，空洞为 {@code null}
     * @param subTile 子图块编号栅格
     * @param heightLevel 高度栅格
     * @param templates 已登记模板
     * @param size 地图尺寸
     * @param palette 地形调色盘标识
     * @return 额外立面放置
     */
    static List<CellPlacement> cliffFaces(
            CellPlacement[][] placements,
            List<CellPlacement> halves,
            String[][] entryName,
            int[][] subTile,
            int[][] heightLevel,
            Map<String, TmpFile> templates,
            MapSize size,
            AssetId palette) {
        int width = size.width();
        int height = size.height();
        boolean[][] covered = new boolean[height][width];
        markExistingFaces(placements, templates, covered);
        // 半格与整数格上已经画过的立面：按显示网格坐标占用，避免再按「高格-4」错位补一份。
        Set<Long> occupied = new HashSet<>();
        markRawOccupied(placements, templates, occupied);
        markRawOccupied(halves, templates, occupied);
        Map<Long, Integer> rawHeights = new java.util.HashMap<>();
        collectRawHeights(placements, rawHeights);
        collectRawHeights(halves, rawHeights);
        List<CellPlacement> extras = new ArrayList<>();
        completeTemplates(
                entryName,
                subTile,
                heightLevel,
                templates,
                size,
                covered,
                occupied,
                rawHeights,
                extras,
                palette);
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
     * 补全已放置的多格悬崖或坡道模板中，落在较低邻格上的立面子图块。
     *
     * <p>显示网格里的半格（{@code Dx}/{@code Dy} 同为奇数）是合法落点，高度应取该半格已有地形的 elevation；只有真正越出 {@link
     * IsoCoordinates#rawInRange} 的虚空才按「高格高度 − 4」估一层并只画附加图形。旧逻辑把所有非整数矩形格都当成虚空，会在同一半格上再叠一张低 4
     * 级的立面，悬崖脚与地面错位、出现台阶缝。
     *
     * @param entryName 条目名
     * @param subTile 子图块
     * @param heightLevel 高度
     * @param templates 模板
     * @param size 尺寸
     * @param covered 整数格上已有立面
     * @param occupied 显示网格上已占用的立面槽（不区分高度）
     * @param rawHeights 显示网格坐标到高度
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
            Map<Long, Integer> rawHeights,
            List<CellPlacement> extras,
            AssetId palette) {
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
                    long rawKey = rawOccupyKey(newRawX, newRawY);
                    if (occupied.contains(rawKey)) {
                        continue;
                    }
                    boolean inRange = IsoCoordinates.rawInRange(newRawX, newRawY, size);
                    boolean integerCell = (newRawX & 1) == 0 && (newRawY & 1) == 0;
                    int elev;
                    boolean extraOnly;
                    if (!inRange) {
                        // 地图外虚空：官方仍画出伸出边界的立面，高度按典型四级落差估。
                        elev = Math.max(0, heightLevel[y][x] - 4);
                        extraOnly = true;
                    } else if (integerCell) {
                        int tx = newRawX / 2 + size.originX();
                        int ty = newRawY / 2 + size.originY();
                        if (tx < 0 || ty < 0 || tx >= width || ty >= height) {
                            continue;
                        }
                        if (covered[ty][tx]) {
                            continue;
                        }
                        if (heightLevel[ty][tx] >= heightLevel[y][x]) {
                            continue;
                        }
                        elev = heightLevel[ty][tx];
                        extraOnly = false;
                    } else {
                        // 半格：用该显示槽已有地形高度；没有记录时才退回高格-4。
                        Integer known = rawHeights.get(rawKey);
                        if (known != null) {
                            if (known >= heightLevel[y][x]) {
                                continue;
                            }
                            elev = known;
                        } else {
                            elev = Math.max(0, heightLevel[y][x] - 4);
                        }
                        extraOnly = true;
                    }
                    extras.add(
                            new CellPlacement(
                                    IsoCoordinates.worldXFromRaw(newRawX, newRawY),
                                    IsoCoordinates.worldYFromRaw(newRawX, newRawY),
                                    AssetId.of(AssetKind.TMP, name),
                                    tile.column(),
                                    tile.row(),
                                    FACE_Z,
                                    palette,
                                    elev,
                                    extraOnly));
                    occupied.add(rawKey);
                }
            }
        }
    }

    /**
     * 把已有放置里带立面附加图形的显示网格槽记入占用集。
     *
     * @param cells 放置列表或栅格展开结果
     * @param templates 模板
     * @param occupied 占用集
     */
    private static void markRawOccupied(
            Iterable<CellPlacement> cells, Map<String, TmpFile> templates, Set<Long> occupied) {
        for (CellPlacement placement : cells) {
            if (placement == null || placement.z() != 0) {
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
                int rawX = Math.round(placement.cellX() - placement.cellY());
                int rawY = Math.round(placement.cellX() + placement.cellY());
                occupied.add(rawOccupyKey(rawX, rawY));
            }
        }
    }

    /**
     * 把整数格栅格上已有立面记入占用集。
     *
     * @param placements 主放置
     * @param templates 模板
     * @param occupied 占用集
     */
    private static void markRawOccupied(
            CellPlacement[][] placements, Map<String, TmpFile> templates, Set<Long> occupied) {
        List<CellPlacement> flat = new ArrayList<>();
        for (int y = 0; y < placements.length; y++) {
            for (int x = 0; x < placements[y].length; x++) {
                if (placements[y][x] != null) {
                    flat.add(placements[y][x]);
                }
            }
        }
        markRawOccupied(flat, templates, occupied);
    }

    /**
     * 收集显示网格坐标上的地形高度。
     *
     * @param cells 放置
     * @param rawHeights 输出
     */
    private static void collectRawHeights(
            Iterable<CellPlacement> cells, Map<Long, Integer> rawHeights) {
        for (CellPlacement placement : cells) {
            if (placement == null || placement.z() != 0) {
                continue;
            }
            int rawX = Math.round(placement.cellX() - placement.cellY());
            int rawY = Math.round(placement.cellX() + placement.cellY());
            rawHeights.putIfAbsent(rawOccupyKey(rawX, rawY), placement.elevation());
        }
    }

    /**
     * 收集整数格栅格上的地形高度。
     *
     * @param placements 主放置
     * @param rawHeights 输出
     */
    private static void collectRawHeights(
            CellPlacement[][] placements, Map<Long, Integer> rawHeights) {
        List<CellPlacement> flat = new ArrayList<>();
        for (int y = 0; y < placements.length; y++) {
            for (int x = 0; x < placements[y].length; x++) {
                if (placements[y][x] != null) {
                    flat.add(placements[y][x]);
                }
            }
        }
        collectRawHeights(flat, rawHeights);
    }

    /**
     * 显示网格占用键（不含高度）。同一半格只允许补一次立面。
     *
     * @param rawX 显示 X
     * @param rawY 显示 Y
     * @return 键
     */
    private static long rawOccupyKey(int rawX, int rawY) {
        return (((long) rawX) << 32) ^ (rawY & 0xffffffffL);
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
     * @param palette 地形调色盘标识
     * @return 垫底放置
     */
    static List<CellPlacement> underlays(
            CellPlacement[][] placements,
            List<CellPlacement> halves,
            Map<String, TmpFile> templates,
            TheaterTilesets tilesets,
            TheaterProfile profile,
            MapSize size,
            AssetId palette) {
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
                            palette,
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
                                palette,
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
     * <p>悬崖/水崖格子本身靠附加立面衔接高地，若再按邻格高度抬升垫一张陆地钻石，会画在立面同一屏幕位置上，把崖顶与台地接缝抬乱或挡住立面。坡道/斜坡的半透明钻石才需要这种抬升垫底。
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
        if (lower.startsWith("cliff") || lower.startsWith("wcliff")) {
            return false;
        }
        if (isShore(name) && touchesWater(cell, fine, rawWidth, rawHeight, dx, dy)) {
            return false;
        }
        return isLandBase(name) || isShore(name) || isSlopeOrRamp(name);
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
