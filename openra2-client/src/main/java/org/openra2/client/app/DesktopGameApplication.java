package org.openra2.client.app;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.locks.LockSupport;
import org.openra2.client.audio.AudioEngine;
import org.openra2.client.audio.OpenAlAudioEngine;
import org.openra2.client.audio.RecordingAudioEngine;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.ui.PlayableAreaMask;
import org.openra2.client.ui.RadarMinimapController;
import org.openra2.client.ui.RadarMinimapRenderer;
import org.openra2.client.ui.RetailMouseCursor;
import org.openra2.client.ui.SidebarController;
import org.openra2.client.ui.SidebarState;
import org.openra2.client.ui.SnapshotUserInterface;
import org.openra2.client.ui.TacticalHudOverlay;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.scene.CellLightingMap;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.DynamicSceneAssets;
import org.openra2.renderer.scene.EntityAnimContext;
import org.openra2.renderer.scene.FogRenderOptions;
import org.openra2.renderer.scene.FogVisibility;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoScene;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.IsoViewportCuller;
import org.openra2.renderer.scene.OverlayRenderPass;
import org.openra2.renderer.scene.RgbTint;
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.renderer.scene.WorldViewIsoScene;

/**
 * 基于 GLFW + 持久化零回读 Vulkan 双通道渲染器与独立 30Hz 模拟线程的实时桌面客户端主循环应用。
 *
 * <p>逻辑在后台 {@link RealtimeGameSession} 以固定 30Hz 推进，主线程只读三缓冲平滑插值快照、驱动 {@link
 * CameraController}、{@link RadarMinimapController}、{@link SidebarController}、{@link
 * TacticalInputController}、世界战术 HUD 与右侧 {@link SnapshotUserInterface}，并通过 {@link OverlayRenderPass}
 * 在同一帧提交裁剪世界与 1:1 界面叠加层。
 */
public final class DesktopGameApplication implements GameApplication {

    private static final double ZOOM_WHEEL_BASE = 1.12;
    private static final long MINIMIZED_PARK_NANOS = 16_000_000L;
    private static final long TITLE_REFRESH_NANOS = 1_000_000_000L;

    private final PlayableScenario scenario;
    private final DesktopLaunchOptions options;
    private final RealtimeGameSession session;
    private final GlfwGameWindow window;
    private final CameraController cameraController;
    private final SidebarState sidebarState;
    private final SnapshotUserInterface userInterface;
    private final DynamicSceneAssets dynamicUiAssets;
    private final RadarMinimapRenderer radarRenderer;
    private final RadarMinimapController radarController;
    private final SidebarController sidebarController;
    private final TacticalInputController tacticalInput;
    private final TacticalHudOverlay tacticalHud;
    private final EntityVisualTimeline visualTimeline;
    private final IsoSceneBuilder.ScreenBounds playableBounds;

    private volatile boolean stopRequested;
    private boolean started;
    private boolean closed;

