package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.client.ui.SnapshotUserInterface;
import org.openra2.client.ui.SyntheticUiAssets;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.ArgbPng;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoScene;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.renderer.scene.SceneAssets;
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
 * 后，地形和单位/建筑改用本机原版 TMP/SHP/PAL；找不到零售目录时直接失败，不会退回绿格子和红色十字。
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
     * [--width 宽] [--height 高] [--zoom 缩放] [--sidebar] [--retail] [--retail-dir 目录]}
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
        Simulation simulation = new DeterministicSimulation();
        simulation.load(options.spec, options.rules);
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
        if (options.retail) {
            Path directory =
                    options.retailDir == null
                            ? RetailPaths.require()
                            : RetailPaths.require(options.retailDir);
            RetailSceneAssets.Bundle bundle = RetailSceneAssets.load(directory);
            retailEntries = bundle.entries();
            MemorySceneAssets worldAssets = bundle.assets();
            assets =
                    options.sidebar
                            ? SyntheticUiAssets.addChrome(worldAssets.toBuilder()).build()
                            : worldAssets;
            scene = WorldViewIsoScene.from(world, bundle.binding());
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
        Camera camera = SyntheticIsoScenes.camera(options.width, options.height, options.zoom);
        DrawPlan plan = IsoSceneBuilder.buildCentered(camera, scene, assets);
        IsoRenderRequest request =
                new IsoRenderRequest(
                        plan,
                        assets,
                        options.width,
                        options.height,
                        SyntheticIsoScenes.DEFAULT_BACKGROUND,
                        options.zoom);
        ArgbImage image;
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            image = renderer.render(request);
            if (options.sidebar) {
                SnapshotUserInterface ui =
                        new SnapshotUserInterface(
                                options.width, options.height, 0, firstLivingId(world));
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
    private static int firstLivingId(WorldView world) {
        int[] ids = world.entityIds();
        for (int i = 0; i < ids.length; i++) {
            if (world.entity(ids[i]).isAlive()) {
                return ids[i];
            }
        }
        return -1;
    }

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
                    "用法: sim-png <输出png> [--scenario move|path|attack|produce|place] [--ticks 帧数] [--width 宽] [--height 高] [--zoom 缩放] [--sidebar] [--retail] [--retail-dir 目录]");
        }
        Path output = Path.of(args[1]);
        String scenario = "move";
        Integer ticksOverride = null;
        int width = SyntheticIsoScenes.DEFAULT_WIDTH;
        int height = SyntheticIsoScenes.DEFAULT_HEIGHT;
        float zoom = DEFAULT_ZOOM;
        boolean sidebar = false;
        boolean retail = false;
        Path retailDir = null;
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
                index += 2;
            } else if ("--height".equals(option) && index + 1 < args.length) {
                height = parsePositiveInt(args[index + 1], "height");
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
            } else {
                throw new IllegalArgumentException("无法识别的参数: " + option);
            }
        }
        return Options.create(
                output, scenario, ticksOverride, width, height, zoom, sidebar, retail, retailDir);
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
     * sim-png 的解析结果。
     *
     * @param output 输出路径
     * @param scenario 场景名称
     * @param ticks 要推进的逻辑帧数
     * @param width 视口宽
     * @param height 视口高
     * @param zoom 缩放
     * @param spec 世界规格
     * @param rules 规则表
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
            Path retailDir,
            SyntheticWorldSpec spec,
            Rules rules) {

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
         * @param retailDir 显式零售目录；未指定时为 {@code null}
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
                Path retailDir) {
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
                    output, scenario, ticks, width, height, zoom, sidebar, retail, retailDir, spec,
                    rules);
        }

        /**
         * 构造第 0 帧的开场指令批次。
         *
         * @param initial 加载后的快照
         * @return 批次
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
                                        0, ownerId, firstId, DEFAULT_DEST_X, DEFAULT_DEST_Y)));
            }
            if ("path".equals(scenario)) {
                return CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.move(
                                        0, ownerId, firstId, PATH_DEST_X, PATH_DEST_Y)));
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
        private static CommandBatch placeBatch(int tick, int ownerId) {
            if (tick == 0) {
                return CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.produce(
                                        0, ownerId, SyntheticRules.POWER_PLANT_TYPE_ID, 1),
                                ScenarioCommands.produce(
                                        0, ownerId, SyntheticRules.BARRACKS_TYPE_ID, 1)));
            }
            if (tick == SyntheticRules.POWER_PLANT_PLACE_TICK) {
                return CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick,
                                        ownerId,
                                        SyntheticRules.POWER_PLANT_TYPE_ID,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_X,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_Y)));
            }
            if (tick == SyntheticRules.BARRACKS_PLACE_TICK) {
                return CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick,
                                        ownerId,
                                        SyntheticRules.BARRACKS_TYPE_ID,
                                        SyntheticWorldSpec.BARRACKS_ORIGIN_X,
                                        SyntheticWorldSpec.BARRACKS_ORIGIN_Y)));
            }
            return CommandBatch.empty(tick);
        }
    }
}
