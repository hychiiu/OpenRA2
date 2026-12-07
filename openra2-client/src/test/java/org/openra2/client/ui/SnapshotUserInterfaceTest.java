package org.openra2.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.scenario.RetailScenarioLoader;
import org.openra2.client.scenario.SyntheticRetailFixture;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.scene.ArgbImage;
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

final class SnapshotUserInterfaceTest {

    @Test
    void contributeDrawsSidebarSpritesFromSnapshot() {
        WorldView view = producedView(5);
        SnapshotUserInterface ui = new SnapshotUserInterface(320, 240, 0, view.entityIds()[0]);
        DrawPlan.Builder builder = new DrawPlan.Builder();
        ui.contribute(view, builder);
        DrawPlan plan = builder.build();
        assertTrue(plan.spriteCount() > 0);
        assertTrue(containsSprite(plan, SyntheticUiAssets.PANEL_ID));
        assertTrue(containsSprite(plan, SyntheticUiAssets.FONT_ID));
        assertTrue(containsSprite(plan, SyntheticUiAssets.ICON_ID));
        String text = readText(plan);
        assertTrue(text.contains("CREDITS"));
        assertTrue(text.contains("POWER"));
        assertTrue(text.contains("0/0"));
        assertTrue(text.contains("QUEUE"));
        assertTrue(text.contains("READY"));
        assertTrue(text.contains("UNIT"));
        assertTrue(text.contains("HP"));
        assertTrue(plan.sprites().get(0).screenX() >= ui.sidebarLeft() - 0.01f);
    }

