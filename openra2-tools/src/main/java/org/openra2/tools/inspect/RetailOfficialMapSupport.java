package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.pack.IsoMapCell;
import org.openra2.assets.pack.IsoMapPack5;
import org.openra2.assets.pack.OverlayPack;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.retail.RetailMapLocator;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniParser;
import org.openra2.mod.yr.ini.IniSection;
import org.openra2.mod.yr.ini.TheaterSpriteNames;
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
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.openra2.sim.world.GridGameMap;

/**
 * 把官方地图解码为可模拟、可渲染的完整网格，并附带覆层、地形物件与阴影。
 *
 * <p>本类型只在运行时读取 MIX 与地图包装，不会把地图正文、解包模板或调色盘写入仓库。缺地图时直接失败，不会退回合成棋盘格。地图按 {@code [Map] Size}
 * 完整栅格化，不裁成一小块窗口；场景规格只用来在可玩区内挑选一块放置或绕障用的锚点。
 */
public final class RetailOfficialMapSupport {

    /** 地形物件与覆层精灵的绘制深度。 */
    public static final int OBJECT_Z = 1;

    /** 阴影精灵的绘制深度，保证画在物件之下、地形之上（地形走单独的通道）。 */
    public static final int SHADOW_Z = 0;

    /** 原版把矿石覆层相对其他覆层再向下平移的屏幕像素。 */
    static final int TIBERIUM_SCREEN_OFFSET_Y = 3;

    /** 矿树（{@code SpawnsTiberium}）相对单元格中心上移的屏幕像素。 */
    static final int SPAWNS_TIBERIUM_SCREEN_OFFSET_Y = -16;

    /** 阴影帧使用的调色盘：把原版阴影索引画成深色，避免误用剧场调色盘里的亮色。 */
    public static final AssetId SHADOW_PALETTE_ID = AssetId.of(AssetKind.PAL, "openra2-shadow.pal");

    /** 禁止实例化。 */
    private RetailOfficialMapSupport() {}

