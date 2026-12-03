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
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.campaign.Mission;
import org.openra2.sim.campaign.SyntheticCampaigns;
import org.openra2.sim.scenario.ScenarioCommands;

/**
 * 跑完一条合成任务并把带侧边栏的最终画面写成 PNG，同时在标准输出报告胜负。
 *
 * <p>用法：{@code mission-png <输出png> [--mission first-strike|recon] [--ticks 帧数] [--width 宽]
 * [--height 高]}
 */
public final class MissionPngCommand {

    /** 构造命令处理器。 */
    public MissionPngCommand() {}

    /**
     * 运行任务并写出 PNG。
     *
     * @param args 完整命令行
     * @param out 标准输出，不得为 {@code null}
     * @return 退出码
     * @throws IOException 若写文件失败
     */
    public int run(String[] args, PrintWriter out) throws IOException {
        Objects.requireNonNull(args, "args");
        Objects.requireNonNull(out, "out");
        Options options = parse(args);
        DeterministicSimulation simulation = new DeterministicSimulation();
        simulation.loadMission(options.mission);
        WorldView initial = simulation.view();
        simulation.step(openingBatch(options.mission, initial));
        for (int frame = 1; frame < options.ticks; frame++) {
            simulation.step(CommandBatch.empty(frame));
        }
        WorldView world = simulation.view();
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
                    new SnapshotUserInterface(
                            options.width, options.height, 0, initial.entityIds()[0]);
            DrawPlan.Builder uiBuilder = new DrawPlan.Builder();
            ui.contribute(world, uiBuilder);
            renderer.renderOverlay(image, uiBuilder.build(), assets);
        }
        ArgbPng.write(image, options.output);
        out.println(
                "mission="
                        + world.mission().id()
                        + " status="
                        + world.mission().status()
                        + " tick="
                        + world.tick()
                        + " checksum="
                        + Long.toUnsignedString(world.checksum(), 16)
                        + " output="
                        + options.output);
        return InspectApplication.EXIT_SUCCESS;
    }

    /**
     * 按任务构造开场指令。
     *
     * @param mission 任务
     * @param initial 初始快照
     * @return 批次
     */
    private static CommandBatch openingBatch(Mission mission, WorldView initial) {
        int firstId = initial.entityIds()[0];
        if (SyntheticCampaigns.FIRST_STRIKE_ID.equals(mission.id())) {
            return CommandBatch.of(
                    0, List.of(ScenarioCommands.attack(0, 0, firstId, initial.entityIds()[1])));
        }
        return CommandBatch.of(
                0,
                List.of(
                        ScenarioCommands.move(
                                0,
                                0,
                                firstId,
                                SyntheticCampaigns.RECON_CELL_X,
                                SyntheticCampaigns.RECON_CELL_Y)));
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
                    "用法: mission-png <输出png> [--mission first-strike|recon] [--ticks 帧数] [--width 宽] [--height 高]");
        }
        Path output = Path.of(args[1]);
        String missionId = SyntheticCampaigns.FIRST_STRIKE_ID;
        Integer ticksOverride = null;
        int width = SyntheticIsoScenes.DEFAULT_WIDTH;
        int height = SyntheticIsoScenes.DEFAULT_HEIGHT;
        int index = 2;
        while (index < args.length) {
            String option = args[index];
            if ("--mission".equals(option) && index + 1 < args.length) {
                missionId = args[index + 1];
                index += 2;
            } else if ("--ticks".equals(option) && index + 1 < args.length) {
                int parsed = Integer.parseInt(args[index + 1]);
                if (parsed <= 0) {
                    throw new IllegalArgumentException("ticks 必须为正: " + args[index + 1]);
                }
                ticksOverride = parsed;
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
        Mission mission;
        int defaultTicks;
        if (SyntheticCampaigns.FIRST_STRIKE_ID.equals(missionId)
                || "first-strike".equals(missionId)) {
            mission = SyntheticCampaigns.firstStrike();
            defaultTicks = 20;
        } else if (SyntheticCampaigns.RECON_ID.equals(missionId) || "recon".equals(missionId)) {
            mission = SyntheticCampaigns.recon();
            defaultTicks = 60;
        } else {
            throw new IllegalArgumentException("未知任务: " + missionId);
        }
        int ticks = ticksOverride == null ? defaultTicks : ticksOverride;
        return new Options(output, mission, ticks, width, height);
    }

    /**
     * 解析结果。
     *
     * @param output 输出路径
     * @param mission 任务
     * @param ticks 帧数
     * @param width 宽
     * @param height 高
     */
    private record Options(Path output, Mission mission, int ticks, int width, int height) {}
}
