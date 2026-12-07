package org.openra2.client.scenario;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.VplFile;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.client.audio.RetailSoundBank;
import org.openra2.client.audio.SoundBank;
import org.openra2.client.retail.RetailMapLoader;
import org.openra2.client.retail.RetailMapSession;
import org.openra2.client.retail.RetailRuleLoader;
import org.openra2.client.ui.HudOverlayAssets;
import org.openra2.client.ui.RadarMinimapAssets;
import org.openra2.client.ui.RetailUiAssets;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.mod.retail.RetailContentProvider;
import org.openra2.mod.retail.RetailContentProviders;
import org.openra2.mod.retail.RetailIsoCoords;
import org.openra2.mod.retail.RetailMapBounds;
import org.openra2.mod.retail.RetailMapSpec;
import org.openra2.mod.retail.RetailRuleBundle;
import org.openra2.mod.retail.RetailTheaterProfile;
import org.openra2.renderer.palette.ShadowPalette;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.IsoSceneBinding;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.renderer.scene.ShroudOverlayAssets;
import org.openra2.renderer.scene.SpriteAnimation;
import org.openra2.renderer.voxel.VoxelRaster;
import org.openra2.renderer.voxel.VoxelRasterizer;
import org.openra2.sim.campaign.EliminatePlayerObjective;
import org.openra2.sim.campaign.Mission;
import org.openra2.sim.campaign.SyntheticMission;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.openra2.sim.world.GridGameMap;

/** 从本机零售 RA2/YR 目录、官方地图与 {@link RetailContentProvider} SPI 在运行时原生装配完整可玩场景。 */
public final class RetailScenarioLoader {

    /** 官方零售场景开局默认资金。 */
    public static final int DEFAULT_STARTING_CREDITS = 10_000;

    private static final int MAP_BACKGROUND_ARGB = 0xFF000000;

    /** 禁止实例化。 */
    private RetailScenarioLoader() {}

    /**
     * 使用默认 {@link RetailContentProvider} 从给定零售目录与地图名加载官方零售可玩场景。
     *
     * @param retailDirectory 零售资源目录（支持包含 {@code Game/ra2.mix} 的上级目录），不得为 {@code null}
     * @param mapName 地图逻辑名；为 {@code null} 时按默认候选顺序查找官方地图
     * @return 装配完毕的可玩场景，永不为 {@code null}
     * @throws NullPointerException 若 {@code retailDirectory} 为 {@code null}
     * @throws IOException 若读取零售文件失败
     * @throws AssetFormatException 若 MIX、地图、INI 或必需侧边栏界面资源缺失/损坏
     * @throws IllegalStateException 若零售目录无效、找不到地图或内容提供者未注册
     */
    public static PlayableScenario load(Path retailDirectory, String mapName) throws IOException {
        Objects.requireNonNull(retailDirectory, "retailDirectory");
        Path root = RetailPaths.require(retailDirectory);
        RetailMixLibrary library = RetailMixLibrary.open(root);
        RetailContentProvider provider = RetailContentProviders.requireDefault();
        return load(library, root, mapName, provider);
    }