    /**
     * 为给定可玩场景和启动选项创建实时桌面客户端应用（自动探测 OpenAL 设备，不可用时回退记录式音频）。
     *
     * @param scenario 已装配的可玩场景，不得为 {@code null}
     * @param options 命令行启动选项，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public DesktopGameApplication(PlayableScenario scenario, DesktopLaunchOptions options) {
        this.scenario = Objects.requireNonNull(scenario, "scenario");
        this.options = Objects.requireNonNull(options, "options");
        AudioEngine audio =
                OpenAlAudioEngine.tryCreate(
                                scenario.rules(),
                                scenario.soundBank(),
                                scenario.localPlayerId(),
                                "allied")
                        .<AudioEngine>map(engine -> engine)
                        .orElseGet(
                                () ->
                                        new RecordingAudioEngine(
                                                scenario.rules(),
                                                scenario.soundBank(),
                                                scenario.localPlayerId(),
                                                "allied"));
        this.session = new RealtimeGameSession(scenario, audio, true);
        this.sidebarState = new SidebarState();
        this.userInterface =
                new SnapshotUserInterface(
                        options.width(),
                        options.height(),
                        scenario.localPlayerId(),
                        InputContext.NO_TARGET,
                        scenario.sidebarSkin(),
                        scenario.cameosByType(),
                        scenario.rules(),
                        this.sidebarState);
        int worldWidth = Math.max(1, this.userInterface.sidebarLeft());
        Camera camera = Camera.classicRa2(worldWidth, options.height());
        camera.setZoom(options.zoom());
        this.cameraController = new CameraController(camera);
        WorldView initialView = this.session.sampleRenderState(System.nanoTime()).current();
        this.visualTimeline = new EntityVisualTimeline();
        this.visualTimeline.seed(initialView);
        this.playableBounds = measurePlayableBounds(initialView, scenario);
        this.cameraController.setWorldBounds(this.playableBounds);
        this.cameraController.lookAt(
                scenario.focusWorldX(), scenario.focusWorldY(), scenario.focusElevation());
        this.dynamicUiAssets = new DynamicSceneAssets(scenario.uiAssets());
        this.radarRenderer = new RadarMinimapRenderer();
        this.sidebarController =
                new SidebarController(
                        this.userInterface,
                        scenario.soundBank().catalog(),
                        this.session::triggerAudio);
        this.tacticalInput =
                new TacticalInputController(
                        options.controlScheme(),
                        scenario,
                        this.cameraController,
                        new SelectionManager(),
                        this.sidebarState,
                        this.session::triggerAudio);
        this.radarController =
                new RadarMinimapController(
                        scenario, this.cameraController, this.tacticalInput, this.userInterface);
        this.tacticalHud = new TacticalHudOverlay();
        this.window =
                GlfwGameWindow.open(
                        scenario.title(), options.width(), options.height(), options.pixelScale());
        if (RetailMouseCursor.available(scenario.uiAssets())) {
            this.window.setSystemCursorHidden(true);
        }
    }

    @Override
    public void run() {
        ensureOpen();
        if (started) {
            throw new IllegalStateException("桌面客户端主循环已经启动");
        }
        started = true;
        session.start();
        long startNanos = System.nanoTime();
        long lastNanos = startNanos;
        long fpsWindowStart = startNanos;
        int frameCount = 0;

        while (!stopRequested && !window.shouldClose()) {
            window.pollEvents();
            if (window.shouldClose()) {
                break;
            }
            if (window.isMinimized()) {
                lastNanos = System.nanoTime();
                LockSupport.parkNanos(MINIMIZED_PARK_NANOS);
                continue;
            }
            long now = System.nanoTime();
            float deltaSeconds = Math.max(0.0f, (now - lastNanos) / 1_000_000_000.0f);
            double elapsedSeconds = Math.max(0.0, (now - startNanos) / 1_000_000_000.0);
            lastNanos = now;

            // 画布按物理帧缓冲 ÷ 像素缩放计算：默认 1 个游戏像素对应 1 个物理像素，Retina 上不再被 2× 放大而发虚。
            int windowWidth = window.canvasWidth();
            int windowHeight = window.canvasHeight();
            if (windowWidth != userInterface.width() || windowHeight != userInterface.height()) {
                userInterface.resize(windowWidth, windowHeight);
            }
            int worldViewportWidth = Math.max(1, userInterface.sidebarLeft());
            Camera camera = cameraController.camera();
            if (worldViewportWidth != camera.viewportWidth()
                    || windowHeight != camera.viewportHeight()) {
                cameraController.resizeViewport(worldViewportWidth, windowHeight);
            }

            float dragX = window.consumeDragDeltaX();
            float dragY = window.consumeDragDeltaY();
            if (dragX != 0.0f || dragY != 0.0f) {
                cameraController.panByPixels(-dragX, -dragY);
            }
            float scrollY = window.consumeScrollDeltaY();
            if (scrollY != 0.0f) {
                float factor = (float) Math.pow(ZOOM_WHEEL_BASE, scrollY);
                float anchorX = clamp(window.cursorX(), 0.0f, (float) worldViewportWidth);
                float anchorY = clamp(window.cursorY(), 0.0f, (float) windowHeight);
                cameraController.zoomAtScreenPoint(anchorX, anchorY, factor);
            }
            cameraController.updateScroll(
                    deltaSeconds,
                    window.isKeyLeft(),
                    window.isKeyRight(),
                    window.isKeyUp(),
                    window.isKeyDown(),
                    window.cursorX(),
                    window.cursorY(),
                    window.isCursorInside(),
                    windowWidth,
                    windowHeight,
                    options.edgeScrollEnabled() && !radarController.isDragging());

            RealtimeGameSession.RenderFrameState frameState = session.sampleRenderState(now);
            tacticalInput.selection().pruneDead(frameState.current());
            tacticalInput
                    .selection()
                    .pruneHidden(frameState.current(), scenario.localPlayerId(), scenario.rules());
            sidebarState.syncWithSnapshot(frameState.current(), scenario.localPlayerId());
            tacticalInput.syncWithSidebar();
            List<WindowInputEvent> inputEvents = window.drainInputEvents();
            for (int i = 0; i < inputEvents.size(); i++) {
                WindowInputEvent event = inputEvents.get(i);
                if (!radarController.handle(
                        event, frameState.current(), now, session::submitCommand)) {
                    if (!sidebarController.handle(
                            event, frameState.current(), session::submitCommand)) {
                        tacticalInput.handle(
                                event,
                                frameState.previous(),
                                frameState.current(),
                                frameState.alpha(),
                                worldViewportWidth,
                                windowHeight,
                                now,
                                session::submitCommand);
                    }
                }
                tacticalInput.syncWithSidebar();
            }
            tacticalInput.updateHover(
                    frameState.previous(),
                    frameState.current(),
                    frameState.alpha(),
                    window.isCursorInside(),
                    window.cursorX(),
                    window.cursorY(),
                    worldViewportWidth,
                    windowHeight);
            userInterface.setSelectedEntityId(tacticalInput.selection().primarySelectedId());

            visualTimeline.sync(frameState.current(), scenario.rules(), elapsedSeconds);
            // 世界、HUD 与雷达共用同一整数像素原点副本，避免最近邻采样下的半像素锯齿与发虚。
            Camera renderCamera = cameraController.camera().pixelSnapped();
            IsoScene worldScene =
                    assembleVisibleWorldScene(
                            frameState.previous(),
                            frameState.current(),
                            frameState.alpha(),
                            renderCamera,
                            scenario,
                            visualTimeline);
            DrawPlan worldPlan =
                    IsoSceneBuilder.build(
                            renderCamera, worldScene, scenario.worldAssets(), elapsedSeconds);
            DrawPlan.Builder uiBuilder = DrawPlan.builder();
            PlayableAreaMask.contribute(
                    uiBuilder, renderCamera, playableBounds, worldViewportWidth, windowHeight);
            tacticalHud.contribute(
                    uiBuilder,
                    frameState.previous(),
                    frameState.current(),
                    frameState.alpha(),
                    renderCamera,
                    scenario,
                    tacticalInput,
                    worldViewportWidth,
                    windowHeight,
                    now,
                    window.cursorX(),
                    window.cursorY(),
                    window.isCursorInside());
            userInterface.contribute(frameState.current(), uiBuilder);
            RetailMouseCursor.contribute(
                    uiBuilder,
                    dynamicUiAssets,
                    frameState.previous(),
                    frameState.current(),
                    frameState.alpha(),
                    renderCamera,
                    scenario,
                    tacticalInput,
                    windowWidth,
                    windowHeight,
                    now,
                    window.cursorX(),
                    window.cursorY(),
                    window.isCursorInside());
            radarRenderer.contribute(
                    uiBuilder,
                    dynamicUiAssets,
                    frameState.current(),
                    renderCamera,
                    scenario,
                    tacticalInput.selection(),
                    userInterface.radarRect());
            OverlayRenderPass overlay =
                    OverlayRenderPass.unscaled(uiBuilder.build(), dynamicUiAssets);

            window.renderer()
                    .present(
                            new IsoRenderRequest(
                                    worldPlan,
                                    scenario.worldAssets(),
                                    windowWidth,
                                    windowHeight,
                                    scenario.backgroundArgb(),
                                    camera.zoom()),
                            overlay,
                            worldViewportWidth);

            frameCount++;
            long elapsedTitleNanos = now - fpsWindowStart;
            if (elapsedTitleNanos >= TITLE_REFRESH_NANOS) {
                int fps = Math.round((float) (frameCount * 1_000_000_000.0 / elapsedTitleNanos));
                window.setTitle(
                        formatWindowTitle(
                                scenario.mapName(),
                                fps,
                                frameState.current().tick(),
                                camera.zoom()));
                fpsWindowStart = now;
                frameCount = 0;
            }
        }
    }

    @Override
    public void requestStop() {
        stopRequested = true;
        if (!closed) {
            window.requestClose();
        }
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
        try {
            session.close();
        } finally {
            window.close();
        }
    }

    /**
     * 按当前视口裁剪并插值装配完整等距世界场景，同时应用战争迷雾、动态逐格照明及视口内静态地图物件裁剪。
     *
     * @param previous 上一逻辑帧快照
     * @param current 当前逻辑帧快照
     * @param alpha 插值系数
     * @param camera 已裁剪世界视口尺寸的摄像机
     * @param scenario 可玩场景描述
     * @return 装配完毕的场景，永不为 {@code null}
     */
    static IsoScene assembleVisibleWorldScene(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            PlayableScenario scenario) {
        return assembleVisibleWorldScene(
                previous, current, alpha, camera, scenario, EntityAnimContext.EMPTY);
    }

