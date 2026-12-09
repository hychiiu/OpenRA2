package org.openra2.client.retail;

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
import org.openra2.mod.retail.RetailIsoCoords;
import org.openra2.mod.retail.RetailMapBounds;
import org.openra2.mod.retail.RetailMapSpec;
import org.openra2.mod.retail.RetailRuleBundle;
import org.openra2.mod.retail.RetailTheaterProfile;
import org.openra2.renderer.palette.AmbientPaletteLighting;
import org.openra2.renderer.palette.HouseColorHsv;
import org.openra2.renderer.palette.HouseColorPaletteRemapper;
import org.openra2.renderer.scene.CellLightingMap;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.renderer.scene.SpriteAnimation;
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.renderer.scene.TacticalOffsetProjection;
import org.openra2.renderer.voxel.VoxelRaster;
import org.openra2.renderer.voxel.VoxelRasterizer;

/** 解析零售地图上的覆层、地形物件、建筑、预放载具与飞机，装配对应精灵与调色盘。 */
final class RetailMapObjectAssembler {

    /** 禁止实例化。 */
    private RetailMapObjectAssembler() {}

    /**
     * 地图上识别到的可采集矿石所在矩形网格坐标。
     *
     * @param cellX 矩形单元格 X
     * @param cellY 矩形单元格 Y
     */
    record OreCell(int cellX, int cellY) {}

    /**
     * 地图物件与精灵加载汇总结果。
     *
     * @param sprites 生成的地图物件精灵放置列表，永不为 {@code null}
     * @param loadedNames 本次加载注册的精灵与体素缓存资产名称列表，永不为 {@code null}
     * @param oreCells 从 {@code [OverlayPack]} 识别出的矿区矩形网格坐标，永不为 {@code null}
     * @param overlayCells 成功解析并放置的覆盖层单元格数量
     * @param terrainObjects 解析放置的地形物件数量
     * @param shadows 同步生成的独立阴影精灵实例数量
     * @param skipped 未找到对应精灵或超界而跳过的物件条目数量
     * @param lightingMap 结合全局 {@code [Lighting]} 与局部光源生成的逐格光照表，永不为 {@code null}
     */
    record ObjectAssemblyResult(
            List<SpritePlacement> sprites,
            List<String> loadedNames,
            List<OreCell> oreCells,
            int overlayCells,
            int terrainObjects,
            int shadows,
            int skipped,
            CellLightingMap lightingMap) {

        ObjectAssemblyResult {
            lightingMap = lightingMap == null ? CellLightingMap.NEUTRAL : lightingMap;
        }
    }

    /** 已解析的精灵文件包装。 */
    private record ResolvedSprite(ShpFile file) {}