    /**
     * 从已打开的零售 MIX 资源库与内容提供者装配官方零售可玩场景。
     *
     * @param library 已打开的零售 MIX 库，不得为 {@code null}
     * @param retailDirectory 已规范化的零售根目录，不得为 {@code null}
     * @param mapName 地图逻辑名；为 {@code null} 时按默认候选查找
     * @param provider 零售内容提供者，不得为 {@code null}
     * @return 装配完毕的可玩场景，永不为 {@code null}
     * @throws NullPointerException 若任一必选参数为 {@code null}
     * @throws IOException 若读取失败
     * @throws AssetFormatException 若必需的原版资产、规则或侧边栏界面条目缺失
     */
    public static PlayableScenario load(
            RetailMixLibrary library,
            Path retailDirectory,
            String mapName,
            RetailContentProvider provider)
            throws IOException {
        Objects.requireNonNull(library, "library");
        Objects.requireNonNull(retailDirectory, "retailDirectory");
        Objects.requireNonNull(provider, "provider");
        RetailRuleBundle ruleBundle = RetailRuleLoader.load(library, provider);
        Rules rules =
                ruleBundle.rules().orElseThrow(() -> new IllegalStateException("内容提供者未能产出完整模拟规则表"));
        RetailSceneAssets.Bundle retailWorld = RetailSceneAssets.load(library);
        MemorySceneAssets.Builder assetsBuilder = retailWorld.assets().toBuilder();
        int credits = startingCredits(rules, ruleBundle);
        SyntheticWorldSpec baseSpec = SyntheticWorldSpec.placement(credits);
        RetailMapSession mapSession =
                RetailMapLoader.load(
                        library,
                        retailDirectory,
                        mapName,
                        baseSpec,
                        assetsBuilder,
                        provider,
                        ruleBundle);
        HudOverlayAssets.register(assetsBuilder);
        ShroudOverlayAssets.register(assetsBuilder);
        RadarMinimapAssets.register(assetsBuilder);
        if (!assetsBuilder.hasPalette(ShadowPalette.ID)) {
            assetsBuilder.addPalette(ShadowPalette.create());
        }
        IsoSceneBinding binding =
                buildSceneBinding(
                        library,
                        assetsBuilder,
                        ruleBundle,
                        rules,
                        retailWorld,
                        mapSession.mapSpec().theater());
        RetailUiAssets.Bundle uiBundle =
                RetailUiAssets.load(
                        library,
                        assetsBuilder,
                        cameoBindings(ruleBundle),
                        productionTicksByType(rules));

        SyntheticWorldSpec skirmishSpec = resolveSkirmishSpec(mapSession, credits);
        Mission mission = null;
        if (skirmishSpec.playerCount() >= 2) {
            mission =
                    new SyntheticMission(
                            "skirmish-" + mapSession.located().logicalName(),
                            mapSession.mapSpec().displayName(),
                            skirmishSpec,
                            rules,
                            0,
                            List.of(
                                    new EliminatePlayerObjective(
                                            "eliminate-p1", "Destroy all enemy forces", 0, 1)));
        }

        int startCellX = skirmishSpec.startingCellX(0);
        int startCellY = skirmishSpec.startingCellY(0);
        float focusX = mapSession.appearance().displayX(startCellX, startCellY);
        float focusY = mapSession.appearance().displayY(startCellX, startCellY);
        int focusElevation =
                mapSession
                        .appearance()
                        .placement(startCellX, startCellY)
                        .map(CellPlacement::elevation)
                        .orElse(0);
        String displayName = mapSession.mapSpec().displayName();
        SoundBank soundBank = RetailSoundBank.open(library, ruleBundle.audioCatalog());
        return new PlayableScenario(
                "OpenRA2 - " + displayName,
                mapSession.located().logicalName(),
                mapSession.mapSpec().theater().theater(),
                skirmishSpec,
                rules,
                mapSession.map(),
                mapSession.appearance(),
                uiBundle.assets(),
                uiBundle.assets(),
                binding,
                mapSession.mapObjects(),
                uiBundle.skin(),
                uiBundle.cameosByType(),
                focusX,
                focusY,
                focusElevation,
                MAP_BACKGROUND_ARGB,
                0,
                mission,
                mapSession.lightingMap(),
                soundBank,
                PlayableAreaBounds.fromLocalSize(
                        mapSession.mapSpec().size(), mapSession.mapSpec().localSize()));
    }

    /** 根据官方地图 {@code [Waypoints]} 0/1 构造双人遭遇战出生点规格；若地图唯一可行走格不足两格则回退嵌入式单人规格。 */
    private static SyntheticWorldSpec resolveSkirmishSpec(
            RetailMapSession mapSession, int startingCredits) {
        SyntheticWorldSpec embedded = mapSession.embeddedSpec();
        GridGameMap map = mapSession.map();
        RetailMapBounds bounds = mapSession.mapSpec().size();
        int[] p0 =
                resolveWaypointCell(
                        mapSession.mapSpec().waypoints(),
                        0,
                        bounds,
                        map,
                        embedded.startingCellX(0),
                        embedded.startingCellY(0));
        int[] p1 =
                resolveWaypointCell(
                        mapSession.mapSpec().waypoints(),
                        1,
                        bounds,
                        map,
                        Math.max(0, map.width() - 2 - p0[0]),
                        Math.max(0, map.height() - 2 - p0[1]));
        if (p1[0] == p0[0] && p1[1] == p0[1]) {
            p1 =
                    nearestWalkableDistinct(
                            map,
                            Math.max(0, map.width() - 2 - p0[0]),
                            Math.max(0, map.height() - 2 - p0[1]),
                            p0[0],
                            p0[1]);
        }
        if (p1 == null) {
            return embedded;
        }
        return new SyntheticWorldSpec(
                embedded.mapId(),
                map.width(),
                map.height(),
                new int[] {0, 1},
                new int[] {p0[0], p1[0]},
                new int[] {p0[1], p1[1]},
                embedded.randomSeed(),
                startingCredits,
                new int[0],
                new int[0]);
    }

