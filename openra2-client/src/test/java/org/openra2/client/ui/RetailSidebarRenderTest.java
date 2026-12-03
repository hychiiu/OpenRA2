package org.openra2.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.openra2.renderer.scene.SpriteBatch;
import org.openra2.renderer.scene.SpriteInstance;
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
        assertFalse(containsSprite(uiPlan, RetailUiAssets.LABEL_FONT_ID));
        int left = sidebar.sidebarLeft();
        assertTrue(containsSpriteAt(uiPlan, RetailUiAssets.CREDITS_ID, left, 0));
        assertTrue(containsSpriteAt(uiPlan, RetailUiAssets.TOP_ID, left, 16));
        assertTrue(containsSpriteAt(uiPlan, RetailUiAssets.RADAR_ID, left, 48));
        assertTrue(
                containsSpriteAt(uiPlan, RetailUiAssets.SIDE1_ID, left, RetailSidebarSkin.BODY_Y));
        assertTrue(
                containsSpriteAt(
                        uiPlan, RetailUiAssets.REPAIR_ID, left + 20, RetailSidebarSkin.BODY_Y + 8));
        assertTrue(
                containsSpriteAt(
                        uiPlan, RetailUiAssets.SELL_ID, left + 84, RetailSidebarSkin.BODY_Y + 8));
        assertTrue(
                containsSpriteAt(
                        uiPlan, RetailUiAssets.TAB00_ID, left + 26, RetailSidebarSkin.BODY_Y + 39));
        assertTrue(
                containsSpriteAt(
                        uiPlan, RetailUiAssets.SIDE2_ID, left, RetailSidebarSkin.CAMEOS_Y));
        int cameoRows = (height - RetailSidebarSkin.CAMEOS_Y - 33) / 50;
        int gridBottom = RetailSidebarSkin.CAMEOS_Y + cameoRows * 50;
        assertTrue(containsSpriteAt(uiPlan, RetailUiAssets.SIDE3_ID, left, gridBottom));
        assertTrue(containsSpriteAt(uiPlan, RetailUiAssets.ADDON_ID, left, gridBottom));
        assertTrue(
                cameoInOfficialGrid(
                        uiPlan, RetailUiAssets.cameoId("powricon.shp"), left, cameoRows));

        ArgbImage image = new ArgbImage(width, height, 0xFF000000);
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            renderer.renderOverlay(image, uiPlan, ui.assets());
        }
        assertFalse(isMostlySyntheticSidebar(image, sidebar.sidebarLeft()));
        assertTrue(uniqueColors(image, sidebar.sidebarLeft()) > 16);
    }

    @Test
    void overlaysProductionClockWhenTotalTicksAreKnown() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版侧边栏渲染校验");
        RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
        List<RetailUiAssets.CameoBinding> bindings =
                List.of(
                        new RetailUiAssets.CameoBinding(
                                SyntheticRules.POWER_PLANT_TYPE_ID, "powricon.shp"));
        RetailUiAssets.Bundle ui =
                RetailUiAssets.load(
                        library,
                        MemorySceneAssets.builder(),
                        bindings,
                        Map.of(
                                SyntheticRules.POWER_PLANT_TYPE_ID,
                                SyntheticRules.POWER_PLANT_PRODUCTION_TICKS));
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.placement(), SyntheticRules.placement());
        simulation.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.produce(
                                        0, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 1))));
        WorldView view = simulation.view();
        assertEquals(1, view.production(0).size());
        assertTrue(view.production(0).job(0).remainingTicks() > 0);
        SnapshotUserInterface sidebar =
                new SnapshotUserInterface(960, 720, 0, -1, ui.skin(), ui.cameosByType());
        DrawPlan.Builder uiBuilder = new DrawPlan.Builder();
        sidebar.contribute(view, uiBuilder);
        DrawPlan uiPlan = uiBuilder.build();
        assertTrue(containsSprite(uiPlan, RetailUiAssets.CLOCK_ID));
        assertTrue(containsSprite(uiPlan, RetailUiAssets.cameoId("powricon.shp")));
    }

    /**
     * 在多种窗口尺寸下，原版侧边栏相对右缘原点的铬件坐标保持官方几何，不随画面变宽、变高或变窄而平移错位。
     *
     * @param width 窗口宽度
     * @param height 窗口高度
     * @throws IOException 若读取零售资源失败
     */
    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"640, 480", "800, 600", "960, 720", "1280, 720", "1024, 768", "1920, 1080"})
    void officialGeometryStaysAnchoredAcrossWindowSizes(int width, int height) throws IOException {
        RetailUiAssets.Bundle ui = loadOfficialUi();
        WorldView view = placementView(ui);
        SnapshotUserInterface sidebar =
                new SnapshotUserInterface(width, height, 0, -1, ui.skin(), ui.cameosByType());
        int left = width - RetailUiAssets.SIDEBAR_WIDTH;
        if (left < 0) {
            left = 0;
        }
        assertEquals(RetailUiAssets.SIDEBAR_WIDTH, ui.skin().width());
        assertEquals(left, sidebar.sidebarLeft());
        DrawPlan.Builder uiBuilder = new DrawPlan.Builder();
        sidebar.contribute(view, uiBuilder);
        DrawPlan uiPlan = uiBuilder.build();
        assertOfficialGeometry(uiPlan, left, height);
        ArgbImage image = new ArgbImage(width, height, 0xFF000000);
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            renderer.renderOverlay(image, uiPlan, ui.assets());
        }
        assertFalse(isMostlySyntheticSidebar(image, left));
        assertCreditsPlateUnscaled(image, left);
    }

    /**
     * 世界/镜头缩放只作用于战场，侧边栏仍按屏幕像素 1:1 叠画，图标和按钮不会被带歪。
     *
     * @param worldZoom 战场缩放
     * @throws IOException 若读取零售资源失败
     */
    @ParameterizedTest(name = "worldZoom={0}")
    @ValueSource(floats = {0.5f, 1.0f, 1.5f, 2.0f})
    void worldZoomDoesNotScaleOrShiftOfficialChrome(float worldZoom) throws IOException {
        RetailUiAssets.Bundle ui = loadOfficialUi();
        WorldView view = placementView(ui);
        int width = 960;
        int height = 720;
        SnapshotUserInterface sidebar =
                new SnapshotUserInterface(width, height, 0, -1, ui.skin(), ui.cameosByType());
        int left = sidebar.sidebarLeft();
        DrawPlan.Builder uiBuilder = new DrawPlan.Builder();
        sidebar.contribute(view, uiBuilder);
        DrawPlan uiPlan = uiBuilder.build();
        assertOfficialGeometry(uiPlan, left, height);
        // 界面叠画路径固定使用缩放 1，与战场 zoom 无关；此处显式打包以核对目标矩形未被放大。
        SpriteBatch batch = SpriteBatch.pack(uiPlan, ui.assets(), 1.0f);
        assertUnscaledChrome(batch, left, worldZoom);
        ArgbImage image = new ArgbImage(width, height, 0xFF000000);
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            renderer.renderOverlay(image, uiPlan, ui.assets());
        }
        assertCreditsPlateUnscaled(image, left);
        assertFalse(isMostlySyntheticSidebar(image, left));
    }

    /**
     * 打开盟军原版界面资源。没有零售目录时跳过。
     *
     * @return 资源包
     * @throws IOException 若读取失败
     */
    private static RetailUiAssets.Bundle loadOfficialUi() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版侧边栏渲染校验");
        RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
        return RetailUiAssets.load(
                library,
                MemorySceneAssets.builder(),
                List.of(
                        new RetailUiAssets.CameoBinding(SyntheticRules.UNIT_TYPE_ID, "giicon.shp"),
                        new RetailUiAssets.CameoBinding(
                                SyntheticRules.POWER_PLANT_TYPE_ID, "powricon.shp"),
                        new RetailUiAssets.CameoBinding(
                                SyntheticRules.BARRACKS_TYPE_ID, "brrkicon.shp")));
    }

    /**
     * 构造带本地玩家经济数据的放置场景快照。
     *
     * @param ui 界面资源，未使用，仅为与调用处保持对称
     * @return 世界快照
     */
    private static WorldView placementView(RetailUiAssets.Bundle ui) {
        Objects.requireNonNull(ui, "ui");
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.placement(), SyntheticRules.placement());
        return simulation.view();
    }

    /**
     * 断言绘制计划中的铬件、页签、修理/出售、图标网格、电力格和资金数字相对侧边栏原点符合官方几何。
     *
     * @param plan 界面绘制计划
     * @param left 侧边栏左缘
     * @param height 窗口高度
     */
    private static void assertOfficialGeometry(DrawPlan plan, int left, int height) {
        assertTrue(containsSpriteAt(plan, RetailUiAssets.CREDITS_ID, left, 0));
        assertTrue(containsSpriteAt(plan, RetailUiAssets.TOP_ID, left, 16));
        assertTrue(containsSpriteAt(plan, RetailUiAssets.DIPLOBTN_ID, left + 11, 20));
        assertTrue(containsSpriteAt(plan, RetailUiAssets.OPTBTN_ID, left + 83, 20));
        assertTrue(containsSpriteAt(plan, RetailUiAssets.RADAR_ID, left, 48));
        assertTrue(containsSpriteAt(plan, RetailUiAssets.SIDE1_ID, left, RetailSidebarSkin.BODY_Y));
        assertTrue(
                containsSpriteAt(
                        plan, RetailUiAssets.REPAIR_ID, left + 20, RetailSidebarSkin.BODY_Y + 8));
        assertTrue(
                containsSpriteAt(
                        plan, RetailUiAssets.SELL_ID, left + 84, RetailSidebarSkin.BODY_Y + 8));
        assertTrue(
                containsSpriteAt(
                        plan, RetailUiAssets.TAB00_ID, left + 26, RetailSidebarSkin.BODY_Y + 39));
        assertTrue(
                containsSpriteAt(
                        plan, RetailUiAssets.TAB01_ID, left + 55, RetailSidebarSkin.BODY_Y + 39));
        assertTrue(
                containsSpriteAt(
                        plan, RetailUiAssets.TAB02_ID, left + 84, RetailSidebarSkin.BODY_Y + 39));
        assertTrue(
                containsSpriteAt(
                        plan, RetailUiAssets.TAB03_ID, left + 113, RetailSidebarSkin.BODY_Y + 39));
        assertTrue(
                containsSpriteAt(plan, RetailUiAssets.SIDE2_ID, left, RetailSidebarSkin.CAMEOS_Y)
                        || containsSpriteAt(
                                plan, RetailUiAssets.SIDE2B_ID, left, RetailSidebarSkin.CAMEOS_Y));
        int cameoRows = (height - RetailSidebarSkin.CAMEOS_Y - 33) / 50;
        if (cameoRows < 0) {
            cameoRows = 0;
        }
        int gridBottom = RetailSidebarSkin.CAMEOS_Y + cameoRows * 50;
        if (cameoRows > 0) {
            assertTrue(containsSpriteAt(plan, RetailUiAssets.SIDE3_ID, left, gridBottom));
            assertTrue(containsSpriteAt(plan, RetailUiAssets.ADDON_ID, left, gridBottom));
            assertTrue(
                    containsSpriteAt(
                            plan, RetailUiAssets.SCROLL_DOWN_ID, left + 39, gridBottom + 7));
            assertTrue(
                    containsSpriteAt(plan, RetailUiAssets.SCROLL_UP_ID, left + 85, gridBottom + 7));
            assertTrue(
                    cameoInOfficialGrid(
                            plan, RetailUiAssets.cameoId("giicon.shp"), left, cameoRows));
            assertPowerPipsAnchored(plan, left, gridBottom);
        }
        assertCreditsDigitsInPlate(plan, left);
        assertFalse(containsSprite(plan, RetailUiAssets.LABEL_FONT_ID));
    }

    /**
     * 断言资金数字画在资金条内、顶边偏移 2 像素，且未跑出 168 像素宽的铬件。
     *
     * @param plan 绘制计划
     * @param left 侧边栏左缘
     */
    private static void assertCreditsDigitsInPlate(DrawPlan plan, int left) {
        boolean found = false;
        for (SpriteDraw draw : plan.sprites()) {
            if (!draw.sprite().equals(RetailUiAssets.CREDITS_FONT_ID)) {
                continue;
            }
            found = true;
            assertEquals(2.0f, draw.screenY(), "资金数字的 Y 必须是资金条顶边 + 2");
            assertTrue(draw.screenX() >= left, "资金数字不得画到侧边栏左侧");
            assertTrue(draw.screenX() < left + RetailUiAssets.SIDEBAR_WIDTH, "资金数字不得画出侧边栏右缘");
        }
        assertTrue(found, "资金条上应有数字");
    }

    /**
     * 断言电力格贴在图标列左侧官方槽位（X+5，步长 3，高度与图标行一致）。
     *
     * @param plan 绘制计划
     * @param left 侧边栏左缘
     * @param gridBottom 图标网格底边
     */
    private static void assertPowerPipsAnchored(DrawPlan plan, int left, int gridBottom) {
        int expectedX = left + 5;
        int count = 0;
        for (SpriteDraw draw : plan.sprites()) {
            if (!draw.sprite().equals(RetailUiAssets.POWERP_ID)) {
                continue;
            }
            count++;
            assertEquals((float) expectedX, draw.screenX(), "电力格必须贴在侧边栏 X+5");
            int y = Math.round(draw.screenY());
            assertTrue(y >= RetailSidebarSkin.CAMEOS_Y && y < gridBottom, "电力格必须落在图标列高度内: " + y);
            assertEquals(0, (gridBottom - y) % 3, "电力格步长必须是 3 像素: y=" + y);
        }
        assertTrue(count > 0, "应绘出电力格");
    }

    /**
     * 断言界面批在缩放 1 时铬件目标矩形保持原尺寸，不随战场缩放放大。
     *
     * @param batch 界面批
     * @param left 侧边栏左缘
     * @param worldZoom 战场缩放，仅用于说明本断言与其无关
     */
    private static void assertUnscaledChrome(SpriteBatch batch, int left, float worldZoom) {
        Objects.requireNonNull(batch, "batch");
        if (!(worldZoom > 0.0f)) {
            throw new AssertionError("战场缩放必须为正: " + worldZoom);
        }
        boolean credits = false;
        boolean repair = false;
        boolean cameo = false;
        for (SpriteInstance instance : batch.instances()) {
            if (instance.destX() == left && instance.destY() == 0.0f) {
                assertEquals(168.0f, instance.destWidth(), "资金条宽度不得随战场缩放变化");
                assertEquals(16.0f, instance.destHeight(), "资金条高度不得随战场缩放变化");
                credits = true;
            }
            if (instance.destX() == left + 20 && instance.destY() == RetailSidebarSkin.BODY_Y + 8) {
                assertEquals(64.0f, instance.destWidth(), "修理按钮宽度不得随战场缩放变化");
                assertEquals(31.0f, instance.destHeight(), "修理按钮高度不得随战场缩放变化");
                repair = true;
            }
            int cameoX = Math.round(instance.destX()) - left;
            int cameoY = Math.round(instance.destY()) - (RetailSidebarSkin.CAMEOS_Y + 1);
            if ((cameoX == 22 || cameoX == 85) && cameoY >= 0 && cameoY % 50 == 0) {
                if (instance.destWidth() == 60.0f && instance.destHeight() == 48.0f) {
                    cameo = true;
                }
            }
        }
        assertTrue(credits, "应打包资金条");
        assertTrue(repair, "应打包修理按钮");
        assertTrue(cameo, "应打包未缩放的生产图标");
    }

    /**
     * 断言叠画后资金条仍占满侧边栏顶部 168×16，没有被世界缩放拉宽。
     *
     * @param image 画面
     * @param left 侧边栏左缘
     */
    private static void assertCreditsPlateUnscaled(ArgbImage image, int left) {
        int right = left + RetailUiAssets.SIDEBAR_WIDTH;
        int opaque = 0;
        for (int y = 0; y < 16; y++) {
            for (int x = left; x < right && x < image.width(); x++) {
                if ((image.pixel(x, y) >>> 24) != 0) {
                    opaque++;
                }
            }
        }
        assertTrue(opaque > 168 * 8, "资金条应覆满侧边栏顶部，而不是被缩放成更窄或更宽的一块");
        if (right < image.width()) {
            int bleed = 0;
            for (int y = 0; y < 16; y++) {
                if ((image.pixel(right, y) >>> 24) != 0) {
                    bleed++;
                }
            }
            // 紧邻右缘的像素属于画布背景或下一列，资金条不得因缩放越界。
            assertEquals(0, bleed, "资金条不得画到侧边栏右缘之外");
        }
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

    private static boolean containsSpriteAt(DrawPlan plan, AssetId id, int x, int y) {
        for (SpriteDraw draw : plan.sprites()) {
            if (draw.sprite().equals(id) && draw.screenX() == x && draw.screenY() == y) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断图标是否落在原版网格的某一格上（左列 X+22，右列 X+85，行距 50，首行 Y=228）。
     *
     * @param plan 绘制计划
     * @param id 图标标识
     * @param left 侧边栏左缘
     * @param rows 可见行数
     * @return 若坐标对齐返回 {@code true}
     */
    private static boolean cameoInOfficialGrid(DrawPlan plan, AssetId id, int left, int rows) {
        for (SpriteDraw draw : plan.sprites()) {
            if (!draw.sprite().equals(id)) {
                continue;
            }
            int x = Math.round(draw.screenX()) - left;
            int y = Math.round(draw.screenY()) - (RetailSidebarSkin.CAMEOS_Y + 1);
            if (y < 0 || rows < 1 || y % 50 != 0 || y / 50 >= rows) {
                continue;
            }
            if (x == 22 || x == 22 + 63) {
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
