package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.pack.IsoMapCell;
import org.openra2.assets.pack.IsoMapPack5;
import org.openra2.assets.retail.RetailMapLocator;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniParser;
import org.openra2.mod.yr.map.IsoCoordinates;
import org.openra2.mod.yr.map.MapSize;
import org.openra2.mod.yr.map.TheaterProfile;
import org.openra2.mod.yr.map.TheaterTilesets;
import org.openra2.mod.yr.map.YrMapDocument;
import org.openra2.mod.yr.map.YrMapReader;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.openra2.sim.world.GridGameMap;

/**
 * 把零售目录中的官方地图解码为可模拟、可渲染的窗口。
 *
 * <p>本类型只在运行时读取 MIX 与地图包装，不会把地图正文、解包模板或调色盘写入仓库。缺地图时直接失败，不会退回合成棋盘格。
 */
public final class RetailOfficialMapSupport {

    /** 禁止实例化。 */
    private RetailOfficialMapSupport() {}

    /**
     * 一次成功的官方地图加载结果。
     *
     * @param located 定位结果
     * @param document 解析后的地图
     * @param tilesets 剧场图块表
     * @param map 与场景规格同尺寸的网格地图
     * @param appearance 与网格对齐的逐格地形外观
     * @param windowOriginX 窗口在可玩矩形中的原点 X
     * @param windowOriginY 窗口在可玩矩形中的原点 Y
     * @param uniqueTemplates 窗口内用到的不同模板文件数
     * @param waterCells 窗口内被判定为水域或不可通行的格数
     * @param loadedTemplates 已注册到场景资源表的模板名
     */
    public record Session(
            RetailMapLocator.LocatedMap located,
            YrMapDocument document,
            TheaterTilesets tilesets,
            GridGameMap map,
            CellTerrainAppearance appearance,
            int windowOriginX,
            int windowOriginY,
            int uniqueTemplates,
            int waterCells,
            List<String> loadedTemplates) {

        /**
         * 校验会话。
         *
         * @throws NullPointerException 若任一引用字段为 {@code null}
         */
        public Session {
            Objects.requireNonNull(located, "located");
            Objects.requireNonNull(document, "document");
            Objects.requireNonNull(tilesets, "tilesets");
            Objects.requireNonNull(map, "map");
            Objects.requireNonNull(appearance, "appearance");
            Objects.requireNonNull(loadedTemplates, "loadedTemplates");
            loadedTemplates = List.copyOf(loadedTemplates);
        }

        /**
         * 返回供日志使用的一行摘要。
         *
         * @return 摘要，永不为 {@code null}
         */
        public String summary() {
            return "retail-map="
                    + located.logicalName()
                    + " source="
                    + located.sourceLabel()
                    + " theater="
                    + document.theater()
                    + " size="
                    + document.size().width()
                    + "x"
                    + document.size().height()
                    + " local="
                    + document.localSize().width()
                    + "x"
                    + document.localSize().height()
                    + " window="
                    + map.width()
                    + "x"
                    + map.height()
                    + "@"
                    + windowOriginX
                    + ","
                    + windowOriginY
                    + " templates="
                    + uniqueTemplates
                    + " waterCells="
                    + waterCells;
        }
    }

