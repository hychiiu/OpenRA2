package org.openra2.tools.inspect;

import java.io.PrintWriter;
import java.util.List;
import java.util.Objects;
import org.openra2.client.audio.AudioCue;
import org.openra2.client.audio.RecordingAudioEngine;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Rules;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldView;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/**
 * 在合成对局上推进若干帧，并用记录式音频引擎列出由快照差异产生的声音提示。
 *
 * <p>本命令不打开音频设备。用法：{@code audio-cues [--scenario attack|produce|move] [--ticks 帧数]}
 */
public final class AudioCuesCommand {

    /** 构造命令处理器。 */
    public AudioCuesCommand() {}

    /**
     * 运行提示列举。
     *
     * @param args 完整命令行，第一项为 {@code audio-cues}
     * @param out 标准输出，不得为 {@code null}
     * @return 退出码
     * @throws NullPointerException 若参数或输出为 {@code null}
     */
    public int run(String[] args, PrintWriter out) {
        Objects.requireNonNull(args, "args");
        Objects.requireNonNull(out, "out");
        Options options = parse(args);
        Simulation simulation = new DeterministicSimulation();
        simulation.load(options.spec, options.rules);
        try (RecordingAudioEngine audio = new RecordingAudioEngine()) {
            audio.consume(simulation.view());
            for (int frame = 0; frame < options.ticks; frame++) {
                int tick = Math.toIntExact(simulation.view().tick());
                CommandBatch batch =
                        frame == 0
                                ? openingBatch(options.scenario, simulation.view(), tick)
                                : CommandBatch.empty(tick);
                simulation.step(batch);
                audio.consume(simulation.view());
            }
            List<AudioCue> cues = audio.cues();
            out.println(
                    "scenario="
                            + options.scenario
                            + " tick="
                            + simulation.view().tick()
                            + " cues="
                            + cues.size());
            for (int i = 0; i < cues.size(); i++) {
                AudioCue cue = cues.get(i);
                out.println(cue.kind() + " tick=" + cue.tick() + " id=" + cue.subjectId());
            }
        }
        return InspectApplication.EXIT_SUCCESS;
    }

    /**
     * 构造开场指令。
     *
     * @param scenario 场景
     * @param initial 快照
     * @param tick 帧
     * @return 批次
     */
    private static CommandBatch openingBatch(String scenario, WorldView initial, int tick) {
        int firstId = initial.entityIds()[0];
        int ownerId = initial.entity(firstId).ownerId();
        if ("attack".equals(scenario)) {
            return CommandBatch.of(
                    tick,
                    List.of(
                            ScenarioCommands.attack(
                                    tick, ownerId, firstId, initial.entityIds()[1])));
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
        String scenario = "attack";
        Integer ticksOverride = null;
        int index = 1;
        while (index < args.length) {
            String option = args[index];
            if ("--scenario".equals(option) && index + 1 < args.length) {
                scenario = args[index + 1];
                index += 2;
            } else if ("--ticks".equals(option) && index + 1 < args.length) {
                try {
                    int value = Integer.parseInt(args[index + 1]);
                    if (value <= 0) {
                        throw new IllegalArgumentException("ticks 必须为正: " + args[index + 1]);
                    }
                    ticksOverride = value;
                } catch (NumberFormatException exception) {
                    throw new IllegalArgumentException("ticks 不是整数: " + args[index + 1], exception);
                }
                index += 2;
            } else {
                throw new IllegalArgumentException("无法识别的参数: " + option);
            }
        }
        SyntheticWorldSpec spec;
        Rules rules;
        int defaultTicks;
        if ("attack".equals(scenario)) {
            spec = SyntheticWorldSpec.twoPlayers();
            rules = SyntheticRules.combat();
            defaultTicks = 60;
        } else if ("produce".equals(scenario)) {
            spec = SyntheticWorldSpec.withResources(SyntheticRules.SOLDIER_COST);
            rules = SyntheticRules.combat();
            defaultTicks = SyntheticRules.SOLDIER_PRODUCTION_TICKS + 5;
        } else if ("move".equals(scenario)) {
            spec = SyntheticWorldSpec.standard();
            rules = SyntheticRules.standard();
            defaultTicks = 20;
        } else {
            throw new IllegalArgumentException("未知场景: " + scenario);
        }
        int ticks = ticksOverride == null ? defaultTicks : ticksOverride;
        return new Options(scenario, ticks, spec, rules);
    }

    /**
     * 解析结果。
     *
     * @param scenario 场景
     * @param ticks 帧数
     * @param spec 规格
     * @param rules 规则
     */
    private record Options(String scenario, int ticks, SyntheticWorldSpec spec, Rules rules) {}
}