    /**
     * 按当前视口裁剪并插值装配完整等距世界场景，同时驱动实体建造/步兵时间线、战争迷雾、动态逐格照明及视口内静态地图物件裁剪。
     *
     * @param previous 上一逻辑帧快照
     * @param current 当前逻辑帧快照
     * @param alpha 插值系数
     * @param camera 已裁剪世界视口尺寸的摄像机
     * @param scenario 可玩场景描述
     * @param animContext 实体动画时间线查询上下文，不得为 {@code null}
     * @return 装配完毕的场景，永不为 {@code null}
     */
    static IsoScene assembleVisibleWorldScene(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            PlayableScenario scenario,
            EntityAnimContext animContext) {
        Objects.requireNonNull(animContext, "animContext");
        CellTerrainAppearance terrain = scenario.terrainAppearance();
        FogRenderOptions fogOptions =
                FogRenderOptions.forPlayer(
                        scenario.localPlayerId(),
                        typeId ->
                                scenario.rules().hasUnit(typeId)
                                        && scenario.rules().unit(typeId).isStructure());
        CellLightingMap lighting = scenario.lightingMap();
        IsoScene dynamic =
                WorldViewIsoScene.fromVisibleInterpolated(
                        previous,
                        current,
                        alpha,
                        camera,
                        scenario.sceneBinding(),
                        terrain,
                        fogOptions,
                        lighting,
                        animContext);
        List<SpritePlacement> staticObjects = scenario.staticMapObjects();
        if (staticObjects.isEmpty()) {
            return dynamic;
        }
        int viewerId = scenario.localPlayerId();
        IsoScene.Builder combined = IsoScene.builder();
        for (CellPlacement cell : dynamic.cells()) {
            combined.addCell(cell);
        }
        for (SpritePlacement sprite : dynamic.sprites()) {
            combined.addSprite(sprite);
        }
        for (int i = 0; i < staticObjects.size(); i++) {
            SpritePlacement sprite = staticObjects.get(i);
            if (!IsoViewportCuller.isWorldPointVisible(
                    camera,
                    sprite.worldX(),
                    sprite.worldY(),
                    sprite.elevation(),
                    IsoViewportCuller.DEFAULT_SPRITE_MARGIN_PIXELS)) {
                continue;
            }
            float worldX = sprite.worldX();
            float worldY = sprite.worldY();
            boolean explored =
                    FogVisibility.touchesExplored(current, terrain, viewerId, worldX, worldY);
            boolean visible =
                    FogVisibility.touchesVisible(current, terrain, viewerId, worldX, worldY);
            if (!explored) {
                continue;
            }
            RgbTint tint = lighting.tintAt(sprite.worldX(), sprite.worldY(), sprite.elevation());
            if (!visible) {
                tint = tint.multiply(RgbTint.FOG_DIM);
            }
            RgbTint finalTint = sprite.tint().multiply(tint);
            combined.addSprite(
                    finalTint.equals(sprite.tint()) ? sprite : sprite.withTint(finalTint));
        }
        return combined.build();
    }