    /**
     * 从零售目录加载指定或默认官方地图，并裁出与规格同尺寸、可供当前场景放置/绕障的窗口。
     *
     * @param library 已打开的零售库，不得为 {@code null}
     * @param retailDirectory 零售目录，不得为 {@code null}
     * @param mapName 逻辑名；为 {@code null} 时使用默认候选
     * @param spec 场景规格，不得为 {@code null}
     * @param assets 场景资源构建器，不得为 {@code null}
     * @return 会话，永不为 {@code null}
     * @throws NullPointerException 若必选参数为 {@code null}
     * @throws IOException 若读取零售文件失败
     * @throws IllegalStateException 若找不到地图或无法裁出可用窗口
     * @throws AssetFormatException 若地图或模板无法解析
     */
    public static Session load(
            RetailMixLibrary library,
            Path retailDirectory,
            String mapName,
            SyntheticWorldSpec spec,
            MemorySceneAssets.Builder assets)
            throws IOException {
        Objects.requireNonNull(library, "library");
        Objects.requireNonNull(retailDirectory, "retailDirectory");
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(assets, "assets");
        RetailMapLocator.LocatedMap located =
                mapName == null
                        ? RetailMapLocator.requireDefault(retailDirectory)
                        : RetailMapLocator.require(retailDirectory, mapName);
        YrMapDocument document =
                YrMapReader.parse(located.logicalName(), located.sourceLabel(), located.body());
        List<IsoMapCell> packCells = decodeIsoMapPack5(document);
        TheaterProfile profile = document.theaterProfile();
        TheaterTilesets tilesets = loadTilesets(library, profile);
        TerrainGrid grid = rasterize(document, tilesets, packCells);
        Window window = chooseWindow(grid, spec);
        LinkedHashSet<String> used = new LinkedHashSet<>();
        for (int y = 0; y < spec.height(); y++) {
            for (int x = 0; x < spec.width(); x++) {
                CellVisual visual = grid.visual(window.originX() + x, window.originY() + y);
                if (visual.entryName != null) {
                    used.add(visual.entryName);
                }
            }
        }
        if (used.isEmpty()) {
            throw new IllegalStateException(located.sourceLabel() + " 的窗口内没有可绑定的原版地形模板");
        }
        Map<String, TmpFile> templates = new HashMap<>();
        List<String> loaded = registerTemplates(library, assets, used, profile, templates);
        CellPlacement[][] placements = new CellPlacement[spec.height()][spec.width()];
        int[] terrainIds = new int[spec.width() * spec.height()];
        int waterCells = 0;
        for (int y = 0; y < spec.height(); y++) {
            for (int x = 0; x < spec.width(); x++) {
                CellVisual visual = grid.visual(window.originX() + x, window.originY() + y);
                boolean blocked = visual.blocked || isForcedBlocked(spec, x, y);
                if (blocked) {
                    waterCells++;
                    terrainIds[y * spec.width() + x] = GridGameMap.BLOCKED_TERRAIN_ID;
                } else {
                    terrainIds[y * spec.width() + x] = 0;
                }
                if (visual.entryName == null) {
                    continue;
                }
                TmpFile tmp = templates.get(visual.entryName);
                if (tmp == null) {
                    continue;
                }
                int column = tmp.tilesX() <= 0 ? 0 : visual.subTile % tmp.tilesX();
                int row = tmp.tilesX() <= 0 ? 0 : visual.subTile / tmp.tilesX();
                if (tmp.tileAt(column, row).isEmpty()) {
                    column = 0;
                    row = 0;
                    if (tmp.tileAt(column, row).isEmpty()) {
                        continue;
                    }
                }
                placements[y][x] =
                        new CellPlacement(
                                x,
                                y,
                                AssetId.of(AssetKind.TMP, visual.entryName),
                                column,
                                row,
                                0,
                                RetailSceneAssets.TERRAIN_PALETTE_ID);
            }
        }
        GridGameMap map =
                new GridGameMap(
                        AssetId.of(AssetKind.TMP, located.logicalName()),
                        spec.width(),
                        spec.height(),
                        terrainIds);
        CellTerrainAppearance appearance =
                (cellX, cellY) -> {
                    if (cellY < 0
                            || cellY >= placements.length
                            || cellX < 0
                            || cellX >= placements[cellY].length) {
                        return Optional.empty();
                    }
                    CellPlacement placement = placements[cellY][cellX];
                    return placement == null ? Optional.empty() : Optional.of(placement);
                };
        return new Session(
                located,
                document,
                tilesets,
                map,
                appearance,
                window.originX(),
                window.originY(),
                used.size(),
                waterCells,
                loaded);
    }

    /**
     * 从零售库读取剧场图块表。
     *
     * @param library 零售库
     * @param profile 剧场
     * @return 图块表
     */
    private static TheaterTilesets loadTilesets(RetailMixLibrary library, TheaterProfile profile)
            throws IOException {
        RetailMixLibrary.LocatedEntry entry;
        try {
            entry = library.require(profile.iniEntry());
        } catch (AssetFormatException ex) {
            throw new IllegalStateException(
                    "零售资源中找不到剧场图块表 " + profile.iniEntry() + "，无法加载 " + profile.theater() + " 地图",
                    ex);
        }
        IniDocument document =
                IniParser.parse(
                        new StringReader(
                                new String(
                                        entry.bytes().toByteArray(), StandardCharsets.ISO_8859_1)));
        return TheaterTilesets.parse(profile, document);
    }

