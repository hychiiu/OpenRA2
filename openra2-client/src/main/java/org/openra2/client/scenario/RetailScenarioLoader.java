package org.openra2.client.scenario;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.client.retail.RetailMapLoader;
import org.openra2.client.retail.RetailMapSession;
import org.openra2.client.retail.RetailRuleLoader;
import org.openra2.client.ui.HudOverlayAssets;
import org.openra2.client.ui.RetailUiAssets;
import org.openra2.core.api.Rules;
import org.openra2.mod.retail.RetailContentProvider;
import org.openra2.mod.retail.RetailContentProviders;
import org.openra2.mod.retail.RetailRuleBundle;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.IsoSceneBinding;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.sim.scenario.SyntheticWorldSpec;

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
        SyntheticWorldSpec baseSpec =
                SyntheticWorldSpec.placement(startingCredits(rules, ruleBundle));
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
        RetailUiAssets.Bundle uiBundle =
                RetailUiAssets.load(
                        library,
                        assetsBuilder,
                        cameoBindings(ruleBundle),
                        productionTicksByType(rules));
        int defaultId = rules.unitTypeIds()[0];
        int soldierId = ruleBundle.unitTypeId("E1").orElse(defaultId);
        int plantId = ruleBundle.unitTypeId("GAPOWR").orElse(defaultId);
        int barracksId = ruleBundle.unitTypeId("GAPILE").orElse(defaultId);
        IsoSceneBinding binding =
                RetailSceneAssets.bindingFor(
                        soldierId,
                        soldierId,
                        plantId,
                        barracksId,
                        retailWorld.powerPlant(),
                        retailWorld.barracks());

        int startCellX = mapSession.embeddedSpec().startingCellX(0);
        int startCellY = mapSession.embeddedSpec().startingCellY(0);
        float focusX = mapSession.appearance().displayX(startCellX, startCellY);
        float focusY = mapSession.appearance().displayY(startCellX, startCellY);
        int focusElevation =
                mapSession
                        .appearance()
                        .placement(startCellX, startCellY)
                        .map(CellPlacement::elevation)
                        .orElse(0);
        String displayName = mapSession.mapSpec().displayName();
        return new PlayableScenario(
                "OpenRA2 - " + displayName,
                mapSession.located().logicalName(),
                mapSession.mapSpec().theater().theater(),
                mapSession.embeddedSpec(),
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
                0);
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
}
