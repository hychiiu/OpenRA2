package org.openra2.renderer.terrain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.scene.CellPlacement;

/** 在高度落差处补全多格悬崖、水崖、坡道或瀑布模板里缺失的立面子图块，使图块自带的附加图形落到正确的低格与半格上。 */
public final class TerrainCliffFaceBuilder {

    /** 补全立面叠加在原地块之上的绘制深度。 */
    public static final int FACE_Z = 1;

    /** 禁止实例化。 */
    private TerrainCliffFaceBuilder() {}

    /**
     * 扫描已放置的衔接模板，补全落在较低整数格、半格或地图边界外虚空槽上的立面子图块。
     *
     * @param placements 整数格主放置栅格，不得为 {@code null}
     * @param halves 半格放置（显示网格奇偶格），不得为 {@code null}
     * @param entryName 单元格模板条目名栅格，空洞元素可为 {@code null}
     * @param subTile 单元格子图块编号栅格，不得为 {@code null}
     * @param heightLevel 单元格高度等级栅格，不得为 {@code null}
     * @param templates 已加载的 TMP 模板查找表，不得为 {@code null}
     * @param bounds 地图边界，不得为 {@code null}
     * @param palette 地形调色盘标识，不得为 {@code null}
     * @return 不可变的额外立面放置列表，永不为 {@code null}
     * @throws NullPointerException 若任一必选参数为 {@code null}
     */
    public static List<CellPlacement> buildCliffFaces(
            CellPlacement[][] placements,
            List<CellPlacement> halves,
            String[][] entryName,
            int[][] subTile,
            int[][] heightLevel,
            Map<String, TmpFile> templates,
            IsoGridBounds bounds,
            AssetId palette) {
        Objects.requireNonNull(placements, "placements");
        Objects.requireNonNull(halves, "halves");
        Objects.requireNonNull(entryName, "entryName");
        Objects.requireNonNull(subTile, "subTile");
        Objects.requireNonNull(heightLevel, "heightLevel");
        Objects.requireNonNull(templates, "templates");
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(palette, "palette");
        int width = bounds.width();
        int height = bounds.height();
        boolean[][] covered = new boolean[height][width];
        markExistingFaces(placements, templates, covered);
        Set<Long> occupied = new HashSet<>();
        markRawOccupied(placements, templates, occupied);
        markRawOccupied(halves, templates, occupied);
        Map<Long, Integer> rawHeights = new HashMap<>();
        collectRawHeights(placements, rawHeights);
        collectRawHeights(halves, rawHeights);
        List<CellPlacement> extras = new ArrayList<>();
        completeTemplates(
                entryName,
                subTile,
                heightLevel,
                templates,
                bounds,
                covered,
                occupied,
                rawHeights,
                extras,
                palette);
        return List.copyOf(extras);
    }