    /**
     * 从地图文档的 {@code [IsoMapPack5]} 节解码地形单元格。
     *
     * @param document 地图文档
     * @return 单元格列表
     */
    private static List<IsoMapCell> decodeIsoMapPack5(YrMapDocument document) {
        org.openra2.mod.yr.ini.IniSection section = document.isoMapPack5();
        List<String> names = section.keyNames();
        int[] numbers = new int[names.size()];
        String[] payloads = new String[names.size()];
        int count = 0;
        for (int i = 0; i < names.size(); i++) {
            String key = names.get(i);
            try {
                numbers[count] = Integer.parseInt(key);
            } catch (NumberFormatException ex) {
                continue;
            }
            payloads[count] = section.get(key).orElse("").strip();
            if (payloads[count].isEmpty()) {
                throw new AssetFormatException(
                        document.sourceLabel() + " 的 IsoMapPack5 键 " + key + " 为空");
            }
            count++;
        }
        if (count == 0) {
            throw new IllegalStateException(document.sourceLabel() + " 的 IsoMapPack5 没有编号键");
        }
        if (count != numbers.length) {
            int[] trimmedNumbers = new int[count];
            String[] trimmedPayloads = new String[count];
            System.arraycopy(numbers, 0, trimmedNumbers, 0, count);
            System.arraycopy(payloads, 0, trimmedPayloads, 0, count);
            numbers = trimmedNumbers;
            payloads = trimmedPayloads;
        }
        return IsoMapPack5.decode(numbers, payloads);
    }

    /**
     * 把 IsoMapPack5 单元格栅格化到可玩矩形上。
     *
     * @param document 地图
     * @param tilesets 图块表
     * @return 栅格
     */
    private static TerrainGrid rasterize(
            YrMapDocument document, TheaterTilesets tilesets, List<IsoMapCell> records) {
        MapSize local = document.localSize();
        CellVisual[][] cells = new CellVisual[local.height()][local.width()];
        for (int i = 0; i < records.size(); i++) {
            IsoMapCell record = records.get(i);
            Optional<IsoCoordinates.CellIndex> index =
                    IsoCoordinates.toRect(record.isoX(), record.isoY(), document.size());
            if (index.isEmpty()) {
                continue;
            }
            IsoCoordinates.CellIndex cell = index.get();
            if (!local.contains(cell.cellX(), cell.cellY())) {
                continue;
            }
            int localX = cell.cellX() - local.originX();
            int localY = cell.cellY() - local.originY();
            cells[localY][localX] = resolveVisual(tilesets, record);
        }
        int filled = 0;
        for (int y = 0; y < local.height(); y++) {
            for (int x = 0; x < local.width(); x++) {
                if (cells[y][x] == null) {
                    cells[y][x] = CellVisual.MISSING;
                } else {
                    filled++;
                }
            }
        }
        if (filled == 0) {
            throw new IllegalStateException(document.sourceLabel() + " 的可玩区域内没有有效地形单元格");
        }
        return new TerrainGrid(local, cells);
    }

    /**
     * 把一条 IsoMapPack5 记录解析为可绘制、可判定通行性的外观。
     *
     * @param tilesets 图块表
     * @param record 记录
     * @return 外观
     */
    private static CellVisual resolveVisual(TheaterTilesets tilesets, IsoMapCell record) {
        Optional<TheaterTilesets.ResolvedTile> resolved = tilesets.resolve(record.tileNumber());
        if (resolved.isEmpty()) {
            return CellVisual.MISSING;
        }
        TheaterTilesets.ResolvedTile tile = resolved.get();
        return new CellVisual(tile.entryName(), record.subTile(), tile.blocked());
    }

