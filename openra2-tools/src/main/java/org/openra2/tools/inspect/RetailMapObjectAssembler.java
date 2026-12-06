package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.openra2.assets.pack.OverlayPack;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.VplFile;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.yr.ini.DamageFireRules;
import org.openra2.mod.yr.ini.HouseColorRules;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniParser;
import org.openra2.mod.yr.ini.IniSection;
import org.openra2.mod.yr.ini.OverlayVisualRules;
import org.openra2.mod.yr.ini.StructureVisualRules;
import org.openra2.mod.yr.ini.TheaterSpriteNames;
import org.openra2.mod.yr.ini.UnitVisualRules;
import org.openra2.mod.yr.map.IsoCoordinates;
import org.openra2.mod.yr.map.MapDocument;
import org.openra2.mod.yr.map.MapLightingSpec;
import org.openra2.mod.yr.map.MapSize;
import org.openra2.mod.yr.map.TheaterProfile;
import org.openra2.renderer.palette.AmbientPaletteLighting;
import org.openra2.renderer.palette.HouseColorHsv;
import org.openra2.renderer.palette.HouseColorPaletteRemapper;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.renderer.scene.TacticalOffsetProjection;
import org.openra2.renderer.voxel.VoxelRaster;
import org.openra2.renderer.voxel.VoxelRasterizer;

/** 解析零售地图上的覆层、地形物件、建筑、预放载具与飞机，装配对应精灵与调色盘。 */
final class RetailMapObjectAssembler {

    /** 禁止实例化。 */
    private RetailMapObjectAssembler() {}

    /** 地图物件与精灵加载汇总结果。 */
    record ObjectAssemblyResult(
            List<SpritePlacement> sprites,
            List<String> loadedNames,
            int overlayCells,
            int terrainObjects,
            int shadows,
            int skipped) {}

    /** 已解析的精灵文件包装。 */
    private record ResolvedSprite(ShpFile file) {}

