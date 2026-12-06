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

    /**
     * 地图物件与精灵加载汇总结果。
     *
     * @param sprites 生成的地图物件精灵放置列表，永不为 {@code null}
     * @param loadedNames 本次加载注册的精灵与体素缓存资产名称列表，永不为 {@code null}
     * @param overlayCells 成功解析并放置的覆盖层单元格数量
     * @param terrainObjects 解析放置的地形物件数量
     * @param shadows 同步生成的独立阴影精灵实例数量
     * @param skipped 未找到对应精灵或超界而跳过的物件条目数量
     */
    record ObjectAssemblyResult(
            List<SpritePlacement> sprites,
            List<String> loadedNames,
            int overlayCells,
            int terrainObjects,
            int shadows,
            int skipped) {}

    /**
     * 已解析的精灵文件包装。
     *
     * @param file 解析并登记至资产表的 SHP 精灵文件，永不为 {@code null}
     */
    private record ResolvedSprite(ShpFile file) {}

    /**
     * 解析地图上的覆层、地形物件、建筑、预放载具与单位并装配对应精灵放置列表。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @param assets 目标场景资产构建器，不可为 {@code null}
     * @param document 已解析的地图文档，不可为 {@code null}
     * @param profile 战区配置档案，不可为 {@code null}
     * @param grid 全图地形视觉与阻挡栅格，不可为 {@code null}
     * @param templates 已加载的 TMP 地形模板查找表，不可为 {@code null}
     * @param terrainPalette 当前战区地形调色盘资产标识，不可为 {@code null}
     * @return 完成装配的地图物件与统计汇总结果，永不为 {@code null}
     * @throws IOException 读取规则或精灵文件时发生 I/O 错误
     */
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

    /**
     * 解析并缓存指定所属方单位在建筑/单位规则下对应的阵营染色 SHP 调色盘。
     *
     * @param assets 目标场景资产构建器，不可为 {@code null}
     * @param unitPalette 基础单位调色盘，不可为 {@code null}
     * @param housePalettes 所属方名称到已注册调色盘标识的缓存映射，不可为 {@code null}
     * @param rules 合并后的规则 INI 文档，可为 {@code null}
     * @param art 合并后的美术 INI 文档，可为 {@code null}
     * @param owner 单位所属方名称，可为 {@code null}
     * @param typeName 单位规则类型名称
     * @param image 美术条目图像名称
     * @return 应使用的调色盘资产标识，永不为 {@code null}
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

    /**
     * 解析并缓存结合所属方阵营色与地图环境光照的体素单位调色盘。
     *
     * @param assets 目标场景资产构建器，不可为 {@code null}
     * @param unitPalette 基础单位调色盘，不可为 {@code null}
     * @param voxelPalettes 调色盘标识字符串到已注册资产标识的缓存映射，不可为 {@code null}
     * @param lighting 地图环境光计算器，不可为 {@code null}
     * @param rules 合并后的规则 INI 文档，可为 {@code null}
     * @param art 合并后的美术 INI 文档，可为 {@code null}
     * @param owner 单位所属方名称，可为 {@code null}
     * @param typeName 单位规则类型名称
     * @param image 美术条目图像名称
     * @param extraLight 单位或飞行器额外亮度修正
     * @param elevation 单位所处高度层
     * @return 经过染色及环境光调制的调色盘资产标识，永不为 {@code null}
     */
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

    /**
     * 将规则解析得到的 HSV 阵营色转换为渲染器使用的 {@link HouseColorHsv} 值对象。
     *
     * @param color 规则解析层的 HSV 阵营色，不可为 {@code null}
     * @return 渲染器使用的 HSV 阵营色对象，永不为 {@code null}
     */
    private static HouseColorHsv toHouseColorHsv(HouseColorRules.HsvColor color) {
        return new HouseColorHsv(color.hue(), color.saturation(), color.value());
    }

    /**
     * 解析地图 {@code [Units]} 或 {@code [Aircraft]} 节中的预放载具与航空器并装配体素/精灵实例。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @param assets 目标场景资产构建器，不可为 {@code null}
     * @param document 已解析的地图文档，不可为 {@code null}
     * @param profile 战区配置档案，不可为 {@code null}
     * @param grid 全图地形视觉与阻挡栅格，不可为 {@code null}
     * @param rules 合并后的规则 INI 文档，可为 {@code null}
     * @param art 合并后的美术 INI 文档，可为 {@code null}
     * @param unitPalette 基础单位调色盘，不可为 {@code null}
     * @param housePalettes SHP 所属方调色盘缓存，不可为 {@code null}
     * @param voxelPalettes 体素单位调色盘缓存，不可为 {@code null}
     * @param ambientLighting 地图环境光计算器，不可为 {@code null}
     * @param sprites 已缓存精灵映射表，不可为 {@code null}
     * @param loadedNames 已加载资产名集合，不可为 {@code null}
     * @param placements 输出精灵放置列表，不可为 {@code null}
     * @param voxelLighting 可选 VPL 体素光照表，不可为 {@code null}
     * @param sectionName 待读取的地图节名称（如 {@code Units} 或 {@code Aircraft}）
     * @param aircraftOnBridge 航空器是否位于桥梁高度之上
     * @throws IOException 读取模型或精灵资源时发生 I/O 错误
     */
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

    /**
     * 解析地图 {@code [Structures]} 节的预放建筑，包括本体、阴影、常规动画及受损火烟精灵。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @param assets 目标场景资产构建器，不可为 {@code null}
     * @param document 已解析的地图文档，不可为 {@code null}
     * @param profile 战区配置档案，不可为 {@code null}
     * @param grid 全图地形视觉与阻挡栅格，不可为 {@code null}
     * @param rules 合并后的规则 INI 文档，可为 {@code null}
     * @param art 合并后的美术 INI 文档，可为 {@code null}
     * @param terrainPalette 当前战区地形调色盘资产标识，不可为 {@code null}
     * @param unitPalette 基础单位调色盘，不可为 {@code null}
     * @param housePalettes SHP 所属方调色盘缓存，不可为 {@code null}
     * @param sprites 已缓存精灵映射表，不可为 {@code null}
     * @param loadedNames 已加载资产名集合，不可为 {@code null}
     * @param placements 输出精灵放置列表，不可为 {@code null}
     * @throws IOException 读取建筑精灵或动画文件时发生 I/O 错误
     */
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

    /**
     * 为受损建筑挂载规则中定义的火焰挂点与循环火焰精灵。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @param assets 目标场景资产构建器，不可为 {@code null}
     * @param sprites 已缓存精灵映射表，不可为 {@code null}
     * @param loadedNames 已加载资产名集合，不可为 {@code null}
     * @param rules 合并后的规则 INI 文档，可为 {@code null}
     * @param art 合并后的美术 INI 文档，可为 {@code null}
     * @param typeName 建筑规则类型名称
     * @param image 美术条目图像名称
     * @param isoX 建筑等距网格 X 坐标
     * @param isoY 建筑等距网格 Y 坐标
     * @param worldX 建筑世界连续 X 坐标
     * @param worldY 建筑世界连续 Y 坐标
     * @param elevation 建筑所处高度层
     * @param placements 输出精灵放置列表，不可为 {@code null}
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

    /**
     * 根据火焰动画美术节的 {@code AltPalette} 配置选择火焰渲染使用的调色盘标识。
     *
     * @param fireArt 火焰动画的美术节容器，不可为 {@code null}
     * @return 使用备用调色盘时返回单位调色盘标识，否则返回默认动画调色盘标识
     */
    private static AssetId firePalette(Optional<IniSection> fireArt) {
        if (fireArt.isPresent() && !fireArt.get().get("AltPalette").orElse("").isBlank()) {
            return RetailSceneAssets.UNIT_PALETTE_ID;
        }
        return MapLayerDepths.ANIM_PALETTE_ID;
    }

    /**
     * 从零售 MIX 资产库按需加载体素法线查表调色盘 {@code voxels.vpl}。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @return 解析后的 VPL 光照表容器；资产缺失时为空
     */
    private static Optional<VplFile> loadVoxelLighting(RetailMixLibrary library) {
        Optional<RetailMixLibrary.LocatedEntry> entry = library.find("voxels.vpl");
        if (entry.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(VplFile.parse(entry.get().bytes()));
    }

    /**
     * 按图像名称与朝向查找或光栅化体素模型（VXL + 可选 HVA），并注册为精灵帧资产。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @param assets 目标场景资产构建器，不可为 {@code null}
     * @param cache 已生成体素精灵缓存表，不可为 {@code null}
     * @param loadedNames 已加载资产名集合，不可为 {@code null}
     * @param image 体素模型逻辑文件名（不含扩展名）
     * @param direction 256 级离散朝向角
     * @param voxelLighting 可选 VPL 光照表，不可为 {@code null}
     * @param shadowSection 单独投射阴影的部件索引，或负数表示常规模式
     * @return 解析并注册后的体素光栅精灵包装；缺少 VXL 或无可见像素时返回 {@code null}
     */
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

    /**
     * 按逻辑图像名称直接解析并缓存对应的 SHP 精灵资产。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @param assets 目标场景资产构建器，不可为 {@code null}
     * @param sprites 已缓存精灵映射表，不可为 {@code null}
     * @param loadedNames 已加载资产名集合，不可为 {@code null}
     * @param image 精灵逻辑名称，不可为 {@code null}
     * @return 解析并注册后的精灵文件包装；资产不存在时返回 {@code null}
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
     * 结合规则与美术配置及战区前缀规则解析并加载建筑、地形物或覆盖层 SHP 精灵。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @param assets 目标场景资产构建器，不可为 {@code null}
     * @param cache 已缓存精灵映射表，不可为 {@code null}
     * @param loadedNames 已加载资产名集合，不可为 {@code null}
     * @param rules 合并后的规则 INI 文档，可为 {@code null}
     * @param art 合并后的美术 INI 文档，可为 {@code null}
     * @param profile 战区配置档案，不可为 {@code null}
     * @param typeName 物件规则类型名称，不可为 {@code null}
     * @return 解析并注册后的精灵文件包装；未找到可用候选文件时返回 {@code null}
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

    /**
     * 以同一精灵文件作为本体和阴影来源生成并追加精灵放置实例。
     *
     * @param placements 输出精灵放置列表，不可为 {@code null}
     * @param worldX 世界连续 X 坐标
     * @param worldY 世界连续 Y 坐标
     * @param sprite 同时提供本体与阴影帧的精灵包装，不可为 {@code null}
     * @param frame 本体帧索引
     * @param elevation 实体基准高度层
     * @param palette 调色盘资产标识，不可为 {@code null}
     * @param screenOffsetX 额外屏幕横向像素偏移
     * @param screenOffsetY 额外屏幕纵向像素偏移
     * @param bodyZ 本体精灵层深度基准值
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
     * 分别指定本体与阴影精灵文件生成并追加精灵放置实例，默认深度微调为 {@code 0}。
     *
     * @param placements 输出精灵放置列表，不可为 {@code null}
     * @param worldX 世界连续 X 坐标
     * @param worldY 世界连续 Y 坐标
     * @param bodySprite 本体精灵文件包装，不可为 {@code null}
     * @param shadowSprite 提供阴影帧的精灵文件包装，不可为 {@code null}
     * @param frame 本体帧索引
     * @param elevation 实体基准高度层
     * @param palette 调色盘资产标识，不可为 {@code null}
     * @param screenOffsetX 额外屏幕横向像素偏移
     * @param screenOffsetY 额外屏幕纵向像素偏移
     * @param bodyZ 本体精灵层深度基准值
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

    /**
     * 分别指定本体精灵、阴影精灵与深度微调值，生成对应的本体与阴影放置实例。
     *
     * @param placements 输出精灵放置列表，不可为 {@code null}
     * @param worldX 世界连续 X 坐标
     * @param worldY 世界连续 Y 坐标
     * @param bodySprite 本体精灵文件包装，不可为 {@code null}
     * @param shadowSprite 提供阴影帧的精灵文件包装，不可为 {@code null}
     * @param frame 本体帧索引
     * @param elevation 实体基准高度层
     * @param palette 调色盘资产标识，不可为 {@code null}
     * @param screenOffsetX 额外屏幕横向像素偏移
     * @param screenOffsetY 额外屏幕纵向像素偏移
     * @param bodyZ 本体精灵层深度基准值
     * @param zAdjust 叠加在纵向排序深度上的微调像素偏移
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

    /**
     * 检查并校验低矮桥梁覆盖层帧索引在 SHP 中的有效性及非空白状态。
     *
     * @param shp SHP 精灵文件，不可为 {@code null}
     * @param frame 目标帧索引
     * @return 若帧索引合法且该帧非空则返回原帧号，否则返回 {@code -1}
     */
    private static int lowBridgeOverlayFrame(ShpFile shp, int frame) {
        if (frame >= 0 && frame < shp.frameCount() && !shp.isBlank(frame)) {
            return frame;
        }
        return -1;
    }

    /**
     * 检查并校验精灵本体帧索引在 SHP 中的有效性及非空白状态。
     *
     * @param shp SHP 精灵文件，不可为 {@code null}
     * @param frame 目标帧索引
     * @return 若帧索引合法且该帧非空则返回原帧号，否则返回 {@code -1}
     */
    private static int resolveBodyFrame(ShpFile shp, int frame) {
        if (frame >= 0 && frame < shp.frameCount() && !shp.isBlank(frame)) {
            return frame;
        }
        return -1;
    }

    /**
     * 查询指定等距地图坐标下地表图块的 TMP 斜坡类型编码。
     *
     * @param grid 全图地形视觉与阻挡栅格，不可为 {@code null}
     * @param templates 已加载的 TMP 地形模板查找表，可为 {@code null}
     * @param size 地图尺寸描述符，不可为 {@code null}
     * @param isoX 等距横向坐标
     * @param isoY 等距纵向坐标
     * @return TMP 斜坡类型编号；查无模板、越界或无斜坡数据时返回 {@code 0}
     */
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

    /**
     * 按传入顺序查找并合并多个 INI 资源文件为单一 {@link IniDocument}。
     *
     * @param library 零售 MIX 资产库，不可为 {@code null}
     * @param names 待依次叠加的 INI 条目文件名列表
     * @return 合并后的 INI 文档；未找到任何文件时返回 {@code null}
     * @throws IOException 解析 INI 文本内容时发生 I/O 错误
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
     * 判断字符串是否为可带前导负号的十进制整数文本。
     *
     * @param raw 待检查的字符串，不可为 {@code null}
     * @return 若为合法十进制整数格式则返回 {@code true}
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
}
