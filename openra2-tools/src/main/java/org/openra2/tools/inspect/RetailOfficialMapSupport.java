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
import java.util.OptionalInt;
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
import org.openra2.assets.tmp.TmpTile;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.VxlFile;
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
import org.openra2.mod.yr.map.TileVariantLattice;
import org.openra2.mod.yr.map.YrMapDocument;
import org.openra2.mod.yr.map.YrMapReader;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.OfficialShadowPalette;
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

    /** 覆层（矿石、低桥、宝石等）主体的绘制深度。 */
    public static final int OBJECT_Z = 1;

    /**
     * 地形物件（树木、矿树等）主体的绘制深度，位于覆层之上。
     *
     * <p>原版和 ccmaps-net 先走覆层通道再画 {@code TerrainClass}：平坦覆层（桥面）z 抬升为 1，站立的地形物件为 12。若与覆层共用 {@link
     * #OBJECT_Z}，画家算法会按画布锚点的 {@code sortY} 把更大的覆层画布画到树木前面。阴影仍走 {@link #SHADOW_Z}，铺在地面。
     */
    public static final int TERRAIN_OBJECT_Z = 2;

    /**
     * 建筑主体的绘制深度，位于覆层之上。
     *
     * <p>原版和 ccmaps-net 在覆层与 {@code TerrainClass} 之后再画建筑（techno 通道的 BLDG）。IsleLand 低桥桥头的沙箱是 {@code
     * [Structures]} 里的 {@code CABHUT}（艺术图 {@code ctbhut.shp}），不是低桥端帽、也不是 {@code [Terrain]}
     * 物件。若与覆层共用 {@link #OBJECT_Z}，180×120 桥面的画布锚点 {@code sortY} 大于小屋，会把最后几块木板盖到沙箱上。与 {@link
     * #TERRAIN_OBJECT_Z} 同层，树木与建筑之间仍按 {@code sortY} 排序；阴影仍走 {@link #SHADOW_Z}。
     */
    public static final int STRUCTURE_Z = TERRAIN_OBJECT_Z;

    /** 阴影精灵的绘制深度，保证画在物件之下、地形之上（地形走单独的通道）。 */
    public static final int SHADOW_Z = 0;

    /** 原版把矿石覆层相对其他覆层再向下平移的屏幕像素。 */
    static final int TIBERIUM_SCREEN_OFFSET_Y = 3;

    /**
     * 矿树（{@code SpawnsTiberium}）相对单元格菱形顶点再向上平移的屏幕像素。
     *
     * <p>游戏 {@code TerrainClass::Draw_It} 把绘制点上移固定的 16 个 lepton（{@code drawpoint -= (0,16)}）。 在 30
     * 像素高的 RA2 格子上，16 lepton 约为 1 屏幕像素（ccmaps-net 注明：TS 24 像素格为 4 像素，RA2 30 像素格为 1
     * 像素）。这里的精灵锚点已经是菱形顶点，因此取 {@code -1}，而不是把 16 误当成屏幕像素。取 -16 时，RiverRam 西侧宝石田里的矿树会比官方高出约半格（官方顶边约
     * 181，我们约 167）。
     */
    static final int SPAWNS_TIBERIUM_SCREEN_OFFSET_Y = -1;

    /**
     * 路面覆层相对单元格菱形再向下平移的屏幕像素，等于经典单元格高度的一半。
     *
     * <p>原版和 ccmaps-net 在规则 {@code Land=Road} 时把绘制点 {@code Offset.Y} 加上 {@code TileHeight/2}（{@link
     * Camera#CLASSIC_TILE_HEIGHT} 为 30，因此是 15）。低桥 {@code LOBRDG*} 都标了 {@code Land=Road}。缺少这 15
     * 像素时，桥头沙箱画在着陆件画布上沿，会被邻格大画布的桥面板端盖住。
     */
    static final int ROAD_OVERLAY_SCREEN_OFFSET_Y = Camera.CLASSIC_TILE_HEIGHT / 2;

    /**
     * 墙体覆层相对单元格再向下平移的屏幕像素。
     *
     * <p>对齐 ccmaps-net {@code Drawable.LoadFromRules}：规则 {@code Wall=yes} 的 RA2/YR 覆层把 {@code
     * Offset.Y} 再加 3，并改用单位调色盘。城市砖墙、铁丝网和栅栏都标了 {@code Wall}，用剧场地表调色盘会把砖墙画成木色。
     */
    static final int WALL_SCREEN_OFFSET_Y = 3;

    /**
     * 载具相对单元格菱形顶点再向下平移的屏幕像素，等于经典单元格高度的一半。
     *
     * <p>ccmaps-net 给载具 {@code Offset} 为 {@code (TileWidth/2, TileHeight/2)}，建筑只有 {@code
     * (TileWidth/2, 0)}。我们的精灵画布已经以单元格顶点为中心，因此只需再下移 {@link
     * Camera#CLASSIC_TILE_HEIGHT}/2，把体素缓冲的中心对到单元格中心。
     */
    static final int UNIT_SCREEN_OFFSET_Y = Camera.CLASSIC_TILE_HEIGHT / 2;

    /** 位于桥上的载具再向上抬升的屏幕像素，对齐 {@code UnitDrawable}：{@code -4 * TileHeight / 2}。 */
    static final int UNIT_ON_BRIDGE_SCREEN_OFFSET_Y = -4 * (Camera.CLASSIC_TILE_HEIGHT / 2);

    /** 地图 {@code [Units]} 与建筑同属原版 techno 通道，深度与 {@link #STRUCTURE_Z} 相同，彼此仍按 {@code sortY} 排序。 */
    public static final int UNIT_Z = STRUCTURE_Z;

    /** 损坏建筑火焰相对主体再抬一层，等价于原版把火焰 {@code ZAdjust} 调到主体前面，避免大画布按 {@code sortY} 盖住屋顶火。 */
    public static final int DAMAGE_FIRE_Z = STRUCTURE_Z + 1;

    /**
     * 建筑活动/空闲动画在主体前面的深度。官方用负的 {@code ActiveAnimZAdjust} 写入逐像素 Z 缓冲；本渲染器是画家算法，把该层抬到主体之上，避免喷泉的空盆盖住水面。
     */
    public static final int STRUCTURE_ANIM_Z = STRUCTURE_Z + 1;

    /** 火焰等动画使用的 {@code anim.pal}。 */
    public static final AssetId ANIM_PALETTE_ID = AssetId.of(AssetKind.PAL, "anim.pal");

    /** 建筑 Health 达到损坏外观的缺省阈值，对齐未写 {@code ConditionYellow} 时的 128/256。 */
    static final int DEFAULT_CONDITION_YELLOW = 128;

    /** 建筑起火与可占领建筑损坏判定用的缺省红色阈值，对齐未写 {@code ConditionRed} 时的 64/256。 */
    static final int DEFAULT_CONDITION_RED = 64;

    /** 阴影帧使用的调色盘：把原版阴影索引画成深色，避免误用剧场调色盘里的亮色。 */
    public static final AssetId SHADOW_PALETTE_ID = OfficialShadowPalette.ID;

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
        AssetId terrainPalette = registerTheaterPalettes(library, assets, profile);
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
        ObjectPalette objects =
                loadMapObjects(library, assets, document, profile, grid, templates, terrainPalette);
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
                                terrainPalette,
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
        holeFill(placements, setIndex, entryName, templates, tilesets, grid, terrainPalette);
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
        fillFineHoles(fine, document.size(), tilesets, templates);
        OfficialTerrainJoins.applyLat(fine, tilesets, templates);
        OfficialTerrainJoins.applyTileVariants(fine, templates, document.size().width());
        List<CellPlacement> halfPlacements =
                writeFineLayer(
                        document.size(),
                        fine,
                        placements,
                        setIndex,
                        entryName,
                        subTiles,
                        heightLevel,
                        terrainPalette);
        List<CellPlacement> joinFaces =
                OfficialTerrainJoins.cliffFaces(
                        placements,
                        halfPlacements,
                        entryName,
                        subTiles,
                        heightLevel,
                        templates,
                        document.size(),
                        terrainPalette);
        List<CellPlacement> underlays =
                OfficialTerrainJoins.underlays(
                        placements,
                        halfPlacements,
                        templates,
                        tilesets,
                        profile,
                        document.size(),
                        terrainPalette);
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
    /**
     * 把当前剧场的地形和覆层调色盘登记到场景资源表。温带的 {@code isotem.pal} / {@code temperat.pal} 已由 {@link
     * RetailSceneAssets} 预加载，不可重复登记。
     *
     * @param library 库
     * @param assets 资源构建器
     * @param profile 剧场
     * @return 地形调色盘标识
     */
    private static AssetId registerTheaterPalettes(
            RetailMixLibrary library, MemorySceneAssets.Builder assets, TheaterProfile profile) {
        AssetId terrain = terrainPaletteId(profile);
        addPaletteIfNew(library, assets, profile.paletteEntry(), terrain);
        addPaletteIfNew(library, assets, profile.overlayPaletteEntry(), overlayPaletteId(profile));
        addPaletteIfNew(library, assets, "anim.pal", ANIM_PALETTE_ID);
        return terrain;
    }

    /**
     * 若该调色盘尚未登记则从库中读取并加入资源表。
     *
     * @param library 库
     * @param assets 资源构建器
     * @param entryName MIX 内文件名
     * @param id 逻辑标识
     */
    private static void addPaletteIfNew(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            String entryName,
            AssetId id) {
        if (id.equals(RetailSceneAssets.TERRAIN_PALETTE_ID)
                || id.equals(RetailSceneAssets.OVERLAY_PALETTE_ID)
                || id.equals(RetailSceneAssets.UNIT_PALETTE_ID)) {
            return;
        }
        RetailMixLibrary.LocatedEntry entry = library.require(entryName);
        assets.addPalette(PalFile.parse(id, entry.bytes()));
    }

    /**
     * 返回剧场地表调色盘标识，与 {@link TheaterProfile#paletteEntry()} 对应。
     *
     * @param profile 剧场
     * @return 标识，永不为 {@code null}
     */
    static AssetId terrainPaletteId(TheaterProfile profile) {
        return AssetId.of(AssetKind.PAL, profile.paletteEntry());
    }

    /**
     * 返回剧场覆层调色盘标识，与 {@link TheaterProfile#overlayPaletteEntry()} 对应。
     *
     * @param profile 剧场
     * @return 标识，永不为 {@code null}
     */
    static AssetId overlayPaletteId(TheaterProfile profile) {
        return AssetId.of(AssetKind.PAL, profile.overlayPaletteEntry());
    }

    private static TheaterTilesets loadTilesets(RetailMixLibrary library, TheaterProfile profile)
            throws IOException {
        RetailMixLibrary.LocatedEntry entry = null;
        List<String> candidates = profile.iniCandidates();
        AssetFormatException last = null;
        for (int i = 0; i < candidates.size(); i++) {
            try {
                entry = library.require(candidates.get(i));
                last = null;
                break;
            } catch (AssetFormatException ex) {
                last = ex;
            }
        }
        if (entry == null) {
            throw new IllegalStateException(
                    "找不到剧场图块表 "
                            + String.join(" / ", candidates)
                            + "，无法加载 "
                            + profile.theater()
                            + " 地图",
                    last);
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
     * <p>游戏会先把整个矩形铺成线性编号 0 的空地（高度 0、子图块 0），再用包里的记录覆盖。压缩图通常省略这些高度 0 的 Clear；编号 {@code 0xFFFF}
     * 也视为空地，但保留该记录写下的高度和子图块。本方法遵循同一约定，不再把缺格交给邻格投票。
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
        CellVisual clear = defaultClearVisual(tilesets);
        for (int y = 0; y < size.height(); y++) {
            for (int x = 0; x < size.width(); x++) {
                cells[y][x] = clear;
            }
        }
        int filled = 0;
        for (int i = 0; i < records.size(); i++) {
            IsoMapCell record = records.get(i);
            Optional<IsoCoordinates.CellIndex> index =
                    IsoCoordinates.toRect(record.isoX(), record.isoY(), size);
            if (index.isEmpty()) {
                continue;
            }
            IsoCoordinates.CellIndex cell = index.get();
            cells[cell.cellY()][cell.cellX()] = resolveVisual(tilesets, record);
            filled++;
        }
        if (filled == 0) {
            throw new IllegalStateException(document.sourceLabel() + " 的全图中没有有效地形单元格");
        }
        return new TerrainGrid(size, cells);
    }

    /**
     * 把一条 IsoMapPack5 记录解析为可绘制、可判定通行性的外观。
     *
     * <p>编号 {@code 0xFFFF}（以及负编号）按游戏约定改用缺省空地，并保留记录中的高度和子图块。真正超出剧场图块表的编号仍视为缺失，不会冒充空地。
     *
     * @param tilesets 图块表
     * @param record 记录
     * @return 外观
     */
    private static CellVisual resolveVisual(TheaterTilesets tilesets, IsoMapCell record) {
        if (record.tileNumber() < 0 || record.tileNumber() == 0xFFFF) {
            return clearVisual(tilesets, record.height(), record.subTile());
        }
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
     * 返回高度 0、子图块 0 的缺省空地外观，供矩形网格预铺使用。
     *
     * @param tilesets 图块表
     * @return 外观，永不为 {@code null}
     * @throws IllegalStateException 若图块表没有线性编号 0
     */
    private static CellVisual defaultClearVisual(TheaterTilesets tilesets) {
        return clearVisual(tilesets, 0, 0);
    }

    /**
     * 把缺省空地图块做成外观。
     *
     * @param tilesets 图块表
     * @param height 高度
     * @param subTile 子图块
     * @return 外观，永不为 {@code null}
     * @throws IllegalStateException 若图块表没有线性编号 0
     */
    private static CellVisual clearVisual(TheaterTilesets tilesets, int height, int subTile) {
        TheaterTilesets.ResolvedTile tile =
                tilesets.defaultClearTile()
                        .orElseThrow(() -> new IllegalStateException("剧场图块表缺少线性编号 0 的缺省空地图块"));
        int useSubTile = Math.max(0, subTile);
        return new CellVisual(
                tile.entryName(), tile.setIndex(), useSubTile, tile.blocked(), height);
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
     * 把全图用到的 TMP 注册进场景资源表，并始终注册 clear 与 LAT 所需模板，供缺格还原和过渡绘制使用。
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
            loadTemplate(library, assets, templates, loaded, name, used.contains(name));
            // 同一条目的字母后缀变体（clear01a.tem 等）也要登记，供官方格网挑选。
            for (char letter = 'a'; letter <= 'z'; letter++) {
                String variant = TileVariantLattice.lettered(name, letter);
                if (!loadTemplate(library, assets, templates, loaded, variant, false)) {
                    break;
                }
            }
        }
        return List.copyOf(loaded);
    }

    /**
     * 从库中读取一个地形模板并登记到场景资源和模板表。
     *
     * @param library 库
     * @param assets 场景资源
     * @param templates 模板表
     * @param loaded 已加载名字
     * @param name 条目名
     * @param required 缺失时是否抛错
     * @return 若成功登记返回 {@code true}
     */
    private static boolean loadTemplate(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, TmpFile> templates,
            List<String> loaded,
            String name,
            boolean required) {
        if (templates.containsKey(name)) {
            return true;
        }
        Optional<RetailMixLibrary.LocatedEntry> found = library.find(name);
        if (found.isEmpty()) {
            if (required) {
                throw new IllegalStateException("找不到地形模板 " + name);
            }
            return false;
        }
        TmpFile tmp = TmpFile.parse(AssetId.of(AssetKind.TMP, name), found.get().bytes());
        assets.addTileset(tmp);
        templates.put(name, tmp);
        loaded.add(name);
        return true;
    }

    /**
     * 解码覆层包和 {@code [Terrain]} 物件，并把能找到的 SHP（含阴影帧）登记到资源表。
     *
     * @param library 库
     * @param assets 资源构建器
     * @param document 地图
     * @param profile 剧场
     * @param grid 全图栅格，用于给覆层和地形物件附上所在格高度
     * @param templates 已登记的 TMP，用于读取单元格 {@code RampType}/{@code slopeType} 供矿石坡面池挑选
     * @param terrainPalette 剧场地表调色盘
     * @return 物件集合
     */
    private static ObjectPalette loadMapObjects(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            YrMapDocument document,
            TheaterProfile profile,
            TerrainGrid grid,
            Map<String, TmpFile> templates,
            AssetId terrainPalette)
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
                    int rampType =
                            tiberium ? slopeTypeAt(grid, templates, document.size(), rx, ry) : 0;
                    String imageName =
                            tiberium
                                    ? tiberiumPoolImage(type, typeName, rules, rx, ry, rampType)
                                    : typeName;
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
                    // 矿石/宝石：主体走池图，阴影仍取地图所存编号对应的 SHP（CellClass::Draw_Overlay_Shadow）。
                    ResolvedSprite shadowSprite = sprite;
                    if (tiberium) {
                        String storedName = tiberiumStoredImage(type, typeName, rules);
                        ResolvedSprite stored =
                                resolveSprite(
                                        library,
                                        assets,
                                        sprites,
                                        loadedNames,
                                        rules,
                                        art,
                                        profile,
                                        storedName);
                        if (stored != null) {
                            shadowSprite = stored;
                        }
                    }
                    if (!tiberium && overlayFlag(rules, typeName, "IsRubble")) {
                        // 原版 Overlay 规则 IsRubble 的覆层在游戏里不画（InvisibleInGame）。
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
                    AssetId palette = terrainPalette;
                    int screenOffsetY = 0;
                    if (tiberium) {
                        palette = overlayPaletteId(profile);
                        screenOffsetY = TIBERIUM_SCREEN_OFFSET_Y;
                    } else if (overlayFlag(rules, typeName, "Wall")) {
                        // Wall=yes 走单位调色盘，并下移 3 像素，对齐 Drawable.LoadFromRules。
                        palette = RetailSceneAssets.UNIT_PALETTE_ID;
                        screenOffsetY = WALL_SCREEN_OFFSET_Y;
                    } else if (overlayFlag(rules, typeName, "Gate")) {
                        palette = RetailSceneAssets.UNIT_PALETTE_ID;
                    } else {
                        screenOffsetY = overlayLandScreenOffsetY(rules, typeName);
                    }
                    addObjectSprites(
                            placements,
                            worldX,
                            worldY,
                            sprite,
                            shadowSprite,
                            frame,
                            elevation,
                            palette,
                            screenOffsetY,
                            OBJECT_Z);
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
                AssetId palette = terrainPalette;
                int screenOffsetY = 0;
                if (isSpawnsTiberium(rules, typeName)) {
                    // 矿树走单位调色盘，并把落点按 16 lepton（RA2 上为 1 像素）上移，与游戏 TerrainClass::Draw_It 一致。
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
                        screenOffsetY,
                        TERRAIN_OBJECT_Z);
            }
        }
        PalFile unitPalette =
                PalFile.parse(
                        RetailSceneAssets.UNIT_PALETTE_ID, library.require("unittem.pal").bytes());
        Map<String, AssetId> housePalettes = new HashMap<>();
        Map<String, AssetId> voxelPalettes = new HashMap<>();
        OfficialAmbientLighting ambientLighting = OfficialAmbientLighting.from(document, rules);
        loadStructures(
                library,
                assets,
                document,
                profile,
                grid,
                rules,
                art,
                terrainPalette,
                unitPalette,
                housePalettes,
                sprites,
                loadedNames,
                placements);
        Optional<OfficialVplFile> voxelLighting = loadVoxelLighting(library);
        loadUnits(
                library,
                assets,
                document,
                profile,
                grid,
                rules,
                art,
                unitPalette,
                housePalettes,
                voxelPalettes,
                ambientLighting,
                sprites,
                loadedNames,
                placements,
                voxelLighting);
        loadAircraft(
                library,
                assets,
                document,
                profile,
                grid,
                rules,
                art,
                unitPalette,
                housePalettes,
                voxelPalettes,
                ambientLighting,
                sprites,
                loadedNames,
                placements,
                voxelLighting);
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
        String artName = typeName;
        if (art != null) {
            Optional<IniSection> artSection = art.section(typeName);
            if (artSection.isEmpty()) {
                artSection = art.section(image);
            }
            if (artSection.isPresent()) {
                artName = artSection.get().name();
                String artImage = artSection.get().get("Image").orElse("").strip();
                if (!artImage.isEmpty()) {
                    image = artImage;
                }
            }
        }
        // 官方 YR 在 Engine>=RA2 时强制 NewTheater，再按艺术名第二个字母决定是否替换；
        // 不能只看艺术节 NewTheater=yes，否则 CAGARD01（显式 no）会落到雪地 ca* 岗亭。
        boolean newTheater = TheaterSpriteNames.officialAppliesNewTheater(artName);
        List<String> names =
                TheaterSpriteNames.objectCandidates(
                        image, newTheater, profile.newTheaterChar(), profile.tileSuffix());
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
            // 预览资源包已经登记了部分通用建筑图（例如 ggpowr.shp）；同一份文件可供地图上的建筑复用。
            if (!assets.hasSprite(shp.id())) {
                assets.addSprite(shp);
            }
            cache.put(name, shp);
            loadedNames.add(name);
            return new ResolvedSprite(shp);
        }
        return null;
    }

    /**
     * 在同一世界坐标叠画可选的阴影帧和主体帧，并指定主体深度。
     *
     * @param placements 目标列表
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param sprite 精灵
     * @param frame 主体帧；该帧空白或越界时不绘制
     * @param elevation 所在格的高度等级
     * @param palette 调色盘
     * @param screenOffsetY 画布中心对齐菱形顶点之后再向下平移的屏幕像素
     * @param bodyZ 主体绘制深度
     */
    private static void addObjectSprites(
            List<SpritePlacement> placements,
            float worldX,
            float worldY,
            ResolvedSprite sprite,
            int frame,
            int elevation,
            AssetId palette,
            int screenOffsetY,
            int bodyZ) {
        addObjectSprites(
                placements,
                worldX,
                worldY,
                sprite,
                sprite,
                frame,
                elevation,
                palette,
                0,
                screenOffsetY,
                bodyZ);
    }

    /**
     * 在同一世界坐标叠画可选的阴影帧和主体帧，并指定水平和垂直屏幕偏移。
     *
     * @param placements 目标列表
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param sprite 精灵
     * @param frame 主体帧
     * @param elevation 所在格的高度等级
     * @param palette 调色盘
     * @param screenOffsetX 向右的屏幕像素
     * @param screenOffsetY 向下的屏幕像素
     * @param bodyZ 主体绘制深度
     */
    private static void addObjectSprites(
            List<SpritePlacement> placements,
            float worldX,
            float worldY,
            ResolvedSprite sprite,
            int frame,
            int elevation,
            AssetId palette,
            int screenOffsetX,
            int screenOffsetY,
            int bodyZ) {
        addObjectSprites(
                placements,
                worldX,
                worldY,
                sprite,
                sprite,
                frame,
                elevation,
                palette,
                screenOffsetX,
                screenOffsetY,
                bodyZ);
    }

    /**
     * 在同一世界坐标叠画可选的阴影帧和主体帧；阴影可来自另一张 SHP。
     *
     * <p>原版 {@code CellClass::Draw_Overlay_Shadow} 对矿石读的是地图存档编号对应的覆层图，而主体来自坐标池图。多数 {@code
     * tib*.tem}/{@code gem*.tem} 的后半段阴影帧是空的，因此观感往往不变，但仍按引擎规则分开取图。
     *
     * @param placements 目标列表
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param bodySprite 主体精灵（池图）
     * @param shadowSprite 阴影精灵（所存编号图）；不得为 {@code null}
     * @param frame 主体帧；覆层数据即帧号，该帧空白或越界时不绘制
     * @param elevation 所在格的高度等级
     * @param palette 调色盘
     * @param screenOffsetY 画布中心对齐菱形顶点之后再向下平移的屏幕像素；矿石为 3，其余为 0
     * @param bodyZ 主体绘制深度；覆层为 {@link #OBJECT_Z}，地形物件为 {@link #TERRAIN_OBJECT_Z}，建筑为 {@link
     *     #STRUCTURE_Z}
     */
    private static void addObjectSprites(
            List<SpritePlacement> placements,
            float worldX,
            float worldY,
            ResolvedSprite bodySprite,
            ResolvedSprite shadowSprite,
            int frame,
            int elevation,
            AssetId palette,
            int screenOffsetY,
            int bodyZ) {
        addObjectSprites(
                placements,
                worldX,
                worldY,
                bodySprite,
                shadowSprite,
                frame,
                elevation,
                palette,
                0,
                screenOffsetY,
                bodyZ);
    }

    /**
     * 在同一世界坐标叠画可选的阴影帧和主体帧，并指定水平和垂直屏幕偏移。
     *
     * @param placements 目标列表
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param bodySprite 主体精灵
     * @param shadowSprite 阴影精灵，不得为 {@code null}
     * @param frame 主体帧
     * @param elevation 所在格的高度等级
     * @param palette 调色盘
     * @param screenOffsetX 向右的屏幕像素
     * @param screenOffsetY 向下的屏幕像素
     * @param bodyZ 主体绘制深度
     */
    private static void addObjectSprites(
            List<SpritePlacement> placements,
            float worldX,
            float worldY,
            ResolvedSprite bodySprite,
            ResolvedSprite shadowSprite,
            int frame,
            int elevation,
            AssetId palette,
            int screenOffsetX,
            int screenOffsetY,
            int bodyZ) {
        ShpFile bodyShp = bodySprite.file;
        int body = resolveBodyFrame(bodyShp, frame);
        if (body < 0) {
            return;
        }
        ShpFile shadowShp = shadowSprite.file;
        int shadow = -1;
        if ((shadowShp.frameCount() & 1) == 0 && shadowShp.frameCount() >= 2) {
            int half = shadowShp.frameCount() / 2;
            if (body < half) {
                int candidate = body + half;
                if (candidate < shadowShp.frameCount() && !shadowShp.isBlank(candidate)) {
                    shadow = candidate;
                }
            }
        }
        if (shadow >= 0) {
            placements.add(
                    new SpritePlacement(
                            worldX,
                            worldY,
                            shadowShp.id(),
                            shadow,
                            SHADOW_Z,
                            SHADOW_PALETTE_ID,
                            elevation,
                            screenOffsetX,
                            screenOffsetY));
        }
        placements.add(
                new SpritePlacement(
                        worldX,
                        worldY,
                        bodyShp.id(),
                        body,
                        bodyZ,
                        palette,
                        elevation,
                        screenOffsetX,
                        screenOffsetY));
    }

    /**
     * 按规则里的 {@code Land} 给出覆层的屏幕 Y 偏移。
     *
     * <p>对齐 ccmaps-net {@code Drawable.LoadFromRules}：{@code Land=Road} 时 {@code Offset.Y +=
     * TileHeight / 2}。矿石走单独的 +3，不走本方法。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param typeName 覆层类型名
     * @return 向下的屏幕像素；无特殊路面时为 0
     */
    /**
     * 读取覆层或建筑规则中的 yes/no 标志。
     *
     * @param rules 规则文档，可为 {@code null}
     * @param typeName 类型名
     * @param flag 标志名，例如 {@code Wall}
     * @return 若为 yes 返回 {@code true}
     */
    private static boolean overlayFlag(IniDocument rules, String typeName, String flag) {
        if (rules == null
                || typeName == null
                || typeName.isBlank()
                || flag == null
                || flag.isBlank()) {
            return false;
        }
        Optional<IniSection> section = rules.section(typeName);
        return section.isPresent() && section.get().getBoolean(flag, false);
    }

    private static int overlayLandScreenOffsetY(IniDocument rules, String typeName) {
        if (rules == null || typeName == null || typeName.isBlank()) {
            return 0;
        }
        Optional<IniSection> section = rules.section(typeName);
        if (section.isEmpty()) {
            return 0;
        }
        String land = section.get().get("Land").orElse("").strip();
        if (land.equalsIgnoreCase("Road")) {
            return ROAD_OVERLAY_SCREEN_OFFSET_Y;
        }
        return 0;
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
     * <p>游戏在画覆层时用固定的编号区间识别矿种，而不是只看规则里的类型名。这些编号是 {@code OverlayTypes} 有序表的下标（{@code
     * GetDrawable(id)}），不是 INI 键值本身：YR 表从键 1 起编且中间有空洞，因此下标 102 对应 {@code TIB01}，而下标 27 对应 {@code
     * GEM01}。硬编码区间与 ccmaps-net / {@code CellClass} 一致：矿石（Riparius）102–121，宝石（Cruentus）27–38，另两类
     * 127–146 与 147–166。单元格 {@code OverlayData} 是生长阶段（0–11）。地图常把整片矿区都写成区间下限（IsleLand 的 102、RiverRam
     * 的宝石 27）；绘制时再按坐标池与坡度换图。规则里标了 {@code Tiberium=yes} 的条目同样按矿石处理。
     *
     * @param typeId 覆层类型编号（有序表下标）
     * @param typeName 按有序表下标查到的类型名（仅作规则回退）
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

    /** 与 ccmaps {@code Ra2MinIdCruentus}/{@code Ra2MaxIdCruentus} 一致：下标 27–38 → GEM01–GEM12。 */
    private static boolean isCruentusId(int typeId) {
        return typeId >= 27 && typeId <= 38;
    }

    private static boolean isViniferaId(int typeId) {
        return typeId >= 127 && typeId <= 146;
    }

    private static boolean isAboreusId(int typeId) {
        return typeId >= 147 && typeId <= 166;
    }

    /**
     * 为矿石或宝石选择池中的图像名，对齐 {@code SpecialOverlays.GetPooledDrawId}。
     *
     * <p>平坦格：{@code min + (rx * ry) % 12} 对应 12 张平地池图。完整四向坡（TMP {@code RampType}/{@code slopeType}
     * 为 1–4）且该矿种带 8 张坡面图时：{@code min + 12 + (rx * ry) % 2 + (ramp - 1) * 2}，即矿石的 TIB13–TIB20。宝石池只有
     * 12 张，没有坡面件。地图存档编号只用来区分矿种；画面不直接使用它。
     *
     * @param typeId 覆层类型编号
     * @param typeName 类型名
     * @param rules 规则文档，可为 {@code null}
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param rampType 所在格 TMP 的坡型；0 表示平地
     * @return 逻辑图像名，永不为 {@code null}
     */
    private static String tiberiumPoolImage(
            int typeId, String typeName, IniDocument rules, int isoX, int isoY, int rampType) {
        String prefix = null;
        int poolSize = 0;
        if (isRipariusId(typeId)) {
            prefix = "TIB";
            poolSize = 20; // 12 平地 + 8 坡面
        } else if (isCruentusId(typeId)) {
            prefix = "GEM";
            poolSize = 12;
        } else if (isViniferaId(typeId)) {
            prefix = "TIB2_";
            poolSize = 20;
        } else if (isAboreusId(typeId)) {
            prefix = "TIB3_";
            poolSize = 20;
        }
        if (prefix != null) {
            int numImages = Math.min(12, poolSize);
            int numSlopes = poolSize - numImages;
            int cellProduct = isoX * isoY;
            int index;
            if (rampType >= 1 && rampType <= 4 && numSlopes >= 8) {
                index = numImages + Math.floorMod(cellProduct, 2) + (rampType - 1) * 2 + 1;
            } else {
                index = Math.floorMod(cellProduct, numImages) + 1;
            }
            return prefix + twoDigits(index);
        }
        if (rules != null && typeName != null && !typeName.isBlank()) {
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
     * 地图所存矿石/宝石编号对应的 SHP 名（阴影来源），对齐 {@code OverlayTypes} 有序表下标到 TIB/GEM 文件。
     *
     * @param typeId 覆层类型编号
     * @param typeName 类型名回退
     * @param rules 规则文档
     * @return 逻辑图像名
     */
    private static String tiberiumStoredImage(int typeId, String typeName, IniDocument rules) {
        if (isRipariusId(typeId)) {
            return "TIB" + twoDigits(typeId - 102 + 1);
        }
        if (isCruentusId(typeId)) {
            return "GEM" + twoDigits(typeId - 27 + 1);
        }
        if (isViniferaId(typeId)) {
            return "TIB2_" + twoDigits(typeId - 127 + 1);
        }
        if (isAboreusId(typeId)) {
            return "TIB3_" + twoDigits(typeId - 147 + 1);
        }
        if (rules != null && typeName != null && !typeName.isBlank()) {
            Optional<IniSection> section = rules.section(typeName);
            if (section.isPresent()) {
                String image = section.get().get("Image").orElse("").strip();
                if (!image.isEmpty()) {
                    return image;
                }
            }
        }
        return typeName == null ? "" : typeName;
    }

    /**
     * 读取等距覆层格落到的矩形单元格上 TMP 的 {@code slopeType}（即原版 RampType）。
     *
     * @param grid 地形栅格
     * @param templates 已加载 TMP
     * @param size 地图尺寸
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @return 坡型；无法解析时为 0
     */
    private static int slopeTypeAt(
            TerrainGrid grid, Map<String, TmpFile> templates, MapSize size, int isoX, int isoY) {
        if (templates == null || templates.isEmpty()) {
            return 0;
        }
        Optional<IsoCoordinates.CellIndex> rect = IsoCoordinates.toRect(isoX, isoY, size);
        if (rect.isEmpty()) {
            return 0;
        }
        int cellX = rect.get().cellX();
        int cellY = rect.get().cellY();
        if (!grid.contains(cellX, cellY)) {
            return 0;
        }
        CellVisual visual = grid.visual(cellX, cellY);
        if (visual.entryName == null) {
            return 0;
        }
        TmpFile tmp = templates.get(visual.entryName);
        if (tmp == null || tmp.tilesX() <= 0) {
            return 0;
        }
        int column = visual.subTile % tmp.tilesX();
        int row = visual.subTile / tmp.tilesX();
        Optional<TmpTile> tile = tmp.tileAt(column, row);
        return tile.map(TmpTile::slopeType).orElse(0);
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
     * 从地图 {@code [Units]} 读出预放载具。
     *
     * @param library 库
     * @param assets 资源
     * @param document 地图
     * @param profile 剧场
     * @param grid 高度栅格
     * @param rules 规则
     * @param art 艺术表
     * @param unitPalette 单位调色盘
     * @param housePalettes 阵营调色盘缓存
     * @param voxelPalettes 体素加光调色盘缓存
     * @param ambientLighting 官方 Ambient + Extra*Light
     * @param sprites 精灵缓存
     * @param loadedNames 已注册文件名
     * @param placements 输出
     * @param voxelLighting 官方 {@code voxels.vpl}，缺失时为空
     */
    private static void loadUnits(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            YrMapDocument document,
            TheaterProfile profile,
            TerrainGrid grid,
            IniDocument rules,
            IniDocument art,
            PalFile unitPalette,
            Map<String, AssetId> housePalettes,
            Map<String, AssetId> voxelPalettes,
            OfficialAmbientLighting ambientLighting,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            List<SpritePlacement> placements,
            Optional<OfficialVplFile> voxelLighting)
            throws IOException {
        loadPlacedVehicles(
                library,
                assets,
                document,
                profile,
                grid,
                rules,
                art,
                unitPalette,
                housePalettes,
                voxelPalettes,
                ambientLighting,
                sprites,
                loadedNames,
                placements,
                voxelLighting,
                "Units",
                false);
    }

    /**
     * 从地图 {@code [Aircraft]} 读出预放飞机，绘制规则与载具相同。
     *
     * <p>对齐 ccmaps-net {@code ReadAircraft}：{@code Direction} 仍在下标 5，{@code OnBridge} 在倒数第 4 个字段。
     *
     * @param library 库
     * @param assets 资源
     * @param document 地图
     * @param profile 剧场
     * @param grid 高度栅格
     * @param rules 规则
     * @param art 艺术表
     * @param unitPalette 单位调色盘
     * @param housePalettes 阵营调色盘缓存
     * @param voxelPalettes 体素加光调色盘缓存
     * @param ambientLighting 官方 Ambient + Extra*Light
     * @param sprites 精灵缓存
     * @param loadedNames 已注册文件名
     * @param placements 输出
     * @param voxelLighting 官方 {@code voxels.vpl}，缺失时为空
     */
    private static void loadAircraft(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            YrMapDocument document,
            TheaterProfile profile,
            TerrainGrid grid,
            IniDocument rules,
            IniDocument art,
            PalFile unitPalette,
            Map<String, AssetId> housePalettes,
            Map<String, AssetId> voxelPalettes,
            OfficialAmbientLighting ambientLighting,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            List<SpritePlacement> placements,
            Optional<OfficialVplFile> voxelLighting)
            throws IOException {
        loadPlacedVehicles(
                library,
                assets,
                document,
                profile,
                grid,
                rules,
                art,
                unitPalette,
                housePalettes,
                voxelPalettes,
                ambientLighting,
                sprites,
                loadedNames,
                placements,
                voxelLighting,
                "Aircraft",
                true);
    }

    /**
     * 从地图指定节读出预放载具或飞机，按体素或 SHP 画进官方图。
     *
     * <p>对齐 ccmaps-net {@code ReadUnits}/{@code ReadAircraft}/{@code UnitDrawable}：字段为 {@code
     * Owner,Name,Health,X,Y,Direction,...}，Direction 只取低 8 位。多数民用车与飞机 {@code Voxel=yes}，用 {@link
     * OfficialVoxelRasterizer} 按朝向和 {@code voxels.vpl} 光照投影成两帧 SHP（主体+阴影），再按官方 Ambient +
     * Extra*Light 加光后的单位调色盘，锚点下移半格对到单元格中心。不是体素的载具改走 SHP 朝向帧，公式同 {@code
     * SHPVehicleFrameDecider}，仍用未加光的阵营盘以免抬亮非体素汽车。
     *
     * @param library 库
     * @param assets 资源
     * @param document 地图
     * @param profile 剧场
     * @param grid 高度栅格
     * @param rules 规则
     * @param art 艺术表
     * @param unitPalette 未加光的 {@code unittem.pal}
     * @param housePalettes 阵营调色盘缓存（SHP 载具与建筑共用）
     * @param voxelPalettes 体素加光调色盘缓存
     * @param ambientLighting 官方 Ambient + Extra*Light
     * @param sprites 精灵缓存
     * @param loadedNames 已注册文件名
     * @param placements 输出
     * @param voxelLighting 官方 {@code voxels.vpl}，缺失时为空
     * @param sectionName 地图节名，{@code Units} 或 {@code Aircraft}
     * @param aircraftOnBridge 为真时按官方飞机行从倒数第 4 个字段读 OnBridge
     */
    private static void loadPlacedVehicles(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            YrMapDocument document,
            TheaterProfile profile,
            TerrainGrid grid,
            IniDocument rules,
            IniDocument art,
            PalFile unitPalette,
            Map<String, AssetId> housePalettes,
            Map<String, AssetId> voxelPalettes,
            OfficialAmbientLighting ambientLighting,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            List<SpritePlacement> placements,
            Optional<OfficialVplFile> voxelLighting,
            String sectionName,
            boolean aircraftOnBridge)
            throws IOException {
        Optional<IniSection> section = document.section(sectionName);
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
            // 载具官方解析要求字段多过 11 个，OnBridge 在下标 10；飞机的 OnBridge 在倒数第 4 个字段。
            if (!aircraftOnBridge && fields.length <= 11) {
                continue;
            }
            if (fields.length < 6) {
                continue;
            }
            String owner = fields[0].strip();
            String typeName = fields[1].strip();
            int isoX;
            int isoY;
            int direction;
            try {
                isoX = Integer.parseInt(fields[3].strip());
                isoY = Integer.parseInt(fields[4].strip());
                direction = Integer.parseInt(fields[5].strip()) & 0xFF;
            } catch (NumberFormatException ex) {
                continue;
            }
            if (!IsoCoordinates.projectsOnto(isoX, isoY, document.size())) {
                continue;
            }
            boolean onBridge = false;
            if (aircraftOnBridge) {
                if (fields.length >= 4) {
                    onBridge = "1".equals(fields[fields.length - 4].strip());
                }
            } else {
                onBridge = "1".equals(fields[10].strip());
            }
            float worldX = IsoCoordinates.worldX(isoX, isoY, document.size());
            float worldY = IsoCoordinates.worldY(isoX, isoY, document.size());
            int elevation = elevationAt(grid, worldX, worldY);
            // 桥上载具只按官方 Offset 上移 4 级像素，高度仍锚在所在格，避免再抬 elevation 叠加上移。
            int screenOffsetY =
                    UNIT_SCREEN_OFFSET_Y + (onBridge ? UNIT_ON_BRIDGE_SCREEN_OFFSET_Y : 0);
            String image = unitImageName(typeName, rules, art);
            if (unitIsVoxel(typeName, image, art)) {
                int shadowSection = voxelShadowSection(art, typeName, image);
                ResolvedSprite sprite =
                        resolveUnitVoxel(
                                library,
                                assets,
                                sprites,
                                loadedNames,
                                image,
                                direction,
                                voxelLighting,
                                shadowSection);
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
                        voxelUnitPalette(
                                assets,
                                unitPalette,
                                voxelPalettes,
                                ambientLighting,
                                rules,
                                art,
                                owner,
                                typeName,
                                image,
                                aircraftOnBridge
                                        ? ambientLighting.extraAircraftLight()
                                        : ambientLighting.extraUnitLight(),
                                elevation),
                        screenOffsetY,
                        UNIT_Z);
                continue;
            }
            ResolvedSprite sprite =
                    resolveSprite(
                            library, assets, sprites, loadedNames, rules, art, profile, image);
            if (sprite == null) {
                continue;
            }
            int frame =
                    shpVehicleFrame(
                            artSection(art, typeName, image), direction, sprite.file.frameCount());
            addObjectSprites(
                    placements,
                    worldX,
                    worldY,
                    sprite,
                    frame,
                    elevation,
                    housePalette(
                            assets, unitPalette, housePalettes, rules, art, owner, typeName, image),
                    screenOffsetY,
                    UNIT_Z);
        }
    }

    /**
     * 解析载具图像逻辑名：规则 {@code Image}，再被艺术节 {@code Image} 覆盖。
     *
     * @param typeName 类型名
     * @param rules 规则
     * @param art 艺术表
     * @return 逻辑名，永不为 {@code null}
     */
    static String unitImageName(String typeName, IniDocument rules, IniDocument art) {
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
        if (art != null) {
            Optional<IniSection> section = art.section(typeName);
            if (section.isEmpty()) {
                section = art.section(image);
            }
            if (section.isPresent()) {
                String listed = section.get().get("Image").orElse("").strip();
                if (!listed.isEmpty()) {
                    image = listed;
                }
            }
        }
        return image;
    }

    /**
     * 判断载具是否应按体素绘制，读取艺术节 {@code Voxel=yes}。
     *
     * @param typeName 类型名
     * @param image 图像名
     * @param art 艺术表
     * @return 若为体素返回 {@code true}
     */
    static boolean unitIsVoxel(String typeName, String image, IniDocument art) {
        Optional<IniSection> section = artSection(art, typeName, image);
        return section.isPresent() && section.get().getBoolean("Voxel", false);
    }

    /**
     * 查找载具艺术节，先类型名再图像名。
     *
     * @param art 艺术表，可为 {@code null}
     * @param typeName 类型名
     * @param image 图像名
     * @return 艺术节
     */
    /**
     * 若该类型使用单位盘，则为所属方登记并返回重映射后的调色盘；否则仍用原单位盘。
     *
     * @param assets 资源构建器
     * @param unitPalette 未重映射的 {@code unittem.pal}
     * @param housePalettes 已登记的阵营盘
     * @param rules 规则
     * @param art 艺术表
     * @param owner 所属方
     * @param typeName 类型名
     * @param image 图像名
     * @return 调色盘标识，永不为 {@code null}
     */
    static AssetId housePalette(
            MemorySceneAssets.Builder assets,
            PalFile unitPalette,
            Map<String, AssetId> housePalettes,
            IniDocument rules,
            IniDocument art,
            String owner,
            String typeName,
            String image) {
        Objects.requireNonNull(assets, "assets");
        Objects.requireNonNull(unitPalette, "unitPalette");
        Objects.requireNonNull(housePalettes, "housePalettes");
        if (owner == null
                || owner.isBlank()
                || !OfficialHouseRemap.isRemappable(art, typeName, image)) {
            return RetailSceneAssets.UNIT_PALETTE_ID;
        }
        String key = owner.strip();
        AssetId existing = housePalettes.get(key);
        if (existing != null) {
            return existing;
        }
        AssetId id = OfficialHouseRemap.paletteId(key);
        assets.addPalette(
                OfficialHouseRemap.remap(
                        unitPalette, OfficialHouseRemap.houseColor(rules, key), id));
        housePalettes.put(key, id);
        return id;
    }

    /**
     * 为体素单位登记 Ambient + Extra*Light 后的阵营盘。结果单独缓存，避免把加光后的盘发给建筑或 SHP 载具。
     *
     * @param assets 资源构建器
     * @param unitPalette 未重映射的 {@code unittem.pal}
     * @param voxelPalettes 已登记的体素加光盘
     * @param lighting 官方 Ambient 加光
     * @param rules 规则
     * @param art 艺术表
     * @param owner 所属方
     * @param typeName 类型名
     * @param image 图像名
     * @param extraLight {@code ExtraUnitLight} 或 {@code ExtraAircraftLight}
     * @param elevation 所在格高度
     * @return 调色盘标识，永不为 {@code null}
     */
    static AssetId voxelUnitPalette(
            MemorySceneAssets.Builder assets,
            PalFile unitPalette,
            Map<String, AssetId> voxelPalettes,
            OfficialAmbientLighting lighting,
            IniDocument rules,
            IniDocument art,
            String owner,
            String typeName,
            String image,
            double extraLight,
            int elevation) {
        Objects.requireNonNull(assets, "assets");
        Objects.requireNonNull(unitPalette, "unitPalette");
        Objects.requireNonNull(voxelPalettes, "voxelPalettes");
        Objects.requireNonNull(lighting, "lighting");
        boolean remappable =
                owner != null
                        && !owner.isBlank()
                        && OfficialHouseRemap.isRemappable(art, typeName, image);
        String ownerKey = remappable ? owner.strip() : "-";
        AssetId id = lighting.paletteId(ownerKey, extraLight, elevation);
        AssetId existing = voxelPalettes.get(id.name());
        if (existing != null) {
            return existing;
        }
        PalFile source = unitPalette;
        if (remappable) {
            source =
                    OfficialHouseRemap.remap(
                            unitPalette,
                            OfficialHouseRemap.houseColor(rules, ownerKey),
                            OfficialHouseRemap.paletteId(ownerKey));
        }
        assets.addPalette(lighting.apply(source, id, extraLight, elevation));
        voxelPalettes.put(id.name(), id);
        return id;
    }

    /**
     * 按艺术节 {@code DamageFireOffset*} 叠画损坏火焰。起始火焰类型固定为名单第一项，对齐官方渲染器在随机被钉在 0 时的选择。
     *
     * @param library 库
     * @param assets 资源构建器
     * @param sprites 精灵缓存
     * @param loadedNames 已加载文件名
     * @param rules 规则
     * @param art 艺术表
     * @param typeName 建筑类型
     * @param image 图像名
     * @param isoX 建筑所在等距格 X，与地图字段及官方 {@code Tile.Rx} 相同
     * @param isoY 建筑所在等距格 Y，与官方 {@code Tile.Ry} 相同
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param elevation 高度等级
     * @param placements 目标列表
     */
    private static void addDamageFires(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            IniDocument rules,
            IniDocument art,
            String typeName,
            String image,
            int isoX,
            int isoY,
            float worldX,
            float worldY,
            int elevation,
            List<SpritePlacement> placements) {
        Optional<IniSection> section = artSection(art, typeName, image);
        if (section.isEmpty()) {
            return;
        }
        List<OfficialDamageFires.Offset> offsets = OfficialDamageFires.offsets(section.get());
        if (offsets.isEmpty()) {
            return;
        }
        List<String> fireTypes = OfficialDamageFires.fireTypeNames(rules);
        for (int i = 0; i < offsets.size(); i++) {
            OfficialDamageFires.Offset offset = offsets.get(i);
            String fireName = OfficialDamageFires.fireTypeAt(fireTypes, 0, i);
            ResolvedSprite sprite =
                    resolveNamedShp(library, assets, sprites, loadedNames, fireName);
            if (sprite == null) {
                continue;
            }
            int drawOffsetY = 0;
            Optional<IniSection> fireArt = art.section(fireName);
            if (fireArt.isPresent()) {
                drawOffsetY = fireArt.get().getInt("YDrawOffset", 0);
            }
            int fireFrame =
                    OfficialDamageFires.loopFrame(fireArt.orElse(null), sprite.file.frameCount());
            int[] screen =
                    OfficialDamageFires.placementOffset(isoX, isoY, offset.artX(), offset.artY());
            addObjectSprites(
                    placements,
                    worldX,
                    worldY,
                    sprite,
                    fireFrame,
                    elevation,
                    firePalette(fireArt),
                    screen[0],
                    screen[1] + drawOffsetY,
                    DAMAGE_FIRE_Z);
        }
    }

    /**
     * 火焰调色盘：默认动画盘；艺术节写了 {@code AltPalette} 时改用单位盘。
     *
     * @param fireArt 火焰艺术节
     * @return 调色盘标识
     */
    private static AssetId firePalette(Optional<IniSection> fireArt) {
        if (fireArt.isPresent() && !fireArt.get().get("AltPalette").orElse("").isBlank()) {
            return RetailSceneAssets.UNIT_PALETTE_ID;
        }
        return ANIM_PALETTE_ID;
    }

    /**
     * 按文件名直接读取 SHP（火焰动画不走 NewTheater）。
     *
     * @param library 库
     * @param assets 资源构建器
     * @param sprites 缓存
     * @param loadedNames 已加载名
     * @param image 逻辑名
     * @return 精灵；找不到时为 {@code null}
     */
    private static ResolvedSprite resolveNamedShp(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            String image) {
        String name = TheaterSpriteNames.shpFileName(image);
        ShpFile existing = sprites.get(name);
        if (existing != null) {
            return new ResolvedSprite(existing);
        }
        Optional<RetailMixLibrary.LocatedEntry> found = library.find(name);
        if (found.isEmpty()) {
            return null;
        }
        ShpFile shp = ShpFile.parse(AssetId.of(AssetKind.SHP, name), found.get().bytes());
        if (!assets.hasSprite(shp.id())) {
            assets.addSprite(shp);
        }
        sprites.put(name, shp);
        loadedNames.add(name);
        return new ResolvedSprite(shp);
    }

    /**
     * 读取艺术表中的官方体素 {@code ShadowIndex}，缺省为 0，对齐 {@code VoxelDrawable} 交给 {@code VxlRenderer.Render}
     * 的参数。
     *
     * @param art 艺术表，可为空
     * @param typeName 单位类型
     * @param image 图像名
     * @return 阴影部件下标，至少为 0
     */
    private static int voxelShadowSection(IniDocument art, String typeName, String image) {
        Optional<IniSection> section = artSection(art, typeName, image);
        if (section.isEmpty()) {
            return 0;
        }
        return Math.max(0, section.get().getInt("ShadowIndex", 0));
    }

    private static Optional<IniSection> artSection(IniDocument art, String typeName, String image) {
        if (art == null) {
            return Optional.empty();
        }
        Optional<IniSection> section = art.section(typeName);
        if (section.isEmpty()) {
            section = art.section(image);
        }
        return section;
    }

    /**
     * 从零售 MIX 读取官方 {@code voxels.vpl}。找不到时返回空，体素仍可投影但没有按法线换页的高光。
     *
     * @param library 库
     * @return VPL，缺失时为空
     * @throws IOException 若读取失败
     */
    private static Optional<OfficialVplFile> loadVoxelLighting(RetailMixLibrary library)
            throws IOException {
        Optional<RetailMixLibrary.LocatedEntry> entry = library.find("voxels.vpl");
        if (entry.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(OfficialVplFile.parse(entry.get().bytes()));
    }

    /**
     * 加载并缓存某一朝向的体素载具 SHP。若提供 {@code voxels.vpl}，按官方光照换页后写入主体帧。
     *
     * @param library 库
     * @param assets 资源
     * @param cache 缓存
     * @param loadedNames 已注册名
     * @param image 图像名
     * @param direction 朝向
     * @param voxelLighting 官方 {@code voxels.vpl}，缺失时为空
     * @param shadowSection 官方 {@code ShadowIndex}，默认 0，只给该部件盖阴影
     * @return 精灵；缺失时为 {@code null}
     */
    private static ResolvedSprite resolveUnitVoxel(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, ShpFile> cache,
            Set<String> loadedNames,
            String image,
            int direction,
            Optional<OfficialVplFile> voxelLighting,
            int shadowSection)
            throws IOException {
        AssetId id = OfficialVoxelRasterizer.spriteId(image, direction);
        String cacheKey = id.name();
        ShpFile existing = cache.get(cacheKey);
        if (existing != null) {
            return new ResolvedSprite(existing);
        }
        String stem = image.strip().toLowerCase(Locale.ROOT);
        Optional<RetailMixLibrary.LocatedEntry> vxlEntry = library.find(stem + ".vxl");
        if (vxlEntry.isEmpty()) {
            return null;
        }
        VxlFile model =
                VxlFile.parse(AssetId.of(AssetKind.VXL, stem + ".vxl"), vxlEntry.get().bytes());
        Optional<HvaFile> animation = Optional.empty();
        Optional<RetailMixLibrary.LocatedEntry> hvaEntry = library.find(stem + ".hva");
        if (hvaEntry.isPresent()) {
            animation =
                    Optional.of(
                            HvaFile.parse(
                                    AssetId.of(AssetKind.HVA, stem + ".hva"),
                                    hvaEntry.get().bytes()));
        }
        OfficialVoxelRasterizer.Raster raster =
                OfficialVoxelRasterizer.render(
                        model, animation, direction, voxelLighting, shadowSection);
        if (!raster.hasBody()) {
            return null;
        }
        ShpFile shp = raster.toSprite(id);
        if (!assets.hasSprite(shp.id())) {
            assets.addSprite(shp);
        }
        cache.put(cacheKey, shp);
        loadedNames.add(cacheKey);
        return new ResolvedSprite(shp);
    }

    /**
     * 为非体素载具选择 SHP 朝向帧，对齐 {@code FrameDeciders.SHPVehicleFrameDecider} 在 RA2/YR 下的公式。
     *
     * @param artSection 艺术节，可为空
     * @param direction 朝向 0–255
     * @param frameCount SHP 帧数
     * @return 帧号，越界时为 0
     */
    static int shpVehicleFrame(Optional<IniSection> artSection, int direction, int frameCount) {
        int facings = 0;
        int startStand = 0;
        int standing = 0;
        int startWalk = 0;
        int walk = 0;
        if (artSection.isPresent()) {
            IniSection section = artSection.get();
            facings = section.getInt("Facings", 0);
            startStand = section.getInt("StartStandFrame", 0);
            standing = section.getInt("StandingFrames", 0);
            startWalk = section.getInt("StartWalkFrame", 0);
            walk = section.getInt("WalkFrames", 0);
        }
        int frameOffset = 0;
        int facing = direction & 0xFF;
        if (facings == 8) {
            frameOffset = (facing / 32) + 1;
            if (frameOffset >= 8) {
                frameOffset -= 8;
            }
        } else if (facings == 32) {
            frameOffset = facing / 8 + 5;
            if (frameOffset >= 32) {
                frameOffset -= 32;
            }
        }
        int frame;
        if (standing == 0 && startStand == 0 && walk > 0) {
            frame = startWalk + frameOffset * walk;
        } else if (standing == 0 && startStand == 0 && walk == 0) {
            frame = startWalk + frameOffset;
        } else if (standing == 0 && startStand > 0) {
            frame = startStand + frameOffset;
        } else {
            frame = startStand + frameOffset * standing;
        }
        if (frame < 0 || frame >= frameCount) {
            return 0;
        }
        return frame;
    }

    /**
     * 解析 {@code [Units]} 行的 OnBridge 字段（下标 10）。
     *
     * @param fields 已拆开的字段
     * @return 若在桥上返回 {@code true}
     */
    static boolean unitOnBridge(String[] fields) {
        return fields != null && fields.length > 10 && "1".equals(fields[10].strip());
    }

    /**
     * 解析 {@code [Units]} 行的 Direction 字段（下标 5），只保留低 8 位。
     *
     * @param fields 已拆开的字段
     * @return 朝向；无法解析时为 0
     */
    static int parseUnitDirection(String[] fields) {
        if (fields == null || fields.length < 6) {
            return 0;
        }
        try {
            return Integer.parseInt(fields[5].strip()) & 0xFF;
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    /**
     * 从地图 {@code [Structures]} 读出建筑，按建筑 SHP（含活动动画）用单位调色盘绘制。
     *
     * <p>对齐 ccmaps-net {@code BuildingDrawable}：{@code Health == 0} 且 SHP 不少于 8 帧时画废墟帧（{@code
     * frameCount/2-1}）并改用剧场地表调色盘；{@code Health} 不高于 {@code ConditionYellow}（缺省 128）时主体改用损坏帧 1。规则
     * {@code InvisibleInGame} 的灯具只负责光照，这里不画精灵。
     *
     * @param library 库
     * @param assets 资源
     * @param document 地图
     * @param profile 剧场
     * @param grid 高度栅格
     * @param rules 规则
     * @param art 艺术表
     * @param terrainPalette 废墟使用的剧场地表调色盘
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
            AssetId terrainPalette,
            PalFile unitPalette,
            Map<String, AssetId> housePalettes,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            List<SpritePlacement> placements)
            throws IOException {
        Optional<IniSection> section = document.section("Structures");
        if (section.isEmpty()) {
            return;
        }
        int yellow =
                structureConditionThreshold(rules, "ConditionYellow", DEFAULT_CONDITION_YELLOW);
        int red = structureConditionThreshold(rules, "ConditionRed", DEFAULT_CONDITION_RED);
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
            String owner = fields[0].strip();
            String typeName = fields[1].strip();
            if (overlayFlag(rules, typeName, "InvisibleInGame")) {
                continue;
            }
            int health = parseStructureHealth(fields);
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
            boolean occupied = overlayFlag(rules, typeName, "CanBeOccupied");
            int techLevel = rulesInt(rules, typeName, "TechLevel", 0);
            boolean damaged = isStructureDamaged(health, yellow, red, occupied, techLevel);
            // 官方只在 Health==0 且主体 SHP 不少于 8 帧时走废墟并提前返回（不画火焰）。
            // 主体废墟仍按总帧数 >= 8；火焰按主体帧数计，CATEXS06（4+4）仍会点燃 DamageFireOffset。
            List<String> bodyNames = structureImages(typeName, rules, art, damaged, true);
            ResolvedSprite bodySprite = null;
            if (!bodyNames.isEmpty()) {
                bodySprite =
                        resolveSprite(
                                library,
                                assets,
                                sprites,
                                loadedNames,
                                rules,
                                art,
                                profile,
                                bodyNames.get(0));
            }
            int bodyFrames = bodySprite == null ? 0 : bodySprite.file.frameCount();
            boolean rubble = isOfficialRubble(health, bodyFrames);
            List<String> images = structureImages(typeName, rules, art, damaged, rubble);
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
                boolean body = n == 0;
                int frame = 0;
                AssetId palette = RetailSceneAssets.UNIT_PALETTE_ID;
                int layerZ = STRUCTURE_Z;
                if (body && rubble && sprite.file.frameCount() >= 8) {
                    frame = structureRubbleFrame(sprite.file.frameCount());
                    palette = terrainPalette;
                } else if (body) {
                    frame = structureBodyFrame(sprite.file.frameCount(), damaged);
                    palette =
                            housePalette(
                                    assets,
                                    unitPalette,
                                    housePalettes,
                                    rules,
                                    art,
                                    owner,
                                    typeName,
                                    images.get(n));
                } else {
                    // 活动/空闲动画：官方 {@code ShouldUseCellDrawer} 默认为真，沿用建筑单位盘，不切 anim.pal。
                    // 负 {@code ActiveAnimZAdjust} 画在主体前面，避免喷泉空盆盖住水面。
                    palette =
                            housePalette(
                                    assets,
                                    unitPalette,
                                    housePalettes,
                                    rules,
                                    art,
                                    owner,
                                    typeName,
                                    images.get(n));
                    Optional<IniSection> animArt =
                            art == null ? Optional.empty() : art.section(images.get(n));
                    frame =
                            OfficialDamageFires.loopFrame(
                                    animArt.orElse(null), sprite.file.frameCount());
                    if (structureAnimZAdjust(art, typeName, images.get(n)) < 0) {
                        layerZ = STRUCTURE_ANIM_Z;
                    }
                }
                addObjectSprites(
                        placements, worldX, worldY, sprite, frame, elevation, palette, 0, layerZ);
            }
            if (OfficialDamageFires.isOnFire(
                    health, skipsDamageFires(health, bodyFrames), occupied, yellow, red)) {
                addDamageFires(
                        library,
                        assets,
                        sprites,
                        loadedNames,
                        rules,
                        art,
                        typeName,
                        images.isEmpty() ? typeName : images.get(0),
                        isoX,
                        isoY,
                        worldX,
                        worldY,
                        elevation,
                        placements);
            }
        }
    }

    /**
     * 收集一座建筑要画的图像逻辑名：主体，以及艺术节里的活动或空闲动画。
     *
     * <p>损坏时优先使用带 {@code Damaged} 后缀的动画槽，没有再回退到完好动画。废墟只画主体，不再叠动画。
     *
     * @param typeName 建筑类型
     * @param rules 规则
     * @param art 艺术表
     * @param damaged 是否处于损坏外观
     * @param rubble 是否画成废墟
     * @return 逻辑名列表
     */
    static List<String> structureImages(
            String typeName, IniDocument rules, IniDocument art, boolean damaged, boolean rubble) {
        LinkedHashSet<String> images = new LinkedHashSet<>();
        images.add(typeName);
        if (art == null) {
            return List.copyOf(images);
        }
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
        if (artSection.isEmpty()) {
            return List.copyOf(images);
        }
        IniSection section = artSection.get();
        addIfPresent(images, section.get("Image").orElse(""));
        if (rubble) {
            return List.copyOf(images);
        }
        // 与 ccmaps-net BuildingDrawable.AnimImages 顺序一致，不含 ProductionAnim。
        String[] slots = {
            "IdleAnim",
            "SuperAnim",
            "ActiveAnimFour",
            "ActiveAnimThree",
            "ActiveAnimTwo",
            "ActiveAnim"
        };
        for (int i = 0; i < slots.length; i++) {
            addStructureAnim(images, section, slots[i], damaged);
        }
        return List.copyOf(images);
    }

    /**
     * 按损坏状态向图像集合加入一个动画槽。
     *
     * @param images 集合
     * @param section 艺术节
     * @param slot 槽名，例如 {@code ActiveAnim}
     * @param damaged 是否优先取损坏动画
     */
    private static void addStructureAnim(
            Set<String> images, IniSection section, String slot, boolean damaged) {
        if (damaged) {
            String damagedName = section.get(slot + "Damaged").orElse("").strip();
            if (!damagedName.isEmpty()) {
                images.add(damagedName);
                return;
            }
        }
        addIfPresent(images, section.get(slot).orElse(""));
    }

    /**
     * 读取建筑某一叠画动画的官方 {@code ZAdjust}（例如 {@code ActiveAnimZAdjust}）。
     *
     * <p>对齐 ccmaps-net {@code BuildingDrawable}：优先用主体艺术节上的 {@code ActiveAnimZAdjust}
     * 这类槽位键，没有再看动画自身艺术节的 {@code ZAdjust}。负值表示画在主体前面。
     *
     * @param art 艺术表，可为 {@code null}
     * @param typeName 建筑类型
     * @param animName 动画逻辑名
     * @return ZAdjust，缺省 0
     */
    static int structureAnimZAdjust(IniDocument art, String typeName, String animName) {
        if (art == null || animName == null || animName.isBlank()) {
            return 0;
        }
        Optional<IniSection> building = art.section(typeName);
        if (building.isPresent()) {
            String[] slots = {
                "IdleAnim",
                "SuperAnim",
                "ActiveAnimFour",
                "ActiveAnimThree",
                "ActiveAnimTwo",
                "ActiveAnim"
            };
            IniSection section = building.get();
            for (int i = 0; i < slots.length; i++) {
                String listed = section.get(slots[i]).orElse("").strip();
                if (listed.equalsIgnoreCase(animName)) {
                    OptionalInt value = section.getInt(slots[i] + "ZAdjust");
                    if (value.isPresent()) {
                        return value.getAsInt();
                    }
                    break;
                }
            }
        }
        Optional<IniSection> anim = art.section(animName);
        if (anim.isPresent()) {
            OptionalInt value = anim.get().getInt("ZAdjust");
            if (value.isPresent()) {
                return value.getAsInt();
            }
        }
        return 0;
    }

    /**
     * 从地图结构行解析 Health 字段，缺省为满血 256。
     *
     * @param fields 已按逗号拆开的字段
     * @return Health
     */
    static int parseStructureHealth(String[] fields) {
        if (fields == null || fields.length < 3 || !isDecimal(fields[2].strip())) {
            return 256;
        }
        return Integer.parseInt(fields[2].strip());
    }

    /**
     * 读取 {@code [AudioVisual]} 中的条件百分比并换算成 0–256 的 Health 阈值。
     *
     * @param rules 规则，可为 {@code null}
     * @param key {@code ConditionYellow} 或 {@code ConditionRed}
     * @param defaultValue 缺省阈值
     * @return 阈值
     */
    static int structureConditionThreshold(IniDocument rules, String key, int defaultValue) {
        if (rules == null) {
            return defaultValue;
        }
        Optional<IniSection> section = rules.section("AudioVisual");
        if (section.isEmpty() || !section.get().contains(key)) {
            return defaultValue;
        }
        String raw = section.get().get(key).orElse("").strip();
        if (raw.endsWith("%")) {
            raw = raw.substring(0, raw.length() - 1).strip();
        }
        if (!isDecimal(raw)) {
            return defaultValue;
        }
        return 256 * Integer.parseInt(raw) / 100;
    }

    /**
     * 判断建筑是否应按废墟绘制。
     *
     * @param health 地图 Health
     * @return 若为 0 返回 {@code true}
     */
    static boolean isStructureRubble(int health) {
        return health == 0;
    }

    /**
     * 判断建筑是否应按官方废墟路径绘制并跳过火焰。
     *
     * <p>主体废墟外观仍按官方 {@code NumImages >= 8}（含阴影半段）判断，这样 {@code CATEXS06} 的镂空残骸帧和剧场地表盘与官方一致。火焰则另见
     * {@link #skipsDamageFires}：只在真正够 8 个主体朝向时才随废墟提前返回而不画火。
     *
     * @param health 地图 Health
     * @param frameCount 主体 SHP 总帧数（含阴影半段）；解析失败时为 0
     * @return 若主体应按废墟绘制返回 {@code true}
     */
    static boolean isOfficialRubble(int health, int frameCount) {
        return isStructureRubble(health) && frameCount >= 8;
    }

    /**
     * 判断废墟是否应跳过 {@code DamageFireOffset} 火焰。
     *
     * <p>官方 {@code BuildingDrawable.Draw} 在 {@code Health==0 && NumImages >= 8} 时提前返回，连阴影帧也算进
     * {@code NumImages}。{@code CATEXS06} 只有 4 帧主体 + 4 帧阴影，对照图里残骸孔洞中仍有火焰，因此这里按主体帧数计：至少 8 个主体朝向才跳过火焰。
     *
     * @param health 地图 Health
     * @param frameCount 主体 SHP 总帧数
     * @return 若应跳过火焰返回 {@code true}
     */
    static boolean skipsDamageFires(int health, int frameCount) {
        return isStructureRubble(health) && structureBodyFrameCount(frameCount) >= 8;
    }

    /**
     * 计算建筑主体帧数：偶数帧 SHP 的后半是阴影。
     *
     * @param frameCount 总帧数
     * @return 主体帧数
     */
    static int structureBodyFrameCount(int frameCount) {
        if (frameCount >= 2 && (frameCount & 1) == 0) {
            return frameCount / 2;
        }
        return Math.max(0, frameCount);
    }

    /**
     * 判断建筑主体是否应改用损坏帧，对齐 {@code BuildingDrawable.Draw}。
     *
     * @param health 地图 Health
     * @param yellow {@code ConditionYellow} 阈值
     * @param red {@code ConditionRed} 阈值
     * @param occupied 规则 {@code CanBeOccupied}
     * @param techLevel 规则 {@code TechLevel}
     * @return 若应画损坏帧返回 {@code true}
     */
    static boolean isStructureDamaged(
            int health, int yellow, int red, boolean occupied, int techLevel) {
        if (health > yellow) {
            return false;
        }
        if (health > red && occupied && techLevel < 1) {
            return false;
        }
        return true;
    }

    /**
     * 完好或损坏状态下的主体帧。损坏时用第 1 帧，与 {@code BaseBuildingFrameDecider} 一致。
     *
     * @param frameCount SHP 总帧数
     * @param damaged 是否损坏
     * @return 主体帧
     */
    static int structureBodyFrame(int frameCount, boolean damaged) {
        if (damaged && frameCount > 1) {
            return 1;
        }
        return 0;
    }

    /**
     * 废墟主体帧，对齐 {@code BuildingRubbleFrameDecider}：{@code (NumImages / 2) - 1}。
     *
     * @param frameCount SHP 总帧数，应不少于 8
     * @return 废墟帧
     */
    static int structureRubbleFrame(int frameCount) {
        return (frameCount / 2) - 1;
    }

    /**
     * 读取规则节中的整数，缺失时返回缺省值。
     *
     * @param rules 规则，可为 {@code null}
     * @param typeName 类型名
     * @param key 键
     * @param defaultValue 缺省值
     * @return 整数
     */
    private static int rulesInt(IniDocument rules, String typeName, String key, int defaultValue) {
        if (rules == null || typeName == null || typeName.isBlank()) {
            return defaultValue;
        }
        Optional<IniSection> section = rules.section(typeName);
        if (section.isEmpty()) {
            return defaultValue;
        }
        return section.get().getInt(key, defaultValue);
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
     * 从 {@code [OverlayTypes]} 按有序表下标建立编号到名称的对照。
     *
     * <p>游戏和 ccmaps-net 用 {@code OverlayTypes} 有序表的下标做 {@code GetDrawable(id)}，不是 INI 键。YR 表从键 1
     * 起编，且中间缺 40–41、183 等键，因此键 77 才是 {@code LOBRDG01}，而下标 74 才对应地图 OverlayPack 里的 74。按键查找会把
     * IsleLand 的木桥画成货盘或错位的桥段。下标 27 是 {@code GEM01}、102 是 {@code TIB01}，与矿石硬编码区间一致。空值条目跳过，不按键号补洞，对齐
     * {@code ObjectCollection} 按 {@code OrderedEntries} 依次 {@code AddObject}。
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
        int index = 0;
        for (int i = 0; i < keys.size(); i++) {
            String name = section.get().get(keys.get(i)).orElse("").strip();
            if (name.isEmpty()) {
                continue;
            }
            names.put(index, name);
            index++;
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
     * 登记官方阴影调色盘。叠画时由软件渲染器按目标 RGB 整除 2 变暗，盘中颜色只作占位。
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
     * 把显示网格上尚无 IsoMapPack 记录的官方槽位填成缺省空地。
     *
     * <p>这些槽位与矩形网格里被省略的高度 0 Clear 是同一类缺省格，应当使用线性编号 0、高度 0，而不是按邻格投票填沙或填水。坡道或落差处钻石未铺满而露出的空隙，仍由 {@link
     * OfficialTerrainJoins#underlays} 用邻格底图垫上，不在这里处理。
     *
     * @param fine 显示网格
     * @param size 地图尺寸
     * @param tilesets 图块表
     * @param templates 已登记模板
     */
    private static void fillFineHoles(
            OfficialTerrainJoins.LatCell[][] fine,
            MapSize size,
            TheaterTilesets tilesets,
            Map<String, TmpFile> templates) {
        TheaterTilesets.ResolvedTile clear =
                tilesets.defaultClearTile()
                        .orElseThrow(() -> new IllegalStateException("剧场图块表缺少线性编号 0 的缺省空地图块"));
        TmpFile tmp = templates.get(clear.entryName());
        if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
            throw new IllegalStateException("缺省空地模板 " + clear.entryName() + " 未登记或没有可用子图块");
        }
        for (int rawY = 0; rawY < fine.length; rawY++) {
            for (int rawX = 0; rawX < fine[rawY].length; rawX++) {
                if (!IsoCoordinates.rawInRange(rawX, rawY, size)) {
                    continue;
                }
                OfficialTerrainJoins.LatCell existing = fine[rawY][rawX];
                if (existing != null && existing.entryName != null) {
                    continue;
                }
                fine[rawY][rawX] =
                        new OfficialTerrainJoins.LatCell(
                                IsoCoordinates.worldXFromRaw(rawX, rawY),
                                IsoCoordinates.worldYFromRaw(rawX, rawY),
                                clear.setIndex(),
                                clear.entryName(),
                                0,
                                0,
                                0,
                                0);
            }
        }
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
     * @param terrainPalette 地形调色盘
     * @return 半格放置
     */
    private static List<CellPlacement> writeFineLayer(
            MapSize size,
            OfficialTerrainJoins.LatCell[][] fine,
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            int[][] subTiles,
            int[][] heightLevel,
            AssetId terrainPalette) {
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
                                terrainPalette,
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
     * 把矩形网格上仍未绑定模板的格子填成缺省空地。
     *
     * <p>栅格化阶段已经按游戏约定预铺了 Clear。这里只处理模板未能登记、因而还没有 {@link CellPlacement} 的残留格，不再按邻格猜测沙地或水面。
     *
     * @param placements 单元格阵列
     * @param setIndex 节号
     * @param entryName 条目名
     * @param templates 已注册模板
     * @param tilesets 图块表
     * @param grid 全图栅格，用于保留该格原有高度
     * @param terrainPalette 地形调色盘
     */
    private static void holeFill(
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            Map<String, TmpFile> templates,
            TheaterTilesets tilesets,
            TerrainGrid grid,
            AssetId terrainPalette) {
        TheaterTilesets.ResolvedTile clear =
                tilesets.defaultClearTile()
                        .orElseThrow(() -> new IllegalStateException("剧场图块表缺少线性编号 0 的缺省空地图块"));
        TmpFile tmp = templates.get(clear.entryName());
        if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
            throw new IllegalStateException("缺省空地模板 " + clear.entryName() + " 未登记或没有可用子图块");
        }
        for (int y = 0; y < placements.length; y++) {
            for (int x = 0; x < placements[y].length; x++) {
                if (placements[y][x] != null) {
                    continue;
                }
                placements[y][x] =
                        new CellPlacement(
                                x,
                                y,
                                AssetId.of(AssetKind.TMP, clear.entryName()),
                                0,
                                0,
                                0,
                                terrainPalette,
                                grid.visual(x, y).height);
                entryName[y][x] = clear.entryName();
                setIndex[y][x] = clear.setIndex();
            }
        }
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
