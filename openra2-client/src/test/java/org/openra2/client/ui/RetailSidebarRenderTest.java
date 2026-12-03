package org.openra2.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class RetailSidebarRenderTest {

    @Test
    void loadsOfficialChromeCameosAndRendersThemInsteadOfSyntheticText() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版侧边栏渲染校验");
        RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
        List<RetailUiAssets.CameoBinding> bindings =
                List.of(
                        new RetailUiAssets.CameoBinding(SyntheticRules.UNIT_TYPE_ID, "giicon.shp"),
                        new RetailUiAssets.CameoBinding(
                                SyntheticRules.POWER_PLANT_TYPE_ID, "powricon.shp"),
                        new RetailUiAssets.CameoBinding(
                                SyntheticRules.BARRACKS_TYPE_ID, "brrkicon.shp"));
        RetailUiAssets.Bundle ui =
                RetailUiAssets.load(library, MemorySceneAssets.builder(), bindings);
        assertEquals("sidec01.mix", findArchive(ui, "side1.shp"));
        assertEquals("sidec01.mix", findArchive(ui, "sidebar.pal"));
        assertEquals("cache.mix", findArchive(ui, "cameo.pal"));
        assertEquals("cache.mix", findArchive(ui, "grad6fnt.fnt"));
        assertEquals("language.mix/cameo.mix", findArchive(ui, "powricon.shp"));
        assertEquals("language.mix/cameo.mix", findArchive(ui, "brrkicon.shp"));
        assertEquals("language.mix/cameo.mix", findArchive(ui, "giicon.shp"));
        assertEquals(3, ui.cameosByType().size());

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
        int width = 960;
        int height = 720;
        SnapshotUserInterface sidebar =
                new SnapshotUserInterface(
                        width, height, 0, view.entityIds()[0], ui.skin(), ui.cameosByType());
        assertEquals(RetailUiAssets.SIDEBAR_WIDTH, ui.skin().width());
        assertEquals(width - RetailUiAssets.SIDEBAR_WIDTH, sidebar.sidebarLeft());
        DrawPlan.Builder uiBuilder = new DrawPlan.Builder();
        sidebar.contribute(view, uiBuilder);
        DrawPlan uiPlan = uiBuilder.build();
        assertTrue(containsSprite(uiPlan, RetailUiAssets.SIDE1_ID));
        assertTrue(containsSprite(uiPlan, RetailUiAssets.CREDITS_ID));
        assertTrue(containsSprite(uiPlan, RetailUiAssets.CREDITS_FONT_ID));
        assertTrue(containsSprite(uiPlan, RetailUiAssets.cameoId("powricon.shp")));
        assertTrue(containsSprite(uiPlan, RetailUiAssets.cameoId("giicon.shp")));
        assertFalse(containsSprite(uiPlan, SyntheticUiAssets.PANEL_ID));
        assertFalse(containsSprite(uiPlan, SyntheticUiAssets.FONT_ID));

        ArgbImage image = new ArgbImage(width, height, 0xFF000000);
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            renderer.renderOverlay(image, uiPlan, ui.assets());
        }
        assertFalse(isMostlySyntheticSidebar(image, sidebar.sidebarLeft()));
        assertTrue(uniqueColors(image, sidebar.sidebarLeft()) > 16);
    }

    private static String findArchive(RetailUiAssets.Bundle ui, String entryName) {
        for (RetailMixLibrary.LocatedEntry entry : ui.entries()) {
            if (entry.entryName().equals(entryName)) {
                return entry.archiveName();
            }
        }
        throw new AssertionError("未加载条目: " + entryName);
    }

    private static boolean containsSprite(DrawPlan plan, AssetId id) {
        for (SpriteDraw draw : plan.sprites()) {
            if (draw.sprite().equals(id)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 若右侧几乎全是合成海军蓝面板或黄字，则视为未使用原版界面。
     *
     * @param image 画面
     * @param left 侧边栏左缘
     * @return 若仍是合成侧边栏返回 {@code true}
     */
    private static boolean isMostlySyntheticSidebar(ArgbImage image, int left) {
        int total = 0;
        int synthetic = 0;
        for (int y = 0; y < image.height(); y++) {
            for (int x = left; x < image.width(); x++) {
                int pixel = image.pixel(x, y);
                if ((pixel >>> 24) == 0) {
                    continue;
                }
                total++;
                int rgb = pixel | 0xFF000000;
                if (rgb == SyntheticUiAssets.PANEL_ARGB || rgb == 0xFF141624 || rgb == 0xFFF4D03F) {
                    synthetic++;
                }
            }
        }
        return total > 0 && synthetic * 5 >= total * 4;
    }

    private static int uniqueColors(ArgbImage image, int left) {
        Set<Integer> colors = new HashSet<>();
        for (int y = 0; y < image.height(); y++) {
            for (int x = left; x < image.width(); x++) {
                colors.add(image.pixel(x, y));
            }
        }
        return colors.size();
    }
}
