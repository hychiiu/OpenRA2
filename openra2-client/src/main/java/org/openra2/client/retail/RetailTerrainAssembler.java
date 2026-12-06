package org.openra2.client.retail;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.pack.IsoMapCell;
import org.openra2.assets.pack.IsoMapPack5;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.retail.RetailMapLocator;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.retail.RetailContentProvider;
import org.openra2.mod.retail.RetailIsoCoords;
import org.openra2.mod.retail.RetailLatCell;
import org.openra2.mod.retail.RetailMapBounds;
import org.openra2.mod.retail.RetailMapSpec;
import org.openra2.mod.retail.RetailTemplateLookup;
import org.openra2.mod.retail.RetailTheaterProfile;
import org.openra2.mod.retail.RetailTheaterTileset;
import org.openra2.renderer.palette.ShadowPalette;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.renderer.terrain.IsoGridBounds;
import org.openra2.renderer.terrain.IsoMapTerrainAppearance;
import org.openra2.renderer.terrain.TerrainCliffFaceBuilder;
import org.openra2.renderer.terrain.TerrainUnderlayBuilder;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.openra2.sim.world.GridGameMap;

/** 解码地图地形包、注册剧场图集与调色盘、解析 LAT 过渡、变体选图与立面垫底，产出全图地形外观。 */
final class RetailTerrainAssembler {

    /** 禁止实例化。 */
    private RetailTerrainAssembler() {}

    /**
     * 已解码并完成精细层 LAT 与立面处理的地形装配中间状态。
     *
     * @param profile 战区配置档案，永不为 {@code null}
     * @param tilesets 已解析的战区图块集定义，永不为 {@code null}
     * @param terrainPalette 已注册的地形调色盘资产标识，永不为 {@code null}
     * @param grid 完整矩形地形视觉与阻挡栅格，永不为 {@code null}
     * @param pad 选定的合成场景嵌入窗口，永不为 {@code null}
     * @param map 构建好的仿真网格地图，永不为 {@code null}
     * @param appearance 渲染用单元格地形外观集合，永不为 {@code null}
     * @param embeddedSpec 偏移对齐到选定窗口后的合成世界规格，永不为 {@code null}
     * @param uniqueTemplates 主图层面实际引用到的唯一模板数量
     * @param waterCells 全图估算包含的水面单元格数量
     * @param loadedTemplates 已注册加载的地形模板条目名称列表，永不为 {@code null}
     * @param templates 已解析加载的 TMP 模板查找表，永不为 {@code null}
     */
    record TerrainResult(
            RetailTheaterProfile profile,
            RetailTheaterTileset tilesets,
            AssetId terrainPalette,
            ScenarioPadSelector.TerrainGrid grid,
            ScenarioPadSelector.Window pad,
            GridGameMap map,
            CellTerrainAppearance appearance,
            SyntheticWorldSpec embeddedSpec,
            int uniqueTemplates,
            int waterCells,
            List<String> loadedTemplates,
            Map<String, TmpFile> templates) {}

    /** 未落入整数矩形格的等距奇偶半格记录。 */
    private record HalfCell(
            int rawX,
            int rawY,
            float worldX,
            float worldY,
            ScenarioPadSelector.CellVisual visual) {}