    /**
     * 在覆盖标记网格中标注已经带有附加崖壁图形的地形单元格。
     *
     * @param placements 已放置地形单元的二维细网格，不可为 {@code null}
     * @param templates 地形模板查找表，不可为 {@code null}
     * @param covered 输出布尔网格，对应位置存在附加崖壁图像时置为 {@code true}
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
     * 对跨多格的崖壁与坡道模板补齐缺失的子图块及其附加崖壁层。
     *
     * @param entryName 各细网格单元格对应的模板名称二维数组，不可为 {@code null}
     * @param subTile 各细网格单元格对应的线性子图块索引，不可为 {@code null}
     * @param heightLevel 各细网格单元格对应的高度层二维数组，不可为 {@code null}
     * @param templates 已加载的地形模板查找表，不可为 {@code null}
     * @param bounds 等距网格边界信息，不可为 {@code null}
     * @param covered 已有崖壁面的占位标记矩阵，不可为 {@code null}
     * @param occupied 已占用的原始等距坐标键集合，不可为 {@code null}
     * @param rawHeights 原始坐标键到基准高度的映射，不可为 {@code null}
     * @param extras 用于收集补充生成的额外图块放置项，不可为 {@code null}
     * @param palette 地形调色盘资产标识，不可为 {@code null}
     */
    private static void completeTemplates(
            String[][] entryName,
            int[][] subTile,
            int[][] heightLevel,
            Map<String, TmpFile> templates,
            IsoGridBounds bounds,
            boolean[][] covered,
            Set<Long> occupied,
            Map<Long, Integer> rawHeights,
            List<CellPlacement> extras,
            AssetId palette) {
        int width = bounds.width();
        int height = bounds.height();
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
                    int baseRawX = (x - bounds.originX()) * 2;
                    int baseRawY = (y - bounds.originY()) * 2;
                    int newRawX = baseRawX + dCol - dRow;
                    int newRawY = baseRawY + dCol + dRow;
                    long rawKey = rawOccupyKey(newRawX, newRawY);
                    if (occupied.contains(rawKey)) {
                        continue;
                    }
                    boolean inRange = bounds.rawInRange(newRawX, newRawY);
                    boolean integerCell = (newRawX & 1) == 0 && (newRawY & 1) == 0;
                    int elev;
                    boolean extraOnly;
                    if (!inRange) {
                        elev = Math.max(0, heightLevel[y][x] - 4);
                        extraOnly = true;
                    } else if (integerCell) {
                        int tx = newRawX / 2 + bounds.originX();
                        int ty = newRawY / 2 + bounds.originY();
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
                                    IsoGridBounds.worldXFromRaw(newRawX, newRawY),
                                    IsoGridBounds.worldYFromRaw(newRawX, newRawY),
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
     * 遍历可迭代单元格集合并在占位集合中登记已有崖壁附加图形的原始等距坐标。
     *
     * @param cells 地形单元格放置项序列，不可为 {@code null}
     * @param templates 已加载的地形模板查找表，不可为 {@code null}
     * @param occupied 输出原始坐标占用键集合，不可为 {@code null}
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
     * 遍历二维单元格网格并在占位集合中登记已有崖壁附加图形的原始等距坐标。
     *
     * @param placements 已放置地形单元二维数组，不可为 {@code null}
     * @param templates 已加载的地形模板查找表，不可为 {@code null}
     * @param occupied 输出原始坐标占用键集合，不可为 {@code null}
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
     * 从可迭代地形单元格序列收集每个原始等距坐标对应的基准地面高度。
     *
     * @param cells 地形单元格放置项序列，不可为 {@code null}
     * @param rawHeights 输出原始坐标键到基准高度的映射，不可为 {@code null}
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
     * 从二维地形单元格网格收集每个原始等距坐标对应的基准地面高度。
     *
     * @param placements 已放置地形单元二维数组，不可为 {@code null}
     * @param rawHeights 输出原始坐标键到基准高度的映射，不可为 {@code null}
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
     * 将原始等距整数坐标 {@code (rawX, rawY)} 压缩编码为 64 位映射键。
     *
     * @param rawX 原始等距 X 坐标
     * @param rawY 原始等距 Y 坐标
     * @return 唯一的 64 位坐标键值
     */
    private static long rawOccupyKey(int rawX, int rawY) {
        return (((long) rawX) << 32) ^ (rawY & 0xffffffffL);
    }

    /**
     * 判断地形模板名称是否属于需要补全多格连接的崖壁或斜坡类型。
     *
     * @param name 模板名称，不可为 {@code null}
     * @return 若为崖壁、坡道或水岸洞窟拼接模板则返回 {@code true}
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
     * 判断子图块是否包含用于绘制崖壁立面的附加图形层。
     *
     * @param tile TMP 子图块，不可为 {@code null}
     * @return 若包含附加立体图形则返回 {@code true}
     */
    private static boolean hasFace(TmpTile tile) {
        return tile.hasExtraGraphics();
    }
}
