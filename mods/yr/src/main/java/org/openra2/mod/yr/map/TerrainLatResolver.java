package org.openra2.mod.yr.map;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** 提供与具体渲染像素解耦的地形图集连接（LAT）、字母变体挑选、空洞回填与预登记模板收集规则。 */
public final class TerrainLatResolver {

    /** 禁止实例化。 */
    private TerrainLatResolver() {}

    /**
     * 收集衔接过渡与地形空洞回填可能用到的模板名，便于场景加载阶段预先登记。
     *
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @return 去重且保持声明顺序的模板条目名集合，永不为 {@code null}
     * @throws NullPointerException 若 {@code tilesets} 为 {@code null}
     */
    public static Set<String> requiredTemplates(TheaterTilesets tilesets) {
        Objects.requireNonNull(tilesets, "tilesets");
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
        return Set.copyOf(names);
    }

    /**
     * 根据八邻网格信息选择地形空洞或垫底回填所用的模板名。
     *
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @param neighborSets 八邻图块集节号数组，未知位置用 {@code -1} 表示
     * @param neighborEntries 八邻模板条目名数组，未知位置用 {@code null} 表示
     * @return 回填模板名；没有任何可用邻居时为空
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static Optional<String> holeFillTemplate(
            TheaterTilesets tilesets, int[] neighborSets, String[] neighborEntries) {
        Objects.requireNonNull(tilesets, "tilesets");
        Objects.requireNonNull(neighborSets, "neighborSets");
        Objects.requireNonNull(neighborEntries, "neighborEntries");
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
        if (sand > 0 && sand >= clear && sand >= shore) {
            return firstSetFile(tilesets, tilesets.sandTile(), sandName);
        }
        if (shore > 0 && shore >= clear) {
            return Optional.ofNullable(shoreName)
                    .or(() -> firstSetFile(tilesets, tilesets.shorePieces(), null));
        }
        if (green > 0 && sand == 0 && shore == 0) {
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
     * 按 LAT 规则在完整精细显示网格上重算所有地貌过渡块。
     *
     * @param fine 以原始显示坐标索引的二维网格，空洞格为 {@code null}
     * @param tilesets 剧场图块表，不得为 {@code null}
     * @param templates 模板元数据查询接口，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static void applyLat(
            TerrainLatCell[][] fine, TheaterTilesets tilesets, TerrainTemplateCatalog templates) {
        Objects.requireNonNull(fine, "fine");
        Objects.requireNonNull(tilesets, "tilesets");
        Objects.requireNonNull(templates, "templates");
        int height = fine.length;
        int width = height == 0 ? 0 : fine[0].length;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                TerrainLatCell cell = fine[y][x];
                if (cell == null || !LandAutoTiling.isClat(tilesets, cell.setIndex())) {
                    continue;
                }
                int baseSet = LandAutoTiling.latSet(tilesets, cell.setIndex());
                replaceLatCell(cell, templates, tilesets, baseSet, 1, true);
            }
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                TerrainLatCell cell = fine[y][x];
                if (cell == null || !LandAutoTiling.isBase(tilesets, cell.setIndex())) {
                    continue;
                }
                Optional<LandAutoTiling.Choice> choice =
                        LandAutoTiling.transition(
                                tilesets,
                                cell.setIndex(),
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
     * 在 {@link #applyLat} 之后按变体格网改写每一格的模板文件名，消除大片同种地表的重复接缝。
     *
     * @param fine 显示网格，不得为 {@code null}
     * @param templates 模板元数据查询接口，不得为 {@code null}
     * @param mapWidth 全图 {@code Size} 宽度，用于恢复等距坐标
     * @throws NullPointerException 若 {@code fine} 或 {@code templates} 为 {@code null}
     */
    public static void applyTileVariants(
            TerrainLatCell[][] fine, TerrainTemplateCatalog templates, int mapWidth) {
        Objects.requireNonNull(fine, "fine");
        Objects.requireNonNull(templates, "templates");
        int height = fine.length;
        int width = height == 0 ? 0 : fine[0].length;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                TerrainLatCell cell = fine[y][x];
                if (cell == null || cell.entryName() == null) {
                    continue;
                }
                String base = TileVariantLattice.unsuffixed(cell.entryName());
                int isoX = (x + y) / 2 + 1;
                int isoY = y - isoX + mapWidth + 1;
                int tilesX = templates.tilesX(base);
                int tilesY = templates.tilesY(base);
                if (tilesX > 0 && tilesY > 0 && cell.subTile() != 0) {
                    int originX =
                            TileVariantLattice.originIsoX(
                                    isoX, isoY, cell.subTile(), tilesX, tilesY);
                    int originY =
                            TileVariantLattice.originIsoY(
                                    isoX, isoY, cell.subTile(), tilesX, tilesY);
                    isoX = originX;
                    isoY = originY;
                }
                String chosen = TileVariantLattice.choose(base, isoX, isoY, templates::contains);
                if (!chosen.equals(cell.entryName())
                        && templates.hasTile(chosen, cell.column(), cell.row())) {
                    cell.setEntryName(chosen);
                }
            }
        }
    }

    /**
     * 将指定图块集包含的所有条目名称收集到集合中。
     *
     * @param names 目标名称集合，不可为 {@code null}
     * @param tilesets 战区图块集定义，不可为 {@code null}
     * @param setIndex 图块集编号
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
     * 解析指定图块集的第一个图块条目名称，不存在时回退至默认名。
     *
     * @param tilesets 战区图块集定义，不可为 {@code null}
     * @param setIndex 图块集编号
     * @param fallback 回退条目名称，可为 {@code null}
     * @return 解析得到的条目名称容器，永不为 {@code null}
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
     * 解析水面图块集的默认填充图块条目名称。
     *
     * @param tilesets 战区图块集定义，不可为 {@code null}
     * @param fallback 回退条目名称，可为 {@code null}
     * @return 解析得到的水面填充条目名称容器，永不为 {@code null}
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
     * 读取细网格指定位置单元格所属的图块集编号。
     *
     * @param fine 细网格二维数组，不可为 {@code null}
     * @param width 细网格宽度
     * @param height 细网格高度
     * @param x 目标列坐标
     * @param y 目标行坐标
     * @return 图块集编号；越界或单元格为空时返回 {@code -1}
     */
    private static int neighborSet(TerrainLatCell[][] fine, int width, int height, int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height || fine[y][x] == null) {
            return -1;
        }
        return fine[y][x].setIndex();
    }

    /**
     * 将单元格替换为指定图块集和序号对应的 LAT 图块。
     *
     * @param cell 待替换的地形单元格，不可为 {@code null}
     * @param templates 已加载的地形模板目录，不可为 {@code null}
     * @param tilesets 战区图块集定义，不可为 {@code null}
     * @param set 目标图块集编号
     * @param fileIndex 图块集内的 1 基文件序号
     * @param updateSet 是否同步更新单元格记录的图块集编号
     */
    private static void replaceLatCell(
            TerrainLatCell cell,
            TerrainTemplateCatalog templates,
            TheaterTilesets tilesets,
            int set,
            int fileIndex,
            boolean updateSet) {
        Optional<TheaterTilesets.ResolvedTile> resolved = tilesets.resolveSetFile(set, fileIndex);
        if (resolved.isEmpty()) {
            return;
        }
        String name = resolved.get().entryName();
        if (!templates.hasTile(name, 0, 0)) {
            return;
        }
        cell.setEntryName(name);
        cell.setSubTile(0);
        cell.setColumn(0);
        cell.setRow(0);
        if (updateSet) {
            cell.setSetIndex(set);
        }
    }
}
