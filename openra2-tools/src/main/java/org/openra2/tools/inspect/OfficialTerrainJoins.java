package org.openra2.tools.inspect;

import java.util.ArrayList;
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

    /** 给低处补 1×1 立面时优先朝向镜头的落差（南、东及其对角线），避免先被北向占用。 */
    private static final int[][] FACE_DIRECTIONS = {
        {0, 1}, {1, 0}, {1, 1}, {-1, 1}, {-1, 0}, {0, -1}, {1, -1}, {-1, -1}
    };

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
        if (green >= shore && green >= water && green >= clear && green >= sand && green > 0) {
            return firstSetFile(tilesets, tilesets.greenTile(), greenName);
        }
        if (shore >= water && shore >= clear && shore >= sand && shore > 0) {
            return Optional.ofNullable(shoreName)
                    .or(() -> firstSetFile(tilesets, tilesets.shorePieces(), null));
        }
        if (sand >= water && sand >= clear && sand > 0) {
            return firstSetFile(tilesets, tilesets.sandTile(), sandName);
        }
        if (water >= clear && water > 0) {
            return waterFill(tilesets, waterName);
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
     * 为底图块按四邻改画 LAT 过渡模板。已经是过渡块的格子保持不动。
     *
     * @param placements 主放置栅格
     * @param setIndex 与栅格对齐的图块集节号，空洞为 {@code -1}
     * @param tilesets 图块表
     * @param templates 已登记模板
     * @param width 宽
     * @param height 高
     */
    static void applyLat(
            CellPlacement[][] placements,
            int[][] setIndex,
            TheaterTilesets tilesets,
            Map<String, TmpFile> templates,
            int width,
            int height) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (placements[y][x] == null || !LandAutoTiling.isBase(tilesets, setIndex[y][x])) {
                    continue;
                }
                Optional<LandAutoTiling.Choice> choice =
                        LandAutoTiling.transition(
                                tilesets,
                                setIndex[y][x],
                                neighborSet(setIndex, width, height, x, y - 1),
                                neighborSet(setIndex, width, height, x + 1, y),
                                neighborSet(setIndex, width, height, x, y + 1),
                                neighborSet(setIndex, width, height, x - 1, y));
                if (choice.isEmpty()) {
                    continue;
                }
                Optional<TheaterTilesets.ResolvedTile> resolved =
                        tilesets.resolveSetFile(choice.get().setIndex(), choice.get().fileIndex());
                if (resolved.isEmpty()) {
                    continue;
                }
                String name = resolved.get().entryName();
                TmpFile tmp = templates.get(name);
                if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                    continue;
                }
                CellPlacement previous = placements[y][x];
                placements[y][x] =
                        new CellPlacement(
                                x,
                                y,
                                AssetId.of(AssetKind.TMP, name),
                                0,
                                0,
                                previous.z(),
                                previous.palette(),
                                previous.elevation());
                setIndex[y][x] = resolved.get().setIndex();
            }
        }
    }

    /**
     * 读取邻居图块集节号。
     *
     * @param setIndex 栅格
     * @param width 宽
     * @param height 高
     * @param x 列
     * @param y 行
     * @return 节号；越界为 {@code -1}
     */
    private static int neighborSet(int[][] setIndex, int width, int height, int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            return -1;
        }
        return setIndex[y][x];
    }

    /**
     * 在高度落差处补画悬崖或坡道立面。优先补全高处已经放下的多格悬崖模板中缺失的立面子图块；否则在低处放置朝向合适的 1×1 立面。
     *
     * @param placements 主放置栅格
     * @param setIndex 图块集节号
     * @param entryName 条目名栅格，空洞为 {@code null}
     * @param subTile 子图块编号栅格
     * @param heightLevel 高度栅格
     * @param tilesets 图块表
     * @param templates 已登记模板
     * @param size 地图尺寸
     * @return 额外立面放置
     */
    static List<CellPlacement> cliffFaces(
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            int[][] subTile,
            int[][] heightLevel,
            TheaterTilesets tilesets,
            Map<String, TmpFile> templates,
            MapSize size) {
        int width = size.width();
        int height = size.height();
        List<FaceCandidate> faces = catalogFaces(tilesets, templates);
        boolean[][] covered = new boolean[height][width];
        markExistingFaces(placements, templates, covered);
        List<CellPlacement> extras = new ArrayList<>();
        boolean[][] filled = new boolean[height][width];
        completeTemplates(
                entryName, subTile, heightLevel, templates, size, covered, filled, extras);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int high = heightLevel[y][x];
                for (int d = 0; d < FACE_DIRECTIONS.length; d++) {
                    int nx = x + FACE_DIRECTIONS[d][0];
                    int ny = y + FACE_DIRECTIONS[d][1];
                    if (nx < 0 || ny < 0 || nx >= width || ny >= height) {
                        continue;
                    }
                    int drop = high - heightLevel[ny][nx];
                    if (drop < 4) {
                        continue;
                    }
                    // 低处即便已有官方立面，也不一定朝向这条落差；只要还没补过衔接立面就再画一块。
                    if (filled[ny][nx]) {
                        continue;
                    }
                    Optional<FaceCandidate> face =
                            pickFace(
                                    faces,
                                    tilesets,
                                    setIndex[y][x],
                                    setIndex[ny][nx],
                                    directionIndex(FACE_DIRECTIONS[d]));
                    if (face.isEmpty()) {
                        continue;
                    }
                    FaceCandidate chosen = face.get();
                    extras.add(
                            new CellPlacement(
                                    nx,
                                    ny,
                                    chosen.tileset,
                                    chosen.column,
                                    chosen.row,
                                    FACE_Z,
                                    RetailSceneAssets.TERRAIN_PALETTE_ID,
                                    heightLevel[ny][nx]));
                    filled[ny][nx] = true;
                    covered[ny][nx] = true;
                }
            }
        }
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
     * @param entryName 条目名
     * @param subTile 子图块
     * @param heightLevel 高度
     * @param templates 模板
     * @param size 尺寸
     * @param covered 已有立面
     * @param filled 本方法新补的立面
     * @param extras 输出
     */
    private static void completeTemplates(
            String[][] entryName,
            int[][] subTile,
            int[][] heightLevel,
            Map<String, TmpFile> templates,
            MapSize size,
            boolean[][] covered,
            boolean[][] filled,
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
                    if (tx < 0 || ty < 0 || tx >= width || ty >= height) {
                        continue;
                    }
                    if (covered[ty][tx] || filled[ty][tx]) {
                        continue;
                    }
                    if (heightLevel[ty][tx] >= heightLevel[y][x]) {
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
                                    heightLevel[ty][tx]));
                    filled[ty][tx] = true;
                    covered[ty][tx] = true;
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
     * 收集可用的 1×1 立面。
     *
     * @param tilesets 图块表
     * @param templates 模板
     * @return 候选列表
     */
    private static List<FaceCandidate> catalogFaces(
            TheaterTilesets tilesets, Map<String, TmpFile> templates) {
        List<FaceCandidate> faces = new ArrayList<>();
        collectSetFaces(faces, tilesets, templates, tilesets.cliffSet());
        collectSetFaces(faces, tilesets, templates, tilesets.waterCliffs());
        collectSetFaces(faces, tilesets, templates, tilesets.rampBase());
        return faces;
    }

    /**
     * 把一个图块集里带立面的 1×1 模板加入候选。
     *
     * @param faces 候选
     * @param tilesets 图块表
     * @param templates 模板
     * @param setIndex 节号
     */
    private static void collectSetFaces(
            List<FaceCandidate> faces,
            TheaterTilesets tilesets,
            Map<String, TmpFile> templates,
            int setIndex) {
        Optional<TheaterTilesets.TileSet> maybe = tilesets.set(setIndex);
        if (maybe.isEmpty()) {
            return;
        }
        TheaterTilesets.TileSet set = maybe.get();
        for (int i = 1; i <= set.tilesInSet(); i++) {
            Optional<TheaterTilesets.ResolvedTile> resolved = tilesets.resolveSetFile(setIndex, i);
            if (resolved.isEmpty()) {
                continue;
            }
            TmpFile tmp = templates.get(resolved.get().entryName());
            if (tmp == null || tmp.tilesX() != 1 || tmp.tilesY() != 1) {
                continue;
            }
            Optional<TmpTile> tile = tmp.tileAt(0, 0);
            if (tile.isEmpty() || !hasFace(tile.get())) {
                continue;
            }
            faces.add(
                    new FaceCandidate(
                            setIndex,
                            AssetId.of(AssetKind.TMP, resolved.get().entryName()),
                            0,
                            0,
                            tile.get().extraWidth(),
                            tile.get().extraHeight(),
                            tile.get().extraX(),
                            tile.get().extraY()));
        }
    }

    /**
     * 把位移换成北东南西下标，对角线归到邻近的南或东，供立面打分使用。
     *
     * @param step 位移
     * @return 0=北、1=东、2=南、3=西
     */
    private static int directionIndex(int[] step) {
        if (step[1] > 0) {
            return 2;
        }
        if (step[0] > 0) {
            return 1;
        }
        if (step[0] < 0) {
            return 3;
        }
        return 0;
    }

    /**
     * 按落差方向和邻接地表挑选 1×1 立面。
     *
     * @param faces 候选
     * @param tilesets 图块表
     * @param highSet 高处图块集
     * @param lowSet 低处图块集
     * @param direction 北东南西下标
     * @return 选中的立面
     */
    private static Optional<FaceCandidate> pickFace(
            List<FaceCandidate> faces,
            TheaterTilesets tilesets,
            int highSet,
            int lowSet,
            int direction) {
        boolean water =
                highSet == tilesets.waterSet()
                        || highSet == tilesets.waterCliffs()
                        || lowSet == tilesets.waterSet()
                        || lowSet == tilesets.waterCliffs()
                        || lowSet == tilesets.shorePieces()
                        || highSet == tilesets.shorePieces();
        FaceCandidate best = null;
        for (int i = 0; i < faces.size(); i++) {
            FaceCandidate face = faces.get(i);
            if (water
                    && face.setIndex != tilesets.waterCliffs()
                    && face.setIndex != tilesets.cliffSet()) {
                continue;
            }
            if (!water && face.setIndex == tilesets.waterCliffs()) {
                continue;
            }
            if (best == null || rank(face, direction) > rank(best, direction)) {
                best = face;
            }
        }
        if (best == null && !faces.isEmpty()) {
            best = faces.get(0);
        }
        return Optional.ofNullable(best);
    }

    /**
     * 给立面打分：更宽、更高，并且附加图形偏移更贴近该落差方向的优先。
     *
     * @param face 立面
     * @param direction 方向
     * @return 分数
     */
    private static int rank(FaceCandidate face, int direction) {
        int score = face.extraHeight * 2 + face.extraWidth;
        // 南向或东向落差（朝向镜头）优先使用较居中的整格立面。
        if (direction == 2 || direction == 1) {
            score += 8;
        }
        if (face.extraX == 0) {
            score += 4;
        }
        return score;
    }

    /**
     * 一块可用的 1×1 立面。
     *
     * @param setIndex 图块集
     * @param tileset 模板标识
     * @param column 列
     * @param row 行
     * @param extraWidth 附加宽
     * @param extraHeight 附加高
     * @param extraX 附加 X
     * @param extraY 附加 Y
     */
    private record FaceCandidate(
            int setIndex,
            AssetId tileset,
            int column,
            int row,
            int extraWidth,
            int extraHeight,
            int extraX,
            int extraY) {}
}
