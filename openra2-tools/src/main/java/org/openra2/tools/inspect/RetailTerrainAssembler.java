package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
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
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniParser;
import org.openra2.mod.yr.ini.IniSection;
import org.openra2.mod.yr.map.IsoCoordinates;
import org.openra2.mod.yr.map.MapDocument;
import org.openra2.mod.yr.map.MapSize;
import org.openra2.mod.yr.map.TerrainLatCell;
import org.openra2.mod.yr.map.TerrainLatResolver;
import org.openra2.mod.yr.map.TerrainTemplateCatalog;
import org.openra2.mod.yr.map.TheaterProfile;
import org.openra2.mod.yr.map.TheaterTilesets;
import org.openra2.mod.yr.map.TileVariantLattice;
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

    /** 已解码并完成精细层 LAT 与立面处理的地形装配中间状态。 */
    record TerrainResult(
            TheaterProfile profile,
            TheaterTilesets tilesets,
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

    /** 节内编号 Base64 分片键值对。 */
    static final class NumberedPayload {

        private final int[] numbers;
        private final String[] payloads;

        NumberedPayload(int[] numbers, String[] payloads) {
            this.numbers = numbers;
            this.payloads = payloads;
        }

        int[] numbers() {
            return numbers;
        }

        String[] payloads() {
            return payloads;
        }
    }

    /** 未落入整数矩形格的等距奇偶半格记录。 */
    private record HalfCell(
            int rawX,
            int rawY,
            float worldX,
            float worldY,
            ScenarioPadSelector.CellVisual visual) {}

    static TerrainResult assemble(
            RetailMixLibrary library,
            RetailMapLocator.LocatedMap located,
            MapDocument document,
            SyntheticWorldSpec spec,
            MemorySceneAssets.Builder assets)
            throws IOException {
        List<IsoMapCell> packCells = decodeIsoMapPack5(document);
        TheaterProfile profile = document.theaterProfile();
        TheaterTilesets tilesets = loadTilesets(library, profile);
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
        TerrainLatCell[][] fine =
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
        TerrainTemplateCatalog catalog = catalogOf(templates);
        TerrainLatResolver.applyLat(fine, tilesets, catalog);
        TerrainLatResolver.applyTileVariants(fine, catalog, document.size().width());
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
                        (neighborSets, neighborEntries) ->
                                TerrainLatResolver.holeFillTemplate(
                                        tilesets, neighborSets, neighborEntries));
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

    static AssetId terrainPaletteId(TheaterProfile profile) {
        return AssetId.of(AssetKind.PAL, profile.paletteEntry());
    }

    static AssetId overlayPaletteId(TheaterProfile profile) {
        return AssetId.of(AssetKind.PAL, profile.overlayPaletteEntry());
    }

    static NumberedPayload numberedKeys(IniSection section, String label) {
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

    private static TerrainTemplateCatalog catalogOf(Map<String, TmpFile> templates) {
        return new TerrainTemplateCatalog() {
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

    private static AssetId registerTheaterPalettes(
            RetailMixLibrary library, MemorySceneAssets.Builder assets, TheaterProfile profile) {
        AssetId terrain = terrainPaletteId(profile);
        addPaletteIfNew(library, assets, profile.paletteEntry(), terrain);
        addPaletteIfNew(library, assets, profile.overlayPaletteEntry(), overlayPaletteId(profile));
        addPaletteIfNew(library, assets, "anim.pal", MapLayerDepths.ANIM_PALETTE_ID);
        return terrain;
    }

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

    private static List<IsoMapCell> decodeIsoMapPack5(MapDocument document) {
        NumberedPayload iso =
                numberedKeys(document.isoMapPack5(), document.sourceLabel() + " 的 IsoMapPack5");
        return IsoMapPack5.decode(iso.numbers(), iso.payloads());
    }

    private static ScenarioPadSelector.TerrainGrid rasterize(
            MapDocument document, TheaterTilesets tilesets, List<IsoMapCell> records) {
        MapSize size = document.size();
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
        return new ScenarioPadSelector.TerrainGrid(size, cells);
    }

    private static ScenarioPadSelector.CellVisual resolveVisual(
            TheaterTilesets tilesets, IsoMapCell record) {
        if (record.tileNumber() < 0 || record.tileNumber() == 0xFFFF) {
            return ScenarioPadSelector.clearVisual(tilesets, record.height(), record.subTile());
        }
        Optional<TheaterTilesets.ResolvedTile> resolved = tilesets.resolve(record.tileNumber());
        if (resolved.isEmpty()) {
            return ScenarioPadSelector.CellVisual.missing(record.height());
        }
        TheaterTilesets.ResolvedTile tile = resolved.get();
        return new ScenarioPadSelector.CellVisual(
                tile.entryName(),
                tile.setIndex(),
                record.subTile(),
                tile.blocked(),
                record.height());
    }

    private static List<String> registerTemplates(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Set<String> used,
            TheaterProfile profile,
            TheaterTilesets tilesets,
            Map<String, TmpFile> templates) {
        LinkedHashSet<String> required = new LinkedHashSet<>(used);
        required.addAll(TerrainLatResolver.requiredTemplates(tilesets));
        required.add("clear01" + profile.tileSuffix());
        List<String> loaded = new ArrayList<>();
        for (String name : required) {
            loadTemplate(library, assets, templates, loaded, name, used.contains(name));
            for (char letter = 'a'; letter <= 'z'; letter++) {
                String variant = TileVariantLattice.lettered(name, letter);
                if (!loadTemplate(library, assets, templates, loaded, variant, false)) {
                    break;
                }
            }
        }
        return List.copyOf(loaded);
    }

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

    private static List<HalfCell> collectHalfCells(
            MapDocument document, TheaterTilesets tilesets, List<IsoMapCell> records) {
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
            ScenarioPadSelector.CellVisual visual = resolveVisual(tilesets, record);
            if (visual.entryName() == null) {
                continue;
            }
            float worldX = IsoCoordinates.worldXFromRaw(rawX, rawY);
            float worldY = IsoCoordinates.worldYFromRaw(rawX, rawY);
            halves.add(new HalfCell(rawX, rawY, worldX, worldY, visual));
        }
        return halves;
    }

    private static TerrainLatCell[][] buildFineLayer(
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
        TerrainLatCell[][] fine = new TerrainLatCell[rawHeight][rawWidth];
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
                        new TerrainLatCell(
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
                    new TerrainLatCell(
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

    private static void fillFineHoles(
            TerrainLatCell[][] fine,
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
                TerrainLatCell existing = fine[rawY][rawX];
                if (existing != null && existing.entryName() != null) {
                    continue;
                }
                fine[rawY][rawX] =
                        new TerrainLatCell(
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

    private static List<CellPlacement> writeFineLayer(
            MapSize size,
            TerrainLatCell[][] fine,
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            int[][] subTiles,
            int[][] heightLevel,
            AssetId terrainPalette) {
        List<CellPlacement> halves = new ArrayList<>();
        for (int rawY = 0; rawY < fine.length; rawY++) {
            for (int rawX = 0; rawX < fine[rawY].length; rawX++) {
                TerrainLatCell cell = fine[rawY][rawX];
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

    private static void holeFill(
            CellPlacement[][] placements,
            int[][] setIndex,
            String[][] entryName,
            Map<String, TmpFile> templates,
            TheaterTilesets tilesets,
            ScenarioPadSelector.TerrainGrid grid,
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
                                grid.visual(x, y).height());
                entryName[y][x] = clear.entryName();
                setIndex[y][x] = clear.setIndex();
            }
        }
    }
}