    /** 把指定路径点转换为零售地图内最近的可行走单元格。 */
    private static int[] resolveWaypointCell(
            List<RetailMapSpec.Waypoint> waypoints,
            int waypointIndex,
            RetailMapBounds bounds,
            GridGameMap map,
            int fallbackX,
            int fallbackY) {
        int targetX = clampInt(fallbackX, 0, map.width() - 1);
        int targetY = clampInt(fallbackY, 0, map.height() - 1);
        for (int i = 0; i < waypoints.size(); i++) {
            RetailMapSpec.Waypoint wp = waypoints.get(i);
            if (wp.index() == waypointIndex) {
                Optional<RetailIsoCoords.CellIndex> cell =
                        RetailIsoCoords.toRect(wp.isoX(), wp.isoY(), bounds);
                if (cell.isPresent() && map.inBounds(cell.get().cellX(), cell.get().cellY())) {
                    targetX = cell.get().cellX();
                    targetY = cell.get().cellY();
                }
                break;
            }
        }
        int[] snapped = nearestWalkableDistinct(map, targetX, targetY, -1, -1);
        return snapped != null ? snapped : new int[] {targetX, targetY};
    }

    /** 按距离从近到远搜索可行走且不同于排除格的单元格。 */
    private static int[] nearestWalkableDistinct(
            GridGameMap map, int anchorX, int anchorY, int excludeX, int excludeY) {
        int bestX = -1;
        int bestY = -1;
        int bestDist = Integer.MAX_VALUE;
        for (int y = 0; y < map.height(); y++) {
            for (int x = 0; x < map.width(); x++) {
                if ((x == excludeX && y == excludeY)
                        || !GridGameMap.isWalkableTerrain(map.terrainId(x, y))) {
                    continue;
                }
                int dist = Math.abs(x - anchorX) + Math.abs(y - anchorY);
                if (dist < bestDist) {
                    bestDist = dist;
                    bestX = x;
                    bestY = y;
                }
            }
        }
        return bestX >= 0 ? new int[] {bestX, bestY} : null;
    }

    /** 构造官方地图场景单位、步兵序列、体素载具与全部建筑精灵（含 {@code Buildup} 建造动画）的完整绑定。 */
    private static IsoSceneBinding buildSceneBinding(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailRuleBundle ruleBundle,
            Rules rules,
            RetailSceneAssets.Bundle retailWorld,
            RetailTheaterProfile theater) {
        int defaultId = rules.unitTypeIds()[0];
        int plantId = ruleBundle.unitTypeId("GAPOWR").orElse(-1);
        int barracksId = ruleBundle.unitTypeId("GAPILE").orElse(-1);
        Set<String> startingVehicles = Set.of("AMCV", "SMCV", "PCV", "CMIN", "HARV", "HORV");

        Optional<VplFile> voxelLighting = loadVoxelLighting(library);
        Map<AssetId, ShpSprite> loadedShps = new HashMap<>();
        loadedShps.put(retailWorld.powerPlant().sprite().id(), retailWorld.powerPlant().sprite());
        loadedShps.put(retailWorld.barracks().sprite().id(), retailWorld.barracks().sprite());
        if (retailWorld.powerPlant().overlay() != null) {
            loadedShps.put(
                    retailWorld.powerPlant().overlay().id(), retailWorld.powerPlant().overlay());
        }
        if (retailWorld.barracks().overlay() != null) {
            loadedShps.put(retailWorld.barracks().overlay().id(), retailWorld.barracks().overlay());
        }
        ShpSprite giFallback = retailWorld.assets().sprite(RetailSceneAssets.GI_SPRITE_ID);
        loadedShps.put(RetailSceneAssets.GI_SPRITE_ID, giFallback);
        Map<String, AssetId> voxelSprites = new HashMap<>();

        IsoSceneBinding.Builder builder =
                IsoSceneBinding.builder()
                        .tileset(RetailSceneAssets.TILESET_ID)
                        .terrainPalette(RetailSceneAssets.TERRAIN_PALETTE_ID)
                        .maxTileColumn(RetailSceneAssets.BLOCKED_COLUMN)
                        .defaultSprite(
                                RetailSceneAssets.GI_SPRITE_ID,
                                0,
                                RetailSceneAssets.UNIT_PALETTE_ID);

        int[] typeIds = rules.unitTypeIds();
        for (int i = 0; i < typeIds.length; i++) {
            int typeId = typeIds[i];
            String logicalId = ruleBundle.unitLogicalId(typeId).orElse("");
            if (logicalId.isEmpty()) {
                continue;
            }
            UnitRules unitRules = rules.unit(typeId);
            if (unitRules.isStructure()) {
                bindStructureType(
                        builder,
                        library,
                        assets,
                        ruleBundle,
                        theater,
                        retailWorld,
                        loadedShps,
                        typeId,
                        logicalId,
                        unitRules,
                        typeId == plantId,
                        typeId == barracksId,
                        typeId == defaultId);
                continue;
            }

            Optional<RetailRuleBundle.InfantrySequence> sequenceOpt =
                    ruleBundle.infantrySequence(logicalId);
            if (sequenceOpt.isPresent()) {
                bindInfantryType(
                        builder,
                        library,
                        assets,
                        ruleBundle,
                        theater,
                        giFallback,
                        loadedShps,
                        typeId,
                        logicalId,
                        sequenceOpt.get());
                continue;
            }

            if (ruleBundle.isPlayableBuildItem(logicalId) || startingVehicles.contains(logicalId)) {
                bindVehicleType(
                        builder,
                        library,
                        assets,
                        ruleBundle,
                        theater,
                        loadedShps,
                        voxelSprites,
                        voxelLighting,
                        typeId,
                        logicalId,
                        startingVehicles.contains(logicalId));
            }
        }
        return builder.singleSpriteBuildings(true).build();
    }