    /**
     * 为窗口挑选一块与场景规格同尺寸、能放下当前单位/建筑且地形变化尽量丰富的区域。
     *
     * @param grid 可玩区域栅格
     * @param spec 场景规格
     * @return 窗口
     */
    private static Window chooseWindow(TerrainGrid grid, SyntheticWorldSpec spec) {
        int width = spec.width();
        int height = spec.height();
        if (grid.width() < width || grid.height() < height) {
            throw new IllegalStateException(
                    "官方地图可玩区域 "
                            + grid.width()
                            + "x"
                            + grid.height()
                            + " 小于场景所需的 "
                            + width
                            + "x"
                            + height);
        }
        Window best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int originY = 0; originY + height <= grid.height(); originY++) {
            for (int originX = 0; originX + width <= grid.width(); originX++) {
                if (!windowFits(grid, spec, originX, originY)) {
                    continue;
                }
                int score = scoreWindow(grid, originX, originY, width, height);
                if (score > bestScore) {
                    bestScore = score;
                    best = new Window(originX, originY);
                }
            }
        }
        if (best == null) {
            throw new IllegalStateException("官方地图中找不到可容纳当前场景（" + width + "x" + height + "）的可通行窗口");
        }
        return best;
    }

    /**
     * 判断窗口是否能放下规格中的起始格，并且规格里未强制封锁的格在原图上可通行。
     *
     * @param grid 栅格
     * @param spec 规格
     * @param originX 窗口原点 X
     * @param originY 窗口原点 Y
     * @return 若可放置返回 {@code true}
     */
    private static boolean windowFits(
            TerrainGrid grid, SyntheticWorldSpec spec, int originX, int originY) {
        for (int playerId = 0; playerId < spec.playerCount(); playerId++) {
            int cellX = spec.startingCellX(playerId);
            int cellY = spec.startingCellY(playerId);
            if (grid.visual(originX + cellX, originY + cellY).blocked) {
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
                if (grid.visual(originX + x, originY + y).blocked) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * 计算窗口的多样性分数：模板种类、水域与陆地并存时加分，并略微偏好靠近可玩区中心的窗口。
     *
     * @param grid 栅格
     * @param originX 原点 X
     * @param originY 原点 Y
     * @param width 宽
     * @param height 高
     * @return 分数
     */
    private static int scoreWindow(
            TerrainGrid grid, int originX, int originY, int width, int height) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        int water = 0;
        int land = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                CellVisual visual = grid.visual(originX + x, originY + y);
                if (visual.entryName != null) {
                    names.add(visual.entryName);
                }
                if (visual.blocked) {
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
        int dx = originX - centerX;
        int dy = originY - centerY;
        if (dx < 0) {
            dx = -dx;
        }
        if (dy < 0) {
            dy = -dy;
        }
        return variety + mixed - (dx + dy);
    }

    /**
     * 判断场景规格是否把该相对格强制设为障碍（例如绕障墙）。
     *
     * @param spec 规格
     * @param cellX 窗口内 X
     * @param cellY 窗口内 Y
     * @return 若强制封锁返回 {@code true}
     */
    private static boolean isForcedBlocked(SyntheticWorldSpec spec, int cellX, int cellY) {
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
     * 把窗口用到的 TMP 注册进场景资源表，并始终注册 clear 模板作为空洞回填。
     *
     * @param library 零售库
     * @param assets 资源构建器
     * @param used 用到的条目名
     * @param profile 剧场
     * @param templates 用于回写已解析模板的表
     * @return 成功注册的条目名
     * @throws IllegalStateException 若必要模板缺失
     */
    private static List<String> registerTemplates(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Set<String> used,
            TheaterProfile profile,
            Map<String, TmpFile> templates) {
        LinkedHashSet<String> required = new LinkedHashSet<>(used);
        required.add("clear01" + profile.tileSuffix());
        List<String> loaded = new ArrayList<>();
        for (String name : required) {
            Optional<RetailMixLibrary.LocatedEntry> found = library.find(name);
            if (found.isEmpty()) {
                if (used.contains(name)) {
                    throw new IllegalStateException("零售等距 MIX 中找不到地形模板 " + name);
                }
                continue;
            }
            TmpFile tmp = TmpFile.parse(AssetId.of(AssetKind.TMP, name), found.get().bytes());
            assets.addTileset(tmp);
            templates.put(name, tmp);
            loaded.add(name);
        }
        return List.copyOf(loaded);
    }

    /** 可玩区域的栅格。 */
    private static final class TerrainGrid {
        private final MapSize local;
        private final CellVisual[][] cells;

        /**
         * 构造栅格。
         *
         * @param local 可玩矩形
         * @param cells 外观
         */
        private TerrainGrid(MapSize local, CellVisual[][] cells) {
            this.local = local;
            this.cells = cells;
        }

        /**
         * 返回可玩宽度。
         *
         * @return 宽度
         */
        private int width() {
            return local.width();
        }

        /**
         * 返回可玩高度。
         *
         * @return 高度
         */
        private int height() {
            return local.height();
        }

        /**
         * 读取一格外观。
         *
         * @param x 局部 X
         * @param y 局部 Y
         * @return 外观
         */
        private CellVisual visual(int x, int y) {
            return cells[y][x];
        }
    }

    /**
     * 一个已选窗口。
     *
     * @param originX 原点 X
     * @param originY 原点 Y
     */
    private record Window(int originX, int originY) {}

    /** 一格的视觉与通行性。 */
    private static final class CellVisual {
        private static final CellVisual MISSING = new CellVisual(null, 0, true);

        private final String entryName;
        private final int subTile;
        private final boolean blocked;

        /**
         * 构造外观。
         *
         * @param entryName 条目名，可以为 {@code null}
         * @param subTile 子图块线性编号
         * @param blocked 是否封锁
         */
        private CellVisual(String entryName, int subTile, boolean blocked) {
            this.entryName = entryName;
            this.subTile = subTile;
            this.blocked = blocked;
        }
    }
}