    /**
     * 一次成功的官方地图加载结果。
     *
     * @param located 定位结果
     * @param document 解析后的地图
     * @param tilesets 剧场图块表
     * @param map 与全图尺寸一致的网格地图
     * @param appearance 与网格对齐的逐格地形外观
     * @param embeddedSpec 已把起始格和障碍平移到全图锚点上的场景规格
     * @param padOriginX 场景锚点在全图中的原点 X
     * @param padOriginY 场景锚点在全图中的原点 Y
     * @param uniqueTemplates 全图用到的不同模板文件数
     * @param waterCells 全图中被判定为水域或不可通行的格数
     * @param loadedTemplates 已注册到场景资源表的模板名
     * @param mapObjects 覆层、地形物件与阴影精灵
     * @param loadedSprites 已注册的物件精灵文件名
     * @param overlayCells 落在全图上的覆层格数
     * @param terrainObjects 落在全图上的地形物件数
     * @param shadowSprites 画出来的阴影数
     * @param skippedObjects 因缺少图像而跳过的物件数
     */
    public record Session(
            RetailMapLocator.LocatedMap located,
            YrMapDocument document,
            TheaterTilesets tilesets,
            GridGameMap map,
            CellTerrainAppearance appearance,
            SyntheticWorldSpec embeddedSpec,
            int padOriginX,
            int padOriginY,
            int uniqueTemplates,
            int waterCells,
            List<String> loadedTemplates,
            List<SpritePlacement> mapObjects,
            List<String> loadedSprites,
            int overlayCells,
            int terrainObjects,
            int shadowSprites,
            int skippedObjects) {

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
            Objects.requireNonNull(embeddedSpec, "embeddedSpec");
            Objects.requireNonNull(loadedTemplates, "loadedTemplates");
            Objects.requireNonNull(mapObjects, "mapObjects");
            Objects.requireNonNull(loadedSprites, "loadedSprites");
            loadedTemplates = List.copyOf(loadedTemplates);
            mapObjects = List.copyOf(mapObjects);
            loadedSprites = List.copyOf(loadedSprites);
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
                    + " pad=@"
                    + padOriginX
                    + ","
                    + padOriginY
                    + " templates="
                    + uniqueTemplates
                    + " waterCells="
                    + waterCells
                    + " overlays="
                    + overlayCells
                    + " terrain-objects="
                    + terrainObjects
                    + " shadows="
                    + shadowSprites
                    + " skipped="
                    + skippedObjects;
        }
    }

    /**
     * 从指定或默认官方地图加载完整网格、覆层与地形物件，并为当前场景规格挑选可玩区内的锚点。
     *
     * @param library 已打开的库，不得为 {@code null}
     * @param retailDirectory 资源目录，不得为 {@code null}
     * @param mapName 逻辑名；为 {@code null} 时使用默认候选
     * @param spec 场景规格，不得为 {@code null}；其尺寸只用于锚点，不再裁切地图
     * @param assets 场景资源构建器，不得为 {@code null}
     * @return 会话，永不为 {@code null}
     * @throws NullPointerException 若必选参数为 {@code null}
     * @throws IOException 若读取文件失败
     * @throws IllegalStateException 若找不到地图、无法挑选锚点或必要图像缺失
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
        Window pad = choosePad(grid, document.localSize(), spec);
        List<HalfCell> halfCells = collectHalfCells(document, tilesets, packCells);
        LinkedHashSet<String> usedTemplates = new LinkedHashSet<>();
        for (int y = 0; y < grid.height(); y++) {
            for (int x = 0; x < grid.width(); x++) {
                CellVisual visual = grid.visual(x, y);
                if (visual.entryName != null) {
                    usedTemplates.add(visual.entryName);
                }
            }
        }
        for (int i = 0; i < halfCells.size(); i++) {
            if (halfCells.get(i).visual.entryName != null) {
                usedTemplates.add(halfCells.get(i).visual.entryName);
            }
        }
        if (usedTemplates.isEmpty()) {
            throw new IllegalStateException(located.sourceLabel() + " 的全图中没有可绑定的原版地形模板");
        }
        Map<String, TmpFile> templates = new HashMap<>();
        List<String> loaded =
                registerTemplates(library, assets, usedTemplates, profile, tilesets, templates);
        registerShadowPalette(assets);
        ObjectPalette objects = loadMapObjects(library, assets, document, profile, grid);
        CellPlacement[][] placements = new CellPlacement[grid.height()][grid.width()];
        int[] terrainIds = new int[grid.width() * grid.height()];
        int waterCells = 0;
        for (int y = 0; y < grid.height(); y++) {
            for (int x = 0; x < grid.width(); x++) {
                CellVisual visual = grid.visual(x, y);
                boolean blocked =
                        visual.blocked
                                || isForcedBlocked(spec, x - pad.originX(), y - pad.originY());
                if (blocked) {
                    waterCells++;
                    terrainIds[y * grid.width() + x] = GridGameMap.BLOCKED_TERRAIN_ID;
                } else {
                    terrainIds[y * grid.width() + x] = 0;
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
                                RetailSceneAssets.TERRAIN_PALETTE_ID,
                                visual.height);
            }
        }
        int[][] setIndex = new int[grid.height()][grid.width()];
        String[][] entryName = new String[grid.height()][grid.width()];
        int[][] subTiles = new int[grid.height()][grid.width()];
        int[][] heightLevel = new int[grid.height()][grid.width()];
        for (int y = 0; y < grid.height(); y++) {
            for (int x = 0; x < grid.width(); x++) {
                CellVisual visual = grid.visual(x, y);
                setIndex[y][x] = visual.setIndex;
                entryName[y][x] = visual.entryName;
                subTiles[y][x] = visual.subTile;
                heightLevel[y][x] = visual.height;
            }
        }
        holeFill(placements, setIndex, entryName, templates, tilesets, profile, grid);
        OfficialTerrainJoins.LatCell[][] fine =
                buildFineLayer(
                        document.size(),
                        placements,
                        setIndex,
                        entryName,
                        subTiles,
                        heightLevel,
                        halfCells,
                        templates);
        fillFineHoles(fine, document.size(), tilesets, profile, templates);
        OfficialTerrainJoins.applyLat(fine, tilesets, templates);
        List<CellPlacement> halfPlacements =
                writeFineLayer(
                        document.size(),
                        fine,
                        placements,
                        setIndex,
                        entryName,
                        subTiles,
                        heightLevel);
        List<CellPlacement> joinFaces =
                OfficialTerrainJoins.cliffFaces(
                        placements, entryName, subTiles, heightLevel, templates, document.size());
        List<CellPlacement> underlays =
                OfficialTerrainJoins.underlays(
                        placements, halfPlacements, templates, tilesets, profile, document.size());
        List<CellPlacement> extras = new ArrayList<>(underlays);
        extras.addAll(halfPlacements);
        extras.addAll(joinFaces);
        AssetId mapId = AssetId.of(AssetKind.TMP, located.logicalName());
        GridGameMap map = new GridGameMap(mapId, grid.width(), grid.height(), terrainIds);
        CellTerrainAppearance appearance =
                new OfficialAppearance(placements, extras, document.size());
        SyntheticWorldSpec embedded = embedSpec(spec, mapId, grid.width(), grid.height(), pad);
        return new Session(
                located,
                document,
                tilesets,
                map,
                appearance,
                embedded,
                pad.originX(),
                pad.originY(),
                usedTemplates.size(),
                waterCells,
                loaded,
                objects.sprites,
                objects.loadedNames,
                objects.overlayCells,
                objects.terrainObjects,
                objects.shadows,
                objects.skipped);
    }

    /**
     * 从库中读取剧场图块表。
     *
     * @param library 库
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
                    "找不到剧场图块表 " + profile.iniEntry() + "，无法加载 " + profile.theater() + " 地图", ex);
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
        NumberedPayload iso =
                numberedKeys(document.isoMapPack5(), document.sourceLabel() + " 的 IsoMapPack5");
        return IsoMapPack5.decode(iso.numbers, iso.payloads);
    }

    /**
     * 把 IsoMapPack5 单元格栅格化到全图 {@code Size} 矩形上，可玩区外的边框格只要包里有记录也会保留。
     *
     * @param document 地图
     * @param tilesets 图块表
     * @param records 记录
     * @return 栅格
     */
    private static TerrainGrid rasterize(
            YrMapDocument document, TheaterTilesets tilesets, List<IsoMapCell> records) {
        MapSize size = document.size();
        CellVisual[][] cells = new CellVisual[size.height()][size.width()];
        for (int i = 0; i < records.size(); i++) {
            IsoMapCell record = records.get(i);
            Optional<IsoCoordinates.CellIndex> index =
                    IsoCoordinates.toRect(record.isoX(), record.isoY(), size);
            if (index.isEmpty()) {
                continue;
            }
            IsoCoordinates.CellIndex cell = index.get();
            cells[cell.cellY()][cell.cellX()] = resolveVisual(tilesets, record);
        }
        int filled = 0;
        for (int y = 0; y < size.height(); y++) {
            for (int x = 0; x < size.width(); x++) {
                if (cells[y][x] == null) {
                    cells[y][x] = CellVisual.MISSING;
                } else {
                    filled++;
                }
            }
        }
        if (filled == 0) {
            throw new IllegalStateException(document.sourceLabel() + " 的全图中没有有效地形单元格");
        }
        return new TerrainGrid(size, cells);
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
            return CellVisual.missing(record.height());
        }
        TheaterTilesets.ResolvedTile tile = resolved.get();
        return new CellVisual(
                tile.entryName(),
                tile.setIndex(),
                record.subTile(),
                tile.blocked(),
                record.height());
    }

    /**
     * 在可玩区内挑选一块与场景规格同尺寸、能放下当前单位或建筑的锚点，但不裁切其余地图。
     *
     * @param grid 全图栅格
     * @param local 可玩矩形
     * @param spec 场景规格
     * @return 锚点
     */
    private static Window choosePad(TerrainGrid grid, MapSize local, SyntheticWorldSpec spec) {
        int width = spec.width();
        int height = spec.height();
        if (local.width() < width || local.height() < height) {
            throw new IllegalStateException(
                    "官方地图可玩区域 "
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
            throw new IllegalStateException("官方地图中找不到可容纳当前场景（" + width + "x" + height + "）的可通行锚点");
        }
        return best;
    }

    /**
     * 判断锚点处能否放下规格中的起始格，并且规格里未强制封锁的格在原图上可通行。
     *
     * @param grid 栅格
     * @param spec 规格
     * @param originX 锚点 X
     * @param originY 锚点 Y
     * @return 若可放置返回 {@code true}
     */
    private static boolean padFits(
            TerrainGrid grid, SyntheticWorldSpec spec, int originX, int originY) {
        for (int playerId = 0; playerId < spec.playerCount(); playerId++) {
            int cellX = originX + spec.startingCellX(playerId);
            int cellY = originY + spec.startingCellY(playerId);
            if (!grid.contains(cellX, cellY) || grid.visual(cellX, cellY).blocked) {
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
                if (!grid.contains(cellX, cellY) || grid.visual(cellX, cellY).blocked) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * 计算锚点附近的多样性分数：模板种类、水域与陆地并存时加分，并略微偏好靠近可玩区中心的位置。
     *
     * @param grid 栅格
     * @param originX 原点 X
     * @param originY 原点 Y
     * @param width 宽
     * @param height 高
     * @return 分数
     */
    private static int scorePad(TerrainGrid grid, int originX, int originY, int width, int height) {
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
     * @param cellX 锚点内 X
     * @param cellY 锚点内 Y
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
     * 把场景规格平移到全图上的锚点，使模拟世界与完整地图同尺寸。
     *
     * @param spec 原始规格
     * @param mapId 地图标识
     * @param width 全图宽
     * @param height 全图高
     * @param pad 锚点
     * @return 新规格
     */
    private static SyntheticWorldSpec embedSpec(
            SyntheticWorldSpec spec, AssetId mapId, int width, int height, Window pad) {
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

    /**
     * 把全图用到的 TMP 注册进场景资源表，并始终注册 clear 模板作为空洞回填。
     *
     * @param library 库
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
            TheaterTilesets tilesets,
            Map<String, TmpFile> templates) {
        LinkedHashSet<String> required = new LinkedHashSet<>(used);
        required.addAll(OfficialTerrainJoins.requiredTemplates(tilesets, profile));
        required.add("clear01" + profile.tileSuffix());
        List<String> loaded = new ArrayList<>();
        for (String name : required) {
            Optional<RetailMixLibrary.LocatedEntry> found = library.find(name);
            if (found.isEmpty()) {
                if (used.contains(name)) {
                    throw new IllegalStateException("找不到地形模板 " + name);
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

    /**
     * 解码覆层包和 {@code [Terrain]} 物件，并把能找到的 SHP（含阴影帧）登记到资源表。
     *
     * @param library 库
     * @param assets 资源构建器
     * @param document 地图
     * @param profile 剧场
     * @param grid 全图栅格，用于给覆层和地形物件附上所在格高度
     * @return 物件集合
     */
    private static ObjectPalette loadMapObjects(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            YrMapDocument document,
            TheaterProfile profile,
            TerrainGrid grid)
            throws IOException {
        IniDocument rules = loadMergedIni(library, "rules.ini", "rulesmd.ini");
        IniDocument art = loadMergedIni(library, "art.ini", "artmd.ini");
        Map<Integer, String> overlayNames = overlayTypeNames(rules);
        Map<String, ShpFile> sprites = new HashMap<>();
        LinkedHashSet<String> loadedNames = new LinkedHashSet<>();
        List<SpritePlacement> placements = new ArrayList<>();
        int overlayCells = 0;
        int skipped = 0;
        Optional<IniSection> overlaySection = document.section("OverlayPack");
        Optional<IniSection> overlayDataSection = document.section("OverlayDataPack");
        if (overlaySection.isPresent()) {
            int stride =
                    OverlayPack.strideForMap(document.size().width(), document.size().height());
            NumberedPayload overlayKeys =
                    numberedKeys(overlaySection.get(), document.sourceLabel() + " 的 OverlayPack");
            byte[] types =
                    OverlayPack.decode(
                            overlayKeys.numbers, overlayKeys.payloads, "OverlayPack", stride);
            byte[] frames = new byte[types.length];
            if (overlayDataSection.isPresent()) {
                NumberedPayload dataKeys =
                        numberedKeys(
                                overlayDataSection.get(),
                                document.sourceLabel() + " 的 OverlayDataPack");
                frames =
                        OverlayPack.decode(
                                dataKeys.numbers, dataKeys.payloads, "OverlayDataPack", stride);
            }
            for (int ry = 0; ry < stride; ry++) {
                for (int rx = 0; rx < stride; rx++) {
                    int type = OverlayPack.valueAt(types, stride, rx, ry);
                    if (type == OverlayPack.EMPTY) {
                        continue;
                    }
                    if (!IsoCoordinates.projectsOnto(rx, ry, document.size())) {
                        continue;
                    }
                    String typeName = overlayNames.get(type);
                    if (typeName == null || typeName.isBlank()) {
                        skipped++;
                        continue;
                    }
                    int frame = OverlayPack.valueAt(frames, stride, rx, ry);
                    if (frame == OverlayPack.EMPTY) {
                        frame = 0;
                    }
                    boolean tiberium = isEngineTiberium(type, typeName, rules);
                    String imageName =
                            tiberium ? tiberiumPoolImage(type, typeName, rules, rx, ry) : typeName;
                    ResolvedSprite sprite =
                            resolveSprite(
                                    library,
                                    assets,
                                    sprites,
                                    loadedNames,
                                    rules,
                                    art,
                                    profile,
                                    imageName);
                    if (sprite == null) {
                        skipped++;
                        continue;
                    }
                    overlayCells++;
                    float worldX = IsoCoordinates.worldX(rx, ry, document.size());
                    float worldY = IsoCoordinates.worldY(rx, ry, document.size());
                    int elevation = elevationAt(grid, worldX, worldY);
                    if (!tiberium && isHighBridge(typeName)) {
                        // 高桥陆于较低的格子，绘制时再抬升四级；桥面完整跨段按单元格位置在四个互换帧里选一格。
                        elevation += 4;
                        frame = highBridgeFrame(frame, rx, ry);
                    } else if (!tiberium && isLowWoodenBridge(typeName)) {
                        frame = lowBridgeOverlayFrame(sprite.file, frame);
                    }
                    AssetId palette = RetailSceneAssets.TERRAIN_PALETTE_ID;
                    int screenOffsetY = 0;
                    if (tiberium) {
                        palette = RetailSceneAssets.OVERLAY_PALETTE_ID;
                        screenOffsetY = TIBERIUM_SCREEN_OFFSET_Y;
                    }
                    addObjectSprites(
                            placements,
                            worldX,
                            worldY,
                            sprite,
                            frame,
                            elevation,
                            palette,
                            screenOffsetY);
                }
            }
        }
        int terrainObjects = 0;
        Optional<IniSection> terrain = document.section("Terrain");
        if (terrain.isPresent()) {
            List<String> keys = terrain.get().keyNames();
            for (int i = 0; i < keys.size(); i++) {
                String key = keys.get(i);
                int packed;
                try {
                    packed = Integer.parseInt(key);
                } catch (NumberFormatException ex) {
                    continue;
                }
                int isoX = IsoCoordinates.packedIsoX(packed);
                int isoY = IsoCoordinates.packedIsoY(packed);
                if (!IsoCoordinates.projectsOnto(isoX, isoY, document.size())) {
                    continue;
                }
                String typeName = terrain.get().get(key).orElse("").strip();
                if (typeName.isEmpty()) {
                    skipped++;
                    continue;
                }
                ResolvedSprite sprite =
                        resolveSprite(
                                library,
                                assets,
                                sprites,
                                loadedNames,
                                rules,
                                art,
                                profile,
                                typeName);
                if (sprite == null) {
                    skipped++;
                    continue;
                }
                terrainObjects++;
                float worldX = IsoCoordinates.worldX(isoX, isoY, document.size());
                float worldY = IsoCoordinates.worldY(isoX, isoY, document.size());
                AssetId palette = RetailSceneAssets.TERRAIN_PALETTE_ID;
                int screenOffsetY = 0;
                if (isSpawnsTiberium(rules, typeName)) {
                    // 矿树走单位调色盘，并把落点上移 16 像素，与游戏 TerrainClass::Draw_It 一致。
                    palette = RetailSceneAssets.UNIT_PALETTE_ID;
                    screenOffsetY = SPAWNS_TIBERIUM_SCREEN_OFFSET_Y;
                }
                addObjectSprites(
                        placements,
                        worldX,
                        worldY,
                        sprite,
                        0,
                        elevationAt(grid, worldX, worldY),
                        palette,
                        screenOffsetY);
            }
        }
        loadStructures(
                library,
                assets,
                document,
                profile,
                grid,
                rules,
                art,
                sprites,
                loadedNames,
                placements);
        int shadows = 0;
        for (int i = 0; i < placements.size(); i++) {
            if (placements.get(i).z() == SHADOW_Z) {
                shadows++;
            }
        }
        if (terrain.isPresent() && terrain.get().keyNames().size() > 0 && terrainObjects == 0) {
            throw new IllegalStateException(document.sourceLabel() + " 的 [Terrain] 物件全部无法解析或找不到图像");
        }
        return new ObjectPalette(
                List.copyOf(placements),
                List.copyOf(loadedNames),
                overlayCells,
                terrainObjects,
                shadows,
                skipped);
    }

    /**
     * 按规则中的图像名和艺术节标志查找并注册一帧可画的 SHP。
     *
     * @param library 库
     * @param assets 资源
     * @param cache 已解析精灵
     * @param loadedNames 已注册文件名
     * @param rules 规则文档，可为 {@code null}
     * @param art 艺术文档，可为 {@code null}
     * @param profile 剧场
     * @param typeName 类型名
     * @return 精灵；找不到时为 {@code null}
     */
    private static ResolvedSprite resolveSprite(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, ShpFile> cache,
            Set<String> loadedNames,
            IniDocument rules,
            IniDocument art,
            TheaterProfile profile,
            String typeName) {
        String image = typeName;
        if (rules != null) {
            Optional<IniSection> section = rules.section(typeName);
            if (section.isPresent()) {
                String listed = section.get().get("Image").orElse("").strip();
                if (!listed.isEmpty()) {
                    image = listed;
                }
            }
        }
        boolean newTheater = false;
        if (art != null) {
            Optional<IniSection> artSection = art.section(typeName);
            if (artSection.isEmpty()) {
                artSection = art.section(image);
            }
            if (artSection.isPresent()) {
                newTheater = artSection.get().getBoolean("NewTheater", false);
                String artImage = artSection.get().get("Image").orElse("").strip();
                if (!artImage.isEmpty()) {
                    image = artImage;
                }
            }
        }
        List<String> names =
                TheaterSpriteNames.temperateObjectCandidates(
                        image, newTheater, profile.tileSuffix());
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            ShpFile existing = cache.get(name);
            if (existing != null) {
                return new ResolvedSprite(existing);
            }
            Optional<RetailMixLibrary.LocatedEntry> found = library.find(name);
            if (found.isEmpty()) {
                continue;
            }
            ShpFile shp = ShpFile.parse(AssetId.of(AssetKind.SHP, name), found.get().bytes());
            assets.addSprite(shp);
            cache.put(name, shp);
            loadedNames.add(name);
            return new ResolvedSprite(shp);
        }
        return null;
    }

    /**
     * 在同一世界坐标叠画可选的阴影帧和主体帧。
     *
     * <p>当精灵帧数为偶数时，后半段视为阴影：主体帧 {@code frame} 对应阴影帧 {@code frame + frameCount / 2}。这与温带树木（2
     * 帧）和动画矿树（22 帧）的原版编排一致。
     *
     * @param placements 目标列表
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param sprite 精灵
     * @param frame 主体帧；覆层数据即帧号，该帧空白或越界时不绘制
     * @param elevation 所在格的高度等级
     */
    private static void addObjectSprites(
            List<SpritePlacement> placements,
            float worldX,
            float worldY,
            ResolvedSprite sprite,
            int frame,
            int elevation,
            AssetId palette) {
        addObjectSprites(placements, worldX, worldY, sprite, frame, elevation, palette, 0);
    }

    /**
     * 在同一世界坐标叠画可选的阴影帧和主体帧，并可附加屏幕 Y 偏移。
     *
     * @param placements 目标列表
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param sprite 精灵
     * @param frame 主体帧；覆层数据即帧号，该帧空白或越界时不绘制
     * @param elevation 所在格的高度等级
     * @param palette 调色盘
     * @param screenOffsetY 画布中心对齐菱形顶点之后再向下平移的屏幕像素；矿石为 3，其余为 0
     */
    private static void addObjectSprites(
            List<SpritePlacement> placements,
            float worldX,
            float worldY,
            ResolvedSprite sprite,
            int frame,
            int elevation,
            AssetId palette,
            int screenOffsetY) {
        ShpFile shp = sprite.file;
        int body = resolveBodyFrame(shp, frame);
        if (body < 0) {
            return;
        }
        int shadow = -1;
        if ((shp.frameCount() & 1) == 0 && shp.frameCount() >= 2) {
            int half = shp.frameCount() / 2;
            if (body < half) {
                int candidate = body + half;
                if (candidate < shp.frameCount() && !shp.isBlank(candidate)) {
                    shadow = candidate;
                }
            }
        }
        if (shadow >= 0) {
            placements.add(
                    new SpritePlacement(
                            worldX,
                            worldY,
                            shp.id(),
                            shadow,
                            SHADOW_Z,
                            SHADOW_PALETTE_ID,
                            elevation,
                            screenOffsetY));
        }
        placements.add(
                new SpritePlacement(
                        worldX,
                        worldY,
                        shp.id(),
                        body,
                        OBJECT_Z,
                        palette,
                        elevation,
                        screenOffsetY));
    }

    /**
     * 判断覆层是否为陆于低格、需要抬升绘制的高桥。
     *
     * @param typeName 覆层类型名
     * @return 若是高桥返回 {@code true}
     */
    private static boolean isHighBridge(String typeName) {
        String lower = typeName.toLowerCase(Locale.ROOT);
        return lower.startsWith("bridge")
                && !lower.startsWith("bridgel")
                && !lower.contains("lobrdg");
    }

    /**
     * 判断覆层是否为低矮木桥或混凝土低桥段。
     *
     * @param typeName 覆层类型名
     * @return 若是低桥返回 {@code true}
     */
    private static boolean isLowWoodenBridge(String typeName) {
        return typeName.toLowerCase(Locale.ROOT).startsWith("lobrdg");
    }

    /**
     * 为低桥选择一帧可画的主体。
     *
     * <p>低桥 {@code lobrdg*.tem} 画布通常只有第 1 帧有像素，画布比单格菱形大，一块可见桥面已经盖住相邻格子。中段覆层数据常写成 0、1、2：只有非空白帧（多为
     * 1）应当画出来；0 和 2
     * 对应空白帧，正是留给邻格大图遮盖的空位。把空白数据回退成可见主体帧，会让每格都叠画同一张大图，桥面变得杂乱。超出帧数的连接掩码和后半段阴影空帧同样不画。破损件的可见残骸帧仍按其数据绘制，但空白数据不得回退。
     *
     * @param shp 精灵
     * @param frame 覆层数据中的帧号
     * @return 用于绘制的帧号；不应绘制时为 {@code -1}
     */
    private static int lowBridgeOverlayFrame(ShpFile shp, int frame) {
        if (frame >= 0 && frame < shp.frameCount() && !shp.isBlank(frame)) {
            return frame;
        }
        return -1;
    }

    private static boolean isTiberiumOverlay(IniDocument rules, String typeName) {
        if (rules == null || typeName == null || typeName.isBlank()) {
            return false;
        }
        Optional<IniSection> section = rules.section(typeName);
        if (section.isEmpty()) {
            return false;
        }
        String flag = section.get().get("Tiberium").orElse("").strip();
        return flag.equalsIgnoreCase("yes") || flag.equals("1") || flag.equalsIgnoreCase("true");
    }

    /**
     * 判断地形物件是否为会生长矿石的矿树。这类物件要用单位调色盘绘制。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param typeName 类型名
     * @return 若规则写了 {@code SpawnsTiberium} 返回 {@code true}
     */
    private static boolean isSpawnsTiberium(IniDocument rules, String typeName) {
        if (rules == null || typeName == null || typeName.isBlank()) {
            return false;
        }
        Optional<IniSection> section = rules.section(typeName);
        if (section.isEmpty()) {
            return false;
        }
        String flag = section.get().get("SpawnsTiberium").orElse("").strip();
        return flag.equalsIgnoreCase("yes") || flag.equals("1") || flag.equalsIgnoreCase("true");
    }

    /**
     * 判断该覆层在引擎里是否按矿石或宝石绘制。
     *
     * <p>游戏在画覆层时用固定的编号区间识别矿种，而不是只看规则里的类型名。红色警戒 2 与尤里的复仇里矿石（Riparius）是 102–121，宝石是 28–39，另外两类是
     * 127–146 与 147–166。单元格上的覆层数据是生长阶段（0–11）。IsleLand 上大片金黄矿区的编号落在 102 一段；规则表虽把 102 写成 {@code
     * LOBRDG26}，但数据形态是矿石密度，官方渲染也按矿石池画出。规则里标了 {@code Tiberium=yes} 的条目（例如 {@code TIB3_19}）同样按矿石处理。
     *
     * @param typeId 覆层类型编号
     * @param typeName 类型名
     * @param rules 规则文档，可为 {@code null}
     * @return 若应按矿石或宝石绘制返回 {@code true}
     */
    private static boolean isEngineTiberium(int typeId, String typeName, IniDocument rules) {
        if (isRipariusId(typeId)
                || isCruentusId(typeId)
                || isViniferaId(typeId)
                || isAboreusId(typeId)) {
            return true;
        }
        return isTiberiumOverlay(rules, typeName);
    }

    private static boolean isRipariusId(int typeId) {
        return typeId >= 102 && typeId <= 121;
    }

    private static boolean isCruentusId(int typeId) {
        return typeId >= 28 && typeId <= 39;
    }

    private static boolean isViniferaId(int typeId) {
        return typeId >= 127 && typeId <= 146;
    }

    private static boolean isAboreusId(int typeId) {
        return typeId >= 147 && typeId <= 166;
    }

    /**
     * 为矿石或宝石选择池中的图像名。平坦格按 {@code (rx * ry) % 12} 在 12 张池图里取一张；图块本身只用来区分矿种，不直接决定画面。
     *
     * @param typeId 覆层类型编号
     * @param typeName 类型名
     * @param rules 规则文档，可为 {@code null}
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @return 逻辑图像名，永不为 {@code null}
     */
    private static String tiberiumPoolImage(
            int typeId, String typeName, IniDocument rules, int isoX, int isoY) {
        int index = (isoX * isoY) % 12 + 1;
        if (isRipariusId(typeId)) {
            return "TIB" + twoDigits(index);
        }
        if (isCruentusId(typeId)) {
            return "GEM" + twoDigits(index);
        }
        if (isViniferaId(typeId)) {
            return "TIB2_" + twoDigits(index);
        }
        if (isAboreusId(typeId)) {
            return "TIB3_" + twoDigits(index);
        }
        if (rules != null) {
            Optional<IniSection> section = rules.section(typeName);
            if (section.isPresent()) {
                String image = section.get().get("Image").orElse("").strip();
                if (!image.isEmpty()) {
                    return image;
                }
            }
        }
        return typeName;
    }

    /**
     * 把 1–12 格式化成两位数字。
     *
     * @param value 数值
     * @return 两位文本
     */
    private static String twoDigits(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }

    /**
     * 为高桥完整跨段按单元格位置挑选互换帧。地图通常只写下每组的首帧（0 或 9）。
     *
     * @param frame 覆层数据中的帧号
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @return 用于绘制的帧号
     */
    private static int highBridgeFrame(int frame, int isoX, int isoY) {
        if (frame == 0 || frame == 9) {
            return frame + ((isoX + isoY * 2) & 3);
        }
        return frame;
    }

    /**
     * 从地图 {@code [Structures]} 读出建筑，按建筑 SHP（含活动动画）用单位调色盘绘制。
     *
     * @param library 库
     * @param assets 资源
     * @param document 地图
     * @param profile 剧场
     * @param grid 高度栅格
     * @param rules 规则
     * @param art 艺术表
     * @param sprites 精灵缓存
     * @param loadedNames 已注册文件名
     * @param placements 输出
     */
    private static void loadStructures(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            YrMapDocument document,
            TheaterProfile profile,
            TerrainGrid grid,
            IniDocument rules,
            IniDocument art,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            List<SpritePlacement> placements)
            throws IOException {
        Optional<IniSection> section = document.section("Structures");
        if (section.isEmpty()) {
            return;
        }
        List<String> keys = section.get().keyNames();
        for (int i = 0; i < keys.size(); i++) {
            String raw = section.get().get(keys.get(i)).orElse("").strip();
            if (raw.isEmpty()) {
                continue;
            }
            String[] fields = raw.split(",", -1);
            if (fields.length < 4) {
                continue;
            }
            String typeName = fields[1].strip();
            int isoX;
            int isoY;
            try {
                // 官方图通常写成 Health,X,Y；少数旧格式把单元格收成 ry*1000+rx。
                int first = Integer.parseInt(fields[3].strip());
                if (fields.length >= 5 && isDecimal(fields[4].strip())) {
                    isoX = first;
                    isoY = Integer.parseInt(fields[4].strip());
                } else if (first >= 0) {
                    isoX = IsoCoordinates.packedIsoX(first);
                    isoY = IsoCoordinates.packedIsoY(first);
                } else {
                    continue;
                }
            } catch (NumberFormatException ex) {
                continue;
            }
            if (!IsoCoordinates.projectsOnto(isoX, isoY, document.size())) {
                continue;
            }
            float worldX = IsoCoordinates.worldX(isoX, isoY, document.size());
            float worldY = IsoCoordinates.worldY(isoX, isoY, document.size());
            int elevation = elevationAt(grid, worldX, worldY);
            List<String> images = structureImages(typeName, rules, art);
            for (int n = 0; n < images.size(); n++) {
                ResolvedSprite sprite =
                        resolveSprite(
                                library,
                                assets,
                                sprites,
                                loadedNames,
                                rules,
                                art,
                                profile,
                                images.get(n));
                if (sprite == null) {
                    continue;
                }
                addObjectSprites(
                        placements,
                        worldX,
                        worldY,
                        sprite,
                        0,
                        elevation,
                        RetailSceneAssets.UNIT_PALETTE_ID);
            }
        }
    }

    /**
     * 收集一座建筑要画的图像逻辑名：主体，以及艺术节里的活动或空闲动画。
     *
     * @param typeName 建筑类型
     * @param rules 规则
     * @param art 艺术表
     * @return 逻辑名列表
     */
    private static List<String> structureImages(
            String typeName, IniDocument rules, IniDocument art) {
        LinkedHashSet<String> images = new LinkedHashSet<>();
        images.add(typeName);
        if (art != null) {
            Optional<IniSection> artSection = art.section(typeName);
            if (artSection.isEmpty() && rules != null) {
                Optional<IniSection> ruleSection = rules.section(typeName);
                if (ruleSection.isPresent()) {
                    String listed = ruleSection.get().get("Image").orElse("").strip();
                    if (!listed.isEmpty()) {
                        artSection = art.section(listed);
                    }
                }
            }
            if (artSection.isPresent()) {
                IniSection section = artSection.get();
                addIfPresent(images, section.get("Image").orElse(""));
                addIfPresent(images, section.get("IdleAnim").orElse(""));
                addIfPresent(images, section.get("ActiveAnim").orElse(""));
            }
        }
        return List.copyOf(images);
    }

    /**
     * 把非空图像名加入集合。
     *
     * @param images 集合
     * @param raw 原始值
     */
    private static void addIfPresent(Set<String> images, String raw) {
        String name = raw.strip();
        if (!name.isEmpty()) {
            images.add(name);
        }
    }

    /**
     * 判断字段是否为整数坐标。
     *
     * @param raw 字段
     * @return 若可解析为整数返回 {@code true}
     */
    private static boolean isDecimal(String raw) {
        if (raw.isEmpty()) {
            return false;
        }
        int i = 0;
        if (raw.charAt(0) == '-' && raw.length() > 1) {
            i = 1;
        }
        for (; i < raw.length(); i++) {
            if (raw.charAt(i) < '0' || raw.charAt(i) > '9') {
                return false;
            }
        }
        return true;
    }

    /**
     * 为覆层或地形物件选择一帧可画的主体。
     *
     * <p>覆层数据就是帧号。低桥在调用本方法前已经由 {@link #lowBridgeOverlayFrame(ShpFile, int)}
     * 把范围内的空白数据改成唯一可见桥面，越界掩码则保持为 {@code -1}。此处仍只接受有像素的帧，不会把阴影空帧回退成桥面。树木、箱子等物件的画面本来就在有像素的帧上，不受影响。
     *
     * @param shp 精灵
     * @param frame 覆层数据中的帧号
     * @return 主体帧；不应绘制时为 {@code -1}
     */
    private static int resolveBodyFrame(ShpFile shp, int frame) {
        if (frame >= 0 && frame < shp.frameCount() && !shp.isBlank(frame)) {
            return frame;
        }
        return -1;
    }

    /**
     * 从 {@code [OverlayTypes]} 读取类型编号到名称的对照。
     *
     * @param rules 规则文档，可为 {@code null}
     * @return 对照表，永不为 {@code null}
     */
    private static Map<Integer, String> overlayTypeNames(IniDocument rules) {
        Map<Integer, String> names = new HashMap<>();
        if (rules == null) {
            return names;
        }
        Optional<IniSection> section = rules.section("OverlayTypes");
        if (section.isEmpty()) {
            return names;
        }
        List<String> keys = section.get().keyNames();
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            try {
                int id = Integer.parseInt(key);
                String name = section.get().get(key).orElse("").strip();
                if (!name.isEmpty()) {
                    names.put(id, name);
                }
            } catch (NumberFormatException ignored) {
                // 跳过不能解析为编号的键。
            }
        }
        return names;
    }

    /**
     * 按顺序合并若干 INI 文档；缺失的文件会被跳过。
     *
     * @param library 库
     * @param names 文件名
     * @return 合并结果；全部缺失时为 {@code null}
     */
    private static IniDocument loadMergedIni(RetailMixLibrary library, String... names)
            throws IOException {
        IniDocument merged = null;
        for (int i = 0; i < names.length; i++) {
            Optional<RetailMixLibrary.LocatedEntry> found = library.find(names[i]);
            if (found.isEmpty()) {
                continue;
            }
            IniDocument document =
                    IniParser.parse(
                            new StringReader(
                                    new String(
                                            found.get().bytes().toByteArray(),
                                            StandardCharsets.ISO_8859_1)));
            merged = merged == null ? document : merged.merge(document);
        }
        return merged;
    }

    /**
     * 抽出节里所有编号键及其载荷。
     *
     * @param section 节
     * @param label 错误说明
     * @return 编号与载荷
     */
    private static NumberedPayload numberedKeys(IniSection section, String label) {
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
                throw new AssetFormatException(label + " 键 " + key + " 为空");
            }
            count++;
        }
        if (count == 0) {
            throw new IllegalStateException(label + " 没有编号键");
        }
        if (count != numbers.length) {
            int[] trimmedNumbers = new int[count];
            String[] trimmedPayloads = new String[count];
            System.arraycopy(numbers, 0, trimmedNumbers, 0, count);
            System.arraycopy(payloads, 0, trimmedPayloads, 0, count);
            numbers = trimmedNumbers;
            payloads = trimmedPayloads;
        }
        return new NumberedPayload(numbers, payloads);
    }

    /** 编号 Base64 片段。 */
    private static final class NumberedPayload {
        private final int[] numbers;
        private final String[] payloads;

        private NumberedPayload(int[] numbers, String[] payloads) {
            this.numbers = numbers;
            this.payloads = payloads;
        }
    }

    /** 已解析的地图物件精灵。 */
    private static final class ResolvedSprite {
        private final ShpFile file;

        private ResolvedSprite(ShpFile file) {
            this.file = file;
        }
    }

    /** 地图物件汇总。 */
    private static final class ObjectPalette {
        private final List<SpritePlacement> sprites;
        private final List<String> loadedNames;
        private final int overlayCells;
        private final int terrainObjects;
        private final int shadows;
        private final int skipped;

        private ObjectPalette(
                List<SpritePlacement> sprites,
                List<String> loadedNames,
                int overlayCells,
                int terrainObjects,
                int shadows,
                int skipped) {
            this.sprites = sprites;
            this.loadedNames = loadedNames;
            this.overlayCells = overlayCells;
            this.terrainObjects = terrainObjects;
            this.shadows = shadows;
            this.skipped = skipped;
        }
    }

    /**
     * 登记一盘用于阴影帧的深色调色盘。
     *
     * @param assets 资源构建器
     */
    private static void registerShadowPalette(MemorySceneAssets.Builder assets) {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        for (int i = 1; i < 256; i++) {
            reds[i] = 0x18;
            greens[i] = 0x18;
            blues[i] = 0x20;
        }
        assets.addPalette(PalFile.ofRgb(SHADOW_PALETTE_ID, reds, greens, blues));
    }

    /**
     * 收集未落入整数矩形格、但应画在半格位置上的等距奇偶记录。
     *
     * @param document 地图文档
     * @param tilesets 图块表
     * @param records IsoMapPack5 记录
     * @return 半格列表
     */
    private static List<HalfCell> collectHalfCells(
            YrMapDocument document, TheaterTilesets tilesets, List<IsoMapCell> records) {
        MapSize size = document.size();
        List<HalfCell> halves = new ArrayList<>();
        for (int i = 0; i < records.size(); i++) {
            IsoMapCell record = records.get(i);
            int rawX = IsoCoordinates.rawX(record.isoX(), record.isoY(), size);
            int rawY = IsoCoordinates.rawY(record.isoX(), record.isoY(), size);
            if (!IsoCoordinates.rawInRange(rawX, rawY, size)) {
                continue;
            }
            if ((rawX & 1) == 0 && (rawY & 1) == 0) {
                continue;
            }
            CellVisual visual = resolveVisual(tilesets, record);
            if (visual.entryName == null) {
                continue;
            }
            float worldX = IsoCoordinates.worldXFromRaw(rawX, rawY);
            float worldY = IsoCoordinates.worldYFromRaw(rawX, rawY);
            halves.add(new HalfCell(rawX, rawY, worldX, worldY, visual));
        }
        return halves;
    }

    /**
     * 把整数格与半格拼成完整显示网格，供 LAT 重算使用。
     *
     * @param size 地图尺寸
     * @param placements 整数格放置
     * @param setIndex 节号
     * @param entryName 条目名
     * @param subTiles 子图块
     * @param heightLevel 高度
     * @param halves 半格
     * @param templates 模板
     * @return 显示网格
     */
    private static OfficialTerrainJoins.LatCell[][] buildFineLayer(
            MapSize size,
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            int[][] subTiles,
            int[][] heightLevel,
            List<HalfCell> halves,
            Map<String, TmpFile> templates) {
        int rawWidth = IsoCoordinates.rawWidth(size);
        int rawHeight = IsoCoordinates.rawHeight(size);
        OfficialTerrainJoins.LatCell[][] fine =
                new OfficialTerrainJoins.LatCell[rawHeight][rawWidth];
        for (int y = 0; y < size.height(); y++) {
            for (int x = 0; x < size.width(); x++) {
                if (placements[y][x] == null) {
                    continue;
                }
                int rawX = (x - size.originX()) * 2;
                int rawY = (y - size.originY()) * 2;
                if (!IsoCoordinates.rawInRange(rawX, rawY, size)) {
                    continue;
                }
                int column = placements[y][x].tileColumn();
                int row = placements[y][x].tileRow();
                fine[rawY][rawX] =
                        new OfficialTerrainJoins.LatCell(
                                IsoCoordinates.worldXFromRaw(rawX, rawY),
                                IsoCoordinates.worldYFromRaw(rawX, rawY),
                                setIndex[y][x],
                                entryName[y][x],
                                subTiles[y][x],
                                heightLevel[y][x],
                                column,
                                row);
            }
        }
        for (int i = 0; i < halves.size(); i++) {
            HalfCell half = halves.get(i);
            if (half.rawX < 0
                    || half.rawY < 0
                    || half.rawX >= rawWidth
                    || half.rawY >= rawHeight
                    || fine[half.rawY][half.rawX] != null) {
                continue;
            }
            TmpFile tmp = templates.get(half.visual.entryName);
            int column = 0;
            int row = 0;
            if (tmp != null && tmp.tilesX() > 0) {
                column = half.visual.subTile % tmp.tilesX();
                row = half.visual.subTile / tmp.tilesX();
                if (tmp.tileAt(column, row).isEmpty()) {
                    column = 0;
                    row = 0;
                }
            }
            fine[half.rawY][half.rawX] =
                    new OfficialTerrainJoins.LatCell(
                            half.worldX,
                            half.worldY,
                            half.visual.setIndex,
                            half.visual.entryName,
                            half.visual.subTile,
                            half.visual.height,
                            column,
                            row);
        }
        return fine;
    }

    /**
     * 按官方间距补上显示网格里空着的有效槽位，避免陆地或水面留下规则空洞。
     *
     * @param fine 显示网格
     * @param size 地图尺寸
     * @param tilesets 图块表
     * @param profile 剧场
     * @param templates 已登记模板
     */
    private static void fillFineHoles(
            OfficialTerrainJoins.LatCell[][] fine,
            MapSize size,
            TheaterTilesets tilesets,
            TheaterProfile profile,
            Map<String, TmpFile> templates) {
        String clearName = "clear01" + profile.tileSuffix();
        int[] dx = {1, 1, -1, -1, 2, -2, 0, 0};
        int[] dy = {1, -1, 1, -1, 0, 0, 2, -2};
        for (int rawY = 0; rawY < fine.length; rawY++) {
            for (int rawX = 0; rawX < fine[rawY].length; rawX++) {
                if (!IsoCoordinates.rawInRange(rawX, rawY, size)) {
                    continue;
                }
                OfficialTerrainJoins.LatCell existing = fine[rawY][rawX];
                if (existing != null && existing.entryName != null) {
                    continue;
                }
                int[] neighborSets = new int[8];
                String[] neighborEntries = new String[8];
                int height = 0;
                int heightCount = 0;
                for (int i = 0; i < 8; i++) {
                    int nx = rawX + dx[i];
                    int ny = rawY + dy[i];
                    if (ny < 0
                            || nx < 0
                            || ny >= fine.length
                            || nx >= fine[ny].length
                            || fine[ny][nx] == null
                            || fine[ny][nx].setIndex < 0) {
                        neighborSets[i] = -1;
                        neighborEntries[i] = null;
                    } else {
                        neighborSets[i] = fine[ny][nx].setIndex;
                        neighborEntries[i] = fine[ny][nx].entryName;
                        height += fine[ny][nx].height;
                        heightCount++;
                    }
                }
                String name =
                        OfficialTerrainJoins.holeFillTemplate(
                                        tilesets, profile, neighborSets, neighborEntries)
                                .orElse(clearName);
                TmpFile tmp = templates.get(name);
                int useSet = -1;
                if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                    name = clearName;
                    tmp = templates.get(name);
                    if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                        continue;
                    }
                    useSet = tilesets.clearTile();
                } else {
                    useSet = setIndexOfName(tilesets, name);
                }
                int cellHeight = heightCount == 0 ? 0 : height / heightCount;
                fine[rawY][rawX] =
                        new OfficialTerrainJoins.LatCell(
                                IsoCoordinates.worldXFromRaw(rawX, rawY),
                                IsoCoordinates.worldYFromRaw(rawX, rawY),
                                useSet,
                                name,
                                0,
                                cellHeight,
                                0,
                                0);
            }
        }
        replaceInlandWaterHoles(fine, size, tilesets, templates);
    }

    /**
     * 把四周等距邻格都是陆地、自身却是水面的格子改回邻格地面。矩形邻格误判会把岛上 65535 空洞填成水面，官方同位置是沙地或草地。
     *
     * @param fine 显示网格
     * @param size 地图尺寸
     * @param tilesets 图块表
     * @param templates 模板
     */
    private static void replaceInlandWaterHoles(
            OfficialTerrainJoins.LatCell[][] fine,
            MapSize size,
            TheaterTilesets tilesets,
            Map<String, TmpFile> templates) {
        int[] dx = {1, 1, -1, -1, 2, -2, 0, 0};
        int[] dy = {1, -1, 1, -1, 0, 0, 2, -2};
        for (int rawY = 0; rawY < fine.length; rawY++) {
            for (int rawX = 0; rawX < fine[rawY].length; rawX++) {
                if (!IsoCoordinates.rawInRange(rawX, rawY, size)) {
                    continue;
                }
                OfficialTerrainJoins.LatCell existing = fine[rawY][rawX];
                if (existing == null
                        || existing.entryName == null
                        || !isWaterTileName(existing.entryName)) {
                    continue;
                }
                String landName = null;
                int landSet = -1;
                boolean waterNeighbor = false;
                for (int i = 0; i < 8; i++) {
                    int nx = rawX + dx[i];
                    int ny = rawY + dy[i];
                    if (ny < 0
                            || nx < 0
                            || ny >= fine.length
                            || nx >= fine[ny].length
                            || fine[ny][nx] == null
                            || fine[ny][nx].entryName == null) {
                        continue;
                    }
                    OfficialTerrainJoins.LatCell neighbor = fine[ny][nx];
                    if (isWaterTileName(neighbor.entryName)) {
                        waterNeighbor = true;
                        break;
                    }
                    if (landName == null) {
                        landName = neighbor.entryName;
                        landSet = neighbor.setIndex;
                    }
                }
                if (waterNeighbor || landName == null) {
                    continue;
                }
                TmpFile tmp = templates.get(landName);
                if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                    continue;
                }
                int useSet = landSet >= 0 ? landSet : setIndexOfName(tilesets, landName);
                fine[rawY][rawX] =
                        new OfficialTerrainJoins.LatCell(
                                existing.worldX,
                                existing.worldY,
                                useSet,
                                landName,
                                0,
                                existing.height,
                                0,
                                0);
            }
        }
    }

    /**
     * 判断条目是否为水面图块（不含岸线、水桥或水崖）。
     *
     * @param name 条目名
     * @return 若是水面返回 {@code true}
     */
    private static boolean isWaterTileName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.startsWith("water");
    }

    /**
     * 把重算后的显示网格写回整数栅格，并收集半格放置。
     *
     * @param size 尺寸
     * @param fine 显示网格
     * @param placements 整数格放置
     * @param setIndex 节号
     * @param entryName 条目名
     * @param subTiles 子图块
     * @param heightLevel 高度
     * @return 半格放置
     */
    private static List<CellPlacement> writeFineLayer(
            MapSize size,
            OfficialTerrainJoins.LatCell[][] fine,
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            int[][] subTiles,
            int[][] heightLevel) {
        List<CellPlacement> halves = new ArrayList<>();
        for (int rawY = 0; rawY < fine.length; rawY++) {
            for (int rawX = 0; rawX < fine[rawY].length; rawX++) {
                OfficialTerrainJoins.LatCell cell = fine[rawY][rawX];
                if (cell == null || cell.entryName == null) {
                    continue;
                }
                CellPlacement placement =
                        new CellPlacement(
                                cell.worldX,
                                cell.worldY,
                                AssetId.of(AssetKind.TMP, cell.entryName),
                                cell.column,
                                cell.row,
                                0,
                                RetailSceneAssets.TERRAIN_PALETTE_ID,
                                cell.height);
                if ((rawX & 1) == 0 && (rawY & 1) == 0) {
                    int x = rawX / 2 + size.originX();
                    int y = rawY / 2 + size.originY();
                    if (y >= 0 && y < placements.length && x >= 0 && x < placements[y].length) {
                        placements[y][x] = placement;
                        setIndex[y][x] = cell.setIndex;
                        entryName[y][x] = cell.entryName;
                        subTiles[y][x] = cell.subTile;
                        heightLevel[y][x] = cell.height;
                    }
                } else {
                    halves.add(placement);
                }
            }
        }
        return halves;
    }

    /**
     * 一条画在半格上的地形记录。
     *
     * @param rawX 显示网格 X
     * @param rawY 显示网格 Y
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param visual 外观
     */
    private record HalfCell(int rawX, int rawY, float worldX, float worldY, CellVisual visual) {}

    /**
     * 用 clear 模板填上没有画到的格子，避免全图出现背景色镂空。
     *
     * @param placements 单元格阵列
     * @param templates 已注册模板
     * @param profile 剧场
     * @param grid 全图栅格，用于保留该格原有高度
     */
    private static void holeFill(
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            Map<String, TmpFile> templates,
            TheaterTilesets tilesets,
            TheaterProfile profile,
            TerrainGrid grid) {
        String clearName = "clear01" + profile.tileSuffix();
        int[] dx = {-1, 0, 1, -1, 1, -1, 0, 1};
        int[] dy = {-1, -1, -1, 0, 0, 1, 1, 1};
        for (int y = 0; y < placements.length; y++) {
            for (int x = 0; x < placements[y].length; x++) {
                if (placements[y][x] != null) {
                    continue;
                }
                int[] neighborSets = new int[8];
                String[] neighborEntries = new String[8];
                for (int i = 0; i < 8; i++) {
                    int nx = x + dx[i];
                    int ny = y + dy[i];
                    if (ny < 0
                            || nx < 0
                            || ny >= placements.length
                            || nx >= placements[ny].length
                            || setIndex[ny][nx] < 0) {
                        neighborSets[i] = -1;
                        neighborEntries[i] = null;
                    } else {
                        neighborSets[i] = setIndex[ny][nx];
                        neighborEntries[i] = entryName[ny][nx];
                    }
                }
                String name =
                        OfficialTerrainJoins.holeFillTemplate(
                                        tilesets, profile, neighborSets, neighborEntries)
                                .orElse(clearName);
                TmpFile tmp = templates.get(name);
                int useSet = -1;
                if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                    name = clearName;
                    tmp = templates.get(name);
                    if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
                        continue;
                    }
                    useSet = tilesets.clearTile();
                } else {
                    useSet = setIndexOfName(tilesets, name);
                }
                placements[y][x] =
                        new CellPlacement(
                                x,
                                y,
                                AssetId.of(AssetKind.TMP, name),
                                0,
                                0,
                                0,
                                RetailSceneAssets.TERRAIN_PALETTE_ID,
                                grid.visual(x, y).height);
                entryName[y][x] = name;
                setIndex[y][x] = useSet;
            }
        }
    }

    /**
     * 根据已解析的条目名反查图块集节号。
     *
     * @param tilesets 图块表
     * @param name 条目名
     * @return 节号；找不到时为 {@code -1}
     */
    private static int setIndexOfName(TheaterTilesets tilesets, String name) {
        for (int i = 0; i < tilesets.setCount(); i++) {
            Optional<TheaterTilesets.TileSet> maybe = tilesets.set(i);
            if (maybe.isEmpty() || maybe.get().tilesInSet() <= 0) {
                continue;
            }
            TheaterTilesets.TileSet set = maybe.get();
            for (int file = 1; file <= set.tilesInSet(); file++) {
                Optional<TheaterTilesets.ResolvedTile> resolved = tilesets.resolveSetFile(i, file);
                if (resolved.isPresent() && resolved.get().entryName().equals(name)) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** 全图栅格。 */
    private static final class TerrainGrid {
        private final MapSize size;
        private final CellVisual[][] cells;

        private TerrainGrid(MapSize size, CellVisual[][] cells) {
            this.size = size;
            this.cells = cells;
        }

        private int width() {
            return size.width();
        }

        private int height() {
            return size.height();
        }

        private boolean contains(int x, int y) {
            return size.contains(x, y);
        }

        private CellVisual visual(int x, int y) {
            return cells[y][x];
        }
    }

    /** 全图逐格外观，并附带高度衔接立面。 */
    private static final class OfficialAppearance implements CellTerrainAppearance {

        private final CellPlacement[][] placements;
        private final List<CellPlacement> extras;
        private final MapSize size;

        private OfficialAppearance(
                CellPlacement[][] placements, List<CellPlacement> extras, MapSize size) {
            this.placements = placements;
            this.extras = List.copyOf(extras);
            this.size = size;
        }

        @Override
        public Optional<CellPlacement> placement(int cellX, int cellY) {
            if (cellY < 0
                    || cellY >= placements.length
                    || cellX < 0
                    || cellX >= placements[cellY].length) {
                return Optional.empty();
            }
            CellPlacement placement = placements[cellY][cellX];
            return placement == null ? Optional.empty() : Optional.of(placement);
        }

        @Override
        public List<CellPlacement> extraPlacements() {
            return extras;
        }

        @Override
        public float displayX(float cellX, float cellY) {
            return IsoCoordinates.worldXFromRect(cellX, cellY, size);
        }

        @Override
        public float displayY(float cellX, float cellY) {
            return IsoCoordinates.worldYFromRect(cellX, cellY, size);
        }
    }

    /**
     * 一个已选锚点。
     *
     * @param originX 原点 X
     * @param originY 原点 Y
     */
    private record Window(int originX, int originY) {}

    /** 一格的视觉、通行性与高度。 */
    private static final class CellVisual {
        private static final CellVisual MISSING = missing(0);

        private final String entryName;
        private final int setIndex;
        private final int subTile;
        private final boolean blocked;
        private final int height;

        private static CellVisual missing(int height) {
            return new CellVisual(null, -1, 0, true, height);
        }

        private CellVisual(
                String entryName, int setIndex, int subTile, boolean blocked, int height) {
            this.entryName = entryName;
            this.setIndex = setIndex;
            this.subTile = subTile;
            this.blocked = blocked;
            this.height = height;
        }
    }

    /**
     * 读取世界坐标所在格的高度；越界时为 0。半格位置取最近的整数格。
     *
     * @param grid 全图栅格
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @return 高度等级
     */
    private static int elevationAt(TerrainGrid grid, float worldX, float worldY) {
        Optional<IsoCoordinates.CellIndex> cell =
                IsoCoordinates.nearestRectFromWorld(worldX, worldY, grid.size);
        if (cell.isEmpty()) {
            return 0;
        }
        return grid.visual(cell.get().cellX(), cell.get().cellY()).height;
    }
}