    /** 绑定单个建筑类型（常态主体、活动动画、可选建造展开动画及阴影）。 */
    private static void bindStructureType(
            IsoSceneBinding.Builder builder,
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailRuleBundle ruleBundle,
            RetailTheaterProfile theater,
            RetailSceneAssets.Bundle retailWorld,
            Map<AssetId, ShpSprite> loadedShps,
            int typeId,
            String logicalId,
            UnitRules unitRules,
            boolean isPowerPlant,
            boolean isBarracks,
            boolean isFallbackDefault) {
        List<String> buildupCandidates = ruleBundle.structureBuildupCandidates(logicalId, theater);
        ShpSprite buildupShp = tryLoadFirstShp(library, assets, loadedShps, buildupCandidates);
        IsoSceneBinding.BuildupAnimSpec buildupSpec = toBuildupSpec(buildupShp);

        int offsetX =
                IsoSceneBinding.foundationScreenOffsetX(
                        unitRules.footprintWidth(), unitRules.footprintHeight());
        int offsetY =
                IsoSceneBinding.foundationScreenOffsetY(
                        unitRules.footprintWidth(), unitRules.footprintHeight());
        if (isPowerPlant || isBarracks) {
            RetailSceneAssets.ResolvedBuilding structure =
                    isPowerPlant ? retailWorld.powerPlant() : retailWorld.barracks();
            mapStructureBinding(builder, typeId, structure, buildupSpec, offsetX, offsetY);
            return;
        }

        List<String> images = ruleBundle.structureImages(logicalId, false, false);
        List<String> bodyCandidates = new ArrayList<>();
        if (!images.isEmpty()) {
            String primaryImage = images.get(0);
            bodyCandidates.addAll(ruleBundle.objectSpriteCandidates(primaryImage, theater));
            bodyCandidates.add(ruleBundle.shpFileName(primaryImage));
        }
        bodyCandidates.addAll(ruleBundle.objectSpriteCandidates(logicalId, theater));
        ShpSprite bodyShp = tryLoadFirstShp(library, assets, loadedShps, bodyCandidates);
        if (bodyShp != null) {
            int bodyFrame =
                    clampFrame(
                            ruleBundle.structureBodyFrame(bodyShp.frameCount(), false),
                            bodyShp.frameCount());
            int bodyShadowOffset = spriteShadowOffset(bodyShp, bodyFrame);
            List<IsoSceneBinding.StructureLayer> layers =
                    structureLayers(
                            library,
                            assets,
                            ruleBundle,
                            theater,
                            loadedShps,
                            logicalId,
                            bodyShp.id(),
                            images);
            builder.mapLayeredStructureType(
                    typeId,
                    bodyShp.id(),
                    bodyFrame,
                    RetailSceneAssets.UNIT_PALETTE_ID,
                    layers,
                    buildupSpec,
                    bodyShadowOffset,
                    offsetX,
                    offsetY);
            return;
        }

        if (ruleBundle.isPlayableBuildItem(logicalId)
                || isFallbackDefault
                || logicalId.endsWith("CNST")
                || logicalId.endsWith("REFN")) {
            RetailSceneAssets.ResolvedBuilding fallback =
                    (unitRules.powerSupplied() > 0
                                    || logicalId.endsWith("POWR")
                                    || logicalId.endsWith("REFN"))
                            ? retailWorld.powerPlant()
                            : retailWorld.barracks();
            mapStructureBinding(builder, typeId, fallback, buildupSpec, offsetX, offsetY);
        }
    }

