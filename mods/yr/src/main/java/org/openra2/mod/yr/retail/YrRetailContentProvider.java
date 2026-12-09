package org.openra2.mod.yr.retail;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.Rules;
import org.openra2.mod.retail.RetailAudioCatalog;
import org.openra2.mod.retail.RetailContentProvider;
import org.openra2.mod.retail.RetailContentProviders;
import org.openra2.mod.retail.RetailIsoCoords;
import org.openra2.mod.retail.RetailLatCell;
import org.openra2.mod.retail.RetailMapBounds;
import org.openra2.mod.retail.RetailMapSpec;
import org.openra2.mod.retail.RetailRuleBundle;
import org.openra2.mod.retail.RetailTemplateLookup;
import org.openra2.mod.retail.RetailTheaterProfile;
import org.openra2.mod.retail.RetailTheaterTileset;
import org.openra2.mod.yr.ini.ArtEntry;
import org.openra2.mod.yr.ini.CompositeIniSource;
import org.openra2.mod.yr.ini.DamageFireRules;
import org.openra2.mod.yr.ini.HouseColorRules;
import org.openra2.mod.yr.ini.ImportedIniContent;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniParser;
import org.openra2.mod.yr.ini.IniSection;
import org.openra2.mod.yr.ini.OverlayVisualRules;
import org.openra2.mod.yr.ini.RuleUnitConversions;
import org.openra2.mod.yr.ini.SoundIniCatalog;
import org.openra2.mod.yr.ini.StandardIniRulesImporter;
import org.openra2.mod.yr.ini.StructureVisualRules;
import org.openra2.mod.yr.ini.TheaterSpriteNames;
import org.openra2.mod.yr.ini.UnitVisualRules;
import org.openra2.mod.yr.map.IsoCoordinates;
import org.openra2.mod.yr.map.MapDocument;
import org.openra2.mod.yr.map.MapDocumentReader;
import org.openra2.mod.yr.map.MapLightingSpec;
import org.openra2.mod.yr.map.MapSize;
import org.openra2.mod.yr.map.TerrainLatCell;
import org.openra2.mod.yr.map.TerrainLatResolver;
import org.openra2.mod.yr.map.TerrainTemplateCatalog;
import org.openra2.mod.yr.map.TheaterProfile;
import org.openra2.mod.yr.map.TheaterTilesets;
import org.openra2.mod.yr.map.TileVariantLattice;

/**
 * 尤里的复仇与红色警戒 2 内容包的 {@link RetailContentProvider} SPI 默认实现。
 *
 * <p>通过 {@link java.util.ServiceLoader} 注册于 {@code META-INF/services}，统一承载全部原版 INI
 * 语法解析、战区图块表推导与规则映射。
 */
public final class YrRetailContentProvider implements RetailContentProvider {

    /** 通过无参构造方法供 {@link java.util.ServiceLoader} 实例化。 */
    public YrRetailContentProvider() {}

    @Override
    public String modId() {
        return RetailContentProviders.DEFAULT_MOD_ID;
    }

    @Override
    public RetailRuleBundle loadRules(Map<String, AssetBytes> documents) {
        Objects.requireNonNull(documents, "documents");
        if (documents.isEmpty()) {
            throw new IllegalArgumentException("规则文档集合不能为空");
        }
        IniBundleParts parts = parseIniParts(documents, true);
        return new YrRetailRuleBundle(
                parts.imported,
                parts.rulesDoc,
                parts.artDoc,
                parts.soundDoc,
                parts.evaDoc,
                parts.loaded,
                parts.skipped);
    }

    @Override
    public RetailRuleBundle loadVisualRules(Map<String, AssetBytes> documents) {
        Objects.requireNonNull(documents, "documents");
        IniBundleParts parts = parseIniParts(documents, false);
        return new YrRetailRuleBundle(
                parts.imported,
                parts.rulesDoc,
                parts.artDoc,
                parts.soundDoc,
                parts.evaDoc,
                parts.loaded,
                parts.skipped);
    }

