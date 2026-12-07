package org.openra2.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openra2.assets.pal.Palette;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.client.app.CameraController;
import org.openra2.client.app.ControlScheme;
import org.openra2.client.app.KeyCodes;
import org.openra2.client.app.SelectionManager;
import org.openra2.client.app.TacticalInputController;
import org.openra2.client.app.WindowInputEvent;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.scenario.RetailScenarioLoader;
import org.openra2.client.scenario.SyntheticRetailFixture;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.CommandType;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.CellLightingMap;
import org.openra2.renderer.scene.DynamicSceneAssets;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoScene;
import org.openra2.renderer.scene.IsoSceneBinding;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.OverlayRenderPass;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.renderer.scene.ShroudOverlayAssets;
import org.openra2.renderer.scene.SpriteAnimation;
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.renderer.scene.SyntheticIsoScenes;
import org.openra2.renderer.scene.WorldViewIsoScene;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class RadarMinimapAndFogClientTest {

    @Test
    void rendersRadarMinimapWithShroudFogEntitiesViewportAndDynamicRevisionUpdates(
            @TempDir Path retailRoot) throws IOException {
        PlayableScenario synthetic = twoPlayerFogScenario(false);
        verifyRadarRendering(synthetic, 800, 600);

        SyntheticRetailFixture.writeTo(retailRoot);
        PlayableScenario retail = RetailScenarioLoader.load(retailRoot, "TestMap");
        verifyRadarRendering(retail, 800, 600);
    }

    @Test
    void radarControllerJumpsAndDragsCameraAndIssuesRightClickMoveAndAttackMoveOnBothSkins(
            @TempDir Path retailRoot) throws IOException {
        PlayableScenario synthetic = twoPlayerFogScenario(false);
        verifyRadarControllerInteractions(synthetic, 800, 600);

        SyntheticRetailFixture.writeTo(retailRoot);
        PlayableScenario retail = RetailScenarioLoader.load(retailRoot, "TestMap");
        verifyRadarControllerInteractions(retail, 800, 600);
    }

    @Test
    void fogStealthBlocksHoverPickingMarqueeHudAndPrunesDeselectedEnemiesWhenVisionLost() {
        // Player 0 starts at (2, 2) with sight range 6; Player 1 starts at (13, 13) under shroud.
        PlayableScenario scenario = twoPlayerFogScenario(true);
        DeterministicSimulation sim = new DeterministicSimulation();
        sim.load(scenario.worldSpec(), scenario.rules());
        WorldView world = sim.view();

        int friendlyId = -1;
        int enemyId = -1;
        for (int id : world.entityIds()) {
            EntityView entity = world.entity(id);
            if (entity.ownerId() == 0) {
                friendlyId = id;
            } else {
                enemyId = id;
            }
        }
        assertTrue(friendlyId >= 0 && enemyId >= 0);
        assertFalse(world.fog().isExplored(0, 13, 13));
        assertFalse(world.fog().isVisible(0, 13, 13));

        int worldWidth = 800 - scenario.sidebarSkin().width();
        int height = 600;
        Camera camera = Camera.classicRa2(worldWidth, height);
        CameraController camCtrl = new CameraController(camera);
        camCtrl.lookAt(13.0f, 13.0f, 0);

        SelectionManager selection = new SelectionManager();
        TacticalInputController input =
                new TacticalInputController(ControlScheme.MODERN, scenario, camCtrl, selection);
        List<Command> emitted = new ArrayList<>();
        TacticalInputController.CommandSink sink =
                factory -> emitted.add(factory.create((int) world.tick()));

        ScreenPoint hiddenEnemyScreen = camera.worldToScreen(13.0f, 13.0f, 0);
        input.updateHover(
                null,
                world,
                1.0f,
                true,
                hiddenEnemyScreen.x(),
                hiddenEnemyScreen.y(),
                worldWidth,
                height);
        assertEquals(-1, input.hoveredEntityId());

        // Clicking directly over the hidden enemy must NOT select it.
        input.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_LEFT, true, hiddenEnemyScreen.x(), hiddenEnemyScreen.y(), 0),
                null,
                world,
                1.0f,
                worldWidth,
                height,
                100_000_000L,
                sink);
        input.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_LEFT,
                        false,
                        hiddenEnemyScreen.x(),
                        hiddenEnemyScreen.y(),
                        0),
                null,
                world,
                1.0f,
                worldWidth,
                height,
                110_000_000L,
                sink);
        assertTrue(selection.isEmpty());

        // HUD overlay must not draw selection or damage brackets for hidden enemy.
        TacticalHudOverlay hud = new TacticalHudOverlay();
        DrawPlan.Builder hudBuilder = DrawPlan.builder();
        hud.contribute(
                hudBuilder,
                null,
                world,
                1.0f,
                camera,
                scenario,
                input,
                worldWidth,
                height,
                120_000_000L,
                hiddenEnemyScreen.x(),
                hiddenEnemyScreen.y(),
                true);
        assertTrue(hudBuilder.build().sprites().isEmpty());

        // Selecting own unit then right-clicking over hidden enemy issues MOVE, never ATTACK.
        selection.selectSingle(friendlyId, false);
        input.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_RIGHT,
                        true,
                        hiddenEnemyScreen.x(),
                        hiddenEnemyScreen.y(),
                        0),
                null,
                world,
                1.0f,
                worldWidth,
                height,
                200_000_000L,
                sink);
        input.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_RIGHT,
                        false,
                        hiddenEnemyScreen.x(),
                        hiddenEnemyScreen.y(),
                        0),
                null,
                world,
                1.0f,
                worldWidth,
                height,
                210_000_000L,
                sink);
        assertEquals(1, emitted.size());
        assertEquals(CommandType.MOVE, emitted.get(0).type());

        // Visible enemy can be selected, then once friendly moves out of sight it is pruned
        // cleanly.
        PlayableScenario closeScenario = twoPlayerFogScenario(false);
        DeterministicSimulation closeSim = new DeterministicSimulation();
        closeSim.load(closeScenario.worldSpec(), closeScenario.rules());
        WorldView closeWorld = closeSim.view();
        int closeOwn = -1;
        int closeEnemy = -1;
        for (int id : closeWorld.entityIds()) {
            EntityView e = closeWorld.entity(id);
            if (e.ownerId() == 0) {
                closeOwn = id;
            } else {
                closeEnemy = id;
            }
        }
        assertTrue(closeOwn >= 0 && closeEnemy >= 0);
        SelectionManager dynamicSelection = new SelectionManager();
        dynamicSelection.selectSingle(closeEnemy, false);
        dynamicSelection.pruneHidden(closeWorld, 0, closeScenario.rules());
        assertEquals(List.of(closeEnemy), dynamicSelection.selectedIds());

        // Move own unit across to (0, 0) and enemy away until enemy leaves sight radius, or prune
        // directly when simulating lost sight.
        int ownMove = closeOwn;
        int enemyMove = closeEnemy;
        int startTick = (int) closeSim.view().tick();
        closeSim.step(
                CommandBatch.of(
                        startTick,
                        List.of(
                                ScenarioCommands.move(startTick, 0, ownMove, 0, 0),
                                ScenarioCommands.move(startTick, 1, enemyMove, 14, 14))));
        for (int i = 0; i < 200; i++) {
            int t = (int) closeSim.view().tick();
            closeSim.step(CommandBatch.empty(t));
        }
        WorldView separated = closeSim.view();
        assertFalse(
                separated
                        .fog()
                        .isVisible(
                                0,
                                separated.entity(enemyMove).occupiedCellX(),
                                separated.entity(enemyMove).occupiedCellY()));
        dynamicSelection.pruneHidden(separated, 0, closeScenario.rules());
        assertTrue(dynamicSelection.isEmpty());
    }

    @Test
    void lightingAndClockAnimationsWorkAcrossRetailFixtureAndAssembleVisibleWorldScene(
            @TempDir Path retailRoot) throws IOException {
        SyntheticRetailFixture.writeTo(retailRoot);
        PlayableScenario retail = RetailScenarioLoader.load(retailRoot, "TestMap");
        assertTrue(retail.lightingMap() != null);

        SpriteAnimation anim = new SpriteAnimation(0, 4, 2, 10.0f);
        assertEquals(2, anim.frameAt(0.0));
        assertEquals(3, anim.frameAt(0.11));

        CellLightingMap lighting =
                new CellLightingMap(
                        1.0f,
                        0.0f,
                        0.0f,
                        1.0f,
                        1.0f,
                        1.0f,
                        List.of(
                                new CellLightingMap.LightSource(
                                        2.0f, 2.0f, 2.0f, 0.4f, 1.0f, 0.0f, 0.0f)));
        PlayableScenario litScenario =
                new PlayableScenario(
                        retail.title(),
                        retail.mapName(),
                        retail.theaterName(),
                        retail.worldSpec(),
                        retail.rules(),
                        retail.map(),
                        retail.terrainAppearance(),
                        retail.worldAssets(),
                        retail.uiAssets(),
                        retail.sceneBinding(),
                        List.of(
                                new SpritePlacement(
                                        retail.focusWorldX(),
                                        retail.focusWorldY(),
                                        RetailSceneAssets.GI_SPRITE_ID,
                                        0,
                                        2,
                                        RetailSceneAssets.UNIT_PALETTE_ID)),
                        retail.sidebarSkin(),
                        retail.cameosByType(),
                        retail.focusWorldX(),
                        retail.focusWorldY(),
                        retail.focusElevation(),
                        retail.backgroundArgb(),
                        retail.localPlayerId(),
                        retail.mission(),
                        lighting);

        DeterministicSimulation sim = new DeterministicSimulation();
        sim.load(litScenario.worldSpec(), litScenario.rules());
        WorldView view = sim.view();
        Camera camera = Camera.classicRa2(640, 480);
        camera.lookAt(litScenario.focusWorldX(), litScenario.focusWorldY(), 0);
        IsoScene built =
                WorldViewIsoScene.fromVisible(
                        view, camera, litScenario.sceneBinding(), litScenario.terrainAppearance());
        assertTrue(!built.cells().isEmpty());

        AssetId animSpriteId = AssetId.of(AssetKind.SHP, "clock-test.shp");
        byte[] f0 = new byte[64];
        byte[] f1 = new byte[64];
        java.util.Arrays.fill(f0, (byte) 1);
        java.util.Arrays.fill(f1, (byte) 2);
        DynamicSceneAssets animAssets = new DynamicSceneAssets(retail.worldAssets());
        animAssets.putDynamicSprite(ShpFile.ofFrames(animSpriteId, 8, 8, List.of(f0, f1)));
        IsoScene animScene =
                IsoScene.builder()
                        .addSprite(
                                new SpritePlacement(
                                                litScenario.focusWorldX(),
                                                litScenario.focusWorldY(),
                                                animSpriteId,
                                                1,
                                                2,
                                                RetailSceneAssets.UNIT_PALETTE_ID)
                                        .withAnimation(new SpriteAnimation(0, 2, 1, 10.0f)))
                        .build();
        DrawPlan planZero = IsoSceneBuilder.build(camera, animScene, animAssets, 0.0);
        DrawPlan planStep = IsoSceneBuilder.build(camera, animScene, animAssets, 0.11);
        assertEquals(1, planZero.sprites().get(0).frame());
        assertEquals(0, planStep.sprites().get(0).frame());
    }

    private static void verifyRadarRendering(
            PlayableScenario scenario, int windowWidth, int windowHeight) {
        DeterministicSimulation sim = new DeterministicSimulation();
        sim.load(scenario.worldSpec(), scenario.rules());
        WorldView world = sim.view();

        int worldWidth = windowWidth - scenario.sidebarSkin().width();
        Camera camera = Camera.classicRa2(worldWidth, windowHeight);
        camera.lookAt(scenario.focusWorldX(), scenario.focusWorldY(), scenario.focusElevation());

        DynamicSceneAssets dynamicUi = new DynamicSceneAssets(scenario.uiAssets());
        SelectionManager selection = new SelectionManager();
        for (int id : world.entityIds()) {
            EntityView e = world.entity(id);
            if (e.ownerId() == scenario.localPlayerId()) {
                selection.selectSingle(id, false);
                break;
            }
        }
        RadarMinimapRenderer radar = new RadarMinimapRenderer();
        DrawPlan.Builder uiBuilder = DrawPlan.builder();
        radar.contribute(
                uiBuilder,
                dynamicUi,
                world,
                camera,
                scenario,
                selection,
                scenario.sidebarSkin(),
                worldWidth,
                windowHeight);

        DrawPlan uiPlan = uiBuilder.build();
        List<SpriteDraw> radarDraws =
                uiPlan.sprites().stream()
                        .filter(s -> RadarMinimapAssets.RADAR_SPRITE_ID.equals(s.sprite()))
                        .toList();
        assertEquals(1, radarDraws.size());
        long rev1 = dynamicUi.spriteRevision(RadarMinimapAssets.RADAR_SPRITE_ID, 0);
        assertEquals(1L, rev1);

        ShpSprite sprite = dynamicUi.sprite(RadarMinimapAssets.RADAR_SPRITE_ID);
        boolean sawFriendly = false;
        boolean sawViewport = false;
        boolean sawShroud = false;
        boolean sawEnemy = false;
        for (int y = 0; y < sprite.height(0); y++) {
            for (int x = 0; x < sprite.width(0); x++) {
                int idx = sprite.colorIndex(0, x, y);
                if (idx == RadarMinimapAssets.INDEX_FRIENDLY_SELECTED
                        || idx == RadarMinimapAssets.INDEX_FRIENDLY) {
                    sawFriendly = true;
                } else if (idx == RadarMinimapAssets.INDEX_VIEWPORT) {
                    sawViewport = true;
                } else if (idx == RadarMinimapAssets.INDEX_SHROUD) {
                    sawShroud = true;
                } else if (idx == RadarMinimapAssets.INDEX_ENEMY) {
                    sawEnemy = true;
                }
            }
        }
        assertTrue(sawFriendly, "Radar must mark local player unit");
        assertTrue(sawViewport, "Radar must draw white camera viewport frame");
        assertTrue(sawShroud, "Unexplored distant corners must show black shroud on radar");
        if (!scenario.mapName().equals("TestMap")) {
            // twoPlayerFogScenario(false) places enemy unit at distance <= 6 inside vision
            assertTrue(sawEnemy, "Visible enemy must appear red on radar");
        }

        // Second frame updates sprite revision monotonically in place & renders via software path.
        DrawPlan.Builder uiBuilder2 = DrawPlan.builder();
        radar.contribute(
                uiBuilder2,
                dynamicUi,
                world,
                camera,
                scenario,
                selection,
                scenario.sidebarSkin(),
                worldWidth,
                windowHeight);
        assertEquals(2L, dynamicUi.spriteRevision(RadarMinimapAssets.RADAR_SPRITE_ID, 0));

        IsoScene scene =
                WorldViewIsoScene.fromVisible(
                        world, camera, scenario.sceneBinding(), scenario.terrainAppearance());
        DrawPlan worldPlan = IsoSceneBuilder.build(camera, scene, scenario.worldAssets());
        OverlayRenderPass overlay = OverlayRenderPass.unscaled(uiBuilder2.build(), dynamicUi);
        SidebarSkin.RadarRect rect =
                scenario.sidebarSkin().radarRect(worldWidth, windowHeight).orElseThrow();
        Palette radarPal = dynamicUi.palette(RadarMinimapAssets.RADAR_PALETTE_ID);
        int borderIdx = RadarMinimapAssets.INDEX_BORDER;
        int expectedBorderArgb =
                0xFF000000
                        | (radarPal.red(borderIdx) << 16)
                        | (radarPal.green(borderIdx) << 8)
                        | radarPal.blue(borderIdx);

        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage image =
                    renderer.renderWithOverlay(
                            new IsoRenderRequest(
                                    worldPlan,
                                    scenario.worldAssets(),
                                    windowWidth,
                                    windowHeight,
                                    0xFF000000,
                                    1.0f),
                            overlay,
                            worldWidth);
            assertEquals(expectedBorderArgb, image.pixel(rect.x(), rect.y()));
        }
    }

    private static void verifyRadarControllerInteractions(
            PlayableScenario scenario, int windowWidth, int windowHeight) {
        DeterministicSimulation sim = new DeterministicSimulation();
        sim.load(scenario.worldSpec(), scenario.rules());
        WorldView world = sim.view();

        int worldWidth = windowWidth - scenario.sidebarSkin().width();
        Camera camera = Camera.classicRa2(worldWidth, windowHeight);
        CameraController camCtrl = new CameraController(camera);
        camCtrl.setWorldBounds(
                IsoSceneBuilder.measure(
                        1.0f,
                        WorldViewIsoScene.from(
                                world, scenario.sceneBinding(), scenario.terrainAppearance()),
                        scenario.worldAssets()));
        camCtrl.lookAt(scenario.focusWorldX(), scenario.focusWorldY(), scenario.focusElevation());

        SelectionManager selection = new SelectionManager();
        for (int id : world.entityIds()) {
            EntityView e = world.entity(id);
            if (e.ownerId() == scenario.localPlayerId()
                    && !scenario.rules().unit(e.typeId()).isStructure()) {
                selection.selectSingle(id, false);
                break;
            }
        }
        SidebarState sidebarState = new SidebarState();
        SnapshotUserInterface ui =
                new SnapshotUserInterface(
                        windowWidth,
                        windowHeight,
                        scenario.localPlayerId(),
                        selection.primarySelectedId(),
                        scenario.sidebarSkin(),
                        scenario.cameosByType(),
                        scenario.rules(),
                        sidebarState);
        TacticalInputController tactical =
                new TacticalInputController(
                        ControlScheme.MODERN, scenario, camCtrl, selection, sidebarState);
        RadarMinimapController controller =
                new RadarMinimapController(scenario, camCtrl, tactical, ui);

        SidebarSkin.RadarRect rect =
                scenario.sidebarSkin().radarRect(worldWidth, windowHeight).orElseThrow();

        float startOriginX = camera.originX();
        float startOriginY = camera.originY();
        float targetX = rect.x() + rect.width() * 0.78f;
        float targetY = rect.y() + rect.height() * 0.78f;

        assertTrue(
                controller.handle(
                        new WindowInputEvent.MouseButton(
                                KeyCodes.MOUSE_LEFT, true, targetX, targetY, 0),
                        world,
                        10_000_000L,
                        f -> {}));
        assertTrue(controller.isDragging());
        assertTrue(camera.originX() != startOriginX || camera.originY() != startOriginY);

        float afterPressX = camera.originX();
        float dragX = rect.x() + rect.width() * 0.25f;
        float dragY = rect.y() + rect.height() * 0.25f;
        assertTrue(
                controller.handle(
                        new WindowInputEvent.MouseMove(dragX, dragY), world, 20_000_000L, f -> {}));
        assertTrue(camera.originX() != afterPressX);
        assertTrue(
                controller.handle(
                        new WindowInputEvent.MouseButton(
                                KeyCodes.MOUSE_LEFT, false, dragX, dragY, 0),
                        world,
                        30_000_000L,
                        f -> {}));
        assertFalse(controller.isDragging());

        // Right-click on radar moves selected unit.
        List<Command> emitted = new ArrayList<>();
        TacticalInputController.CommandSink sink = f -> emitted.add(f.create((int) world.tick()));
        assertTrue(
                controller.handle(
                        new WindowInputEvent.MouseButton(
                                KeyCodes.MOUSE_RIGHT, true, targetX, targetY, 0),
                        world,
                        40_000_000L,
                        sink));
        assertTrue(
                controller.handle(
                        new WindowInputEvent.MouseButton(
                                KeyCodes.MOUSE_RIGHT, false, targetX, targetY, 0),
                        world,
                        50_000_000L,
                        sink));
        assertEquals(1, emitted.size());
        assertEquals(CommandType.MOVE, emitted.get(0).type());

        // Attack-move mode armed -> right-click on radar emits ATTACK_MOVE and clears mode.
        emitted.clear();
        tactical.handle(
                new WindowInputEvent.Key(KeyCodes.A, true, 0),
                null,
                world,
                1.0f,
                worldWidth,
                windowHeight,
                60_000_000L,
                sink);
        assertEquals(TacticalInputController.CommandMode.ATTACK_MOVE, tactical.commandMode());
        assertTrue(
                controller.handle(
                        new WindowInputEvent.MouseButton(
                                KeyCodes.MOUSE_RIGHT, true, targetX, targetY, 0),
                        world,
                        70_000_000L,
                        sink));
        assertTrue(
                controller.handle(
                        new WindowInputEvent.MouseButton(
                                KeyCodes.MOUSE_RIGHT, false, targetX, targetY, 0),
                        world,
                        80_000_000L,
                        sink));
        assertEquals(1, emitted.size());
        assertEquals(CommandType.ATTACK_MOVE, emitted.get(0).type());
        assertEquals(TacticalInputController.CommandMode.NORMAL, tactical.commandMode());
    }

    private static PlayableScenario twoPlayerFogScenario(boolean enemyDistant) {
        int enemyX = enemyDistant ? 13 : 5;
        int enemyY = enemyDistant ? 13 : 2;
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        AssetId.of(AssetKind.TMP, "radar-fog-test"),
                        16,
                        16,
                        new int[] {0, 1},
                        new int[] {2, enemyX},
                        new int[] {2, enemyY},
                        SyntheticWorldSpec.DEFAULT_SEED,
                        10_000,
                        new int[0],
                        new int[0]);
        MemorySceneAssets.Builder builder = SyntheticUiAssets.worldAndUiAssets().toBuilder();
        HudOverlayAssets.register(builder);
        ShroudOverlayAssets.register(builder);
        RadarMinimapAssets.register(builder);
        MemorySceneAssets assets = builder.build();
        IsoSceneBinding binding =
                IsoSceneBinding.builder()
                        .tileset(SyntheticIsoScenes.TILESET_ID)
                        .terrainPalette(SyntheticIsoScenes.PALETTE_ID)
                        .maxTileColumn(1)
                        .defaultSprite(
                                SyntheticIsoScenes.SPRITE_ID, 0, SyntheticIsoScenes.PALETTE_ID)
                        .build();
        return new PlayableScenario(
                "Test Radar Fog",
                "radar-fog-test",
                "SYNTHETIC",
                spec,
                SyntheticRules.placement(),
                null,
                null,
                assets,
                assets,
                binding,
                List.of(),
                SyntheticSidebarSkin.INSTANCE,
                Map.of(SyntheticRules.POWER_PLANT_TYPE_ID, SyntheticUiAssets.ICON_ID),
                2.0f,
                2.0f,
                0,
                SyntheticIsoScenes.DEFAULT_BACKGROUND,
                0);
    }
}