    /**
     * 收集建筑主体之外的全部附加图层：先是 {@code BibShape} 地基，再是 {@code structureImages} 中主体之后的每一个活动动画（{@code
     * IdleAnim}、{@code SuperAnim}、{@code ActiveAnim}…{@code ActiveAnimFour}）。
     *
     * <p>此前只绑定第一个叠加动画且从不加载地基，导致苏军战车工厂缺少出口坡道、盟军战车工厂与苏军建造厂缺少第二个活动动画部件。 与主体解析到同一 SHP 的条目（艺术节 {@code
     * Image} 别名）会被跳过，避免主体被当作动画重复叠画。
     */
    private static List<IsoSceneBinding.StructureLayer> structureLayers(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailRuleBundle ruleBundle,
            RetailTheaterProfile theater,
            Map<AssetId, ShpSprite> loadedShps,
            String logicalId,
            AssetId bodyId,
            List<String> images) {
        List<IsoSceneBinding.StructureLayer> layers = new ArrayList<>();
        Optional<String> bib = ruleBundle.structureBibShape(logicalId);
        if (bib.isPresent()) {
            ShpSprite bibShp =
                    tryLoadFirstShp(
                            library,
                            assets,
                            loadedShps,
                            imageCandidates(ruleBundle, theater, bib.get()));
            if (bibShp != null && !bibShp.id().equals(bodyId)) {
                int frame =
                        clampFrame(
                                ruleBundle.structureBodyFrame(bibShp.frameCount(), false),
                                bibShp.frameCount());
                layers.add(new IsoSceneBinding.StructureLayer(bibShp.id(), frame, null, 0, true));
            }
        }
        for (int i = 1; i < images.size(); i++) {
            String animName = images.get(i);
            ShpSprite animShp =
                    tryLoadFirstShp(
                            library,
                            assets,
                            loadedShps,
                            imageCandidates(ruleBundle, theater, animName));
            if (animShp == null || animShp.id().equals(bodyId)) {
                continue;
            }
            int fc = animShp.frameCount();
            int loopFrames = (fc >= 2 && (fc & 1) == 0) ? fc / 2 : fc;
            int frame = clampFrame(ruleBundle.structureAnimLoopFrame(animName, fc), loopFrames);
            SpriteAnimation animation = null;
            if (loopFrames > 1) {
                animation =
                        new SpriteAnimation(
                                0,
                                loopFrames,
                                Math.floorMod(frame, loopFrames),
                                (float) ruleBundle.animRateFps(animName));
            }
            layers.add(
                    new IsoSceneBinding.StructureLayer(
                            animShp.id(),
                            frame,
                            animation,
                            ruleBundle.structureAnimZAdjust(logicalId, animName),
                            false));
        }
        return List.copyOf(layers);
    }

    /** 给出某逻辑图像名的 SHP 候选文件名（剧院专用、通用回退与原名）。 */
    private static List<String> imageCandidates(
            RetailRuleBundle ruleBundle, RetailTheaterProfile theater, String imageName) {
        List<String> candidates =
                new ArrayList<>(ruleBundle.objectSpriteCandidates(imageName, theater));
        candidates.add(ruleBundle.shpFileName(imageName));
        return candidates;
    }

    /** 绑定步兵单位及其 8 方向待机/行走动作序列（在包含完整序列帧的 SHP 上启用动作切换，迷你回退精灵保持静态帧）。 */
    private static void bindInfantryType(
            IsoSceneBinding.Builder builder,
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailRuleBundle ruleBundle,
            RetailTheaterProfile theater,
            ShpSprite giFallback,
            Map<AssetId, ShpSprite> loadedShps,
            int typeId,
            String logicalId,
            RetailRuleBundle.InfantrySequence seq) {
        String imageName = ruleBundle.unitImageName(logicalId);
        List<String> candidates = new ArrayList<>();
        candidates.addAll(ruleBundle.objectSpriteCandidates(logicalId, theater));
        candidates.add(ruleBundle.shpFileName(imageName));
        candidates.addAll(ruleBundle.objectSpriteCandidates(imageName, theater));
        ShpSprite shp = tryLoadFirstShp(library, assets, loadedShps, candidates);
        if (shp == null) {
            shp = giFallback;
        }
        int fc = shp.frameCount();
        int half = (fc >= 2 && (fc & 1) == 0) ? fc / 2 : fc;
        int readyCount = Math.max(1, seq.readyCount());
        int walkCount = Math.max(1, seq.walkCount());
        int readyMax = seq.readyStart() + 7 * seq.readyFacingStride() + readyCount - 1;
        int walkMax = seq.walkStart() + 7 * seq.walkFacingStride() + walkCount - 1;
        int maxSeqFrame = Math.max(readyMax, walkMax);
        if (fc >= 16 && (seq.readyStart() < half || seq.walkStart() < half)) {
            int bodyFrameCount = (fc >= 2 && (fc & 1) == 0 && maxSeqFrame < half) ? half : fc;
            int shadowOffset =
                    (bodyFrameCount == half && (fc & 1) == 0 && !isRangeBlank(shp, half, half))
                            ? half
                            : 0;
            IsoSceneBinding.InfantryAnimSpec animSpec =
                    new IsoSceneBinding.InfantryAnimSpec(
                            seq.readyStart(),
                            readyCount,
                            seq.readyFacingStride(),
                            seq.walkStart(),
                            walkCount,
                            seq.walkFacingStride(),
                            12.0f,
                            bodyFrameCount,
                            shadowOffset);
            builder.mapInfantryType(typeId, shp.id(), RetailSceneAssets.UNIT_PALETTE_ID, animSpec);
        } else {
            builder.mapType(typeId, shp.id(), 0, RetailSceneAssets.UNIT_PALETTE_ID);
        }
    }