    @Test
    void contributeShowsRealPowerAfterPlacement() {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.placement(), SyntheticRules.placement());
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.produce(
                                        0, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 1))));
        while (simulation.view().tick() < SyntheticRules.POWER_PLANT_PLACE_TICK) {
            int tick = (int) simulation.view().tick();
            simulation.step(CommandBatch.empty(tick));
        }
        int tick = (int) simulation.view().tick();
        simulation.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.place(
                                        tick,
                                        0,
                                        SyntheticRules.POWER_PLANT_TYPE_ID,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_X,
                                        SyntheticWorldSpec.POWER_PLANT_ORIGIN_Y))));
        WorldView view = simulation.view();
        SnapshotUserInterface ui = new SnapshotUserInterface(320, 240, 0, view.entityIds()[0]);
        DrawPlan.Builder builder = new DrawPlan.Builder();
        ui.contribute(view, builder);
        String text = readText(builder.build());
        assertTrue(text.contains("100/0"));
        assertTrue(text.contains("READY"));
        assertTrue(text.contains("2X2") || text.contains("1X1"));
    }

    @Test
    void contributeMenuDrawsTitleSprites() {
        SnapshotUserInterface ui = new SnapshotUserInterface(320, 240, 0, -1);
        DrawPlan.Builder builder = new DrawPlan.Builder();
        ui.contributeMenu(builder);
        DrawPlan plan = builder.build();
        String text = readText(plan);
        assertTrue(text.contains("OPENRA2"));
        assertTrue(text.contains("MENU"));
    }

    @Test
    void resizeUpdatesViewportDimensionsAndSidebarLeft() {
        SnapshotUserInterface ui = new SnapshotUserInterface(640, 480, 0, -1);
        int expectedInitialLeft = 640 - ui.skin().width();
        assertEquals(expectedInitialLeft, ui.sidebarLeft());

        ui.resize(1280, 720);
        assertEquals(1280, ui.width());
        assertEquals(720, ui.height());
        assertEquals(1280 - ui.skin().width(), ui.sidebarLeft());
    }

    @Test
    void smallViewportScalesSidebarAndTranslatesHitTestCoordinates(@TempDir Path retailRoot)
            throws IOException {
        WorldView view = producedView(2);
        // 合成皮肤在 360x220 下应按比例缩小且保留侧边栏按钮可点击区域
        SnapshotUserInterface syntheticSmall =
                new SnapshotUserInterface(360, 220, 0, view.entityIds()[0]);
        assertTrue(syntheticSmall.sidebarScale() < 1.0f);
        assertTrue(syntheticSmall.scaledSidebarWidth() < syntheticSmall.skin().width());
        assertEquals(360 - syntheticSmall.scaledSidebarWidth(), syntheticSmall.sidebarLeft());
        assertTrue(syntheticSmall.virtualSidebarHeight() > 220);

        // 零售皮肤在 418x272 小窗口下应缩小宽度、缩放图标并将虚拟高度放大以容纳 Cameo 列表
        SyntheticRetailFixture.writeTo(retailRoot);
        PlayableScenario retailScenario = RetailScenarioLoader.load(retailRoot, "TestMap");
        SnapshotUserInterface retailSmall =
                new SnapshotUserInterface(
                        418,
                        272,
                        retailScenario.localPlayerId(),
                        -1,
                        retailScenario.sidebarSkin(),
                        retailScenario.cameosByType(),
                        retailScenario.rules(),
                        new SidebarState());
        assertTrue(retailSmall.sidebarScale() < 1.0f);
        assertTrue(retailSmall.scaledSidebarWidth() < retailScenario.sidebarSkin().width());
        assertEquals(418 - retailSmall.scaledSidebarWidth(), retailSmall.sidebarLeft());
        assertTrue(retailSmall.virtualSidebarHeight() >= 480);

        DrawPlan.Builder builder = new DrawPlan.Builder();
        retailSmall.contribute(view, builder);
        DrawPlan plan = builder.build();
        assertTrue(plan.spriteCount() > 0);
        for (SpriteDraw draw : plan.sprites()) {
            assertTrue(draw.scale() < 1.0f);
            assertTrue(draw.screenX() >= retailSmall.sidebarLeft() - 0.5f);
        }

        boolean foundHit = false;
        float probeX = retailSmall.sidebarLeft() + retailSmall.scaledSidebarWidth() * 0.3f;
        for (int y = 40; y < 260; y += 6) {
            if (retailSmall.hitTest(view, probeX, y).isPresent()) {
                foundHit = true;
                break;
            }
        }
        assertTrue(foundHit, "缩放后的零售侧边栏在缩小时的窗口内仍应有可命中交互按钮");
    }

    @Test
    void softwareOverlayPaintsSidebarPanelColor() {
        WorldView view = producedView(5);
        int width = 320;
        int height = 240;
        SnapshotUserInterface ui = new SnapshotUserInterface(width, height, 0, view.entityIds()[0]);
        SceneAssets assets = SyntheticUiAssets.worldAndUiAssets();
        IsoScene scene =
                WorldViewIsoScene.from(
                        view,
                        SyntheticIsoScenes.TILESET_ID,
                        SyntheticIsoScenes.PALETTE_ID,
                        SyntheticIsoScenes.SPRITE_ID);
        DrawPlan worldPlan =
                IsoSceneBuilder.buildCentered(
                        SyntheticIsoScenes.camera(width, height, 2.0f), scene, assets);
        DrawPlan.Builder uiBuilder = new DrawPlan.Builder();
        ui.contribute(view, uiBuilder);
        DrawPlan uiPlan = uiBuilder.build();
        ArgbImage image;
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            image =
                    renderer.render(
                            new IsoRenderRequest(
                                    worldPlan,
                                    assets,
                                    width,
                                    height,
                                    SyntheticIsoScenes.DEFAULT_BACKGROUND,
                                    2.0f));
            renderer.renderOverlay(image, uiPlan, assets);
        }
        int left = ui.sidebarLeft();
        boolean sawPanel = false;
        boolean worldUntouched = image.pixel(0, 0) != SyntheticUiAssets.PANEL_ARGB;
        for (int y = 8; y < height - 8; y++) {
            int pixel = image.pixel(left + 20, y);
            if (pixel == SyntheticUiAssets.PANEL_ARGB) {
                sawPanel = true;
                break;
            }
        }
        assertTrue(sawPanel);
        assertTrue(worldUntouched);
        // 摄像机放大不应把侧边栏拉宽：最右侧一列必须仍是界面像素。
        assertEquals(
                SyntheticUiAssets.PANEL_ARGB & 0xFF000000, image.pixel(width - 1, 20) & 0xFF000000);
        int edge = image.pixel(width - 1, 20);
        assertTrue(edge == SyntheticUiAssets.PANEL_ARGB || edge == 0xFF141624);
    }

    /**
     * 推进生产场景若干帧，使队列和资源都能从快照中读到。
     *
     * @param ticks 帧数
     * @return 快照
     */
    private static WorldView producedView(int ticks) {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(
                SyntheticWorldSpec.withResources(SyntheticRules.SOLDIER_COST),
                SyntheticRules.combat());
        WorldView initial = simulation.view();
        int entityId = initial.entityIds()[0];
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.produce(
                                        0,
                                        initial.entity(entityId).ownerId(),
                                        SyntheticRules.UNIT_TYPE_ID,
                                        1))));
        for (int frame = 1; frame < ticks; frame++) {
            simulation.step(CommandBatch.empty(frame));
        }
        return simulation.view();
    }

    /**
     * 判断计划中是否包含指定精灵。
     *
     * @param plan 计划
     * @param id 精灵标识
     * @return 若包含返回 {@code true}
     */
    private static boolean containsSprite(DrawPlan plan, org.openra2.core.api.AssetId id) {
        for (SpriteDraw draw : plan.sprites()) {
            if (draw.sprite().equals(id)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按行从左到右拼出字体精灵对应的文字，用于断言侧边栏内容。
     *
     * @param plan 计划
     * @return 文本
     */
    private static String readText(DrawPlan plan) {
        List<SpriteDraw> glyphs = new java.util.ArrayList<>();
        for (SpriteDraw draw : plan.sprites()) {
            if (draw.sprite().equals(SyntheticUiAssets.FONT_ID)) {
                glyphs.add(draw);
            }
        }
        glyphs.sort(
                (left, right) -> {
                    int byY = Float.compare(left.screenY(), right.screenY());
                    if (byY != 0) {
                        return byY;
                    }
                    return Float.compare(left.screenX(), right.screenX());
                });
        StringBuilder text = new StringBuilder();
        float row = Float.NaN;
        for (int i = 0; i < glyphs.size(); i++) {
            SpriteDraw draw = glyphs.get(i);
            if (!Float.isNaN(row) && Math.abs(draw.screenY() - row) > 0.5f) {
                text.append('\n');
            }
            row = draw.screenY();
            if (draw.frame() >= 0 && draw.frame() < SyntheticUiAssets.FONT_CHARS.length()) {
                text.append(SyntheticUiAssets.FONT_CHARS.charAt(draw.frame()));
            }
        }
        return text.toString();
    }
}