    @Override
    public RetailMapSpec parseMap(String logicalName, String sourceLabel, AssetBytes body) {
        Objects.requireNonNull(logicalName, "logicalName");
        Objects.requireNonNull(sourceLabel, "sourceLabel");
        Objects.requireNonNull(body, "body");
        MapDocument doc = MapDocumentReader.parse(logicalName, sourceLabel, body);
        String displayName =
                doc.section("Basic")
                        .flatMap(sec -> sec.get("Name"))
                        .map(String::strip)
                        .filter(name -> !name.isEmpty())
                        .orElse(doc.logicalName());
        RetailTheaterProfile theater = toRetailProfile(doc.theaterProfile());
        RetailMapBounds size = toBounds(doc.size());
        RetailMapBounds localSize = toBounds(doc.localSize());
        RetailMapSpec.NumberedChunks isoMapPack5 =
                extractNumberedChunks(doc.isoMapPack5(), sourceLabel + " 的 IsoMapPack5");
        Optional<RetailMapSpec.NumberedChunks> overlayPack =
                doc.section("OverlayPack")
                        .map(sec -> extractNumberedChunks(sec, sourceLabel + " 的 OverlayPack"));
        Optional<RetailMapSpec.NumberedChunks> overlayDataPack =
                doc.section("OverlayDataPack")
                        .map(sec -> extractNumberedChunks(sec, sourceLabel + " 的 OverlayDataPack"));
        Optional<IniSection> terrainSection = doc.section("Terrain");
        boolean hasTerrainEntries =
                terrainSection.isPresent() && !terrainSection.get().keyNames().isEmpty();
        List<RetailMapSpec.TerrainObjectPlacement> terrainObjects =
                extractTerrainObjects(terrainSection);
        List<RetailMapSpec.StructurePlacement> structures =
                extractStructures(doc.section("Structures"));
        List<RetailMapSpec.UnitPlacement> units = extractUnits(doc.section("Units"), false);
        List<RetailMapSpec.UnitPlacement> aircraft = extractUnits(doc.section("Aircraft"), true);
        List<RetailMapSpec.Waypoint> waypoints = extractWaypoints(doc.section("Waypoints"));
        MapLightingSpec lightSpec =
                MapLightingSpec.fromSections(doc.section("Lighting"), Optional.empty());
        RetailMapSpec.LightingOverrides lighting =
                new RetailMapSpec.LightingOverrides(
                        lightSpec.ambient(),
                        lightSpec.ground(),
                        lightSpec.level(),
                        lightSpec.red(),
                        lightSpec.green(),
                        lightSpec.blue());
        return new RetailMapSpec(
                doc.logicalName(),
                doc.sourceLabel(),
                displayName,
                theater,
                size,
                localSize,
                isoMapPack5,
                overlayPack,
                overlayDataPack,
                hasTerrainEntries,
                terrainObjects,
                structures,
                units,
                aircraft,
                waypoints,
                lighting);
    }

    @Override
    public RetailTheaterTileset parseTheaterTileset(
            RetailTheaterProfile profile, AssetBytes iniBytes) {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(iniBytes, "iniBytes");
        TheaterProfile yrProfile = TheaterProfile.require(profile.theater());
        String text = CompositeIniSource.latin1Text(iniBytes.toByteArray());
        IniDocument document;
        try {
            document = IniParser.parse(new StringReader(text));
        } catch (IOException ex) {
            throw new IllegalArgumentException("无法解析战区图块表 INI: " + profile.iniEntry(), ex);
        }
        return new YrRetailTheaterTileset(TheaterTilesets.parse(yrProfile, document));
    }

    /** 把规则、艺术与音频/EVA 文档字节解包、分类并合并。 */
    private static IniBundleParts parseIniParts(
            Map<String, AssetBytes> documents, boolean importFullRules) {
        LinkedHashMap<String, String> textDocs = new LinkedHashMap<>();
        LinkedHashMap<String, String> ruleAndArtDocs = new LinkedHashMap<>();
        for (Map.Entry<String, AssetBytes> entry : documents.entrySet()) {
            String key = Objects.requireNonNull(entry.getKey(), "document name");
            AssetBytes value = Objects.requireNonNull(entry.getValue(), "document bytes");
            if (key.isBlank()) {
                throw new IllegalArgumentException("文档名称不能为空白");
            }
            String text = CompositeIniSource.latin1Text(value.toByteArray());
            textDocs.put(key, text);
            String folded = key.toLowerCase(Locale.ROOT);
            if (!isSoundIni(folded) && !isEvaIni(folded)) {
                ruleAndArtDocs.put(key, text);
            }
        }
        ImportedIniContent imported = null;
        if (importFullRules) {
            LinkedHashMap<String, String> importSource =
                    ruleAndArtDocs.isEmpty() ? textDocs : ruleAndArtDocs;
            try {
                imported =
                        new StandardIniRulesImporter()
                                .importAll(new CompositeIniSource(importSource));
            } catch (IOException ex) {
                throw new IllegalArgumentException("导入规则 INI 失败", ex);
            }
        }
        IniDocument rulesDoc = null;
        IniDocument artDoc = null;
        IniDocument baseSoundDoc = null;
        IniDocument mdSoundDoc = null;
        IniDocument baseEvaDoc = null;
        IniDocument mdEvaDoc = null;
        List<String> loaded = new ArrayList<>();
        List<String> audioLoaded = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (Map.Entry<String, String> entry : textDocs.entrySet()) {
            String name = entry.getKey();
            String folded = name.toLowerCase(Locale.ROOT);
            if (folded.equals("ra2md.ini")) {
                skipped.add(name);
                continue;
            }
            IniDocument parsed;
            try {
                parsed = IniParser.parse(new StringReader(entry.getValue()));
            } catch (IOException ex) {
                throw new IllegalArgumentException("读取 INI 文档失败: " + name, ex);
            }
            if (isSoundIni(folded)) {
                if (folded.equals("soundmd.ini")) {
                    mdSoundDoc = mdSoundDoc == null ? parsed : mdSoundDoc.merge(parsed);
                } else {
                    baseSoundDoc = baseSoundDoc == null ? parsed : baseSoundDoc.merge(parsed);
                }
                audioLoaded.add(name);
            } else if (isEvaIni(folded)) {
                if (folded.equals("evamd.ini")) {
                    mdEvaDoc = mdEvaDoc == null ? parsed : mdEvaDoc.merge(parsed);
                } else {
                    baseEvaDoc = baseEvaDoc == null ? parsed : baseEvaDoc.merge(parsed);
                }
                audioLoaded.add(name);
            } else if (folded.contains("art") && !folded.contains("rules")) {
                artDoc = artDoc == null ? parsed : artDoc.merge(parsed);
                loaded.add(name);
            } else if (folded.contains("rules") && !folded.contains("art")) {
                rulesDoc = rulesDoc == null ? parsed : rulesDoc.merge(parsed);
                loaded.add(name);
            } else if (textDocs.size() == 1) {
                rulesDoc = rulesDoc == null ? parsed : rulesDoc.merge(parsed);
                artDoc = artDoc == null ? parsed : artDoc.merge(parsed);
                loaded.add(name);
            } else if (parsed.hasSection("BuildingTypes")
                    || parsed.hasSection("InfantryTypes")
                    || parsed.hasSection("VehicleTypes")) {
                rulesDoc = rulesDoc == null ? parsed : rulesDoc.merge(parsed);
                loaded.add(name);
            } else {
                skipped.add(name);
            }
        }
        IniDocument soundDoc = mergeOptional(baseSoundDoc, mdSoundDoc);
        IniDocument evaDoc = mergeOptional(baseEvaDoc, mdEvaDoc);
        if (artDoc == null && rulesDoc != null && ruleAndArtDocs.size() == 1) {
            artDoc = rulesDoc;
        }
        if (imported != null) {
            List<String> combinedLoaded = new ArrayList<>(imported.loadedDocuments());
            combinedLoaded.addAll(audioLoaded);
            loaded = List.copyOf(combinedLoaded);
            skipped = imported.skippedDocuments();
        } else {
            loaded.addAll(audioLoaded);
        }
        return new IniBundleParts(imported, rulesDoc, artDoc, soundDoc, evaDoc, loaded, skipped);
    }