    /** 绑定体素或 SHP 载具单位，对 VXL 模型按 32 离散朝向预烘焙为 64 帧（前 32 帧本体 + 后 32 帧阴影）。 */
    private static void bindVehicleType(
            IsoSceneBinding.Builder builder,
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailRuleBundle ruleBundle,
            RetailTheaterProfile theater,
            Map<AssetId, ShpSprite> loadedShps,
            Map<String, AssetId> voxelSprites,
            Optional<VplFile> voxelLighting,
            int typeId,
            String logicalId,
            boolean isStartingFallback) {
        String imageName = ruleBundle.unitImageName(logicalId);
        String stem = stemLower(imageName);
        if (ruleBundle.unitIsVoxel(logicalId, imageName) && !stem.isEmpty()) {
            int shadowSection = ruleBundle.voxelShadowSection(logicalId, imageName);
            AssetId packedVoxelId =
                    resolveVoxelFacingsSprite(
                            library, assets, voxelSprites, stem, voxelLighting, shadowSection);
            if (packedVoxelId != null) {
                builder.mapTypeWithFacings(
                        typeId, packedVoxelId, 32, RetailSceneAssets.UNIT_PALETTE_ID, 32);
                return;
            }
        }
        List<String> candidates = new ArrayList<>();
        candidates.addAll(ruleBundle.objectSpriteCandidates(logicalId, theater));
        candidates.add(ruleBundle.shpFileName(imageName));
        candidates.addAll(ruleBundle.objectSpriteCandidates(imageName, theater));
        ShpSprite shp = tryLoadFirstShp(library, assets, loadedShps, candidates);
        if (shp != null) {
            int fc = shp.frameCount();
            int facings = fc >= 32 ? 32 : (fc >= 16 ? 16 : (fc >= 8 ? 8 : 0));
            if (facings > 1) {
                int shadowOff =
                        ((fc & 1) == 0 && fc >= facings * 2 && !isRangeBlank(shp, fc / 2, fc / 2))
                                ? fc / 2
                                : 0;
                builder.mapTypeWithFacings(
                        typeId, shp.id(), facings, RetailSceneAssets.UNIT_PALETTE_ID, shadowOff);
            } else {
                builder.mapType(typeId, shp.id(), 0, RetailSceneAssets.UNIT_PALETTE_ID);
            }
            return;
        }
        if (isStartingFallback) {
            builder.mapType(
                    typeId, RetailSceneAssets.GI_SPRITE_ID, 0, RetailSceneAssets.UNIT_PALETTE_ID);
        }
    }

    /** 把已解析建筑（含可选顶层时钟动画及建造展开序列）以多图层绑定映射到构建器，并应用地基对齐屏幕偏移。 */
    private static void mapStructureBinding(
            IsoSceneBinding.Builder builder,
            int typeId,
            RetailSceneAssets.ResolvedBuilding structure,
            IsoSceneBinding.BuildupAnimSpec buildupSpec,
            int offsetX,
            int offsetY) {
        List<IsoSceneBinding.StructureLayer> layers = new ArrayList<>();
        if (structure.overlay() != null) {
            SpriteAnimation overlayAnimation = null;
            int fc = structure.overlay().frameCount();
            int loopFrames = (fc >= 2 && (fc & 1) == 0) ? fc / 2 : fc;
            if (loopFrames > 1) {
                overlayAnimation =
                        new SpriteAnimation(
                                0,
                                loopFrames,
                                Math.floorMod(structure.overlayFrame(), loopFrames),
                                15.0f);
            }
            layers.add(
                    new IsoSceneBinding.StructureLayer(
                            structure.overlay().id(),
                            structure.overlayFrame(),
                            overlayAnimation,
                            0,
                            false));
        }
        int shadowOffset = spriteShadowOffset(structure.sprite(), structure.frame());
        builder.mapLayeredStructureType(
                typeId,
                structure.sprite().id(),
                structure.frame(),
                RetailSceneAssets.UNIT_PALETTE_ID,
                layers,
                buildupSpec,
                shadowOffset,
                offsetX,
                offsetY);
    }

