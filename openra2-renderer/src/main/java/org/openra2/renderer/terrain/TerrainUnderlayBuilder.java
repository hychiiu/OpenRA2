package org.openra2.renderer.terrain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.openra2.assets.tmp.IsoDiamondLayout;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.scene.CellPlacement;

/** 为坡道、斜坡等菱形未铺满的图块垫上邻格底图，并在一级高度落差处垫底陆地钻石，避免露出画布背景色。 */
public final class TerrainUnderlayBuilder {

    /** 垫底图块的绘制深度，保证先于主地形画出。 */
    public static final int UNDERLAY_Z = -1;

    /** 禁止实例化。 */
    private TerrainUnderlayBuilder() {}

    /** 当邻格未提供可直接匹配的陆地条目时，由上层剧场规则提供回退填充模板名。 */
    @FunctionalInterface
    public interface HoleFillFallback {

        /**
         * 根据八邻信息挑选回退模板名。
         *
         * @param neighborSets 八邻图块集节号数组
         * @param neighborEntries 八邻模板条目名数组
         * @return 模板条目名；无可用模板时为空
         */
        Optional<String> resolve(int[] neighborSets, String[] neighborEntries);
    }

    /**
     * 为坡道未铺满的半透明钻石及高度落差接缝生成垫底放置。
     *
     * @param placements 整数格主放置栅格，不得为 {@code null}
     * @param halves 半格放置列表，不得为 {@code null}
     * @param templates 已加载模板查找表，不得为 {@code null}
     * @param tileSuffix 剧场模板后缀（例如 {@code .tem}），不得为 {@code null} 或空白
     * @param bounds 地图边界，不得为 {@code null}
     * @param palette 地形调色盘标识，不得为 {@code null}
     * @param fallback 邻格回退模板解析器，不得为 {@code null}
     * @return 不可变的垫底放置列表，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code tileSuffix} 为空白
     */
    public static List<CellPlacement> buildUnderlays(
            CellPlacement[][] placements,
            List<CellPlacement> halves,
            Map<String, TmpFile> templates,
            String tileSuffix,
            IsoGridBounds bounds,
            AssetId palette,
            HoleFillFallback fallback) {
        Objects.requireNonNull(placements, "placements");
        Objects.requireNonNull(halves, "halves");
        Objects.requireNonNull(templates, "templates");
        Objects.requireNonNull(tileSuffix, "tileSuffix");
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(fallback, "fallback");
        if (tileSuffix.isBlank()) {
            throw new IllegalArgumentException("剧场模板后缀不能为空白");
        }
        int rawWidth = bounds.rawWidth();
        int rawHeight = bounds.rawHeight();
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
                    landUnderlayName(
                            tileSuffix, neighborSets, neighborEntries, templates, fallback);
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
                String name = landBaseEntry(neighbor.tileset().name(), tileSuffix);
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

    private static void putFine(
            CellPlacement[][] fine, CellPlacement cell, int rawWidth, int rawHeight) {
        int rawX = Math.round(cell.cellX() - cell.cellY());
        int rawY = Math.round(cell.cellX() + cell.cellY());
        if (rawY >= 0 && rawY < rawHeight && rawX >= 0 && rawX < rawWidth && cell.z() == 0) {
            fine[rawY][rawX] = cell;
        }
    }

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

    private static boolean isSlopeOrRamp(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.startsWith("slope") || lower.startsWith("ramp") || lower.startsWith("rmpfx");
    }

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

    private static boolean isWater(String name) {
        return name.toLowerCase(Locale.ROOT).startsWith("water");
    }

    private static boolean isShore(String name) {
        return name.toLowerCase(Locale.ROOT).startsWith("shore");
    }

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

    private static Optional<String> landUnderlayName(
            String tileSuffix,
            int[] neighborSets,
            String[] neighborEntries,
            Map<String, TmpFile> templates,
            HoleFillFallback fallback) {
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
            String base = landBaseEntry(entry, tileSuffix);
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
        return fallback.resolve(neighborSets, neighborEntries)
                .filter(name -> isLandBase(name) && templates.containsKey(name));
    }

    private static String landBaseEntry(String entry, String tileSuffix) {
        String lower = entry.toLowerCase(Locale.ROOT);
        if (lower.startsWith("green") || lower.startsWith("glat")) {
            return "green01" + tileSuffix;
        }
        if (lower.startsWith("sand") || lower.startsWith("dlat")) {
            return "sandy01" + tileSuffix;
        }
        if (lower.startsWith("ruff")) {
            return "ruff01" + tileSuffix;
        }
        return "clear01" + tileSuffix;
    }

    private static long occupyKey(int cellX, int cellY, int elevation) {
        return ((cellX + 0x8000L) << 32) | ((cellY + 0x8000L) << 16) | (elevation & 0xFFFF);
    }
}