    /**
     * 解码零售地图地形数据包并装配用于模拟和渲染的完整地形资源与外观结果。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @param located 已定位的零售地图资源描述，不可为 {@code null}
     * @param document 已解析的地图规格，不可为 {@code null}
     * @param spec 待嵌入零售地图的可玩合成世界规格，不可为 {@code null}
     * @param assets 用于登记调色盘与 TMP 模板的资产构建器，不可为 {@code null}
     * @param provider 零售内容提供者，不可为 {@code null}
     * @return 完成装配的地形中间与最终数据集合，永不为 {@code null}
     * @throws IOException 读取战区配置或解析图块资源时发生 I/O 错误
     */
    static TerrainResult assemble(
            RetailMixLibrary library,
            RetailMapLocator.LocatedMap located,
            RetailMapSpec document,
            SyntheticWorldSpec spec,
            MemorySceneAssets.Builder assets,
            RetailContentProvider provider)
            throws IOException {
        List<IsoMapCell> packCells = decodeIsoMapPack5(document);
        RetailTheaterProfile profile = document.theater();
        RetailTheaterTileset tilesets = loadTilesets(library, profile, provider);
        AssetId terrainPalette = registerTheaterPalettes(library, assets, profile);
        ScenarioPadSelector.TerrainGrid grid = rasterize(document, tilesets, packCells);
        ScenarioPadSelector.Window pad =
                ScenarioPadSelector.choosePad(grid, document.localSize(), spec);
        List<HalfCell> halfCells = collectHalfCells(document, tilesets, packCells);
        LinkedHashSet<String> usedTemplates = new LinkedHashSet<>();
        for (int y = 0; y < grid.height(); y++) {
            for (int x = 0; x < grid.width(); x++) {
                ScenarioPadSelector.CellVisual visual = grid.visual(x, y);
                if (visual.entryName() != null) {
                    usedTemplates.add(visual.entryName());
                }
            }
        }
        for (int i = 0; i < halfCells.size(); i++) {
            if (halfCells.get(i).visual().entryName() != null) {
                usedTemplates.add(halfCells.get(i).visual().entryName());
            }
        }
        if (usedTemplates.isEmpty()) {
            throw new IllegalStateException(located.sourceLabel() + " 的全图中没有可绑定的地形模板");
        }
        Map<String, TmpFile> templates = new HashMap<>();
        List<String> loaded =
                registerTemplates(library, assets, usedTemplates, profile, tilesets, templates);
        assets.addPalette(ShadowPalette.create());

        CellPlacement[][] placements = new CellPlacement[grid.height()][grid.width()];
        int[] terrainIds = new int[grid.width() * grid.height()];
        int waterCells = 0;
        for (int y = 0; y < grid.height(); y++) {
            for (int x = 0; x < grid.width(); x++) {
                ScenarioPadSelector.CellVisual visual = grid.visual(x, y);
                boolean blocked =
                        visual.blocked()
                                || ScenarioPadSelector.isForcedBlocked(
                                        spec, x - pad.originX(), y - pad.originY());
                if (blocked) {
                    waterCells++;
                    terrainIds[y * grid.width() + x] = GridGameMap.BLOCKED_TERRAIN_ID;
                } else {
                    terrainIds[y * grid.width() + x] = 0;
                }
                if (visual.entryName() == null) {
                    continue;
                }
                TmpFile tmp = templates.get(visual.entryName());
                if (tmp == null) {
                    continue;
                }
                int column = tmp.tilesX() <= 0 ? 0 : visual.subTile() % tmp.tilesX();
                int row = tmp.tilesX() <= 0 ? 0 : visual.subTile() / tmp.tilesX();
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
                                AssetId.of(AssetKind.TMP, visual.entryName()),
                                column,
                                row,
                                0,
                                terrainPalette,
                                visual.height());
            }
        }
        int[][] setIndex = new int[grid.height()][grid.width()];
        String[][] entryName = new String[grid.height()][grid.width()];
        int[][] subTiles = new int[grid.height()][grid.width()];
        int[][] heightLevel = new int[grid.height()][grid.width()];
        for (int y = 0; y < grid.height(); y++) {
            for (int x = 0; x < grid.width(); x++) {
                ScenarioPadSelector.CellVisual visual = grid.visual(x, y);
                setIndex[y][x] = visual.setIndex();
                entryName[y][x] = visual.entryName();
                subTiles[y][x] = visual.subTile();
                heightLevel[y][x] = visual.height();
            }
        }
        holeFill(placements, setIndex, entryName, templates, tilesets, grid, terrainPalette);
        RetailLatCell[][] fine =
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
        tilesets.applyLatAndVariants(fine, catalogOf(templates), document.size().width());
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
        IsoGridBounds bounds =
                new IsoGridBounds(
                        document.size().originX(),
                        document.size().originY(),
                        document.size().width(),
                        document.size().height());
        List<CellPlacement> joinFaces =
                TerrainCliffFaceBuilder.buildCliffFaces(
                        placements,
                        halfPlacements,
                        entryName,
                        subTiles,
                        heightLevel,
                        templates,
                        bounds,
                        terrainPalette);
        List<CellPlacement> underlays =
                TerrainUnderlayBuilder.buildUnderlays(
                        placements,
                        halfPlacements,
                        templates,
                        profile.tileSuffix(),
                        bounds,
                        terrainPalette,
                        tilesets::holeFillTemplate);
        List<CellPlacement> extras = new ArrayList<>(underlays);
        extras.addAll(halfPlacements);
        extras.addAll(joinFaces);
        AssetId mapId = AssetId.of(AssetKind.TMP, located.logicalName());
        GridGameMap map = new GridGameMap(mapId, grid.width(), grid.height(), terrainIds);
        CellTerrainAppearance appearance = new IsoMapTerrainAppearance(placements, extras, bounds);
        SyntheticWorldSpec embedded =
                ScenarioPadSelector.embedSpec(spec, mapId, grid.width(), grid.height(), pad);
        return new TerrainResult(
                profile,
                tilesets,
                terrainPalette,
                grid,
                pad,
                map,
                appearance,
                embedded,
                usedTemplates.size(),
                waterCells,
                loaded,
                templates);
    }

    /**
     * 生成给定战区对应的主地形调色盘资产标识。
     *
     * @param profile 战区配置档案，不可为 {@code null}
     * @return 地形调色盘资产标识，永不为 {@code null}
     */
    static AssetId terrainPaletteId(RetailTheaterProfile profile) {
        return AssetId.of(AssetKind.PAL, profile.paletteEntry());
    }

    /**
     * 生成给定战区对应的覆盖层与城市调色盘资产标识。
     *
     * @param profile 战区配置档案，不可为 {@code null}
     * @return 覆盖层调色盘资产标识，永不为 {@code null}
     */
    static AssetId overlayPaletteId(RetailTheaterProfile profile) {
        return AssetId.of(AssetKind.PAL, profile.overlayPaletteEntry());
    }

    /** 基于已加载 TMP 模板映射构建供 LAT 解析器查询的只读目录视图。 */
    private static RetailTemplateLookup catalogOf(Map<String, TmpFile> templates) {
        return new RetailTemplateLookup() {
            @Override
            public boolean contains(String name) {
                return templates.containsKey(name);
            }

            @Override
            public boolean hasTile(String name, int column, int row) {
                TmpFile tmp = templates.get(name);
                return tmp != null && tmp.tileAt(column, row).isPresent();
            }

            @Override
            public int tilesX(String name) {
                TmpFile tmp = templates.get(name);
                return tmp == null ? 0 : tmp.tilesX();
            }

            @Override
            public int tilesY(String name) {
                TmpFile tmp = templates.get(name);
                return tmp == null ? 0 : tmp.tilesY();
            }
        };
    }

    /** 加载并向资产构建器注册战区所需的地形、覆盖层及通用动画调色盘。 */
    private static AssetId registerTheaterPalettes(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailTheaterProfile profile) {
        AssetId terrain = terrainPaletteId(profile);
        addPaletteIfNew(library, assets, profile.paletteEntry(), terrain);
        addPaletteIfNew(library, assets, profile.overlayPaletteEntry(), overlayPaletteId(profile));
        addPaletteIfNew(library, assets, "anim.pal", MapLayerDepths.ANIM_PALETTE_ID);
        return terrain;
    }

    /** 若指定调色盘尚未作为基础调色盘注册，则从 MIX 资产库解析并注册。 */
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

    /** 按战区配置从零售 MIX 资产库加载并解析战区图块集 INI 定义。 */
    private static RetailTheaterTileset loadTilesets(
            RetailMixLibrary library,
            RetailTheaterProfile profile,
            RetailContentProvider provider) {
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
        return provider.parseTheaterTileset(profile, entry.bytes());
    }

    /** 从地图规格的 {@code [IsoMapPack5]} 载荷解码全部原始等距地形单元格记录。 */
    private static List<IsoMapCell> decodeIsoMapPack5(RetailMapSpec document) {
        RetailMapSpec.NumberedChunks iso = document.isoMapPack5();
        return IsoMapPack5.decode(iso.numbers(), iso.payloads());
    }

    /** 将等距单元格记录光栅化映射到地图全尺寸矩形地形栅格中。 */
    private static ScenarioPadSelector.TerrainGrid rasterize(
            RetailMapSpec document, RetailTheaterTileset tilesets, List<IsoMapCell> records) {
        RetailMapBounds size = document.size();
        ScenarioPadSelector.CellVisual[][] cells =
                new ScenarioPadSelector.CellVisual[size.height()][size.width()];
        ScenarioPadSelector.CellVisual clear = ScenarioPadSelector.defaultClearVisual(tilesets);
        for (int y = 0; y < size.height(); y++) {
            for (int x = 0; x < size.width(); x++) {
                cells[y][x] = clear;
            }
        }
        int filled = 0;
        for (int i = 0; i < records.size(); i++) {
            IsoMapCell record = records.get(i);
            Optional<RetailIsoCoords.CellIndex> index =
                    RetailIsoCoords.toRect(record.isoX(), record.isoY(), size);
            if (index.isEmpty()) {
                continue;
            }
            RetailIsoCoords.CellIndex cell = index.get();
            cells[cell.cellY()][cell.cellX()] = resolveVisual(tilesets, record);
            filled++;
        }
        if (filled == 0) {
            throw new IllegalStateException(document.sourceLabel() + " 的全图中没有有效地形单元格");
        }
        return new ScenarioPadSelector.TerrainGrid(size, cells);
    }

    /** 将单个 {@link IsoMapCell} 解码记录解析为单元格视觉与阻挡属性。 */
    private static ScenarioPadSelector.CellVisual resolveVisual(
            RetailTheaterTileset tilesets, IsoMapCell record) {
        if (record.tileNumber() < 0 || record.tileNumber() == 0xFFFF) {
            return ScenarioPadSelector.clearVisual(tilesets, record.height(), record.subTile());
        }
        Optional<RetailTheaterTileset.ResolvedTile> resolved =
                tilesets.resolve(record.tileNumber());
        if (resolved.isEmpty()) {
            return ScenarioPadSelector.CellVisual.missing(record.height());
        }
        RetailTheaterTileset.ResolvedTile tile = resolved.get();
        return new ScenarioPadSelector.CellVisual(
                tile.entryName(),
                tile.setIndex(),
                record.subTile(),
                tile.blocked(),
                record.height());
    }

    /** 按使用集合与战区自动平铺需求加载并注册全部 TMP 地形模板及其字母变体。 */
    private static List<String> registerTemplates(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Set<String> used,
            RetailTheaterProfile profile,
            RetailTheaterTileset tilesets,
            Map<String, TmpFile> templates) {
        LinkedHashSet<String> required = new LinkedHashSet<>(used);
        required.addAll(tilesets.requiredLatTemplates());
        required.add("clear01" + profile.tileSuffix());
        List<String> loaded = new ArrayList<>();
        for (String name : required) {
            loadTemplate(library, assets, templates, loaded, name, used.contains(name));
            for (char letter = 'a'; letter <= 'z'; letter++) {
                String variant = tilesets.letteredVariant(name, letter);
                if (!loadTemplate(library, assets, templates, loaded, variant, false)) {
                    break;
                }
            }
        }
        return List.copyOf(loaded);
    }

    /** 若指定名称的 TMP 模板尚未缓存，则从 MIX 资产库查找、解析并注册。 */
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

    /** 收集所有落在等距奇偶半格位置且具备有效模板条目的地形单元格。 */
    private static List<HalfCell> collectHalfCells(
            RetailMapSpec document, RetailTheaterTileset tilesets, List<IsoMapCell> records) {
        RetailMapBounds size = document.size();
        List<HalfCell> halves = new ArrayList<>();
        for (int i = 0; i < records.size(); i++) {
            IsoMapCell record = records.get(i);
            int rawX = RetailIsoCoords.rawX(record.isoX(), record.isoY(), size);
            int rawY = RetailIsoCoords.rawY(record.isoX(), record.isoY(), size);
            if (!RetailIsoCoords.rawInRange(rawX, rawY, size)) {
                continue;
            }
            if ((rawX & 1) == 0 && (rawY & 1) == 0) {
                continue;
            }
            ScenarioPadSelector.CellVisual visual = resolveVisual(tilesets, record);
            if (visual.entryName() == null) {
                continue;
            }
            float worldX = RetailIsoCoords.worldXFromRaw(rawX, rawY);
            float worldY = RetailIsoCoords.worldYFromRaw(rawX, rawY);
            halves.add(new HalfCell(rawX, rawY, worldX, worldY, visual));
        }
        return halves;
    }

    /** 将整数格与奇偶半格地形记录统一合并到两倍分辨率的精细层网格中。 */
    private static RetailLatCell[][] buildFineLayer(
            RetailMapBounds size,
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            int[][] subTiles,
            int[][] heightLevel,
            List<HalfCell> halves,
            Map<String, TmpFile> templates) {
        int rawWidth = RetailIsoCoords.rawWidth(size);
        int rawHeight = RetailIsoCoords.rawHeight(size);
        RetailLatCell[][] fine = new RetailLatCell[rawHeight][rawWidth];
        for (int y = 0; y < size.height(); y++) {
            for (int x = 0; x < size.width(); x++) {
                if (placements[y][x] == null) {
                    continue;
                }
                int rawX = (x - size.originX()) * 2;
                int rawY = (y - size.originY()) * 2;
                if (!RetailIsoCoords.rawInRange(rawX, rawY, size)) {
                    continue;
                }
                int column = placements[y][x].tileColumn();
                int row = placements[y][x].tileRow();
                fine[rawY][rawX] =
                        new RetailLatCell(
                                RetailIsoCoords.worldXFromRaw(rawX, rawY),
                                RetailIsoCoords.worldYFromRaw(rawX, rawY),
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
            if (half.rawX() < 0
                    || half.rawY() < 0
                    || half.rawX() >= rawWidth
                    || half.rawY() >= rawHeight
                    || fine[half.rawY()][half.rawX()] != null) {
                continue;
            }
            TmpFile tmp = templates.get(half.visual().entryName());
            int column = 0;
            int row = 0;
            if (tmp != null && tmp.tilesX() > 0) {
                column = half.visual().subTile() % tmp.tilesX();
                row = half.visual().subTile() / tmp.tilesX();
                if (tmp.tileAt(column, row).isEmpty()) {
                    column = 0;
                    row = 0;
                }
            }
            fine[half.rawY()][half.rawX()] =
                    new RetailLatCell(
                            half.worldX(),
                            half.worldY(),
                            half.visual().setIndex(),
                            half.visual().entryName(),
                            half.visual().subTile(),
                            half.visual().height(),
                            column,
                            row);
        }
        return fine;
    }

    /** 对精细层网格中未覆盖到的合法坐标位置填充默认空地单元格。 */
    private static void fillFineHoles(
            RetailLatCell[][] fine,
            RetailMapBounds size,
            RetailTheaterTileset tilesets,
            Map<String, TmpFile> templates) {
        RetailTheaterTileset.ResolvedTile clear =
                tilesets.defaultClearTile()
                        .orElseThrow(() -> new IllegalStateException("剧场图块表缺少线性编号 0 的缺省空地图块"));
        TmpFile tmp = templates.get(clear.entryName());
        if (tmp == null || tmp.tileAt(0, 0).isEmpty()) {
            throw new IllegalStateException("缺省空地模板 " + clear.entryName() + " 未登记或没有可用子图块");
        }
        for (int rawY = 0; rawY < fine.length; rawY++) {
            for (int rawX = 0; rawX < fine[rawY].length; rawX++) {
                if (!RetailIsoCoords.rawInRange(rawX, rawY, size)) {
                    continue;
                }
                RetailLatCell existing = fine[rawY][rawX];
                if (existing != null && existing.entryName() != null) {
                    continue;
                }
                fine[rawY][rawX] =
                        new RetailLatCell(
                                RetailIsoCoords.worldXFromRaw(rawX, rawY),
                                RetailIsoCoords.worldYFromRaw(rawX, rawY),
                                clear.setIndex(),
                                clear.entryName(),
                                0,
                                0,
                                0,
                                0);
            }
        }
    }

    /** 将经过 LAT 边缘过渡处理后的精细层数据写回整数格数组并收集奇偶半格摆放项。 */
    private static List<CellPlacement> writeFineLayer(
            RetailMapBounds size,
            RetailLatCell[][] fine,
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            int[][] subTiles,
            int[][] heightLevel,
            AssetId terrainPalette) {
        List<CellPlacement> halves = new ArrayList<>();
        for (int rawY = 0; rawY < fine.length; rawY++) {
            for (int rawX = 0; rawX < fine[rawY].length; rawX++) {
                RetailLatCell cell = fine[rawY][rawX];
                if (cell == null || cell.entryName() == null) {
                    continue;
                }
                CellPlacement placement =
                        new CellPlacement(
                                cell.worldX(),
                                cell.worldY(),
                                AssetId.of(AssetKind.TMP, cell.entryName()),
                                cell.column(),
                                cell.row(),
                                0,
                                terrainPalette,
                                cell.height());
                if ((rawX & 1) == 0 && (rawY & 1) == 0) {
                    int x = rawX / 2 + size.originX();
                    int y = rawY / 2 + size.originY();
                    if (y >= 0 && y < placements.length && x >= 0 && x < placements[y].length) {
                        placements[y][x] = placement;
                        setIndex[y][x] = cell.setIndex();
                        entryName[y][x] = cell.entryName();
                        subTiles[y][x] = cell.subTile();
                        heightLevel[y][x] = cell.height();
                    }
                } else {
                    halves.add(placement);
                }
            }
        }
        return halves;
    }

    /** 对整数网格中依然缺失放置项的单元格统一填补默认空地模板。 */
    private static void holeFill(
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            Map<String, TmpFile> templates,
            RetailTheaterTileset tilesets,
            ScenarioPadSelector.TerrainGrid grid,
            AssetId terrainPalette) {
        RetailTheaterTileset.ResolvedTile clear =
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
                                grid.visual(x, y).height());
                entryName[y][x] = clear.entryName();
                setIndex[y][x] = clear.setIndex();
            }
        }
    }
}
