package org.openra2.client.scenario;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.assets.shp.ShpFile;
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
import org.openra2.mod.retail.RetailContentProvider;
import org.openra2.mod.retail.RetailContentProviders;
import org.openra2.mod.retail.RetailIsoCoords;
import org.openra2.mod.retail.RetailMapBounds;
import org.openra2.mod.retail.RetailMapSpec;
import org.openra2.mod.retail.RetailRuleBundle;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.IsoSceneBinding;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.renderer.scene.ShroudOverlayAssets;
import org.openra2.renderer.scene.SpriteAnimation;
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
        IsoSceneBinding binding =
                buildSceneBinding(library, assetsBuilder, ruleBundle, rules, retailWorld);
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
                soundBank);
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

    /** 构造官方地图场景单位与建筑精灵绑定，优先使用库中真实建筑 SHP，缺失时安全回退基础建筑/步兵精灵。 */
    private static IsoSceneBinding buildSceneBinding(
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailRuleBundle ruleBundle,
            Rules rules,
            RetailSceneAssets.Bundle retailWorld) {
        int defaultId = rules.unitTypeIds()[0];
        int soldierId = ruleBundle.unitTypeId("E1").orElse(defaultId);
        int plantId = ruleBundle.unitTypeId("GAPOWR").orElse(defaultId);
        int barracksId = ruleBundle.unitTypeId("GAPILE").orElse(defaultId);
        IsoSceneBinding.Builder builder =
                IsoSceneBinding.builder()
                        .tileset(RetailSceneAssets.TILESET_ID)
                        .terrainPalette(RetailSceneAssets.TERRAIN_PALETTE_ID)
                        .maxTileColumn(RetailSceneAssets.BLOCKED_COLUMN)
                        .defaultSprite(
                                RetailSceneAssets.GI_SPRITE_ID,
                                0,
                                RetailSceneAssets.UNIT_PALETTE_ID)
                        .mapType(
                                soldierId,
                                RetailSceneAssets.GI_SPRITE_ID,
                                0,
                                RetailSceneAssets.UNIT_PALETTE_ID);
        mapStructureBinding(builder, plantId, retailWorld.powerPlant());
        mapStructureBinding(builder, barracksId, retailWorld.barracks());

        bindOptionalShp(
                builder,
                library,
                assets,
                ruleBundle,
                List.of("GACNST", "NACNST", "YACNST"),
                List.of("gtcnst.shp", "ggcnst.shp", "ntcnst.shp", "ngcnst.shp"),
                retailWorld.barracks().sprite().id(),
                retailWorld.barracks().frame());
        bindOptionalShp(
                builder,
                library,
                assets,
                ruleBundle,
                List.of("GAREFN", "NAREFN", "YAREFN"),
                List.of("gtrefn.shp", "ggrefn.shp", "ntrefn.shp", "ngrefn.shp"),
                retailWorld.powerPlant().sprite().id(),
                retailWorld.powerPlant().frame());
        bindOptionalShp(
                builder,
                library,
                assets,
                ruleBundle,
                List.of("GAPILL", "NALASR", "YAGGUN"),
                List.of("gtpill.shp", "ggpill.shp", "ntlasr.shp"),
                retailWorld.barracks().sprite().id(),
                retailWorld.barracks().frame());
        for (String vehicleId : List.of("AMCV", "SMCV", "PCV", "CMIN", "HARV", "HORV")) {
            OptionalInt typeId = ruleBundle.unitTypeId(vehicleId);
            if (typeId.isPresent()) {
                builder.mapType(
                        typeId.getAsInt(),
                        RetailSceneAssets.GI_SPRITE_ID,
                        0,
                        RetailSceneAssets.UNIT_PALETTE_ID);
            }
        }
        return builder.singleSpriteBuildings(true).build();
    }

    /** 把已解析建筑（含可选顶层时钟动画）映射到绑定构建器。 */
    private static void mapStructureBinding(
            IsoSceneBinding.Builder builder,
            int typeId,
            RetailSceneAssets.ResolvedBuilding structure) {
        SpriteAnimation overlayAnimation = null;
        if (structure.overlay() != null) {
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
        }
        builder.mapType(
                typeId,
                structure.sprite().id(),
                structure.frame(),
                RetailSceneAssets.UNIT_PALETTE_ID,
                structure.overlay() == null ? null : structure.overlay().id(),
                structure.overlayFrame(),
                overlayAnimation);
    }

    /** 查找零售库中的候选 SHP 文件并绑定到对应规则类型；找不到 SHP 时使用提供的回退精灵。 */
    private static void bindOptionalShp(
            IsoSceneBinding.Builder builder,
            RetailMixLibrary library,
            MemorySceneAssets.Builder assets,
            RetailRuleBundle ruleBundle,
            List<String> logicalIds,
            List<String> shpCandidates,
            AssetId fallbackSprite,
            int fallbackFrame) {
        AssetId spriteId = fallbackSprite;
        int frame = fallbackFrame;
        Optional<RetailMixLibrary.LocatedEntry> entry = library.findFirst(shpCandidates);
        if (entry.isPresent()) {
            AssetId candidateId = AssetId.of(AssetKind.SHP, entry.get().entryName());
            if (!assets.hasSprite(candidateId)) {
                assets.addSprite(ShpFile.parse(candidateId, entry.get().bytes()));
            }
            spriteId = candidateId;
            frame = 0;
        }
        for (int i = 0; i < logicalIds.size(); i++) {
            OptionalInt typeId = ruleBundle.unitTypeId(logicalIds.get(i));
            if (typeId.isPresent()) {
                builder.mapType(
                        typeId.getAsInt(), spriteId, frame, RetailSceneAssets.UNIT_PALETTE_ID);
            }
        }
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

    /** 收集规则中全部声明了 Cameo 图标的类型绑定。 */
    private static List<RetailUiAssets.CameoBinding> cameoBindings(RetailRuleBundle ruleBundle) {
        Map<Integer, String> byType = ruleBundle.cameoFileNamesByType();
        List<RetailUiAssets.CameoBinding> bindings = new ArrayList<>(byType.size());
        for (Map.Entry<Integer, String> entry : byType.entrySet()) {
            bindings.add(new RetailUiAssets.CameoBinding(entry.getKey(), entry.getValue()));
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