    private static boolean isSoundIni(String foldedName) {
        return foldedName.equals("sound.ini") || foldedName.equals("soundmd.ini");
    }

    private static boolean isEvaIni(String foldedName) {
        return foldedName.equals("eva.ini") || foldedName.equals("evamd.ini");
    }

    private static IniDocument mergeOptional(IniDocument base, IniDocument override) {
        if (base == null) {
            return override;
        }
        return override == null ? base : base.merge(override);
    }

    /** 转换战区描述。 */
    private static RetailTheaterProfile toRetailProfile(TheaterProfile profile) {
        return new RetailTheaterProfile(
                profile.theater(),
                profile.iniEntry(),
                profile.isoMix(),
                profile.paletteEntry(),
                profile.overlayPaletteEntry(),
                profile.tileSuffix(),
                profile.iniCandidates(),
                profile.newTheaterChar());
    }

    /** 转换矩形边界。 */
    private static RetailMapBounds toBounds(MapSize size) {
        return new RetailMapBounds(size.originX(), size.originY(), size.width(), size.height());
    }

    /** 提取节内的十进制编号 Base64 分片载荷，非数字键跳过。 */
    private static RetailMapSpec.NumberedChunks extractNumberedChunks(
            IniSection section, String label) {
        List<String> names = section.keyNames();
        int[] numbers = new int[names.size()];
        String[] payloads = new String[names.size()];
        int count = 0;
        for (int i = 0; i < names.size(); i++) {
            String key = names.get(i);
            int number;
            try {
                number = Integer.parseInt(key);
            } catch (NumberFormatException ex) {
                continue;
            }
            String payload = section.get(key).orElse("").strip();
            if (payload.isEmpty()) {
                throw new IllegalArgumentException(label + " 键 " + key + " 为空");
            }
            numbers[count] = number;
            payloads[count] = payload;
            count++;
        }
        if (count == 0) {
            throw new IllegalStateException(label + " 没有编号键");
        }
        if (count != numbers.length) {
            int[] trimmedNums = new int[count];
            String[] trimmedPayloads = new String[count];
            System.arraycopy(numbers, 0, trimmedNums, 0, count);
            System.arraycopy(payloads, 0, trimmedPayloads, 0, count);
            numbers = trimmedNums;
            payloads = trimmedPayloads;
        }
        return new RetailMapSpec.NumberedChunks(numbers, payloads);
    }

