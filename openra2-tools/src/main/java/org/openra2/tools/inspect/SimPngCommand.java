package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.client.retail.RetailMapLoader;
import org.openra2.client.retail.RetailMapSession;
import org.openra2.client.ui.RetailUiAssets;
import org.openra2.client.ui.SidebarSkin;
import org.openra2.client.ui.SnapshotUserInterface;
import org.openra2.client.ui.SyntheticSidebarSkin;
import org.openra2.client.ui.SyntheticUiAssets;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WorldView;
import org.openra2.mod.yr.ini.ArtEntry;
import org.openra2.mod.yr.ini.ImportedIniContent;
import org.openra2.mod.yr.ini.IniRuleSet;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.FixedConversions;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.ArgbPng;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoScene;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.renderer.scene.SceneAssets;
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.renderer.scene.SyntheticIsoScenes;
import org.openra2.renderer.scene.WorldViewIsoScene;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/**
 * 把合成模拟跑过若干逻辑帧后，用软件等距渲染把快照写成 PNG。
 *
 * <p>默认场景 {@code move} 在 5×5 合成地图上把玩家 0 的单位从 (1, 1) 移动到 (3, 3)。{@code path} 展示绕开墙壁的寻路，{@code
 * attack} 展示一次对射，{@code produce} 展示预扣费用后的生产完成，{@code place} 展示建筑生产完成后的放置。渲染只读取 {@link
 * WorldView}，不依赖模拟模块的可变状态。加上 {@code --sidebar} 后，会把由快照生成的侧边栏按缩放 1 叠画到画面右侧。加上 {@code --retail}
 * 后，地形和单位/建筑改用本机原版 TMP/SHP/PAL；叠加侧边栏时还会加载盟军 {@code sidec01} 铬件、生产图标与原版字体，不会退回合成文字界面。{@code place}
 * 场景还会运行时导入原版规则，并绑定温带完成态建筑图。找不到零售目录或原版界面条目时直接失败，不会退回绿格子、红色十字或合成黄字侧边栏。
 */
public final class SimPngCommand {

    /** 默认推进的逻辑帧数（move 场景）。 */
    public static final int DEFAULT_TICKS = 60;

    /** 绕障场景默认帧数，需要覆盖更长的迂回路径。 */
    public static final int DEFAULT_PATH_TICKS = 400;

    /** 默认缩放。 */
    public static final float DEFAULT_ZOOM = 1.0f;

    /** 原版预览默认宽度，给多格建筑留出画布。 */
    public static final int DEFAULT_RETAIL_WIDTH = 960;

    /** 原版预览默认高度。 */
    public static final int DEFAULT_RETAIL_HEIGHT = 720;

    /** 自动铺满完整地图时，在包围盒外侧留出的像素边距。 */
    public static final int FULL_MAP_PADDING = 16;

    /** 固定一比一游戏窗口预览的默认宽度。 */
    public static final int DEFAULT_GAME_WINDOW_WIDTH = 1280;

    /** 固定一比一游戏窗口预览的默认高度。 */
    public static final int DEFAULT_GAME_WINDOW_HEIGHT = 800;

    /** 默认移动目标单元格 X。 */
    public static final int DEFAULT_DEST_X = 3;

    /** 默认移动目标单元格 Y。 */
    public static final int DEFAULT_DEST_Y = 3;

    /** 绕障场景的目标单元格 X。 */
    public static final int PATH_DEST_X = 5;

    /** 绕障场景的目标单元格 Y。 */
    public static final int PATH_DEST_Y = 3;

    /** 构造命令处理器。 */
    public SimPngCommand() {}

