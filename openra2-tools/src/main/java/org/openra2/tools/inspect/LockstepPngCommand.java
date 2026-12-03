package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.openra2.client.ui.SnapshotUserInterface;
import org.openra2.client.ui.SyntheticUiAssets;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.ArgbPng;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoScene;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.SceneAssets;
import org.openra2.renderer.scene.SyntheticIsoScenes;
import org.openra2.renderer.scene.WorldViewIsoScene;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;
import org.openra2.sim.network.LockstepMatch;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/**
 * 用两个独立模拟跑一局进程内锁步，确认校验和一致后把其中一侧画面写成 PNG。
 *
 * <p>用法：{@code lockstep-png <输出png> [--ticks 帧数] [--width 宽] [--height 高]}
 */
public final class LockstepPngCommand {

    /** 默认推进帧数。 */
    public static final int DEFAULT_TICKS = 30;

    /** 构造命令处理器。 */
    public LockstepPngCommand() {}

    /**
     * 运行锁步演示并写出 PNG。
     *
     * @param args 完整命令行
     * @param out 标准输出，不得为 {@code null}
     * @return 退出码
     * @throws IOException 若写文件失败
     * @throws IllegalStateException 若某一帧指令未到齐，或两侧校验和不一致
     */
    public int run(String[] args, PrintWriter out) throws IOException {
        Objects.requireNonNull(args, "args");
        Objects.requireNonNull(out, "out");
        Options options = parse(args);
        LockstepMatch match =
                LockstepMatch.twoPlayers(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        int entityId = match.simulation(0).view().entityIds()[0];
        match.submit(0, CommandBatch.of(0, List.of(ScenarioCommands.move(0, 0, entityId, 3, 3))));
        match.submit(1, CommandBatch.empty(0));
        if (!match.tryAdvance()) {
            throw new IllegalStateException("第 0 帧指令未到齐");
        }
        for (int frame = 1; frame < options.ticks; frame++) {
            match.submit(0, CommandBatch.empty(frame));
            match.submit(1, CommandBatch.empty(frame));
            if (!match.tryAdvance()) {
                throw new IllegalStateException("第 " + frame + " 帧指令未到齐");
            }
        }
        if (match.simulation(0).checksum() != match.simulation(1).checksum()) {
            throw new IllegalStateException("锁步结束后两侧校验和仍不一致");
        }
        WorldView world = match.simulation(0).view();
        SceneAssets assets = SyntheticUiAssets.worldAndUiAssets();
        IsoScene scene =
                WorldViewIsoScene.from(
                        world,
                        SyntheticIsoScenes.TILESET_ID,
                        SyntheticIsoScenes.PALETTE_ID,
                        SyntheticIsoScenes.SPRITE_ID);
        Camera camera = SyntheticIsoScenes.camera(options.width, options.height, 1.0f);
        DrawPlan plan = IsoSceneBuilder.buildCentered(camera, scene, assets);
        ArgbImage image;
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            image =
                    renderer.render(
                            new IsoRenderRequest(
                                    plan,
                                    assets,
                                    options.width,
                                    options.height,
                                    SyntheticIsoScenes.DEFAULT_BACKGROUND,
                                    1.0f));
            SnapshotUserInterface ui =
                    new SnapshotUserInterface(options.width, options.height, 0, entityId);
            DrawPlan.Builder uiBuilder = new DrawPlan.Builder();
            ui.contribute(world, uiBuilder);
            renderer.renderOverlay(image, uiBuilder.build(), assets);
        }
        ArgbPng.write(image, options.output);
        out.println(
                "lockstep=ok tick="
                        + world.tick()
                        + " checksum="
                        + Long.toUnsignedString(world.checksum(), 16)
                        + " output="
                        + options.output);
        return InspectApplication.EXIT_SUCCESS;
    }

    /**
     * 解析参数。
     *
     * @param args 参数
     * @return 选项
     */
    private static Options parse(String[] args) {
        if (args.length < 2 || args[1].startsWith("--")) {
            throw new IllegalArgumentException(
                    "用法: lockstep-png <输出png> [--ticks 帧数] [--width 宽] [--height 高]");
        }
        Path output = Path.of(args[1]);
        int ticks = DEFAULT_TICKS;
        int width = SyntheticIsoScenes.DEFAULT_WIDTH;
        int height = SyntheticIsoScenes.DEFAULT_HEIGHT;
        int index = 2;
        while (index < args.length) {
            String option = args[index];
            if ("--ticks".equals(option) && index + 1 < args.length) {
                ticks = Integer.parseInt(args[index + 1]);
                if (ticks <= 0) {
                    throw new IllegalArgumentException("ticks 必须为正: " + args[index + 1]);
                }
                index += 2;
            } else if ("--width".equals(option) && index + 1 < args.length) {
                width = Integer.parseInt(args[index + 1]);
                index += 2;
            } else if ("--height".equals(option) && index + 1 < args.length) {
                height = Integer.parseInt(args[index + 1]);
                index += 2;
            } else {
                throw new IllegalArgumentException("无法识别的参数: " + option);
            }
        }
        return new Options(output, ticks, width, height);
    }

    /**
     * 解析结果。
     *
     * @param output 输出路径
     * @param ticks 帧数
     * @param width 宽
     * @param height 高
     */
    private record Options(Path output, int ticks, int width, int height) {}
}