    /** 提取地图 {@code [Terrain]} 节中的地形物件。 */
    private static List<RetailMapSpec.TerrainObjectPlacement> extractTerrainObjects(
            Optional<IniSection> section) {
        if (section.isEmpty()) {
            return List.of();
        }
        List<RetailMapSpec.TerrainObjectPlacement> result = new ArrayList<>();
        List<String> keys = section.get().keyNames();
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            int packed;
            try {
                packed = Integer.parseInt(key);
            } catch (NumberFormatException ex) {
                continue;
            }
            if (packed < 0) {
                continue;
            }
            String typeName = section.get().get(key).orElse("").strip();
            if (typeName.isEmpty()) {
                continue;
            }
            result.add(
                    new RetailMapSpec.TerrainObjectPlacement(
                            IsoCoordinates.packedIsoX(packed),
                            IsoCoordinates.packedIsoY(packed),
                            typeName));
        }
        return List.copyOf(result);
    }

    /** 提取地图 {@code [Structures]} 节中的预放建筑。 */
    private static List<RetailMapSpec.StructurePlacement> extractStructures(
            Optional<IniSection> section) {
        if (section.isEmpty()) {
            return List.of();
        }
        List<RetailMapSpec.StructurePlacement> result = new ArrayList<>();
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
            if (typeName.isEmpty()) {
                continue;
            }
            int health = StructureVisualRules.parseStructureHealth(fields);
            int isoX;
            int isoY;
            try {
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
            result.add(new RetailMapSpec.StructurePlacement(owner, typeName, health, isoX, isoY));
        }
        return List.copyOf(result);
    }

    /** 提取地图 {@code [Units]} 或 {@code [Aircraft]} 节中的预放单位。 */
    private static List<RetailMapSpec.UnitPlacement> extractUnits(
            Optional<IniSection> section, boolean aircraft) {
        if (section.isEmpty()) {
            return List.of();
        }
        List<RetailMapSpec.UnitPlacement> result = new ArrayList<>();
        List<String> keys = section.get().keyNames();
        for (int i = 0; i < keys.size(); i++) {
            String raw = section.get().get(keys.get(i)).orElse("").strip();
            if (raw.isEmpty()) {
                continue;
            }
            String[] fields = raw.split(",", -1);
            if (!aircraft && fields.length <= 11) {
                continue;
            }
            if (fields.length < 6) {
                continue;
            }
            String owner = fields[0].strip();
            String typeName = fields[1].strip();
            if (typeName.isEmpty()) {
                continue;
            }
            int health = StructureVisualRules.parseStructureHealth(fields);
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
            boolean onBridge = false;
            if (aircraft) {
                if (fields.length >= 4) {
                    onBridge = "1".equals(fields[fields.length - 4].strip());
                }
            } else {
                onBridge = "1".equals(fields[10].strip());
            }
            result.add(
                    new RetailMapSpec.UnitPlacement(
                            owner, typeName, health, isoX, isoY, direction, onBridge));
        }
        return List.copyOf(result);
    }

    /** 提取地图 {@code [Waypoints]} 节中的路径点与出生点。 */
    private static List<RetailMapSpec.Waypoint> extractWaypoints(Optional<IniSection> section) {
        if (section.isEmpty()) {
            return List.of();
        }
        List<RetailMapSpec.Waypoint> result = new ArrayList<>();
        List<String> keys = section.get().keyNames();
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            String value = section.get().get(key).orElse("").strip();
            if (value.isEmpty()) {
                continue;
            }
            try {
                int index = Integer.parseInt(key.strip());
                int packed = Integer.parseInt(value);
                if (packed < 0) {
                    continue;
                }
                result.add(
                        new RetailMapSpec.Waypoint(
                                index,
                                RetailIsoCoords.packedIsoX(packed),
                                RetailIsoCoords.packedIsoY(packed)));
            } catch (NumberFormatException ignored) {
                // 跳过非数字键或非数字位置编码的路径点项。
            }
        }
        return List.copyOf(result);
    }

    /** 判断文本是否为可带负号的十进制整数。 */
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

    /** 解析中间容器。 */
    private record IniBundleParts(
            ImportedIniContent imported,
            IniDocument rulesDoc,
            IniDocument artDoc,
            IniDocument soundDoc,
            IniDocument evaDoc,
            List<String> loaded,
            List<String> skipped) {}

    /** {@link TheaterTilesets} 的 SPI 适配器。 */
    private static final class YrRetailTheaterTileset implements RetailTheaterTileset {

        private final TheaterTilesets tilesets;

        private YrRetailTheaterTileset(TheaterTilesets tilesets) {
            this.tilesets = tilesets;
        }

        @Override
        public Optional<ResolvedTile> defaultClearTile() {
            return tilesets.defaultClearTile().map(YrRetailTheaterTileset::convertTile);
        }

        @Override
        public Optional<ResolvedTile> resolve(int tileNumber) {
            return tilesets.resolve(tileNumber).map(YrRetailTheaterTileset::convertTile);
        }

        @Override
        public Set<String> requiredLatTemplates() {
            return TerrainLatResolver.requiredTemplates(tilesets);
        }

        @Override
        public String letteredVariant(String baseName, char letter) {
            return TileVariantLattice.lettered(baseName, letter);
        }

        @Override
        public void applyLatAndVariants(
                RetailLatCell[][] fine, RetailTemplateLookup catalog, int mapWidth) {
            Objects.requireNonNull(fine, "fine");
            Objects.requireNonNull(catalog, "catalog");
            int height = fine.length;
            int width = height == 0 ? 0 : fine[0].length;
            TerrainLatCell[][] yrFine = new TerrainLatCell[height][width];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    RetailLatCell src = fine[y][x];
                    if (src != null) {
                        yrFine[y][x] =
                                new TerrainLatCell(
                                        src.worldX(),
                                        src.worldY(),
                                        src.setIndex(),
                                        src.entryName(),
                                        src.subTile(),
                                        src.height(),
                                        src.column(),
                                        src.row());
                    }
                }
            }
            TerrainTemplateCatalog yrCatalog =
                    new TerrainTemplateCatalog() {
                        @Override
                        public boolean contains(String entryName) {
                            return catalog.contains(entryName);
                        }

                        @Override
                        public boolean hasTile(String entryName, int column, int row) {
                            return catalog.hasTile(entryName, column, row);
                        }

                        @Override
                        public int tilesX(String entryName) {
                            return catalog.tilesX(entryName);
                        }

                        @Override
                        public int tilesY(String entryName) {
                            return catalog.tilesY(entryName);
                        }
                    };
            TerrainLatResolver.applyLat(yrFine, tilesets, yrCatalog);
            TerrainLatResolver.applyTileVariants(yrFine, yrCatalog, mapWidth);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    TerrainLatCell updated = yrFine[y][x];
                    RetailLatCell dst = fine[y][x];
                    if (dst != null && updated != null) {
                        dst.setSetIndex(updated.setIndex());
                        dst.setEntryName(updated.entryName());
                        dst.setSubTile(updated.subTile());
                        dst.setHeight(updated.height());
                        dst.setColumn(updated.column());
                        dst.setRow(updated.row());
                    }
                }
            }
        }

        @Override
        public Optional<String> holeFillTemplate(int[] neighborSets, String[] neighborEntries) {
            return TerrainLatResolver.holeFillTemplate(tilesets, neighborSets, neighborEntries);
        }

        private static ResolvedTile convertTile(TheaterTilesets.ResolvedTile tile) {
            return new ResolvedTile(tile.entryName(), tile.setIndex(), tile.blocked());
        }
    }

    /** {@link ImportedIniContent} 与底层 {@link IniDocument} 的 SPI 适配器。 */
    private static final class YrRetailRuleBundle implements RetailRuleBundle {

        private final ImportedIniContent imported;
        private final IniDocument rules;
        private final IniDocument art;
        private final List<String> loadedDocuments;
        private final List<String> skippedDocuments;
        private final Map<Integer, String> overlayNames;
        private final Map<Integer, String> cameoFileNames;
        private final RetailAudioCatalog audioCatalog;
        private final int conditionYellow;
        private final int conditionRed;

        private YrRetailRuleBundle(
                ImportedIniContent imported,
                IniDocument rules,
                IniDocument art,
                IniDocument soundDoc,
                IniDocument evaDoc,
                List<String> loadedDocuments,
                List<String> skippedDocuments) {
            this.imported = imported;
            this.rules = rules;
            this.art = art;
            this.loadedDocuments = List.copyOf(loadedDocuments);
            this.skippedDocuments = List.copyOf(skippedDocuments);
            this.overlayNames = OverlayVisualRules.overlayTypeNames(rules);
            this.audioCatalog =
                    SoundIniCatalog.build(
                            soundDoc, evaDoc, rules, imported == null ? null : imported.rules());
            this.conditionYellow =
                    StructureVisualRules.conditionThreshold(
                            rules,
                            "ConditionYellow",
                            StructureVisualRules.DEFAULT_CONDITION_YELLOW);
            this.conditionRed =
                    StructureVisualRules.conditionThreshold(
                            rules, "ConditionRed", StructureVisualRules.DEFAULT_CONDITION_RED);
            if (imported == null) {
                this.cameoFileNames = Map.of();
            } else {
                LinkedHashMap<Integer, String> cameos = new LinkedHashMap<>();
                for (ArtEntry entry : imported.art().entries()) {
                    if (entry.cameoFileName().isEmpty()) {
                        continue;
                    }
                    OptionalInt typeId = imported.rules().typeIdOf(entry.logicalId());
                    if (typeId.isPresent()) {
                        cameos.put(typeId.getAsInt(), entry.cameoFileName());
                    }
                }
                this.cameoFileNames = Map.copyOf(cameos);
            }
        }

        @Override
        public Optional<Rules> rules() {
            return imported == null ? Optional.empty() : Optional.of(imported.rules());
        }

        @Override
        public List<String> loadedDocuments() {
            return loadedDocuments;
        }

        @Override
        public List<String> skippedDocuments() {
            return skippedDocuments;
        }

        @Override
        public OptionalInt unitTypeId(String logicalId) {
            Objects.requireNonNull(logicalId, "logicalId");
            if (imported == null) {
                return OptionalInt.empty();
            }
            return imported.rules().typeIdOf(logicalId);
        }

        @Override
        public Optional<String> unitLogicalId(int typeId) {
            if (imported == null || !imported.rules().hasUnit(typeId)) {
                return Optional.empty();
            }
            return Optional.of(imported.rules().unit(typeId).logicalId());
        }

        @Override
        public Map<Integer, String> cameoFileNamesByType() {
            return cameoFileNames;
        }

        @Override
        public RetailAudioCatalog audioCatalog() {
            return audioCatalog;
        }

        @Override
        public Optional<String> artImageName(String logicalId) {
            Objects.requireNonNull(logicalId, "logicalId");
            if (imported == null) {
                return Optional.empty();
            }
            return imported.art().get(logicalId).map(ArtEntry::image);
        }

        @Override
        public Lighting resolveLighting(RetailMapSpec map) {
            Objects.requireNonNull(map, "map");
            Optional<IniSection> audiovisual =
                    rules == null ? Optional.empty() : rules.section("AudioVisual");
            MapLightingSpec audioSpec = MapLightingSpec.fromSections(Optional.empty(), audiovisual);
            RetailMapSpec.LightingOverrides ov = map.lighting();
            return new Lighting(
                    ov.ambient(),
                    ov.ground(),
                    ov.level(),
                    ov.red(),
                    ov.green(),
                    ov.blue(),
                    audioSpec.extraUnitLight(),
                    audioSpec.extraAircraftLight());
        }

        @Override
        public boolean isRemappable(String typeName, String imageName) {
            return HouseColorRules.isRemappable(art, typeName, imageName);
        }

        @Override
        public HsvColor houseColor(String ownerName) {
            HouseColorRules.HsvColor color = HouseColorRules.houseColor(rules, ownerName);
            return new HsvColor(color.hue(), color.saturation(), color.value());
        }

        @Override
        public Optional<String> overlayTypeName(int overlayId) {
            return Optional.ofNullable(overlayNames.get(overlayId));
        }

        @Override
        public boolean isTiberiumOverlay(int overlayId, String typeName) {
            return OverlayVisualRules.isTiberiumOverlay(overlayId, typeName, rules);
        }

        @Override
        public String tiberiumPoolImage(
                int overlayId, String typeName, int isoX, int isoY, int rampType) {
            return OverlayVisualRules.tiberiumPoolImage(
                    overlayId, typeName, rules, isoX, isoY, rampType);
        }

        @Override
        public String tiberiumStoredImage(int overlayId, String typeName) {
            return OverlayVisualRules.tiberiumStoredImage(overlayId, typeName, rules);
        }

        @Override
        public boolean isOverlayRubble(String typeName) {
            return OverlayVisualRules.hasFlag(rules, typeName, "IsRubble");
        }

        @Override
        public boolean isHighBridge(String typeName) {
            return OverlayVisualRules.isHighBridge(typeName);
        }

        @Override
        public int highBridgeFrame(int rawFrame, int isoX, int isoY) {
            return OverlayVisualRules.highBridgeFrame(rawFrame, isoX, isoY);
        }

        @Override
        public boolean isLowWoodenBridge(String typeName) {
            return OverlayVisualRules.isLowWoodenBridge(typeName);
        }

        @Override
        public boolean isWallOverlay(String typeName) {
            return OverlayVisualRules.hasFlag(rules, typeName, "Wall");
        }

        @Override
        public boolean isGateOverlay(String typeName) {
            return OverlayVisualRules.hasFlag(rules, typeName, "Gate");
        }

        @Override
        public boolean isRoadLandOverlay(String typeName) {
            return OverlayVisualRules.isRoadLand(rules, typeName);
        }

        @Override
        public boolean spawnsTiberium(String typeName) {
            return OverlayVisualRules.isSpawnsTiberium(rules, typeName);
        }

        @Override
        public boolean isInvisibleInGame(String typeName) {
            return OverlayVisualRules.hasFlag(rules, typeName, "InvisibleInGame");
        }

        @Override
        public List<String> objectSpriteCandidates(String typeName, RetailTheaterProfile profile) {
            Objects.requireNonNull(typeName, "typeName");
            Objects.requireNonNull(profile, "profile");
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
            boolean newTheater = TheaterSpriteNames.appliesNewTheater(artName);
            return TheaterSpriteNames.objectCandidates(
                    image, newTheater, profile.newTheaterChar(), profile.tileSuffix());
        }

        @Override
        public String shpFileName(String imageName) {
            return TheaterSpriteNames.shpFileName(imageName);
        }

        @Override
        public String unitImageName(String typeName) {
            Objects.requireNonNull(typeName, "typeName");
            return UnitVisualRules.unitImageName(typeName, rules, art);
        }

        @Override
        public boolean unitIsVoxel(String typeName, String imageName) {
            return UnitVisualRules.unitIsVoxel(typeName, imageName, art);
        }

        @Override
        public int voxelShadowSection(String typeName, String imageName) {
            return UnitVisualRules.voxelShadowSection(art, typeName, imageName);
        }

        @Override
        public int shpVehicleFrame(
                String typeName, String imageName, int direction, int frameCount) {
            return UnitVisualRules.shpVehicleFrame(
                    UnitVisualRules.artSection(art, typeName, imageName), direction, frameCount);
        }

        @Override
        public boolean isStructureDamaged(String typeName, int health) {
            boolean occupied = OverlayVisualRules.hasFlag(rules, typeName, "CanBeOccupied");
            int techLevel = StructureVisualRules.rulesInt(rules, typeName, "TechLevel", 0);
            return StructureVisualRules.isStructureDamaged(
                    health, conditionYellow, conditionRed, occupied, techLevel);
        }

        @Override
        public boolean isStructureRubble(int health, int bodyFrames) {
            return StructureVisualRules.isRubbleSprite(health, bodyFrames);
        }

        @Override
        public List<String> structureImages(String typeName, boolean damaged, boolean rubble) {
            Objects.requireNonNull(typeName, "typeName");
            return StructureVisualRules.structureImages(typeName, rules, art, damaged, rubble);
        }

        @Override
        public Optional<String> structureBibShape(String typeName) {
            Objects.requireNonNull(typeName, "typeName");
            return StructureVisualRules.structureBibShape(typeName, rules, art);
        }

        @Override
        public int structureBodyFrame(int frameCount, boolean damaged) {
            return StructureVisualRules.structureBodyFrame(frameCount, damaged);
        }

        @Override
        public int structureRubbleFrame(int frameCount) {
            return StructureVisualRules.structureRubbleFrame(frameCount);
        }

        @Override
        public int structureAnimLoopFrame(String animName, int frameCount) {
            Optional<IniSection> animArt =
                    art == null || animName == null ? Optional.empty() : art.section(animName);
            return DamageFireRules.loopFrame(animArt.orElse(null), frameCount);
        }

        @Override
        public int structureAnimZAdjust(String typeName, String animName) {
            return StructureVisualRules.structureAnimZAdjust(art, typeName, animName);
        }

        @Override
        public boolean isStructureOnFire(String typeName, int health, int bodyFrames) {
            boolean occupied = OverlayVisualRules.hasFlag(rules, typeName, "CanBeOccupied");
            return DamageFireRules.isOnFire(
                    health,
                    StructureVisualRules.skipsDamageFires(health, bodyFrames),
                    occupied,
                    conditionYellow,
                    conditionRed);
        }

        @Override
        public List<DamageFireSpec> damageFires(String typeName, String imageName) {
            Optional<IniSection> section = UnitVisualRules.artSection(art, typeName, imageName);
            if (section.isEmpty()) {
                return List.of();
            }
            List<DamageFireRules.Offset> offsets = DamageFireRules.offsets(section.get());
            if (offsets.isEmpty()) {
                return List.of();
            }
            List<String> fireTypes = DamageFireRules.fireTypeNames(rules);
            List<DamageFireSpec> specs = new ArrayList<>(offsets.size());
            for (int i = 0; i < offsets.size(); i++) {
                DamageFireRules.Offset offset = offsets.get(i);
                String fireName = DamageFireRules.fireTypeAt(fireTypes, 0, i);
                int drawOffsetY = 0;
                boolean altPalette = false;
                if (art != null) {
                    Optional<IniSection> fireArt = art.section(fireName);
                    if (fireArt.isPresent()) {
                        drawOffsetY = fireArt.get().getInt("YDrawOffset", 0);
                        altPalette = !fireArt.get().get("AltPalette").orElse("").isBlank();
                    }
                }
                specs.add(
                        new DamageFireSpec(
                                fireName, offset.artX(), offset.artY(), drawOffsetY, altPalette));
            }
            return List.copyOf(specs);
        }

        @Override
        public int damageFireLoopFrame(String fireName, int frameCount) {
            Optional<IniSection> fireArt =
                    art == null || fireName == null ? Optional.empty() : art.section(fireName);
            return DamageFireRules.loopFrame(fireArt.orElse(null), frameCount);
        }

        @Override
        public Optional<LightSourceSpec> lightSourceSpec(String typeName) {
            if (typeName == null || typeName.isBlank()) {
                return Optional.empty();
            }
            Optional<IniSection> section =
                    rules == null ? Optional.empty() : rules.section(typeName);
            if (section.isEmpty() && art != null) {
                section = art.section(typeName);
            }
            if (section.isEmpty()) {
                return Optional.empty();
            }
            IniSection s = section.get();
            float visibilityLeptons = readIniFloat(s, "LightVisibility", 0.0f);
            float visibilityCells = visibilityLeptons / 256.0f;
            float intensity = readIniFloat(s, "LightIntensity", 0.0f);
            if (!Float.isFinite(visibilityCells)
                    || visibilityCells <= 0.0f
                    || !Float.isFinite(intensity)
                    || Math.abs(intensity) < 1.0e-4f) {
                return Optional.empty();
            }
            float redTint = clampNonNegativeFloat(readIniFloat(s, "LightRedTint", 1.0f));
            float greenTint = clampNonNegativeFloat(readIniFloat(s, "LightGreenTint", 1.0f));
            float blueTint = clampNonNegativeFloat(readIniFloat(s, "LightBlueTint", 1.0f));
            return Optional.of(
                    new LightSourceSpec(visibilityCells, intensity, redTint, greenTint, blueTint));
        }

        @Override
        public int animRateFps(String animName) {
            if (art == null || animName == null || animName.isBlank()) {
                return 15;
            }
            Optional<IniSection> section = art.section(animName);
            if (section.isEmpty()) {
                return 15;
            }
            return RuleUnitConversions.animationFps(section.get().getInt("Rate", 900));
        }

        @Override
        public StructureAnimTiming structureAnimTiming(
                String typeName, String animName, int frameCount) {
            IniSection animArt = null;
            if (art != null && animName != null && !animName.isBlank()) {
                animArt = art.section(animName).orElse(null);
            }
            StructureVisualRules.AnimLoop loop = StructureVisualRules.animLoop(animArt, frameCount);
            return new StructureAnimTiming(
                    loop.start(),
                    loop.length(),
                    loop.pingPong(),
                    StructureVisualRules.structureAnimYSort(art, typeName, animName),
                    animRateFps(animName));
        }

        @Override
        public Optional<InfantrySequence> infantrySequence(String typeName) {
            Objects.requireNonNull(typeName, "typeName");
            if (art == null || typeName.isBlank()) {
                return Optional.empty();
            }
            String imageName = UnitVisualRules.unitImageName(typeName, rules, art);
            String sequenceName = readArtValue(typeName, imageName, "Sequence");
            if (sequenceName.isEmpty()) {
                return Optional.empty();
            }
            Optional<IniSection> seqSection = art.section(sequenceName);
            if (seqSection.isEmpty()) {
                return Optional.empty();
            }
            int[] ready = parseSequenceTriplet(seqSection.get().get("Ready").orElse(""));
            int[] walk = parseSequenceTriplet(seqSection.get().get("Walk").orElse(""));
            if (ready == null && walk == null) {
                return Optional.empty();
            }
            int readyStart = ready != null ? ready[0] : 0;
            int readyCount = ready != null ? ready[1] : 1;
            int readyStride = ready != null ? ready[2] : 1;
            int walkStart = walk != null ? walk[0] : readyStart;
            int walkCount = walk != null ? walk[1] : readyCount;
            int walkStride = walk != null ? walk[2] : walkCount;
            return Optional.of(
                    new InfantrySequence(
                            readyStart, readyCount, readyStride, walkStart, walkCount, walkStride));
        }

        @Override
        public List<String> structureBuildupCandidates(
                String typeName, RetailTheaterProfile theater) {
            Objects.requireNonNull(typeName, "typeName");
            if (typeName.isBlank()) {
                return List.of();
            }
            String imageName = UnitVisualRules.unitImageName(typeName, rules, art);
            String buildupRaw = readArtValue(typeName, imageName, "Buildup");
            if (buildupRaw.isEmpty() && rules != null) {
                buildupRaw =
                        rules.section(typeName)
                                .flatMap(section -> section.get("Buildup"))
                                .orElse("")
                                .strip();
            }
            if (buildupRaw.isEmpty()) {
                return List.of();
            }
            char theaterChar =
                    theater == null ? TheaterSpriteNames.GENERIC : theater.newTheaterChar();
            String newTheaterFlag = readArtValue(typeName, imageName, "NewTheater");
            boolean newTheater =
                    TheaterSpriteNames.appliesNewTheater(buildupRaw)
                            || isTruthyFlag(newTheaterFlag);
            return TheaterSpriteNames.objectCandidates(buildupRaw, newTheater, theaterChar, ".shp");
        }

        /** 先查 {@code art[typeName]}，缺失或空白时回退查 {@code art[imageName]} 读取指定键。 */
        private String readArtValue(String typeName, String imageName, String key) {
            if (art == null) {
                return "";
            }
            if (!typeName.isBlank()) {
                String direct = art.section(typeName).flatMap(s -> s.get(key)).orElse("").strip();
                if (!direct.isEmpty()) {
                    return direct;
                }
            }
            if (imageName != null && !imageName.isBlank()) {
                return art.section(imageName).flatMap(s -> s.get(key)).orElse("").strip();
            }
            return "";
        }

        @Override
        public boolean isPlayableBuildItem(String typeName) {
            Objects.requireNonNull(typeName, "typeName");
            if (rules == null || typeName.isBlank()) {
                return false;
            }
            int techLevel = StructureVisualRules.rulesInt(rules, typeName, "TechLevel", -1);
            return techLevel >= 1 && techLevel <= 10;
        }

        /** 解析 {@code start,count[,stride[,dir]]} 序列三元组，格式无效时返回 {@code null}。 */
        private static int[] parseSequenceTriplet(String rawValue) {
            if (rawValue == null || rawValue.isBlank()) {
                return null;
            }
            String[] parts = rawValue.strip().split(",", -1);
            if (parts.length < 2) {
                return null;
            }
            try {
                int start = Integer.parseInt(parts[0].strip());
                int count = Integer.parseInt(parts[1].strip());
                if (start < 0 || count <= 0) {
                    return null;
                }
                int stride = count;
                if (parts.length >= 3) {
                    String strideToken = parts[2].strip();
                    if (!strideToken.isEmpty() && Character.isDigit(strideToken.charAt(0))) {
                        stride = Integer.parseInt(strideToken);
                    }
                }
                if (stride < 0) {
                    return null;
                }
                return new int[] {start, count, stride};
            } catch (NumberFormatException ex) {
                return null;
            }
        }

        /** 判断 INI 布尔标志文本是否表示启用。 */
        private static boolean isTruthyFlag(String rawFlag) {
            if (rawFlag == null) {
                return false;
            }
            String trimmed = rawFlag.strip();
            return "yes".equalsIgnoreCase(trimmed)
                    || "true".equalsIgnoreCase(trimmed)
                    || "1".equals(trimmed);
        }

        /** 解析 INI 键中的单精度浮点数；缺失或格式无效时返回回退值。 */
        private static float readIniFloat(IniSection section, String key, float fallback) {
            Optional<String> raw = section.get(key);
            if (raw.isEmpty() || raw.get().isBlank()) {
                return fallback;
            }
            try {
                float value = Float.parseFloat(raw.get().strip());
                return Float.isFinite(value) ? value : fallback;
            } catch (NumberFormatException ex) {
                return fallback;
            }
        }

        /** 将光源色度分量钳制为非负值。 */
        private static float clampNonNegativeFloat(float value) {
            return (!Float.isFinite(value) || value < 0.0f) ? 0.0f : value;
        }
    }
}