    /**
     * 运行合成模拟并写出 PNG。
     *
     * <p>用法：{@code sim-png <输出png> [--scenario move|path|attack|produce|place] [--ticks 帧数]
     * [--width 宽] [--height 高] [--zoom 缩放] [--sidebar] [--retail] [--retail-dir 目录] [--map 地图名]}
     *
     * @param args 完整命令行，第一项为 {@code sim-png}
     * @param out 标准输出，不得为 {@code null}
     * @return 退出码
     * @throws NullPointerException 若参数或输出为 {@code null}
     * @throws IOException 若写文件失败
     * @throws RenderException 若渲染失败
     * @throws IllegalArgumentException 若参数不合法
     * @throws IllegalStateException 若合成对局没有可绘制的单位
     */
    public int run(String[] args, PrintWriter out) throws IOException {
        Objects.requireNonNull(args, "args");
        Objects.requireNonNull(out, "out");
        Options options = parse(args);
        RetailSceneAssets.Bundle retailBundle = null;
        ImportedIniContent imported = null;
        RetailMixLibrary library = null;
        if (options.retail) {
            Path directory =
                    options.retailDir == null
                            ? RetailPaths.require()
                            : RetailPaths.require(options.retailDir);
            library = RetailMixLibrary.open(directory);
            if ("place".equals(options.scenario) || options.sidebar) {
                imported = RetailIniDocuments.load(library);
                if ("place".equals(options.scenario)) {
                    options = options.withImportedPlace(imported);
                }
            }
            retailBundle = RetailSceneAssets.load(library);
        }
        DeterministicSimulation simulation = new DeterministicSimulation();
        RetailMapSession retailMap = null;
        MemorySceneAssets retailWorldAssets = null;
        if (options.retail) {
            Path directory =
                    options.retailDir == null
                            ? RetailPaths.require()
                            : RetailPaths.require(options.retailDir);
            MemorySceneAssets.Builder mapAssets =
                    Objects.requireNonNull(retailBundle, "retailBundle").assets().toBuilder();
            retailMap =
                    RetailMapLoader.load(
                            Objects.requireNonNull(library, "library"),
                            directory,
                            options.mapName,
                            options.spec,
                            mapAssets);
            retailWorldAssets = mapAssets.build();
            options = options.withRetailMap(retailMap);
            simulation.load(options.spec, options.rules, retailMap.map());
        } else {
            simulation.load(options.spec, options.rules);
        }
        WorldView initial = simulation.view();
        if (initial.entityIds().length == 0) {
            throw new IllegalStateException("合成对局没有可绘制的单位");
        }
        for (int frame = 0; frame < options.ticks; frame++) {
            simulation.step(options.batchForTick(frame, initial));
        }
        WorldView world = simulation.view();
        SceneAssets assets;
        IsoScene scene;
        List<RetailMixLibrary.LocatedEntry> retailEntries = List.of();
        RetailUiAssets.Bundle uiBundle = null;
        SidebarSkin sidebarSkin = SyntheticSidebarSkin.INSTANCE;
        Map<Integer, AssetId> cameosByType = Map.of();
        if (options.retail) {
            RetailSceneAssets.Bundle bundle = Objects.requireNonNull(retailBundle);
            retailEntries = bundle.entries();
            MemorySceneAssets worldAssets =
                    retailWorldAssets == null ? bundle.assets() : retailWorldAssets;
            if (options.sidebar) {
                try {
                    uiBundle =
                            RetailUiAssets.load(
                                    Objects.requireNonNull(library, "library"),
                                    worldAssets.toBuilder(),
                                    cameoBindings(imported),
                                    productionTicksByType(imported));
                } catch (AssetFormatException ex) {
                    throw new IllegalStateException("原版侧边栏资源缺失，拒绝回退合成文字界面: " + ex.getMessage(), ex);
                }
                assets = uiBundle.assets();
                sidebarSkin = uiBundle.skin();
                cameosByType = uiBundle.cameosByType();
            } else {
                assets = worldAssets;
            }
            org.openra2.renderer.scene.CellTerrainAppearance terrain =
                    retailMap == null ? null : retailMap.appearance();
            if (imported != null) {
                IniRuleSet importedRules = imported.rules();
                scene =
                        WorldViewIsoScene.from(
                                world,
                                bundle.bindingFor(
                                        importedRules.unitTypeIds()[0],
                                        importedRules.unit("GAPOWR").typeId(),
                                        importedRules.unit("GAPILE").typeId()),
                                terrain);
            } else {
                scene = WorldViewIsoScene.from(world, bundle.binding(), terrain);
            }
        } else {
            assets =
                    options.sidebar
                            ? SyntheticUiAssets.worldAndUiAssets()
                            : SyntheticIsoScenes.assets();
            scene =
                    WorldViewIsoScene.from(
                            world,
                            SyntheticIsoScenes.TILESET_ID,
                            SyntheticIsoScenes.PALETTE_ID,
                            SyntheticIsoScenes.SPRITE_ID);
        }
        if (retailMap != null && !retailMap.mapObjects().isEmpty()) {
            IsoScene.Builder merged = IsoScene.builder();
            List<CellPlacement> cells = scene.cells();
            for (int i = 0; i < cells.size(); i++) {
                merged.addCell(cells.get(i));
            }
            List<SpritePlacement> objects = retailMap.mapObjects();
            for (int i = 0; i < objects.size(); i++) {
                merged.addSprite(objects.get(i));
            }
            List<SpritePlacement> units = scene.sprites();
            for (int i = 0; i < units.size(); i++) {
                merged.addSprite(units.get(i));
            }
            scene = merged.build();
        }
        int width = options.width;
        int height = options.height;
        int sidebarWidth = options.sidebar ? RetailUiAssets.SIDEBAR_WIDTH : 0;
        IsoSceneBuilder.ScreenBounds bounds = IsoSceneBuilder.measure(options.zoom, scene, assets);
        if (options.retail && !options.explicitSize) {
            int worldWidth = Math.max(1, (int) Math.ceil(bounds.width()) + FULL_MAP_PADDING * 2);
            int worldHeight = Math.max(1, (int) Math.ceil(bounds.height()) + FULL_MAP_PADDING * 2);
            width = worldWidth + sidebarWidth;
            height = worldHeight;
        }
        if (options.sidebar && width <= sidebarWidth) {
            throw new IllegalArgumentException("视口宽度必须大于侧边栏宽度 " + sidebarWidth + ": " + width);
        }
        int worldViewportWidth = width - sidebarWidth;
        Camera camera = SyntheticIsoScenes.camera(worldViewportWidth, height, options.zoom);
        boolean mapFitsViewport = bounds.width() <= worldViewportWidth && bounds.height() <= height;
        String view;
        float focusX = 0.0f;
        float focusY = 0.0f;
        int focusElevation = 0;
        DrawPlan plan;
        if (mapFitsViewport) {
            plan = IsoSceneBuilder.buildCentered(camera, scene, assets);
            view = options.explicitSize ? "centered" : "full-map";
        } else {
            Focus focus = focusPoint(world, retailMap == null ? null : retailMap.appearance());
            focusX = focus.worldX();
            focusY = focus.worldY();
            focusElevation = focus.elevation();
            plan =
                    IsoSceneBuilder.buildLookingAt(
                            camera, scene, assets, focusX, focusY, focusElevation);
            view = "window";
        }
        IsoRenderRequest request =
                new IsoRenderRequest(
                        plan,
                        assets,
                        width,
                        height,
                        SyntheticIsoScenes.DEFAULT_BACKGROUND,
                        options.zoom);
        ArgbImage image;
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            image = renderer.render(request);
            if (options.sidebar) {
                SnapshotUserInterface ui =
                        new SnapshotUserInterface(
                                width, height, 0, firstLivingId(world), sidebarSkin, cameosByType);
                DrawPlan.Builder uiBuilder = new DrawPlan.Builder();
                ui.contribute(world, uiBuilder);
                renderer.renderOverlay(image, uiBuilder.build(), assets);
            }
        }
        ArgbPng.write(image, options.output);
        int entityId = world.entityIds()[0];
        EntityView entity = world.entity(entityId);
        out.println(
                "scenario="
                        + options.scenario
                        + " tick="
                        + world.tick()
                        + " checksum="
                        + Long.toUnsignedString(world.checksum(), 16)
                        + " entities="
                        + world.entityIds().length
                        + " projectiles="
                        + world.projectileIds().length
                        + " resources="
                        + world.economy(0).resources()
                        + " power="
                        + world.economy(0).powerSupplied()
                        + "/"
                        + world.economy(0).powerConsumed()
                        + " ready="
                        + world.placement(0).size()
                        + " entity="
                        + entityId
                        + " pos="
                        + entity.x()
                        + ","
                        + entity.y()
                        + " occupied="
                        + occupiedSummary(world, entityId)
                        + " size="
                        + image.width()
                        + "x"
                        + image.height()
                        + " zoom="
                        + options.zoom
                        + " view="
                        + view
                        + " focus="
                        + focusX
                        + ","
                        + focusY
                        + "@"
                        + focusElevation
                        + " sidebar="
                        + options.sidebar
                        + " retail="
                        + options.retail
                        + " output="
                        + options.output);
        if (options.retail) {
            StringBuilder entries = new StringBuilder();
            for (int i = 0; i < retailEntries.size(); i++) {
                if (i > 0) {
                    entries.append(';');
                }
                entries.append(retailEntries.get(i).summary());
            }
            out.println("retail-entries=" + entries);
            if (retailMap != null) {
                out.println(retailMap.summary());
                out.println(
                        "retail-map-templates=" + String.join(",", retailMap.loadedTemplates()));
                if (!retailMap.loadedSprites().isEmpty()) {
                    out.println(
                            "retail-map-objects=" + String.join(",", retailMap.loadedSprites()));
                }
            }
            if (retailBundle != null) {
                out.println(
                        "retail-buildings="
                                + retailBundle.powerPlant().entryName()
                                + "@"
                                + retailBundle.powerPlantFrame()
                                + (retailBundle.powerPlant().completedIdle() ? "/idle" : "/buildup")
                                + (retailBundle.powerPlant().overlay() == null
                                        ? ""
                                        : "+" + retailBundle.powerPlant().overlay().id().name())
                                + ","
                                + retailBundle.barracks().entryName()
                                + "@"
                                + retailBundle.barracksFrame()
                                + (retailBundle.barracks().completedIdle() ? "/idle" : "/buildup")
                                + (retailBundle.barracks().overlay() == null
                                        ? ""
                                        : "+" + retailBundle.barracks().overlay().id().name()));
            }
            if (uiBundle != null) {
                StringBuilder uiEntries = new StringBuilder();
                List<RetailMixLibrary.LocatedEntry> loaded = uiBundle.entries();
                for (int i = 0; i < loaded.size(); i++) {
                    if (i > 0) {
                        uiEntries.append(';');
                    }
                    uiEntries.append(loaded.get(i).summary());
                }
                out.println("retail-ui=" + uiBundle.skin().getClass().getSimpleName());
                out.println("retail-ui-entries=" + uiEntries);
                out.println("retail-ui-cameos=" + uiBundle.cameosByType().size());
            }
            if (imported != null) {
                out.println(
                        "retail-rules="
                                + String.join(",", imported.loadedDocuments())
                                + (imported.skippedDocuments().isEmpty()
                                        ? ""
                                        : ";skipped="
                                                + String.join(",", imported.skippedDocuments())));
                out.println(summarizeImportedUnits(imported));
            }
        }
        return InspectApplication.EXIT_SUCCESS;
    }

    /**
     * 把指定单位当前占用的单元格格式化成摘要。
     *
     * @param world 快照
     * @param entityId 单位标识
     * @return 摘要文本
     */

    /**
     * 返回第一支存活单位的标识，供侧边栏展示选中信息；没有存活单位时为 -1。
     *
     * @param world 快照
     * @return 实体标识，或 -1
     */

    /**
     * 根据已导入的规则收集各类型的生产总逻辑帧，供侧边栏时钟计算进度。
     *
     * @param imported 导入结果；尚未导入时为 {@code null}
     * @return 类型到总帧数的映射，永不为 {@code null}
     */
    private static Map<Integer, Integer> productionTicksByType(ImportedIniContent imported) {
        if (imported == null) {
            return Map.of();
        }
        LinkedHashMap<Integer, Integer> ticks = new LinkedHashMap<>();
        IniRuleSet rules = imported.rules();
        int[] ids = rules.unitTypeIds();
        for (int i = 0; i < ids.length; i++) {
            ticks.put(ids[i], rules.unit(ids[i]).productionTicks());
        }
        return Map.copyOf(ticks);
    }

    /**
     * 根据已导入的艺术表收集类型与生产图标文件名的对应关系。
     *
     * @param imported 导入结果；尚未导入时为 {@code null}
     * @return 绑定列表，永不为 {@code null}
     */
    private static List<RetailUiAssets.CameoBinding> cameoBindings(ImportedIniContent imported) {
        if (imported == null) {
            return List.of();
        }
        List<RetailUiAssets.CameoBinding> bindings = new ArrayList<>();
        List<ArtEntry> entries = imported.art().entries();
        IniRuleSet rules = imported.rules();
        for (int i = 0; i < entries.size(); i++) {
            ArtEntry art = entries.get(i);
            if (art.cameoFileName().isEmpty()) {
                continue;
            }
            OptionalInt typeId = rules.typeIdOf(art.logicalId());
            if (typeId.isEmpty()) {
                continue;
            }
            bindings.add(new RetailUiAssets.CameoBinding(typeId.getAsInt(), art.cameoFileName()));
        }
        return List.copyOf(bindings);
    }

    /**
     * 选取游戏窗口镜头应对准的世界坐标：存活单位与建筑的几何中心，高度取该点所在格。
     *
     * @param world 快照
     * @param terrain 可空的逐格外观，用于读取高度
     * @return 镜头焦点，永不为 {@code null}
     */
    private static Focus focusPoint(WorldView world, CellTerrainAppearance terrain) {
        float sumX = 0.0f;
        float sumY = 0.0f;
        int count = 0;
        int[] ids = world.entityIds();
        for (int i = 0; i < ids.length; i++) {
            EntityView entity = world.entity(ids[i]);
            if (!entity.isAlive()) {
                continue;
            }
            int width = entity.footprintWidth();
            int height = entity.footprintHeight();
            if (width == 1 && height == 1) {
                sumX += FixedConversions.toFloat(entity.x());
                sumY += FixedConversions.toFloat(entity.y());
            } else {
                sumX += entity.occupiedCellX() + (width - 1) * 0.5f;
                sumY += entity.occupiedCellY() + (height - 1) * 0.5f;
            }
            count++;
        }
        if (count == 0) {
            throw new IllegalStateException("合成对局没有可对准的单位");
        }
        float cellX = sumX / count;
        float cellY = sumY / count;
        int elevation = 0;
        if (terrain != null) {
            elevation =
                    terrain.placement(Math.round(cellX), Math.round(cellY))
                            .map(CellPlacement::elevation)
                            .orElse(0);
        }
        float worldX = terrain == null ? cellX : terrain.displayX(cellX, cellY);
        float worldY = terrain == null ? cellY : terrain.displayY(cellX, cellY);
        return new Focus(worldX, worldY, elevation);
    }

    /**
     * 游戏窗口镜头对准的世界点。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param elevation 高度等级
     */
    private record Focus(float worldX, float worldY, int elevation) {}

    /**
     * 在当前世界快照中查找首个存活实体的标识。
     *
     * @param world 世界只读快照视图，不可为 {@code null}
     * @return 首个存活实体的标识；没有存活实体时返回 {@code -1}
     */
    private static int firstLivingId(WorldView world) {
        int[] ids = world.entityIds();
        for (int i = 0; i < ids.length; i++) {
            if (world.entity(ids[i]).isAlive()) {
                return ids[i];
            }
        }
        return -1;
    }

    /**
     * 按行列顺序汇总指定实体在网格地图上占用的全部单元格坐标文本。
     *
     * @param world 世界只读快照视图，不可为 {@code null}
     * @param entityId 目标实体标识
     * @return 以分号分隔的 {@code x,y} 坐标串，永不为 {@code null}
     */
    private static String occupiedSummary(WorldView world, int entityId) {
        StringBuilder text = new StringBuilder();
        for (int cellY = 0; cellY < world.map().height(); cellY++) {
            for (int cellX = 0; cellX < world.map().width(); cellX++) {
                if (world.map().occupantId(cellX, cellY) == entityId) {
                    if (text.length() > 0) {
                        text.append(';');
                    }
                    text.append(cellX).append(',').append(cellY);
                }
            }
        }
        return text.toString();
    }

    /**
     * 解析命令行参数。
     *
     * @param args 参数
     * @return 选项
     */
    private static Options parse(String[] args) {
        if (args.length < 2 || args[1].startsWith("--")) {
            throw new IllegalArgumentException(
                    "用法: sim-png <输出png> [--scenario move|path|attack|produce|place] [--ticks 帧数] [--width 宽] [--height 高] [--zoom 缩放] [--sidebar] [--retail] [--retail-dir 目录] [--map 地图名]");
        }
        Path output = Path.of(args[1]);
        String scenario = "move";
        Integer ticksOverride = null;
        int width = SyntheticIsoScenes.DEFAULT_WIDTH;
        int height = SyntheticIsoScenes.DEFAULT_HEIGHT;
        float zoom = DEFAULT_ZOOM;
        boolean sidebar = false;
        boolean retail = false;
        boolean explicitSize = false;
        Path retailDir = null;
        String mapName = null;
        int index = 2;
        while (index < args.length) {
            String option = args[index];
            if ("--ticks".equals(option) && index + 1 < args.length) {
                ticksOverride = parsePositiveInt(args[index + 1], "ticks");
                index += 2;
            } else if ("--scenario".equals(option) && index + 1 < args.length) {
                scenario = args[index + 1];
                index += 2;
            } else if ("--width".equals(option) && index + 1 < args.length) {
                width = parsePositiveInt(args[index + 1], "width");
                explicitSize = true;
                index += 2;
            } else if ("--height".equals(option) && index + 1 < args.length) {
                height = parsePositiveInt(args[index + 1], "height");
                explicitSize = true;
                index += 2;
            } else if ("--zoom".equals(option) && index + 1 < args.length) {
                zoom = parsePositiveFloat(args[index + 1], "zoom");
                index += 2;
            } else if ("--sidebar".equals(option)) {
                sidebar = true;
                index += 1;
            } else if ("--retail".equals(option)) {
                retail = true;
                index += 1;
            } else if ("--retail-dir".equals(option) && index + 1 < args.length) {
                retail = true;
                retailDir = Path.of(args[index + 1]);
                index += 2;
            } else if ("--map".equals(option) && index + 1 < args.length) {
                retail = true;
                mapName = args[index + 1];
                if (mapName.isBlank()) {
                    throw new IllegalArgumentException("地图名称不能为空白");
                }
                index += 2;
            } else {
                throw new IllegalArgumentException("无法识别的参数: " + option);
            }
        }
        return Options.create(
                output,
                scenario,
                ticksOverride,
                width,
                height,
                zoom,
                sidebar,
                retail,
                explicitSize,
                retailDir,
                mapName);
    }

    /**
     * 解析正整数。
     *
     * @param text 文本
     * @param name 名称
     * @return 数值
     */
    private static int parsePositiveInt(String text, String name) {
        try {
            int value = Integer.parseInt(text);
            if (value <= 0) {
                throw new IllegalArgumentException(name + " 必须为正: " + text);
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(name + " 不是整数: " + text, exception);
        }
    }

    /**
     * 解析正有限浮点数。
     *
     * @param text 文本
     * @param name 名称
     * @return 数值
     */
    private static float parsePositiveFloat(String text, String name) {
        try {
            float value = Float.parseFloat(text);
            if (!(value > 0.0f) || Float.isInfinite(value)) {
                throw new IllegalArgumentException(name + " 必须是正的有限值: " + text);
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(name + " 不是数字: " + text, exception);
        }
    }

    /**
     * 把已导入的发电厂、兵营和大兵规则写成一行摘要，便于核对造价、电力和占地。
     *
     * @param imported 导入结果，不得为 {@code null}
     * @return 摘要，永不为 {@code null}
     */
    private static String summarizeImportedUnits(ImportedIniContent imported) {
        Objects.requireNonNull(imported, "imported");
        IniRuleSet rules = imported.rules();
        UnitRules plant = rules.unit("GAPOWR");
        UnitRules barracks = rules.unit("GAPILE");
        UnitRules soldier = rules.unit("E1");
        ArtEntry plantArt = imported.art("GAPOWR");
        ArtEntry barracksArt = imported.art("GAPILE");
        return "retail-units="
                + "GAPOWR cost="
                + plant.cost()
                + " power="
                + plant.powerSupplied()
                + "/"
                + plant.powerConsumed()
                + " footprint="
                + plant.footprintWidth()
                + "x"
                + plant.footprintHeight()
                + " image="
                + plantArt.image()
                + ";GAPILE cost="
                + barracks.cost()
                + " power="
                + barracks.powerSupplied()
                + "/"
                + barracks.powerConsumed()
                + " footprint="
                + barracks.footprintWidth()
                + "x"
                + barracks.footprintHeight()
                + " image="
                + barracksArt.image()
                + ";E1 cost="
                + soldier.cost()
                + " speed="
                + soldier.maxSpeed().raw();
    }

    /**
     * sim-png 的解析结果。
     *
     * @param output 输出路径
     * @param scenario 场景名称
     * @param ticks 要推进的逻辑帧数
     * @param width 视口宽
     * @param height 视口高
     * @param zoom 缩放
     * @param sidebar 是否叠画侧边栏
     * @param retail 是否加载原版零售资源
     * @param explicitSize 是否由命令行显式指定了输出画幅尺寸
     * @param retailDir 显式指定的零售资源目录，未指定时为 {@code null}
     * @param mapName 使用的地图名，未指定时为 {@code null}
     * @param spec 世界规格
     * @param rules 规则表
     * @param explicitTicks 是否显式指定了模拟推进帧数
     * @param placePlan 放置演示场景计划，非该场景时可为 {@code null}
     * @param padOriginX 零售地图嵌入场景窗口原点列坐标
     * @param padOriginY 零售地图嵌入场景窗口原点行坐标
     */
    private record Options(
            Path output,
            String scenario,
            int ticks,
            int width,
            int height,
            float zoom,
            boolean sidebar,
            boolean retail,
            boolean explicitSize,
            Path retailDir,
            String mapName,
            SyntheticWorldSpec spec,
            Rules rules,
            boolean explicitTicks,
            PlacePlan placePlan,
            int padOriginX,
            int padOriginY) {

        /**
         * 按场景名称构造选项。
         *
         * @param output 输出路径
         * @param scenario 场景
         * @param ticksOverride 用户指定的帧数；未指定时为 {@code null}
         * @param width 视口宽
         * @param height 视口高
         * @param zoom 缩放
         * @param sidebar 是否叠画侧边栏
         * @param retail 是否加载原版资源
         * @param explicitSize 是否显式指定了画幅宽高
         * @param retailDir 显式零售目录；未指定时为 {@code null}
         * @param mapName 地图名；未指定时为 {@code null}，由默认候选填充
         * @return 选项
         */
        private static Options create(
                Path output,
                String scenario,
                Integer ticksOverride,
                int width,
                int height,
                float zoom,
                boolean sidebar,
                boolean retail,
                boolean explicitSize,
                Path retailDir,
                String mapName) {
            SyntheticWorldSpec spec;
            Rules rules;
            int defaultTicks;
            if ("move".equals(scenario)) {
                spec = SyntheticWorldSpec.standard();
                rules = SyntheticRules.standard();
                defaultTicks = DEFAULT_TICKS;
            } else if ("path".equals(scenario)) {
                spec = SyntheticWorldSpec.walled();
                rules = SyntheticRules.standard();
                defaultTicks = DEFAULT_PATH_TICKS;
            } else if ("attack".equals(scenario)) {
                spec = SyntheticWorldSpec.twoPlayers();
                rules = SyntheticRules.combat();
                defaultTicks = DEFAULT_TICKS;
            } else if ("produce".equals(scenario)) {
                spec = SyntheticWorldSpec.withResources(SyntheticRules.SOLDIER_COST);
                rules = SyntheticRules.combat();
                defaultTicks = SyntheticRules.SOLDIER_PRODUCTION_TICKS + 5;
            } else if ("place".equals(scenario)) {
                spec = SyntheticWorldSpec.placement();
                rules = SyntheticRules.placement();
                defaultTicks = SyntheticRules.BARRACKS_PLACE_TICK + 5;
            } else {
                throw new IllegalArgumentException("未知场景: " + scenario);
            }
            int ticks = ticksOverride == null ? defaultTicks : ticksOverride;
            return new Options(
                    output,
                    scenario,
                    ticks,
                    width,
                    height,
                    zoom,
                    sidebar,
                    retail,
                    explicitSize,
                    retailDir,
                    mapName,
                    spec,
                    rules,
                    ticksOverride != null,
                    PlacePlan.synthetic(),
                    0,
                    0);
        }

        /**
         * 用运行时导入的原版规则重写放置场景的规则表、资源和建造时间。
         *
         * @param imported 导入结果，不得为 {@code null}
         * @return 新选项，永不为 {@code null}
         */
        private Options withImportedPlace(ImportedIniContent imported) {
            Objects.requireNonNull(imported, "imported");
            IniRuleSet importedRules = imported.rules();
            UnitRules plant = importedRules.unit("GAPOWR");
            UnitRules barracks = importedRules.unit("GAPILE");
            int resources = plant.cost() + barracks.cost();
            int powerTick = plant.productionTicks();
            int barracksTick = powerTick + barracks.productionTicks();
            int resolvedTicks = explicitTicks ? ticks : barracksTick + 5;
            return new Options(
                    output,
                    scenario,
                    resolvedTicks,
                    width,
                    height,
                    zoom,
                    sidebar,
                    retail,
                    explicitSize,
                    retailDir,
                    mapName,
                    SyntheticWorldSpec.placement(resources),
                    importedRules,
                    explicitTicks,
                    new PlacePlan(plant.typeId(), barracks.typeId(), powerTick, barracksTick),
                    padOriginX,
                    padOriginY);
        }

        /**
         * 用零售全图替换场景规格，并把放置/移动坐标平移到可玩区锚点。
         *
         * @param retailMap 加载结果，不得为 {@code null}
         * @return 新选项，永不为 {@code null}
         */
        private Options withRetailMap(RetailMapSession retailMap) {
            Objects.requireNonNull(retailMap, "retailMap");
            return new Options(
                    output,
                    scenario,
                    ticks,
                    width,
                    height,
                    zoom,
                    sidebar,
                    retail,
                    explicitSize,
                    retailDir,
                    mapName,
                    retailMap.embeddedSpec(),
                    rules,
                    explicitTicks,
                    placePlan,
                    retailMap.padOriginX(),
                    retailMap.padOriginY());
        }

        /**
         * 构造指定逻辑帧应当提交的指令批次。
         *
         * @param tick 当前逻辑帧号
         * @param initial 加载后的世界初始快照，不可为 {@code null}
         * @return 对应逻辑帧的指令批次，永不为 {@code null}
         */
        private CommandBatch batchForTick(int tick, WorldView initial) {
            int firstId = initial.entityIds()[0];
            int ownerId = initial.entity(firstId).ownerId();
            if ("place".equals(scenario)) {
                return placeBatch(tick, ownerId);
            }
            if (tick != 0) {
                return CommandBatch.empty(tick);
            }
            if ("move".equals(scenario)) {
                return CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.move(
                                        0,
                                        ownerId,
                                        firstId,
                                        DEFAULT_DEST_X + padOriginX,
                                        DEFAULT_DEST_Y + padOriginY)));
            }
            if ("path".equals(scenario)) {
                return CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.move(
                                        0,
                                        ownerId,
                                        firstId,
                                        PATH_DEST_X + padOriginX,
                                        PATH_DEST_Y + padOriginY)));
            }
            if ("attack".equals(scenario)) {
                int targetId = initial.entityIds()[1];
                return CommandBatch.of(
                        0, List.of(ScenarioCommands.attack(0, ownerId, firstId, targetId)));
            }
            if ("produce".equals(scenario)) {
                return CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.produce(
                                        0, ownerId, SyntheticRules.UNIT_TYPE_ID, 1)));
            }
            throw new IllegalArgumentException("未知场景: " + scenario);
        }

        /**
         * 构造放置场景在指定帧的指令：第 0 帧排队发电厂与兵营，随后在可放置帧落下它们。
         *
         * @param tick 逻辑帧
         * @param ownerId 玩家标识
         * @return 批次
         */
        private CommandBatch placeBatch(int tick, int ownerId) {
            if (tick == 0) {
                return CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.produce(0, ownerId, placePlan.powerTypeId(), 1),
                                ScenarioCommands.produce(
                                        0, ownerId, placePlan.barracksTypeId(), 1)));
            }
            if (tick == placePlan.powerPlaceTick()) {
                return CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick,
                                        ownerId,
                                        placePlan.powerTypeId(),
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_X + padOriginX,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_Y + padOriginY)));
            }
            if (tick == placePlan.barracksPlaceTick()) {
                return CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick,
                                        ownerId,
                                        placePlan.barracksTypeId(),
                                        SyntheticWorldSpec.BARRACKS_ORIGIN_X + padOriginX,
                                        SyntheticWorldSpec.BARRACKS_ORIGIN_Y + padOriginY)));
            }
            return CommandBatch.empty(tick);
        }
    }

    /**
     * 放置场景用到的类型标识与可放置帧。
     *
     * @param powerTypeId 发电厂类型标识
     * @param barracksTypeId 兵营类型标识
     * @param powerPlaceTick 发电厂可放置帧
     * @param barracksPlaceTick 兵营可放置帧
     */
    private record PlacePlan(
            int powerTypeId, int barracksTypeId, int powerPlaceTick, int barracksPlaceTick) {

        /**
         * 返回合成放置规则对应的计划。
         *
         * @return 计划，永不为 {@code null}
         */
        private static PlacePlan synthetic() {
            return new PlacePlan(
                    SyntheticRules.POWER_PLANT_TYPE_ID,
                    SyntheticRules.BARRACKS_TYPE_ID,
                    SyntheticRules.POWER_PLANT_PLACE_TICK,
                    SyntheticRules.BARRACKS_PLACE_TICK);
        }
    }
}