    static ObjectAssemblyResult loadMapObjects(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            MapDocument document,
            TheaterProfile profile,
            ScenarioPadSelector.TerrainGrid grid,
            Map<String, TmpFile> templates,
            AssetId terrainPalette)
            throws IOException {
        IniDocument rules = loadMergedIni(library, "rules.ini", "rulesmd.ini");
        IniDocument art = loadMergedIni(library, "art.ini", "artmd.ini");
        Map<Integer, String> overlayNames = OverlayVisualRules.overlayTypeNames(rules);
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
            RetailTerrainAssembler.NumberedPayload overlayKeys =
                    RetailTerrainAssembler.numberedKeys(
                            overlaySection.get(), document.sourceLabel() + " 的 OverlayPack");
            byte[] types =
                    OverlayPack.decode(
                            overlayKeys.numbers(), overlayKeys.payloads(), "OverlayPack", stride);
            byte[] frames = new byte[types.length];
            if (overlayDataSection.isPresent()) {
                RetailTerrainAssembler.NumberedPayload dataKeys =
                        RetailTerrainAssembler.numberedKeys(
                                overlayDataSection.get(),
                                document.sourceLabel() + " 的 OverlayDataPack");
                frames =
                        OverlayPack.decode(
                                dataKeys.numbers(), dataKeys.payloads(), "OverlayDataPack", stride);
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
                    boolean tiberium = OverlayVisualRules.isTiberiumOverlay(type, typeName, rules);
                    int rampType =
                            tiberium ? slopeTypeAt(grid, templates, document.size(), rx, ry) : 0;
                    String imageName =
                            tiberium
                                    ? OverlayVisualRules.tiberiumPoolImage(
                                            type, typeName, rules, rx, ry, rampType)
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
                    ResolvedSprite shadowSprite = sprite;
                    if (tiberium) {
                        String storedName =
                                OverlayVisualRules.tiberiumStoredImage(type, typeName, rules);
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
                    if (!tiberium && OverlayVisualRules.hasFlag(rules, typeName, "IsRubble")) {
                        continue;
                    }
                    overlayCells++;
                    float worldX = IsoCoordinates.worldX(rx, ry, document.size());
                    float worldY = IsoCoordinates.worldY(rx, ry, document.size());
                    int elevation = ScenarioPadSelector.elevationAt(grid, worldX, worldY);
                    if (!tiberium && OverlayVisualRules.isHighBridge(typeName)) {
                        elevation += 4;
                        frame = OverlayVisualRules.highBridgeFrame(frame, rx, ry);
                    } else if (!tiberium && OverlayVisualRules.isLowWoodenBridge(typeName)) {
                        frame = lowBridgeOverlayFrame(sprite.file(), frame);
                    }
                    AssetId palette = terrainPalette;
                    int screenOffsetY = 0;
                    if (tiberium) {
                        palette = RetailTerrainAssembler.overlayPaletteId(profile);
                        screenOffsetY = MapLayerDepths.TIBERIUM_SCREEN_OFFSET_Y;
                    } else if (OverlayVisualRules.hasFlag(rules, typeName, "Wall")) {
                        palette = RetailSceneAssets.UNIT_PALETTE_ID;
                        screenOffsetY = MapLayerDepths.WALL_SCREEN_OFFSET_Y;
                    } else if (OverlayVisualRules.hasFlag(rules, typeName, "Gate")) {
                        palette = RetailSceneAssets.UNIT_PALETTE_ID;
                    } else if (OverlayVisualRules.isRoadLand(rules, typeName)) {
                        screenOffsetY = MapLayerDepths.ROAD_OVERLAY_SCREEN_OFFSET_Y;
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
                            0,
                            screenOffsetY,
                            MapLayerDepths.OBJECT_Z);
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
                if (OverlayVisualRules.isSpawnsTiberium(rules, typeName)) {
                    palette = RetailSceneAssets.UNIT_PALETTE_ID;
                    screenOffsetY = MapLayerDepths.SPAWNS_TIBERIUM_SCREEN_OFFSET_Y;
                }
                addObjectSprites(
                        placements,
                        worldX,
                        worldY,
                        sprite,
                        0,
                        ScenarioPadSelector.elevationAt(grid, worldX, worldY),
                        palette,
                        0,
                        screenOffsetY,
                        MapLayerDepths.TERRAIN_OBJECT_Z);
            }
        }
        PalFile unitPalette =
                PalFile.parse(
                        RetailSceneAssets.UNIT_PALETTE_ID, library.require("unittem.pal").bytes());
        Map<String, AssetId> housePalettes = new HashMap<>();
        Map<String, AssetId> voxelPalettes = new HashMap<>();
        MapLightingSpec lightingSpec = MapLightingSpec.from(document, rules);
        AmbientPaletteLighting ambientLighting =
                AmbientPaletteLighting.of(
                        lightingSpec.ambient(),
                        lightingSpec.ground(),
                        lightingSpec.level(),
                        lightingSpec.red(),
                        lightingSpec.green(),
                        lightingSpec.blue(),
                        lightingSpec.extraUnitLight(),
                        lightingSpec.extraAircraftLight());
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
        Optional<VplFile> voxelLighting = loadVoxelLighting(library);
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
        int shadows = 0;
        for (int i = 0; i < placements.size(); i++) {
            if (placements.get(i).z() == MapLayerDepths.SHADOW_Z) {
                shadows++;
            }
        }
        if (terrain.isPresent() && terrain.get().keyNames().size() > 0 && terrainObjects == 0) {
            throw new IllegalStateException(document.sourceLabel() + " 的 [Terrain] 物件全部无法解析或找不到图像");
        }
        return new ObjectAssemblyResult(
                List.copyOf(placements),
                List.copyOf(loadedNames),
                overlayCells,
                terrainObjects,
                shadows,
                skipped);
    }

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
                || !HouseColorRules.isRemappable(art, typeName, image)) {
            return RetailSceneAssets.UNIT_PALETTE_ID;
        }
        String key = owner.strip();
        AssetId existing = housePalettes.get(key);
        if (existing != null) {
            return existing;
        }
        AssetId id = HouseColorPaletteRemapper.paletteId(key);
        assets.addPalette(
                HouseColorPaletteRemapper.remap(
                        unitPalette, toHouseColorHsv(HouseColorRules.houseColor(rules, key)), id));
        housePalettes.put(key, id);
        return id;
    }

    static AssetId voxelUnitPalette(
            MemorySceneAssets.Builder assets,
            PalFile unitPalette,
            Map<String, AssetId> voxelPalettes,
            AmbientPaletteLighting lighting,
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
                        && HouseColorRules.isRemappable(art, typeName, image);
        String ownerKey = remappable ? owner.strip() : "-";
        AssetId id = lighting.paletteId(ownerKey, extraLight, elevation);
        AssetId existing = voxelPalettes.get(id.name());
        if (existing != null) {
            return existing;
        }
        PalFile source = unitPalette;
        if (remappable) {
            source =
                    HouseColorPaletteRemapper.remap(
                            unitPalette,
                            toHouseColorHsv(HouseColorRules.houseColor(rules, ownerKey)),
                            HouseColorPaletteRemapper.paletteId(ownerKey));
        }
        assets.addPalette(lighting.apply(source, id, extraLight, elevation));
        voxelPalettes.put(id.name(), id);
        return id;
    }

    private static HouseColorHsv toHouseColorHsv(HouseColorRules.HsvColor color) {
        return new HouseColorHsv(color.hue(), color.saturation(), color.value());
    }

    private static void loadPlacedVehicles(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            MapDocument document,
            TheaterProfile profile,
            ScenarioPadSelector.TerrainGrid grid,
            IniDocument rules,
            IniDocument art,
            PalFile unitPalette,
            Map<String, AssetId> housePalettes,
            Map<String, AssetId> voxelPalettes,
            AmbientPaletteLighting ambientLighting,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            List<SpritePlacement> placements,
            Optional<VplFile> voxelLighting,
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
            int elevation = ScenarioPadSelector.elevationAt(grid, worldX, worldY);
            int screenOffsetY =
                    MapLayerDepths.UNIT_SCREEN_OFFSET_Y
                            + (onBridge ? MapLayerDepths.UNIT_ON_BRIDGE_SCREEN_OFFSET_Y : 0);
            String image = UnitVisualRules.unitImageName(typeName, rules, art);
            if (UnitVisualRules.unitIsVoxel(typeName, image, art)) {
                int shadowSection = UnitVisualRules.voxelShadowSection(art, typeName, image);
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
                        0,
                        screenOffsetY,
                        MapLayerDepths.UNIT_Z);
                continue;
            }
            ResolvedSprite sprite =
                    resolveSprite(
                            library, assets, sprites, loadedNames, rules, art, profile, image);
            if (sprite == null) {
                continue;
            }
            int frame =
                    UnitVisualRules.shpVehicleFrame(
                            UnitVisualRules.artSection(art, typeName, image),
                            direction,
                            sprite.file().frameCount());
            addObjectSprites(
                    placements,
                    worldX,
                    worldY,
                    sprite,
                    frame,
                    elevation,
                    housePalette(
                            assets, unitPalette, housePalettes, rules, art, owner, typeName, image),
                    0,
                    screenOffsetY,
                    MapLayerDepths.UNIT_Z);
        }
    }

    private static void loadStructures(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            MapDocument document,
            TheaterProfile profile,
            ScenarioPadSelector.TerrainGrid grid,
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
                StructureVisualRules.conditionThreshold(
                        rules, "ConditionYellow", StructureVisualRules.DEFAULT_CONDITION_YELLOW);
        int red =
                StructureVisualRules.conditionThreshold(
                        rules, "ConditionRed", StructureVisualRules.DEFAULT_CONDITION_RED);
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
            if (OverlayVisualRules.hasFlag(rules, typeName, "InvisibleInGame")) {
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
            if (!IsoCoordinates.projectsOnto(isoX, isoY, document.size())) {
                continue;
            }
            float worldX = IsoCoordinates.worldX(isoX, isoY, document.size());
            float worldY = IsoCoordinates.worldY(isoX, isoY, document.size());
            int elevation = ScenarioPadSelector.elevationAt(grid, worldX, worldY);
            boolean occupied = OverlayVisualRules.hasFlag(rules, typeName, "CanBeOccupied");
            int techLevel = StructureVisualRules.rulesInt(rules, typeName, "TechLevel", 0);
            boolean damaged =
                    StructureVisualRules.isStructureDamaged(
                            health, yellow, red, occupied, techLevel);
            List<String> bodyNames =
                    StructureVisualRules.structureImages(typeName, rules, art, damaged, true);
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
            int bodyFrames = bodySprite == null ? 0 : bodySprite.file().frameCount();
            boolean rubble = StructureVisualRules.isRubbleSprite(health, bodyFrames);
            List<String> images =
                    StructureVisualRules.structureImages(typeName, rules, art, damaged, rubble);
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
                AssetId palette;
                int layerZ = MapLayerDepths.STRUCTURE_Z;
                int zAdjust = 0;
                if (body && rubble && sprite.file().frameCount() >= 8) {
                    frame = StructureVisualRules.structureRubbleFrame(sprite.file().frameCount());
                    palette = terrainPalette;
                } else if (body) {
                    frame =
                            StructureVisualRules.structureBodyFrame(
                                    sprite.file().frameCount(), damaged);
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
                            DamageFireRules.loopFrame(
                                    animArt.orElse(null), sprite.file().frameCount());
                    zAdjust =
                            StructureVisualRules.structureAnimZAdjust(art, typeName, images.get(n));
                }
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
                        0,
                        layerZ,
                        zAdjust);
            }
            if (DamageFireRules.isOnFire(
                    health,
                    StructureVisualRules.skipsDamageFires(health, bodyFrames),
                    occupied,
                    yellow,
                    red)) {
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
        Optional<IniSection> section = UnitVisualRules.artSection(art, typeName, image);
        if (section.isEmpty()) {
            return;
        }
        List<DamageFireRules.Offset> offsets = DamageFireRules.offsets(section.get());
        if (offsets.isEmpty()) {
            return;
        }
        List<String> fireTypes = DamageFireRules.fireTypeNames(rules);
        for (int i = 0; i < offsets.size(); i++) {
            DamageFireRules.Offset offset = offsets.get(i);
            String fireName = DamageFireRules.fireTypeAt(fireTypes, 0, i);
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
                    DamageFireRules.loopFrame(fireArt.orElse(null), sprite.file().frameCount());
            int[] screen =
                    TacticalOffsetProjection.placementOffset(
                            isoX, isoY, offset.artX(), offset.artY());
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
                    MapLayerDepths.DAMAGE_FIRE_Z);
        }
    }

    private static AssetId firePalette(Optional<IniSection> fireArt) {
        if (fireArt.isPresent() && !fireArt.get().get("AltPalette").orElse("").isBlank()) {
            return RetailSceneAssets.UNIT_PALETTE_ID;
        }
        return MapLayerDepths.ANIM_PALETTE_ID;
    }

    private static Optional<VplFile> loadVoxelLighting(RetailMixLibrary library) {
        Optional<RetailMixLibrary.LocatedEntry> entry = library.find("voxels.vpl");
        if (entry.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(VplFile.parse(entry.get().bytes()));
    }

    private static ResolvedSprite resolveUnitVoxel(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, ShpFile> cache,
            Set<String> loadedNames,
            String image,
            int direction,
            Optional<VplFile> voxelLighting,
            int shadowSection) {
        AssetId id = VoxelRasterizer.spriteId(image, direction);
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
        VoxelRaster raster =
                VoxelRasterizer.render(model, animation, direction, voxelLighting, shadowSection);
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
        boolean newTheater = TheaterSpriteNames.appliesNewTheater(artName);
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
            if (!assets.hasSprite(shp.id())) {
                assets.addSprite(shp);
            }
            cache.put(name, shp);
            loadedNames.add(name);
            return new ResolvedSprite(shp);
        }
        return null;
    }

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
        addObjectSprites(
                placements,
                worldX,
                worldY,
                bodySprite,
                shadowSprite,
                frame,
                elevation,
                palette,
                screenOffsetX,
                screenOffsetY,
                bodyZ,
                0);
    }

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
            int bodyZ,
            int zAdjust) {
        ShpFile bodyShp = bodySprite.file();
        int body = resolveBodyFrame(bodyShp, frame);
        if (body < 0) {
            return;
        }
        ShpFile shadowShp = shadowSprite.file();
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
                            MapLayerDepths.SHADOW_Z,
                            MapLayerDepths.SHADOW_PALETTE_ID,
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
                        screenOffsetY,
                        zAdjust));
    }

    private static int lowBridgeOverlayFrame(ShpFile shp, int frame) {
        if (frame >= 0 && frame < shp.frameCount() && !shp.isBlank(frame)) {
            return frame;
        }
        return -1;
    }

    private static int resolveBodyFrame(ShpFile shp, int frame) {
        if (frame >= 0 && frame < shp.frameCount() && !shp.isBlank(frame)) {
            return frame;
        }
        return -1;
    }

    private static int slopeTypeAt(
            ScenarioPadSelector.TerrainGrid grid,
            Map<String, TmpFile> templates,
            MapSize size,
            int isoX,
            int isoY) {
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
        ScenarioPadSelector.CellVisual visual = grid.visual(cellX, cellY);
        if (visual.entryName() == null) {
            return 0;
        }
        TmpFile tmp = templates.get(visual.entryName());
        if (tmp == null || tmp.tilesX() <= 0) {
            return 0;
        }
        int column = visual.subTile() % tmp.tilesX();
        int row = visual.subTile() / tmp.tilesX();
        Optional<TmpTile> tile = tmp.tileAt(column, row);
        return tile.map(TmpTile::slopeType).orElse(0);
    }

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
}