    /** 构造建筑建造展开动画规格；若无有效多帧动画则返回 {@code null}。 */
    private static IsoSceneBinding.BuildupAnimSpec toBuildupSpec(ShpSprite buildupShp) {
        if (buildupShp == null || buildupShp.frameCount() <= 1) {
            return null;
        }
        int fc = buildupShp.frameCount();
        int bodyFrames = (fc >= 2 && (fc & 1) == 0) ? fc / 2 : fc;
        int shadowOffset =
                (fc >= 2 && (fc & 1) == 0 && !isRangeBlank(buildupShp, bodyFrames, bodyFrames))
                        ? bodyFrames
                        : 0;
        return new IsoSceneBinding.BuildupAnimSpec(
                buildupShp.id(), bodyFrames, 15.0f, shadowOffset);
    }

    /** 检查静态建筑帧是否存在配对的下半区阴影帧。 */
    private static int spriteShadowOffset(ShpSprite sprite, int bodyFrame) {
        int fc = sprite.frameCount();
        if (fc >= 2 && (fc & 1) == 0) {
            int half = fc / 2;
            int shadowFrame = bodyFrame + half;
            if (bodyFrame >= 0
                    && bodyFrame < half
                    && shadowFrame < fc
                    && !isBlankFrame(sprite, shadowFrame)) {
                return half;
            }
        }
        return 0;
    }

    /** 按候选名顺序查找并缓存 TS/RA2 SHP 文件；跳过缺失或旧版非 TS/RA2 格式的条目。 */
    private static ShpSprite tryLoadFirstShp(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<AssetId, ShpSprite> cache,
            List<String> candidates) {
        for (int i = 0; i < candidates.size(); i++) {
            String name = candidates.get(i);
            if (name == null || name.isBlank()) {
                continue;
            }
            Optional<RetailMixLibrary.LocatedEntry> entry = library.find(name);
            if (entry.isEmpty()) {
                continue;
            }
            AssetId id = AssetId.of(AssetKind.SHP, entry.get().entryName());
            ShpSprite cached = cache.get(id);
            if (cached != null) {
                return cached;
            }
            try {
                ShpFile shp = ShpFile.parse(id, entry.get().bytes());
                if (!assets.hasSprite(id)) {
                    assets.addSprite(shp);
                }
                cache.put(id, shp);
                return shp;
            } catch (AssetFormatException ignored) {
                // 个别遗留 INI 条目可能引用非 TS/RA2 规格精灵，平滑继续匹配下一个候选或回退
            }
        }
        return null;
    }

    /** 从零售库加载可选的 {@code voxels.vpl} 体素光照查找表。 */
    private static Optional<VplFile> loadVoxelLighting(RetailMixLibrary library) {
        Optional<RetailMixLibrary.LocatedEntry> entry = library.findFirst(List.of("voxels.vpl"));
        if (entry.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(VplFile.parse(entry.get().bytes()));
        } catch (AssetFormatException ignored) {
            return Optional.empty();
        }
    }

    /** 为 VXL 载具按 32 朝向预渲染并打包为单一 64 帧精灵（前 32 帧主体，后 32 帧阴影）。 */
    private static AssetId resolveVoxelFacingsSprite(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            Map<String, AssetId> cache,
            String stem,
            Optional<VplFile> voxelLighting,
            int shadowSection) {
        if (cache.containsKey(stem)) {
            return cache.get(stem);
        }
        Optional<RetailMixLibrary.LocatedEntry> vxlEntry = library.find(stem + ".vxl");
        if (vxlEntry.isEmpty()) {
            cache.put(stem, null);
            return null;
        }
        VxlFile model;
        try {
            model = VxlFile.parse(AssetId.of(AssetKind.VXL, stem + ".vxl"), vxlEntry.get().bytes());
        } catch (AssetFormatException ignored) {
            cache.put(stem, null);
            return null;
        }
        Optional<HvaFile> animation = Optional.empty();
        Optional<RetailMixLibrary.LocatedEntry> hvaEntry = library.find(stem + ".hva");
        if (hvaEntry.isPresent()) {
            try {
                animation =
                        Optional.of(
                                HvaFile.parse(
                                        AssetId.of(AssetKind.HVA, stem + ".hva"),
                                        hvaEntry.get().bytes()));
            } catch (AssetFormatException ignored) {
                animation = Optional.empty();
            }
        }
        VoxelRaster[] rasters = new VoxelRaster[32];
        int maxW = 1;
        int maxH = 1;
        for (int f = 0; f < 32; f++) {
            VoxelRaster r =
                    VoxelRasterizer.render(model, animation, f * 8, voxelLighting, shadowSection);
            rasters[f] = r;
            maxW = Math.max(maxW, r.width());
            maxH = Math.max(maxH, r.height());
        }
        List<byte[]> frames = new ArrayList<>(64);
        for (int f = 0; f < 32; f++) {
            frames.add(
                    centerBlit(
                            rasters[f].body(),
                            rasters[f].width(),
                            rasters[f].height(),
                            maxW,
                            maxH));
        }
        for (int f = 0; f < 32; f++) {
            frames.add(
                    centerBlit(
                            rasters[f].shadow(),
                            rasters[f].width(),
                            rasters[f].height(),
                            maxW,
                            maxH));
        }
        AssetId packedId = AssetId.of(AssetKind.SHP, "openra2-unit:" + stem + ":facings32.shp");
        if (!assets.hasSprite(packedId)) {
            assets.addSprite(ShpFile.ofFrames(packedId, maxW, maxH, frames));
        }
        cache.put(stem, packedId);
        return packedId;
    }

