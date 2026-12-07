package org.openra2.client.retail;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.retail.RetailMapLocator;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.mod.retail.RetailContentProvider;
import org.openra2.mod.retail.RetailContentProviders;
import org.openra2.mod.retail.RetailMapSpec;
import org.openra2.mod.retail.RetailRuleBundle;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/** 把零售目录下的完整地图、地形外观与物件层装配为可渲染且可供模拟嵌入的场景会话。 */
public final class RetailMapLoader {

    /** 禁止实例化。 */
    private RetailMapLoader() {}

    /**
     * 使用默认 {@link RetailContentProvider} 从指定或默认零售地图加载完整地形、覆层、建筑与单位，并挑选可行走锚点。
     *
     * @param library 已打开的零售 MIX 资源库，不得为 {@code null}
     * @param retailDirectory 零售资源目录，不得为 {@code null}
     * @param mapName 逻辑地图名；为 {@code null} 时按默认候选查找
     * @param spec 场景规格，不得为 {@code null}
     * @param assets 场景资源构建器，不得为 {@code null}
     * @return 完整的地图加载会话，永不为 {@code null}
     * @throws NullPointerException 若任一必选参数为 {@code null}
     * @throws IOException 若读取档案失败
     * @throws IllegalStateException 若找不到地图、内容提供者缺失、无法选取锚点或必要图像缺失
     * @throws AssetFormatException 若地图或模板格式非法
     */
    public static RetailMapSession load(
            RetailMixLibrary library,
            Path retailDirectory,
            String mapName,
            SyntheticWorldSpec spec,
            MemorySceneAssets.Builder assets)
            throws IOException {
        Objects.requireNonNull(library, "library");
        RetailContentProvider provider = RetailContentProviders.requireDefault();
        RetailRuleBundle visualRules = RetailRuleLoader.loadVisual(library, provider);
        return load(library, retailDirectory, mapName, spec, assets, provider, visualRules);
    }

    /**
     * 复用给定内容提供者与规则束加载完整零售地图，避免重复解析原版 INI。
     *
     * @param library 已打开的零售 MIX 资源库，不得为 {@code null}
     * @param retailDirectory 零售资源目录，不得为 {@code null}
     * @param mapName 逻辑地图名；为 {@code null} 时按默认候选查找
     * @param spec 场景规格，不得为 {@code null}
     * @param assets 场景资源构建器，不得为 {@code null}
     * @param provider 零售内容提供者，不得为 {@code null}
     * @param ruleBundle 预先加载的规则与视觉表现束，不得为 {@code null}
     * @return 完整的地图加载会话，永不为 {@code null}
     * @throws NullPointerException 若任一必选参数为 {@code null}
     * @throws IOException 若读取档案失败
     * @throws IllegalStateException 若找不到地图、无法选取锚点或必要图像缺失
     * @throws AssetFormatException 若地图或模板格式非法
     */
    public static RetailMapSession load(
            RetailMixLibrary library,
            Path retailDirectory,
            String mapName,
            SyntheticWorldSpec spec,
            MemorySceneAssets.Builder assets,
            RetailContentProvider provider,
            RetailRuleBundle ruleBundle)
            throws IOException {
        Objects.requireNonNull(library, "library");
        Objects.requireNonNull(retailDirectory, "retailDirectory");
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(assets, "assets");
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(ruleBundle, "ruleBundle");
        RetailMapLocator.LocatedMap located =
                mapName == null
                        ? RetailMapLocator.requireDefault(retailDirectory)
                        : RetailMapLocator.require(retailDirectory, mapName);
        RetailMapSpec mapSpec =
                provider.parseMap(located.logicalName(), located.sourceLabel(), located.body());
        RetailTerrainAssembler.TerrainResult terrain =
                RetailTerrainAssembler.assemble(library, located, mapSpec, spec, assets, provider);
        RetailMapObjectAssembler.ObjectAssemblyResult objects =
                RetailMapObjectAssembler.loadMapObjects(
                        library,
                        assets,
                        mapSpec,
                        terrain.profile(),
                        terrain.grid(),
                        terrain.templates(),
                        terrain.terrainPalette(),
                        ruleBundle);
        org.openra2.sim.world.GridGameMap mapWithOre =
                applyOreCells(terrain.map(), objects.oreCells());
        return new RetailMapSession(
                located,
                mapSpec,
                terrain.tilesets(),
                mapWithOre,
                terrain.appearance(),
                terrain.embeddedSpec(),
                terrain.pad().originX(),
                terrain.pad().originY(),
                terrain.uniqueTemplates(),
                terrain.waterCells(),
                terrain.loadedTemplates(),
                objects.sprites(),
                objects.loadedNames(),
                objects.overlayCells(),
                objects.terrainObjects(),
                objects.shadows(),
                objects.skipped(),
                objects.lightingMap());
    }

    /** 将识别到的矿区矩形网格坐标写入模拟地图地形，跳过越界格。 */
    private static org.openra2.sim.world.GridGameMap applyOreCells(
            org.openra2.sim.world.GridGameMap map,
            java.util.List<RetailMapObjectAssembler.OreCell> oreCells) {
        if (oreCells.isEmpty()) {
            return map;
        }
        int[] xs = new int[oreCells.size()];
        int[] ys = new int[oreCells.size()];
        int count = 0;
        for (int i = 0; i < oreCells.size(); i++) {
            RetailMapObjectAssembler.OreCell cell = oreCells.get(i);
            if (map.inBounds(cell.cellX(), cell.cellY())) {
                xs[count] = cell.cellX();
                ys[count] = cell.cellY();
                count++;
            }
        }
        if (count == 0) {
            return map;
        }
        return map.withOreCells(
                java.util.Arrays.copyOf(xs, count), java.util.Arrays.copyOf(ys, count));
    }
}
