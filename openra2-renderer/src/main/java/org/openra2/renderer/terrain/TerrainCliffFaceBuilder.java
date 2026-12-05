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

    private static long rawOccupyKey(int rawX, int rawY) {
        return (((long) rawX) << 32) ^ (rawY & 0xffffffffL);
    }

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

    private static boolean hasFace(TmpTile tile) {
        return tile.hasExtraGraphics();
    }
}
