package org.openra2.tools.inspect;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Rules;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldView;
import org.openra2.core.save.GameSave;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.save.BinarySaveFormat;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/**
 * 把合成对局写成二进制存档，再读回并校验校验和；还可以让恢复后的对局与对照局继续推进同一段指令。
 *
 * <p>本命令不依赖窗口。用法：{@code save-roundtrip <输出文件> [--scenario move|path|attack|produce|place] [--ticks
 * 帧数] [--continue-ticks 续步帧数]}
 */
public final class SaveRoundtripCommand {

    /** 默认推进到存档点的逻辑帧数。 */
    public static final int DEFAULT_TICKS = 20;

    /** 默认在加载后再继续的逻辑帧数。 */
    public static final int DEFAULT_CONTINUE_TICKS = 20;

    /** 构造命令处理器。 */
    public SaveRoundtripCommand() {}

    /**
     * 运行存档往返。
     *
     * @param args 完整命令行，第一项为 {@code save-roundtrip}
     * @param out 标准输出，不得为 {@code null}
     * @return 退出码
     * @throws NullPointerException 若参数或输出为 {@code null}
     * @throws IOException 若读写文件失败
     * @throws IllegalStateException 若读回或恢复后续步的校验和与对照局不一致
     */
    public int run(String[] args, PrintWriter out) throws IOException {
        Objects.requireNonNull(args, "args");
        Objects.requireNonNull(out, "out");
        Options options = parse(args);
        Simulation control = new DeterministicSimulation();
        control.load(options.spec, options.rules);
        play(control, options, options.ticks, true);
        GameSave saved = control.save();
        BinarySaveFormat format = new BinarySaveFormat();
        try (OutputStream stream = Files.newOutputStream(options.output)) {
            format.write(stream, saved);
        }
        GameSave loaded;
        try (InputStream stream = Files.newInputStream(options.output)) {
            loaded = format.read(stream);
        }
        if (loaded.checksum() != saved.checksum() || loaded.tick() != saved.tick()) {
            throw new IllegalStateException(
                    "读回的存档与写出不一致: tick="
                            + loaded.tick()
                            + "/"
                            + saved.tick()
                            + " checksum="
                            + Long.toUnsignedString(loaded.checksum(), 16)
                            + "/"
                            + Long.toUnsignedString(saved.checksum(), 16));
        }
        Simulation restored = new DeterministicSimulation();
        restored.loadSave(loaded, options.rules);
        if (restored.view().checksum() != control.view().checksum()) {
            throw new IllegalStateException("加载后的校验和与对照局不一致");
        }
        if (options.continueTicks > 0) {
            play(control, options, options.continueTicks, false);
            play(restored, options, options.continueTicks, false);
            if (restored.view().checksum() != control.view().checksum()) {
                throw new IllegalStateException(
                        "恢复后继续推进的校验和与对照局不一致: "
                                + Long.toUnsignedString(restored.view().checksum(), 16)
                                + " / "
                                + Long.toUnsignedString(control.view().checksum(), 16));
            }
        }
        WorldView view = restored.view();
        out.println(
                "scenario="
                        + options.scenario
                        + " tick="
                        + view.tick()
                        + " checksum="
                        + Long.toUnsignedString(view.checksum(), 16)
                        + " continueTicks="
                        + options.continueTicks
                        + " output="
                        + options.output);
        return InspectApplication.EXIT_SUCCESS;
    }

    /**
     * 按与 {@code sim-png} 相同的开场指令推进若干帧。
     *
     * @param simulation 模拟
     * @param options 解析后的选项
     * @param ticks 帧数
     * @param opening 若为 {@code true} 则在当前帧发出开场指令，否则全部为空批次
     */
    private static void play(Simulation simulation, Options options, int ticks, boolean opening) {
        for (int frame = 0; frame < ticks; frame++) {
            int tick = Math.toIntExact(simulation.view().tick());
            CommandBatch batch;
            if (opening) {
                batch = batchForTick(options.scenario, simulation.view(), tick);
            } else {
                batch = CommandBatch.empty(tick);
            }
            simulation.step(batch);
        }
    }

