package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.EntityView;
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
import org.openra2.renderer.scene.SceneAssets;
import org.openra2.renderer.scene.SyntheticIsoScenes;
import org.openra2.renderer.scene.WorldViewIsoScene;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/**
 * 把最小模拟跑过若干逻辑帧后，用软件等距渲染把快照写成 PNG。
 *
 * <p>默认在 5×5 合成地图上把玩家 0 的单位从 (1, 1) 移动到 (3, 3)，再渲染当前 {@link WorldView}。渲染只读取快照，不依赖模拟模块的可变状态。
 */
public final class SimPngCommand {

    /** 默认推进的逻辑帧数。 */
    public static final int DEFAULT_TICKS = 60;

    /** 默认缩放。 */
    public static final float DEFAULT_ZOOM = 1.0f;

    /** 默认移动目标单元格 X。 */
    public static final int DEFAULT_DEST_X = 3;

    /** 默认移动目标单元格 Y。 */
    public static final int DEFAULT_DEST_Y = 3;

    /** 构造命令处理器。 */
    public SimPngCommand() {}

    /**
     * 运行最小模拟并写出 PNG。
     *
     * <p>用法：{@code sim-png <输出png> [--ticks 帧数] [--width 宽] [--height 高] [--zoom 缩放]}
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
        simulation.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        WorldView initial = simulation.view();
        if (initial.entityIds().length == 0) {
            throw new IllegalStateException("合成对局没有可绘制的单位");
        }
        int entityId = initial.entityIds()[0];
        int ownerId = initial.entity(entityId).ownerId();
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.move(
                                        0, ownerId, entityId, DEFAULT_DEST_X, DEFAULT_DEST_Y))));
        for (int frame = 1; frame < options.ticks; frame++) {
            simulation.step(CommandBatch.empty(frame));
        }
        WorldView world = simulation.view();
        SceneAssets assets = SyntheticIsoScenes.assets();
        IsoScene scene =
                WorldViewIsoScene.from(
                        world,
                        SyntheticIsoScenes.TILESET_ID,
                        SyntheticIsoScenes.PALETTE_ID,
                        SyntheticIsoScenes.SPRITE_ID);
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
        }
        ArgbPng.write(image, options.output);
        EntityView entity = world.entity(entityId);
        out.println(
                "tick="
                        + world.tick()
                        + " checksum="
                        + Long.toUnsignedString(world.checksum(), 16)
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
                        + " output="
                        + options.output);
        return InspectApplication.EXIT_SUCCESS;
    }

    /**
     * 把指定单位当前占用的单元格格式化成摘要。
     *
     * @param world 快照
     * @param entityId 单位标识
     * @return 摘要文本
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
                    "用法: sim-png <输出png> [--ticks 帧数] [--width 宽] [--height 高] [--zoom 缩放]");
        }
        Path output = Path.of(args[1]);
        int ticks = DEFAULT_TICKS;
        int width = SyntheticIsoScenes.DEFAULT_WIDTH;
        int height = SyntheticIsoScenes.DEFAULT_HEIGHT;
        float zoom = DEFAULT_ZOOM;
        int index = 2;
        while (index < args.length) {
            String option = args[index];
            if ("--ticks".equals(option) && index + 1 < args.length) {
                ticks = parsePositiveInt(args[index + 1], "ticks");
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
            } else {
                throw new IllegalArgumentException("无法识别的参数: " + option);
            }
        }
        return new Options(output, ticks, width, height, zoom);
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
     * @param ticks 要推进的逻辑帧数
     * @param width 视口宽
     * @param height 视口高
     * @param zoom 缩放
     */
    private record Options(Path output, int ticks, int width, int height, float zoom) {}
}