    /**
     * 在缩放 1 下测量地图完整屏幕包围盒，供 {@link CameraController} 做边界钳制。
     *
     * @param initialView 初始快照
     * @param scenario 可玩场景描述
     * @return 屏幕包围盒，永不为 {@code null}
     */
    static IsoSceneBuilder.ScreenBounds measureWorldBounds(
            WorldView initialView, PlayableScenario scenario) {
        IsoScene full =
                WorldViewIsoScene.from(
                        initialView, scenario.sceneBinding(), scenario.terrainAppearance());
        return IsoSceneBuilder.measure(1.0f, full, scenario.worldAssets());
    }

    /**
     * 返回摄像机钳制与世界视口遮罩共用的地图可视区：零售地图取 {@code [Map] LocalSize} 直边矩形，其余场景回退为完整地图屏幕包围盒。
     *
     * @param initialView 初始快照
     * @param scenario 可玩场景描述
     * @return 原点为零、缩放 1 下的可视区屏幕矩形，永不为 {@code null}
     */
    static IsoSceneBuilder.ScreenBounds measurePlayableBounds(
            WorldView initialView, PlayableScenario scenario) {
        IsoSceneBuilder.ScreenBounds declared = scenario.playableScreenBounds();
        return declared != null ? declared : measureWorldBounds(initialView, scenario);
    }

    /**
     * 格式化实时客户端窗口标题栏。
     *
     * @param mapName 地图名
     * @param fps 当前实时渲染帧率
     * @param tick 当前模拟逻辑帧
     * @param zoom 当前缩放倍数
     * @return 标题字符串
     */
    static String formatWindowTitle(String mapName, int fps, long tick, float zoom) {
        return String.format(
                Locale.ROOT, "OpenRA2 - %s | %d FPS | Tick %d | %.2fx", mapName, fps, tick, zoom);
    }

    /** 钳制浮点标量。 */
    private static float clamp(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    /** 关闭后拒绝再启动。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("桌面客户端已经关闭");
        }
    }
}
