package org.openra2.client.app;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.client.audio.AudioEngine;
import org.openra2.client.audio.RecordingAudioEngine;
import org.openra2.client.ui.SnapshotUserInterface;
import org.openra2.client.ui.SyntheticUiAssets;
import org.openra2.client.ui.UserInterface;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Rules;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldSpec;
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

/**
 * 不依赖窗口或显示服务器的桌面应用程序实现。
 *
 * <p>它装配模拟、只读界面、音频引擎和软件渲染，按预先提供的指令批次推进逻辑帧，并可把带侧边栏的最终画面写成 PNG。需要 GLFW
 * 窗口的演示不在本类型中实现，以免在无显示服务器的环境中无法验收。
 */
public final class SoftwareGameApplication implements GameApplication {

    private final Simulation simulation;
    private final UserInterface userInterface;
    private final AudioEngine audio;
    private final SoftwareIsoSceneRenderer renderer;
    private final SceneAssets assets;
    private final InputMapper inputMapper;
    private final List<CommandBatch> script;
    private final int maxTicks;
    private final int width;
    private final int height;
    private final float zoom;
    private final Path output;
    private final boolean closeAudio;
    private boolean started;
    private boolean stopRequested;
    private boolean closed;
    private WorldView lastView;
    private DrawPlan lastUiPlan;

    /**
     * 用给定规格和规则构造应用程序，默认使用记录式音频引擎和带侧边栏的合成界面。
     *
     * @param spec 世界规格，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @param script 预先编排的指令批次，不得为 {@code null}
     * @param maxTicks 最多推进的逻辑帧数，必须为正
     * @param width 视口宽，必须为正
     * @param height 视口高，必须为正
     * @param zoom 摄像机缩放，必须是正的有限值
     * @param output 可选的 PNG 输出路径，可为 {@code null}
     */
    public SoftwareGameApplication(
            WorldSpec spec,
            Rules rules,
            List<CommandBatch> script,
            int maxTicks,
            int width,
            int height,
            float zoom,
            Path output) {
        this(
                createLoaded(spec, rules),
                new SnapshotUserInterface(width, height, 0, InputContext.NO_TARGET),
                new RecordingAudioEngine(),
                true,
                new DefaultInputMapper(),
                script,
                maxTicks,
                width,
                height,
                zoom,
                output);
    }

    /**
     * 用已经装配好的组件构造应用程序。
     *
     * @param simulation 已加载的模拟，不得为 {@code null}
     * @param userInterface 界面，不得为 {@code null}
     * @param audio 音频引擎，不得为 {@code null}
     * @param closeAudio 关闭应用时是否同时关闭音频引擎
     * @param inputMapper 输入映射器，不得为 {@code null}
     * @param script 指令批次，不得为 {@code null}
     * @param maxTicks 最多推进的逻辑帧数，必须为正
     * @param width 视口宽，必须为正
     * @param height 视口高，必须为正
     * @param zoom 摄像机缩放，必须是正的有限值
     * @param output 可选的 PNG 输出路径，可为 {@code null}
     * @throws NullPointerException 若必选参数为 {@code null}
     * @throws IllegalArgumentException 若脚本帧号不是严格递增，或帧数、视口、缩放不合法
     */
    public SoftwareGameApplication(
            Simulation simulation,
            UserInterface userInterface,
            AudioEngine audio,
            boolean closeAudio,
            InputMapper inputMapper,
            List<CommandBatch> script,
            int maxTicks,
            int width,
            int height,
            float zoom,
            Path output) {
        this.simulation = Objects.requireNonNull(simulation, "simulation");
        this.userInterface = Objects.requireNonNull(userInterface, "userInterface");
        this.audio = Objects.requireNonNull(audio, "audio");
        this.closeAudio = closeAudio;
        this.inputMapper = Objects.requireNonNull(inputMapper, "inputMapper");
        Objects.requireNonNull(script, "script");
        if (maxTicks <= 0) {
            throw new IllegalArgumentException("推进帧数必须为正: " + maxTicks);
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("视口尺寸必须为正: " + width + "x" + height);
        }
        if (!(zoom > 0.0f) || Float.isInfinite(zoom)) {
            throw new IllegalArgumentException("缩放必须是正的有限值: " + zoom);
        }
        this.script = copyScript(script);
        this.maxTicks = maxTicks;
        this.width = width;
        this.height = height;
        this.zoom = zoom;
        this.output = output;
        this.renderer = new SoftwareIsoSceneRenderer();
        this.assets = SyntheticUiAssets.worldAndUiAssets();
    }

    /**
     * 加载一份新的确定性模拟。
     *
     * @param spec 规格
     * @param rules 规则
     * @return 已加载的模拟
     */
    private static Simulation createLoaded(WorldSpec spec, Rules rules) {
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(rules, "rules");
        DeterministicSimulation loaded = new DeterministicSimulation();
        loaded.load(spec, rules);
        return loaded;
    }