    /**
     * 按场景名称构造开场指令。
     *
     * @param scenario 场景
     * @param initial 快照
     * @param tick 当前帧
     * @return 批次
     */
    private static CommandBatch batchForTick(String scenario, WorldView initial, int tick) {
        int firstId = initial.entityIds()[0];
        int ownerId = initial.entity(firstId).ownerId();
        if ("place".equals(scenario)) {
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
        if (tick != 0) {
            return CommandBatch.empty(tick);
        }
        if ("path".equals(scenario)) {
            return CommandBatch.of(
                    tick, List.of(ScenarioCommands.move(tick, ownerId, firstId, 5, 3)));
        }
        if ("attack".equals(scenario)) {
            int targetId = initial.entityIds()[1];
            return CommandBatch.of(
                    tick, List.of(ScenarioCommands.attack(tick, ownerId, firstId, targetId)));
        }
        if ("produce".equals(scenario)) {
            return CommandBatch.of(
                    tick,
                    List.of(
                            ScenarioCommands.produce(
                                    tick, ownerId, SyntheticRules.UNIT_TYPE_ID, 1)));
        }
        return CommandBatch.of(tick, List.of(ScenarioCommands.move(tick, ownerId, firstId, 3, 3)));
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
                    "用法: save-roundtrip <输出文件> [--scenario move|path|attack|produce|place] [--ticks 帧数] [--continue-ticks 续步帧数]");
        }
        Path output = Path.of(args[1]);
        String scenario = "move";
        Integer ticksOverride = null;
        Integer continueOverride = null;
        int index = 2;
        while (index < args.length) {
            String option = args[index];
            if ("--scenario".equals(option) && index + 1 < args.length) {
                scenario = args[index + 1];
                index += 2;
            } else if ("--ticks".equals(option) && index + 1 < args.length) {
                ticksOverride = parsePositiveInt(args[index + 1], "ticks");
                index += 2;
            } else if ("--continue-ticks".equals(option) && index + 1 < args.length) {
                continueOverride = parseNonNegativeInt(args[index + 1], "continue-ticks");
                index += 2;
            } else {
                throw new IllegalArgumentException("无法识别的参数: " + option);
            }
        }
        SyntheticWorldSpec spec;
        Rules rules;
        if ("move".equals(scenario)) {
            spec = SyntheticWorldSpec.standard();
            rules = SyntheticRules.standard();
        } else if ("path".equals(scenario)) {
            spec = SyntheticWorldSpec.walled();
            rules = SyntheticRules.standard();
        } else if ("attack".equals(scenario)) {
            spec = SyntheticWorldSpec.twoPlayers();
            rules = SyntheticRules.combat();
        } else if ("produce".equals(scenario)) {
            spec = SyntheticWorldSpec.withResources(SyntheticRules.SOLDIER_COST);
            rules = SyntheticRules.combat();
        } else if ("place".equals(scenario)) {
            spec = SyntheticWorldSpec.placement();
            rules = SyntheticRules.placement();
        } else {
            throw new IllegalArgumentException("未知场景: " + scenario);
        }
        int defaultTicks =
                "place".equals(scenario) ? SyntheticRules.BARRACKS_PLACE_TICK + 5 : DEFAULT_TICKS;
        int ticks = ticksOverride == null ? defaultTicks : ticksOverride;
        int continueTicks = continueOverride == null ? DEFAULT_CONTINUE_TICKS : continueOverride;
        return new Options(output, scenario, ticks, continueTicks, spec, rules);
    }

    /**
     * 解析正整数。
     *
     * @param text 文本
     * @param name 名称
     * @return 数值
     */
    private static int parsePositiveInt(String text, String name) {
        int value = parseNonNegativeInt(text, name);
        if (value <= 0) {
            throw new IllegalArgumentException(name + " 必须为正: " + text);
        }
        return value;
    }

    /**
     * 解析非负整数。
     *
     * @param text 文本
     * @param name 名称
     * @return 数值
     */
    private static int parseNonNegativeInt(String text, String name) {
        try {
            int value = Integer.parseInt(text);
            if (value < 0) {
                throw new IllegalArgumentException(name + " 必须为非负: " + text);
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(name + " 不是整数: " + text, exception);
        }
    }

    /**
     * 解析结果。
     *
     * @param output 输出路径
     * @param scenario 场景名
     * @param ticks 存档前帧数
     * @param continueTicks 加载后续步帧数
     * @param spec 世界规格
     * @param rules 规则表
     */
    private record Options(
            Path output,
            String scenario,
            int ticks,
            int continueTicks,
            SyntheticWorldSpec spec,
            Rules rules) {}
}