    /** 将较小的画布像素居中拷贝到统一公共尺寸的目标画布中。 */
    private static byte[] centerBlit(byte[] src, int srcW, int srcH, int dstW, int dstH) {
        if (srcW == dstW && srcH == dstH) {
            return src.clone();
        }
        byte[] dst = new byte[dstW * dstH];
        int offsetX = (dstW - srcW) / 2;
        int offsetY = (dstH - srcH) / 2;
        for (int y = 0; y < srcH; y++) {
            System.arraycopy(src, y * srcW, dst, (offsetY + y) * dstW + offsetX, srcW);
        }
        return dst;
    }

    /** 判断精灵连续区间是否全为空白透明像素。 */
    private static boolean isRangeBlank(ShpSprite sprite, int startFrame, int count) {
        for (int i = 0; i < count; i++) {
            if (!isBlankFrame(sprite, startFrame + i)) {
                return false;
            }
        }
        return true;
    }

    /** 判断精灵单帧是否为空白。 */
    private static boolean isBlankFrame(ShpSprite sprite, int frame) {
        return sprite instanceof ShpFile file && file.isBlank(frame);
    }

    /** 钳制合法帧下标。 */
    private static int clampFrame(int frame, int frameCount) {
        if (frame < 0) {
            return 0;
        }
        if (frame >= frameCount) {
            return frameCount - 1;
        }
        return frame;
    }

    /** 提取小写不含扩展名的资产词干。 */
    private static String stemLower(String imageName) {
        if (imageName == null || imageName.isBlank()) {
            return "";
        }
        String trimmed = imageName.strip().toLowerCase(Locale.ROOT);
        int dot = trimmed.lastIndexOf('.');
        return dot > 0 ? trimmed.substring(0, dot) : trimmed;
    }

    /** 确保开局资金既充裕又足以覆盖基准建造链路开销。 */
    private static int startingCredits(Rules rules, RetailRuleBundle ruleBundle) {
        int sum = 0;
        for (String logicalId : List.of("GAPOWR", "GAPILE", "E1")) {
            var id = ruleBundle.unitTypeId(logicalId);
            if (id.isPresent()) {
                sum += rules.unit(id.getAsInt()).cost();
            }
        }
        return Math.max(DEFAULT_STARTING_CREDITS, sum);
    }

    /** 只收集属于可建造科技等级（{@code TechLevel} 在 {@code 1..10}）且声明了 Cameo 的图标绑定。 */
    private static List<RetailUiAssets.CameoBinding> cameoBindings(RetailRuleBundle ruleBundle) {
        Map<Integer, String> byType = ruleBundle.cameoFileNamesByType();
        List<RetailUiAssets.CameoBinding> bindings = new ArrayList<>(byType.size());
        for (Map.Entry<Integer, String> entry : byType.entrySet()) {
            int typeId = entry.getKey();
            if (ruleBundle
                    .unitLogicalId(typeId)
                    .map(ruleBundle::isPlayableBuildItem)
                    .orElse(false)) {
                bindings.add(new RetailUiAssets.CameoBinding(typeId, entry.getValue()));
            }
        }
        return List.copyOf(bindings);
    }

    /** 收集各单位/建筑的生产总逻辑帧数，供侧边栏进度时钟绘制使用。 */
    private static Map<Integer, Integer> productionTicksByType(Rules rules) {
        LinkedHashMap<Integer, Integer> ticks = new LinkedHashMap<>();
        int[] ids = rules.unitTypeIds();
        for (int i = 0; i < ids.length; i++) {
            ticks.put(ids[i], rules.unit(ids[i]).productionTicks());
        }
        return Map.copyOf(ticks);
    }

    /** 钳制整数区间。 */
    private static int clampInt(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