    /**
     * 复制并校验脚本批次：帧号必须严格递增。
     *
     * @param source 源列表
     * @return 副本
     */
    private static List<CommandBatch> copyScript(List<CommandBatch> source) {
        List<CommandBatch> copy = new ArrayList<>(source.size());
        int previousTick = -1;
        for (int i = 0; i < source.size(); i++) {
            CommandBatch batch = Objects.requireNonNull(source.get(i), "batch");
            if (batch.tick() <= previousTick) {
                throw new IllegalArgumentException(
                        "脚本批次帧号必须严格递增: previous=" + previousTick + ", current=" + batch.tick());
            }
            previousTick = batch.tick();
            copy.add(batch);
        }
        return List.copyOf(copy);
    }

    @Override
    public void run() {
        ensureOpen();
        if (started) {
            throw new IllegalStateException("应用程序已经启动");
        }
        started = true;
        lastView = simulation.view();
        audio.consume(lastView);
        int scriptIndex = 0;
        int stepped = 0;
        while (!stopRequested && stepped < maxTicks) {
            int tick = Math.toIntExact(simulation.view().tick());
            CommandBatch batch;
            if (scriptIndex < script.size() && script.get(scriptIndex).tick() == tick) {
                batch = script.get(scriptIndex);
                scriptIndex++;
            } else {
                batch = CommandBatch.empty(tick);
            }
            simulation.step(batch);
            lastView = simulation.view();
            audio.consume(lastView);
            stepped++;
        }
        lastUiPlan = composeUi(lastView);
        if (output != null) {
            try {
                ArgbPng.write(renderFrame(lastView, lastUiPlan), output);
            } catch (IOException exception) {
                throw new IllegalStateException("写出最终画面失败: " + output, exception);
            }
        }
    }

    /**
     * 把一次输入事件映射为指令。本方法不推进模拟，便于测试映射路径。
     *
     * @param event 事件，不得为 {@code null}
     * @param context 上下文，不得为 {@code null}
     * @return 指令；该事件不产生指令时为空
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalStateException 若已经关闭
     */
    public Optional<Command> mapInput(InputEvent event, InputContext context) {
        ensureOpen();
        return inputMapper.map(event, context);
    }

    /**
     * 返回最近一次循环结束时的世界快照。
     *
     * @return 快照；尚未运行时为 {@code null}
     */
    public WorldView lastView() {
        return lastView;
    }

    /**
     * 返回最近一次循环结束时由界面贡献的绘制计划。
     *
     * @return 绘制计划；尚未运行时为 {@code null}
     */
    public DrawPlan lastUiPlan() {
        return lastUiPlan;
    }

    /**
     * 返回使用的音频引擎，便于测试读取记录提示。
     *
     * @return 引擎，永不为 {@code null}
     */
    public AudioEngine audio() {
        return audio;
    }

    @Override
    public void requestStop() {
        stopRequested = true;
    }

    @Override
    public boolean isClosed() {
        return closed;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        stopRequested = true;
        renderer.close();
        if (closeAudio) {
            audio.close();
        }
    }

    /**
     * 根据当前快照合成界面绘制计划。
     *
     * @param view 快照
     * @return 计划
     */
    private DrawPlan composeUi(WorldView view) {
        DrawPlan.Builder builder = new DrawPlan.Builder();
        userInterface.contribute(view, builder);
        return builder.build();
    }

    /**
     * 先画世界，再按缩放 1 叠画界面。
     *
     * @param view 快照
     * @param uiPlan 界面计划
     * @return 画布
     */
    private ArgbImage renderFrame(WorldView view, DrawPlan uiPlan) {
        IsoScene scene =
                WorldViewIsoScene.from(
                        view,
                        SyntheticIsoScenes.TILESET_ID,
                        SyntheticIsoScenes.PALETTE_ID,
                        SyntheticIsoScenes.SPRITE_ID);
        Camera camera = SyntheticIsoScenes.camera(width, height, zoom);
        DrawPlan worldPlan = IsoSceneBuilder.buildCentered(camera, scene, assets);
        IsoRenderRequest request =
                new IsoRenderRequest(
                        worldPlan,
                        assets,
                        width,
                        height,
                        SyntheticIsoScenes.DEFAULT_BACKGROUND,
                        zoom);
        ArgbImage image = renderer.render(request);
        renderer.renderOverlay(image, uiPlan, assets);
        return image;
    }

    /**
     * 关闭或尚未装配完成时拒绝操作。
     *
     * @throws IllegalStateException 若已经关闭
     */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("应用程序已经关闭");
        }
    }
}