    /**
     * 解析地图上的覆层、地形物件、建筑、预放载具与飞行器并装配对应精灵放置列表。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @param assets 目标场景资产构建器，不可为 {@code null}
     * @param document 已解析的地图规格，不可为 {@code null}
     * @param profile 战区配置档案，不可为 {@code null}
     * @param grid 全图地形视觉与阻挡栅格，不可为 {@code null}
     * @param templates 已加载的 TMP 地形模板查找表，不可为 {@code null}
     * @param terrainPalette 当前战区地形调色盘资产标识，不可为 {@code null}
     * @param rules 已加载的零售规则与视觉表现束，不可为 {@code null}
     * @return 完成装配的地图物件与统计汇总结果，永不为 {@code null}
     */
    static ObjectAssemblyResult loadMapObjects(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailMapSpec document,
            RetailTheaterProfile profile,
            ScenarioPadSelector.TerrainGrid grid,
            Map<String, TmpFile> templates,
            AssetId terrainPalette,
            RetailRuleBundle rules) {
        Map<String, ShpFile> sprites = new HashMap<>();
        LinkedHashSet<String> loadedNames = new LinkedHashSet<>();
        List<SpritePlacement> placements = new ArrayList<>();
        List<OreCell> oreCells = new ArrayList<>();
        int overlayCells = 0;
        int skipped = 0;
        Optional<RetailMapSpec.NumberedChunks> overlaySection = document.overlayPack();
        Optional<RetailMapSpec.NumberedChunks> overlayDataSection = document.overlayDataPack();
        if (overlaySection.isPresent()) {
            int stride =
                    OverlayPack.strideForMap(document.size().width(), document.size().height());
            RetailMapSpec.NumberedChunks overlayKeys = overlaySection.get();
            byte[] types =
                    OverlayPack.decode(
                            overlayKeys.numbers(), overlayKeys.payloads(), "OverlayPack", stride);
            byte[] frames = new byte[types.length];
            if (overlayDataSection.isPresent()) {
                RetailMapSpec.NumberedChunks dataKeys = overlayDataSection.get();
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
                    if (!RetailIsoCoords.projectsOnto(rx, ry, document.size())) {
                        continue;
                    }
                    Optional<String> maybeTypeName = rules.overlayTypeName(type);
                    if (maybeTypeName.isEmpty() || maybeTypeName.get().isBlank()) {
                        skipped++;
                        continue;
                    }
                    String typeName = maybeTypeName.get();
                    int frame = OverlayPack.valueAt(frames, stride, rx, ry);
                    if (frame == OverlayPack.EMPTY) {
                        frame = 0;
                    }
                    boolean tiberium = rules.isTiberiumOverlay(type, typeName);
                    if (tiberium) {
                        RetailIsoCoords.toRect(rx, ry, document.size())
                                .ifPresent(
                                        cell ->
                                                oreCells.add(
                                                        new OreCell(cell.cellX(), cell.cellY())));
                    }
                    int rampType =
                            tiberium ? slopeTypeAt(grid, templates, document.size(), rx, ry) : 0;
                    String imageName =
                            tiberium
                                    ? rules.tiberiumPoolImage(type, typeName, rx, ry, rampType)
                                    : typeName;
                    ResolvedSprite sprite =
                            resolveSprite(
                                    library,
                                    assets,
                                    sprites,
                                    loadedNames,
                                    rules,
                                    profile,
                                    imageName);
                    if (sprite == null) {
                        skipped++;
                        continue;
                    }
                    ResolvedSprite shadowSprite = sprite;
                    if (tiberium) {
                        String storedName = rules.tiberiumStoredImage(type, typeName);
                        ResolvedSprite stored =
                                resolveSprite(
                                        library,
                                        assets,
                                        sprites,
                                        loadedNames,
                                        rules,
                                        profile,
                                        storedName);
                        if (stored != null) {
                            shadowSprite = stored;
                        }
                    }
                    if (!tiberium && rules.isOverlayRubble(typeName)) {
                        continue;
                    }
                    overlayCells++;
                    float worldX = RetailIsoCoords.worldX(rx, ry, document.size());
                    float worldY = RetailIsoCoords.worldY(rx, ry, document.size());
                    int elevation = ScenarioPadSelector.elevationAt(grid, worldX, worldY);
                    if (!tiberium && rules.isHighBridge(typeName)) {
                        elevation += 4;
                        frame = rules.highBridgeFrame(frame, rx, ry);
                    } else if (!tiberium && rules.isLowWoodenBridge(typeName)) {
                        frame = lowBridgeOverlayFrame(sprite.file(), frame);
                    }
                    AssetId palette = terrainPalette;
                    int screenOffsetY = 0;
                    if (tiberium) {
                        palette = RetailTerrainAssembler.overlayPaletteId(profile);
                        screenOffsetY = MapLayerDepths.TIBERIUM_SCREEN_OFFSET_Y;
                    } else if (rules.isWallOverlay(typeName)) {
                        palette = RetailSceneAssets.UNIT_PALETTE_ID;
                        screenOffsetY = MapLayerDepths.WALL_SCREEN_OFFSET_Y;
                    } else if (rules.isGateOverlay(typeName)) {
                        palette = RetailSceneAssets.UNIT_PALETTE_ID;
                    } else if (rules.isRoadLandOverlay(typeName)) {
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
        List<RetailMapSpec.TerrainObjectPlacement> terrainList = document.terrainObjects();
        for (int i = 0; i < terrainList.size(); i++) {
            RetailMapSpec.TerrainObjectPlacement obj = terrainList.get(i);
            if (!RetailIsoCoords.projectsOnto(obj.isoX(), obj.isoY(), document.size())) {
                continue;
            }
            ResolvedSprite sprite =
                    resolveSprite(
                            library, assets, sprites, loadedNames, rules, profile, obj.typeName());
            if (sprite == null) {
                skipped++;
                continue;
            }
            terrainObjects++;
            float worldX = RetailIsoCoords.worldX(obj.isoX(), obj.isoY(), document.size());
            float worldY = RetailIsoCoords.worldY(obj.isoX(), obj.isoY(), document.size());
            AssetId palette = terrainPalette;
            int screenOffsetY = 0;
            if (rules.spawnsTiberium(obj.typeName())) {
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
        PalFile unitPalette =
                PalFile.parse(
                        RetailSceneAssets.UNIT_PALETTE_ID, library.require("unittem.pal").bytes());
        Map<String, AssetId> housePalettes = new HashMap<>();
        Map<String, AssetId> voxelPalettes = new HashMap<>();
        RetailRuleBundle.Lighting lightingSpec = rules.resolveLighting(document);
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
        List<CellLightingMap.LightSource> lightSources = new ArrayList<>();
        loadStructures(
                library,
                assets,
                document,
                profile,
                grid,
                rules,
                terrainPalette,
                unitPalette,
                housePalettes,
                sprites,
                loadedNames,
                placements,
                lightSources);
        CellLightingMap lightingMap =
                new CellLightingMap(
                        (float) lightingSpec.ambient(),
                        (float) lightingSpec.ground(),
                        (float) lightingSpec.level(),
                        (float) lightingSpec.red(),
                        (float) lightingSpec.green(),
                        (float) lightingSpec.blue(),
                        lightSources);
        Optional<VplFile> voxelLighting = loadVoxelLighting(library);
        loadPlacedVehicles(
                library,
                assets,
                document.size(),
                document.units(),
                profile,
                grid,
                rules,
                unitPalette,
                housePalettes,
                voxelPalettes,
                ambientLighting,
                sprites,
                loadedNames,
                placements,
                voxelLighting,
                false);
        loadPlacedVehicles(
                library,
                assets,
                document.size(),
                document.aircraft(),
                profile,
                grid,
                rules,
                unitPalette,
                housePalettes,
                voxelPalettes,
                ambientLighting,
                sprites,
                loadedNames,
                placements,
                voxelLighting,
                true);
        int shadows = 0;
        for (int i = 0; i < placements.size(); i++) {
            if (placements.get(i).z() == MapLayerDepths.SHADOW_Z) {
                shadows++;
            }
        }
        if (document.hasTerrainSectionEntries() && terrainObjects == 0) {
            throw new IllegalStateException(document.sourceLabel() + " 的 [Terrain] 物件全部无法解析或找不到图像");
        }
        return new ObjectAssemblyResult(
                List.copyOf(placements),
                List.copyOf(loadedNames),
                List.copyOf(oreCells),
                overlayCells,
                terrainObjects,
                shadows,
                skipped,
                lightingMap);
    }

    /** 解析并缓存指定所属方单位在建筑/单位规则下对应的阵营染色 SHP 调色盘。 */
    private static AssetId housePalette(
            MemorySceneAssets.Builder assets,
            PalFile unitPalette,
            Map<String, AssetId> housePalettes,
            RetailRuleBundle rules,
            String owner,
            String typeName,
            String image) {
        Objects.requireNonNull(assets, "assets");
        Objects.requireNonNull(unitPalette, "unitPalette");
        Objects.requireNonNull(housePalettes, "housePalettes");
        if (owner == null || owner.isBlank() || !rules.isRemappable(typeName, image)) {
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
                        unitPalette, toHouseColorHsv(rules.houseColor(key)), id));
        housePalettes.put(key, id);
        return id;
    }

    /** 解析并缓存结合所属方阵营色与地图环境光照的体素单位调色盘。 */
    private static AssetId voxelUnitPalette(
            MemorySceneAssets.Builder assets,
            PalFile unitPalette,
            Map<String, AssetId> voxelPalettes,
            AmbientPaletteLighting lighting,
            RetailRuleBundle rules,
            String owner,
            String typeName,
            String image,
            double extraLight,
            int elevation) {
        boolean remappable =
                owner != null && !owner.isBlank() && rules.isRemappable(typeName, image);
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
                            toHouseColorHsv(rules.houseColor(ownerKey)),
                            HouseColorPaletteRemapper.paletteId(ownerKey));
        }
        assets.addPalette(lighting.apply(source, id, extraLight, elevation));
        voxelPalettes.put(id.name(), id);
        return id;
    }

    /** 把规则束阵营 HSV 颜色转换为渲染器 HSV 值对象。 */
    private static HouseColorHsv toHouseColorHsv(RetailRuleBundle.HsvColor color) {
        return new HouseColorHsv(color.hue(), color.saturation(), color.value());
    }

    /** 解析地图预放载具或飞行器并装配体素/精灵实例。 */
    private static void loadPlacedVehicles(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailMapBounds size,
            List<RetailMapSpec.UnitPlacement> units,
            RetailTheaterProfile profile,
            ScenarioPadSelector.TerrainGrid grid,
            RetailRuleBundle rules,
            PalFile unitPalette,
            Map<String, AssetId> housePalettes,
            Map<String, AssetId> voxelPalettes,
            AmbientPaletteLighting ambientLighting,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            List<SpritePlacement> placements,
            Optional<VplFile> voxelLighting,
            boolean aircraft) {
        for (int i = 0; i < units.size(); i++) {
            RetailMapSpec.UnitPlacement unit = units.get(i);
            if (!RetailIsoCoords.projectsOnto(unit.isoX(), unit.isoY(), size)) {
                continue;
            }
            float worldX = RetailIsoCoords.worldX(unit.isoX(), unit.isoY(), size);
            float worldY = RetailIsoCoords.worldY(unit.isoX(), unit.isoY(), size);
            int elevation = ScenarioPadSelector.elevationAt(grid, worldX, worldY);
            int screenOffsetY =
                    MapLayerDepths.UNIT_SCREEN_OFFSET_Y
                            + (unit.onBridge() ? MapLayerDepths.UNIT_ON_BRIDGE_SCREEN_OFFSET_Y : 0);
            String image = rules.unitImageName(unit.typeName());
            if (rules.unitIsVoxel(unit.typeName(), image)) {
                int shadowSection = rules.voxelShadowSection(unit.typeName(), image);
                ResolvedSprite sprite =
                        resolveUnitVoxel(
                                library,
                                assets,
                                sprites,
                                loadedNames,
                                image,
                                unit.direction(),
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
                                unit.owner(),
                                unit.typeName(),
                                image,
                                aircraft
                                        ? ambientLighting.extraAircraftLight()
                                        : ambientLighting.extraUnitLight(),
                                elevation),
                        0,
                        screenOffsetY,
                        MapLayerDepths.UNIT_Z);
                continue;
            }
            ResolvedSprite sprite =
                    resolveSprite(library, assets, sprites, loadedNames, rules, profile, image);
            if (sprite == null) {
                continue;
            }
            int frame =
                    rules.shpVehicleFrame(
                            unit.typeName(), image, unit.direction(), sprite.file().frameCount());
            addObjectSprites(
                    placements,
                    worldX,
                    worldY,
                    sprite,
                    frame,
                    elevation,
                    housePalette(
                            assets,
                            unitPalette,
                            housePalettes,
                            rules,
                            unit.owner(),
                            unit.typeName(),
                            image),
                    0,
                    screenOffsetY,
                    MapLayerDepths.UNIT_Z);
        }
    }

    /** 解析地图预放建筑，包括本体、阴影、常规动画及受损火烟精灵，并收集点光源建筑的光照规格。 */
    private static void loadStructures(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailMapSpec document,
            RetailTheaterProfile profile,
            ScenarioPadSelector.TerrainGrid grid,
            RetailRuleBundle rules,
            AssetId terrainPalette,
            PalFile unitPalette,
            Map<String, AssetId> housePalettes,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            List<SpritePlacement> placements,
            List<CellLightingMap.LightSource> lightSources) {
        List<RetailMapSpec.StructurePlacement> structures = document.structures();
        for (int i = 0; i < structures.size(); i++) {
            RetailMapSpec.StructurePlacement st = structures.get(i);
            String owner = st.owner();
            String typeName = st.typeName();
            int isoX = st.isoX();
            int isoY = st.isoY();
            boolean projectsOnto = RetailIsoCoords.projectsOnto(isoX, isoY, document.size());
            Optional<RetailRuleBundle.LightSourceSpec> lightSpec = rules.lightSourceSpec(typeName);
            if (lightSpec.isPresent() && projectsOnto) {
                float lightWorldX = RetailIsoCoords.worldX(isoX, isoY, document.size());
                float lightWorldY = RetailIsoCoords.worldY(isoX, isoY, document.size());
                RetailRuleBundle.LightSourceSpec spec = lightSpec.get();
                lightSources.add(
                        new CellLightingMap.LightSource(
                                lightWorldX,
                                lightWorldY,
                                spec.visibilityCells(),
                                spec.intensity(),
                                spec.redTint(),
                                spec.greenTint(),
                                spec.blueTint()));
            }
            if (rules.isInvisibleInGame(typeName)) {
                continue;
            }
            int health = st.health();
            if (!projectsOnto) {
                continue;
            }
            float worldX = RetailIsoCoords.worldX(isoX, isoY, document.size());
            float worldY = RetailIsoCoords.worldY(isoX, isoY, document.size());
            int elevation = ScenarioPadSelector.elevationAt(grid, worldX, worldY);
            boolean damaged = rules.isStructureDamaged(typeName, health);
            List<String> bodyNames = rules.structureImages(typeName, damaged, true);
            ResolvedSprite bodySprite = null;
            if (!bodyNames.isEmpty()) {
                bodySprite =
                        resolveSprite(
                                library,
                                assets,
                                sprites,
                                loadedNames,
                                rules,
                                profile,
                                bodyNames.get(0));
            }
            int bodyFrames = bodySprite == null ? 0 : bodySprite.file().frameCount();
            boolean rubble = rules.isStructureRubble(health, bodyFrames);
            if (!rubble) {
                addStructureBib(
                        library,
                        assets,
                        sprites,
                        loadedNames,
                        rules,
                        profile,
                        typeName,
                        owner,
                        damaged,
                        worldX,
                        worldY,
                        elevation,
                        unitPalette,
                        housePalettes,
                        placements);
            }
            List<String> images = rules.structureImages(typeName, damaged, rubble);
            for (int n = 0; n < images.size(); n++) {
                ResolvedSprite sprite =
                        resolveSprite(
                                library,
                                assets,
                                sprites,
                                loadedNames,
                                rules,
                                profile,
                                images.get(n));
                if (sprite == null) {
                    continue;
                }
                boolean body = n == 0;
                int frame;
                AssetId palette;
                int layerZ = MapLayerDepths.STRUCTURE_Z;
                int zAdjust = 0;
                SpriteAnimation animation = null;
                if (body && rubble && sprite.file().frameCount() >= 8) {
                    frame = rules.structureRubbleFrame(sprite.file().frameCount());
                    palette = terrainPalette;
                } else if (body) {
                    frame = rules.structureBodyFrame(sprite.file().frameCount(), damaged);
                    palette =
                            housePalette(
                                    assets,
                                    unitPalette,
                                    housePalettes,
                                    rules,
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
                                    owner,
                                    typeName,
                                    images.get(n));
                    int fc = sprite.file().frameCount();
                    RetailRuleBundle.StructureAnimTiming timing =
                            rules.structureAnimTiming(typeName, images.get(n), fc);
                    frame = timing.loopStart();
                    zAdjust = rules.structureAnimZAdjust(typeName, images.get(n)) - timing.ySort();
                    if (timing.loopLength() > 1 && timing.framesPerSecond() > 0) {
                        animation =
                                new SpriteAnimation(
                                        timing.loopStart(),
                                        timing.loopLength(),
                                        0,
                                        timing.framesPerSecond(),
                                        timing.pingPong());
                    }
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
                        zAdjust,
                        animation);
            }
            if (rules.isStructureOnFire(typeName, health, bodyFrames)) {
                addDamageFires(
                        library,
                        assets,
                        sprites,
                        loadedNames,
                        rules,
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
     * 为非废墟预放建筑叠画艺术节声明的 {@code BibShape} 地基（例如战车工厂出口坡道），与主体共用锚点。
     *
     * <p>地基放在阴影层（{@link MapLayerDepths#SHADOW_Z}）并带 {@code +1} 深度微调，使其先于同锚点阴影与主体绘制，被二者正确压盖。
     */
    private static void addStructureBib(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            RetailRuleBundle rules,
            RetailTheaterProfile profile,
            String typeName,
            String owner,
            boolean damaged,
            float worldX,
            float worldY,
            int elevation,
            PalFile unitPalette,
            Map<String, AssetId> housePalettes,
            List<SpritePlacement> placements) {
        Optional<String> bibName = rules.structureBibShape(typeName);
        if (bibName.isEmpty()) {
            return;
        }
        ResolvedSprite bib =
                resolveSprite(library, assets, sprites, loadedNames, rules, profile, bibName.get());
        if (bib == null) {
            return;
        }
        AssetId palette =
                housePalette(
                        assets, unitPalette, housePalettes, rules, owner, typeName, bibName.get());
        addObjectSprites(
                placements,
                worldX,
                worldY,
                bib,
                bib,
                rules.structureBodyFrame(bib.file().frameCount(), damaged),
                elevation,
                palette,
                0,
                0,
                MapLayerDepths.SHADOW_Z,
                1);
    }

    /** 为受损建筑挂载规则中定义的火焰挂点与循环火焰精灵。 */
    private static void addDamageFires(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            RetailRuleBundle rules,
            String typeName,
            String image,
            int isoX,
            int isoY,
            float worldX,
            float worldY,
            int elevation,
            List<SpritePlacement> placements) {
        List<RetailRuleBundle.DamageFireSpec> fireSpecs = rules.damageFires(typeName, image);
        for (int i = 0; i < fireSpecs.size(); i++) {
            RetailRuleBundle.DamageFireSpec spec = fireSpecs.get(i);
            ResolvedSprite sprite =
                    resolveNamedShp(
                            library,
                            assets,
                            sprites,
                            loadedNames,
                            rules.shpFileName(spec.fireName()));
            if (sprite == null) {
                continue;
            }
            int fc = sprite.file().frameCount();
            int fireFrame = rules.damageFireLoopFrame(spec.fireName(), fc);
            int[] screen =
                    TacticalOffsetProjection.placementOffset(isoX, isoY, spec.artX(), spec.artY());
            AssetId palette =
                    spec.useUnitPalette()
                            ? RetailSceneAssets.UNIT_PALETTE_ID
                            : MapLayerDepths.ANIM_PALETTE_ID;
            SpriteAnimation fireAnim =
                    fc > 1
                            ? new SpriteAnimation(
                                    0,
                                    fc,
                                    Math.floorMod(fireFrame, fc),
                                    rules.animRateFps(spec.fireName()))
                            : null;
            addObjectSprites(
                    placements,
                    worldX,
                    worldY,
                    sprite,
                    sprite,
                    fireFrame,
                    elevation,
                    palette,
                    screen[0],
                    screen[1] + spec.drawOffsetY(),
                    MapLayerDepths.DAMAGE_FIRE_Z,
                    0,
                    fireAnim);
        }
    }

    /** 从零售 MIX 资产库按需加载体素法线查表调色盘 {@code voxels.vpl}。 */
    private static Optional<VplFile> loadVoxelLighting(RetailMixLibrary library) {
        Optional<RetailMixLibrary.LocatedEntry> entry = library.find("voxels.vpl");
        if (entry.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(VplFile.parse(entry.get().bytes()));
    }

    /** 按图像名称与朝向查找或光栅化体素模型（VXL + 可选 HVA），并注册为精灵帧资产。 */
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

    /** 按已规范化的 SHP 文件名直接解析并缓存精灵资产。 */
    private static ResolvedSprite resolveNamedShp(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, ShpFile> sprites,
            Set<String> loadedNames,
            String shpFileName) {
        ShpFile existing = sprites.get(shpFileName);
        if (existing != null) {
            return new ResolvedSprite(existing);
        }
        Optional<RetailMixLibrary.LocatedEntry> found = library.find(shpFileName);
        if (found.isEmpty()) {
            return null;
        }
        ShpFile shp = ShpFile.parse(AssetId.of(AssetKind.SHP, shpFileName), found.get().bytes());
        if (!assets.hasSprite(shp.id())) {
            assets.addSprite(shp);
        }
        sprites.put(shpFileName, shp);
        loadedNames.add(shpFileName);
        return new ResolvedSprite(shp);
    }

    /** 结合规则与美术配置及战区前缀规则解析并加载建筑、地形物或覆盖层 SHP 精灵。 */
    private static ResolvedSprite resolveSprite(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, ShpFile> cache,
            Set<String> loadedNames,
            RetailRuleBundle rules,
            RetailTheaterProfile profile,
            String typeName) {
        List<String> names = rules.objectSpriteCandidates(typeName, profile);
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

    /** 以同一精灵文件作为本体和阴影来源生成并追加精灵放置实例。 */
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

    /** 分别指定本体与阴影精灵文件生成并追加精灵放置实例，默认深度微调为 {@code 0}。 */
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

    /** 分别指定本体精灵、阴影精灵与深度微调值，生成对应的本体与阴影放置实例。 */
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
                zAdjust,
                null);
    }

    /** 分别指定本体精灵、阴影精灵、深度微调值与时钟动画规格，生成对应的本体与阴影放置实例。 */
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
            int zAdjust,
            SpriteAnimation animation) {
        ShpFile bodyShp = bodySprite.file();
        int body = resolveBodyFrame(bodyShp, frame);
        if (body < 0) {
            return;
        }
        ShpFile shadowShp = shadowSprite.file();
        int shadow = -1;
        SpriteAnimation shadowAnim = null;
        if ((shadowShp.frameCount() & 1) == 0 && shadowShp.frameCount() >= 2) {
            int half = shadowShp.frameCount() / 2;
            if (body < half) {
                int candidate = body + half;
                if (candidate < shadowShp.frameCount() && !shadowShp.isBlank(candidate)) {
                    shadow = candidate;
                    if (animation != null
                            && animation.loopStart() + animation.loopLength() <= half) {
                        shadowAnim =
                                new SpriteAnimation(
                                        animation.loopStart() + half,
                                        animation.loopLength(),
                                        animation.initialOffset(),
                                        animation.framesPerSecond(),
                                        animation.pingPong());
                    }
                }
            }
        }
        if (shadow >= 0) {
            SpritePlacement shadowPlacement =
                    new SpritePlacement(
                            worldX,
                            worldY,
                            shadowShp.id(),
                            shadow,
                            MapLayerDepths.SHADOW_Z,
                            MapLayerDepths.SHADOW_PALETTE_ID,
                            elevation,
                            screenOffsetX,
                            screenOffsetY);
            if (shadowAnim != null) {
                shadowPlacement = shadowPlacement.withAnimation(shadowAnim);
            }
            placements.add(shadowPlacement);
        }
        SpritePlacement bodyPlacement =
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
                        zAdjust);
        if (animation != null && bodyShp.frameCount() > 1) {
            bodyPlacement = bodyPlacement.withAnimation(animation);
        }
        placements.add(bodyPlacement);
    }

    /** 检查并校验低矮桥梁覆盖层帧索引在 SHP 中的有效性及非空白状态。 */
    private static int lowBridgeOverlayFrame(ShpFile shp, int frame) {
        if (frame >= 0 && frame < shp.frameCount() && !shp.isBlank(frame)) {
            return frame;
        }
        return -1;
    }

    /** 检查并校验精灵本体帧索引在 SHP 中的有效性及非空白状态。 */
    private static int resolveBodyFrame(ShpFile shp, int frame) {
        if (frame >= 0 && frame < shp.frameCount() && !shp.isBlank(frame)) {
            return frame;
        }
        return -1;
    }

    /** 查询指定等距地图坐标下地表图块的 TMP 斜坡类型编码。 */
    private static int slopeTypeAt(
            ScenarioPadSelector.TerrainGrid grid,
            Map<String, TmpFile> templates,
            RetailMapBounds size,
            int isoX,
            int isoY) {
        if (templates == null || templates.isEmpty()) {
            return 0;
        }
        Optional<RetailIsoCoords.CellIndex> rect = RetailIsoCoords.toRect(isoX, isoY, size);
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
}
