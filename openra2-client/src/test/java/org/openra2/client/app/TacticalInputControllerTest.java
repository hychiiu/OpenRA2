package org.openra2.client.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.openra2.client.audio.RecordingAudioEngine;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.ui.HudOverlayAssets;
import org.openra2.client.ui.SidebarState;
import org.openra2.client.ui.SyntheticSidebarSkin;
import org.openra2.client.ui.SyntheticUiAssets;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.CommandType;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.scene.IsoSceneBinding;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.SyntheticIsoScenes;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class TacticalInputControllerTest {

    private static PlayableScenario twoPlayerScenario() {
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        AssetId.of(AssetKind.TMP, "tactical-input-test"),
                        16,
                        16,
                        new int[] {0, 1},
                        new int[] {4, 8},
                        new int[] {4, 4},
                        SyntheticWorldSpec.DEFAULT_SEED,
                        10_000,
                        new int[0],
                        new int[0]);
        MemorySceneAssets.Builder builder = SyntheticUiAssets.worldAndUiAssets().toBuilder();
        HudOverlayAssets.register(builder);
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
                "Test Tactical",
                "tactical-input-test",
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
                6.0f,
                5.0f,
                0,
                SyntheticIsoScenes.DEFAULT_BACKGROUND,
                0);
    }

    private static WorldView populatedWorld(PlayableScenario scenario) {
        DeterministicSimulation sim = new DeterministicSimulation();
        sim.load(scenario.worldSpec(), scenario.rules());
        int tick = (int) sim.view().tick();
        sim.step(
                CommandBatch.of(
                        tick,
                        List.of(
                                ScenarioCommands.produce(
                                        tick, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 1))));
        while (sim.view().tick() < SyntheticRules.POWER_PLANT_PLACE_TICK + 2) {
            int t = (int) sim.view().tick();
            sim.step(CommandBatch.empty(t));
        }
        int placeTick = (int) sim.view().tick();
        sim.step(
                CommandBatch.of(
                        placeTick,
                        List.of(
                                ScenarioCommands.place(
                                        placeTick, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 5, 4),
                                ScenarioCommands.produce(
                                        placeTick, 0, SyntheticRules.UNIT_TYPE_ID, 1))));
        for (int i = 0; i < 20; i++) {
            int t = (int) sim.view().tick();
            sim.step(CommandBatch.empty(t));
        }
        return sim.view();
    }

    @Test
    void modernSchemeSupportsSelectMarqueeDoubleClickCommandsHotkeysAndDragSuppression() {
        PlayableScenario scenario = twoPlayerScenario();
        WorldView view = populatedWorld(scenario);
        int worldWidth = 800 - scenario.sidebarSkin().width();
        int height = 600;
        Camera camera = Camera.classicRa2(worldWidth, height);
        CameraController camCtrl = new CameraController(camera);
        camCtrl.setWorldBounds(DesktopGameApplication.measureWorldBounds(view, scenario));
        camCtrl.lookAt(6.0f, 5.0f, 0);

        SelectionManager selection = new SelectionManager();
        TacticalInputController controller =
                new TacticalInputController(ControlScheme.MODERN, scenario, camCtrl, selection);
        List<Command> emitted = new ArrayList<>();
        TacticalInputController.CommandSink sink = f -> emitted.add(f.create((int) view.tick()));

        int friendlyUnitA = -1;
        int friendlyUnitB = -1;
        int friendlyBuilding = -1;
        int enemyUnit = -1;
        for (int id : view.entityIds()) {
            EntityView e = view.entity(id);
            if (e.ownerId() == 0) {
                if (scenario.rules().unit(e.typeId()).isStructure()) {
                    friendlyBuilding = id;
                } else if (friendlyUnitA < 0) {
                    friendlyUnitA = id;
                } else {
                    friendlyUnitB = id;
                }
            } else {
                enemyUnit = id;
            }
        }
        assertTrue(
                friendlyUnitA >= 0
                        && friendlyUnitB >= 0
                        && friendlyBuilding >= 0
                        && enemyUnit >= 0);

        // 1. Clicking sidebar is ignored
        EntityView unitAView = view.entity(friendlyUnitA);
        ScreenPoint unitAScr =
                camera.worldToScreen(unitAView.x().toInt(), unitAView.y().toInt(), 0);
        controller.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_LEFT, true, unitAScr.x(), unitAScr.y(), 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                100_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_LEFT, false, unitAScr.x(), unitAScr.y(), 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                110_000_000L,
                sink);
        assertEquals(List.of(friendlyUnitA), selection.selectedIds());
        assertFalse(
                controller.handle(
                        new WindowInputEvent.MouseButton(
                                KeyCodes.MOUSE_LEFT, true, worldWidth + 20.0f, 100.0f, 0),
                        null,
                        view,
                        1.0f,
                        worldWidth,
                        height,
                        120_000_000L,
                        sink));
        assertEquals(List.of(friendlyUnitA), selection.selectedIds());

        // 2. Double-click same entity within 350ms selects all visible of same type
        controller.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_LEFT, true, unitAScr.x(), unitAScr.y(), 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                200_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_LEFT, false, unitAScr.x(), unitAScr.y(), 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                210_000_000L,
                sink);
        assertEquals(List.of(friendlyUnitA, friendlyUnitB), selection.selectedIds());

        // 3. Right-click empty ground (cell 7, 7) issues MOVE & records RA2-style order lines
        ScreenPoint groundTop = camera.worldToScreen(7.0f, 7.0f, 0);
        float groundX = groundTop.x();
        float groundY = groundTop.y() + camera.tileHeight() * 0.5f * camera.zoom();
        controller.handle(
                new WindowInputEvent.MouseButton(KeyCodes.MOUSE_RIGHT, true, groundX, groundY, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                300_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.MouseButton(KeyCodes.MOUSE_RIGHT, false, groundX, groundY, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                310_000_000L,
                sink);
        assertEquals(2, emitted.size());
        assertEquals(CommandType.MOVE, emitted.get(0).type());
        assertEquals(7, emitted.get(0).cellX());
        assertEquals(7, emitted.get(0).cellY());
        assertTrue(controller.activeOrderMarkers(320_000_000L).isEmpty());
        List<TacticalInputController.OrderLine> lines =
                controller.activeOrderLines(view, 320_000_000L);
        assertEquals(2, lines.size());
        for (TacticalInputController.OrderLine line : lines) {
            assertEquals(TacticalInputController.OrderMarkerKind.MOVE, line.kind());
            assertEquals(7, line.targetCellX());
            assertEquals(7, line.targetCellY());
            assertFalse(line.targetsEntity());
        }
        assertEquals(
                0,
                controller
                        .activeOrderLines(
                                view, 310_000_000L + TacticalInputController.ORDER_LINE_MAX_NANOS)
                        .size());

        // 4. Right-drag >= 6px suppresses MOVE command
        emitted.clear();
        controller.handle(
                new WindowInputEvent.MouseButton(KeyCodes.MOUSE_RIGHT, true, groundX, groundY, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                400_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.MouseMove(groundX + 20.0f, groundY + 15.0f),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                405_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_RIGHT, false, groundX + 20.0f, groundY + 15.0f, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                410_000_000L,
                sink);
        assertTrue(emitted.isEmpty());

        // 5. Right-click enemy entity issues ATTACK
        EntityView enemyView = view.entity(enemyUnit);
        ScreenPoint enemyScr =
                camera.worldToScreen(enemyView.x().toInt(), enemyView.y().toInt(), 0);
        controller.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_RIGHT, true, enemyScr.x(), enemyScr.y(), 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                500_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.MouseButton(
                        KeyCodes.MOUSE_RIGHT, false, enemyScr.x(), enemyScr.y(), 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                510_000_000L,
                sink);
        assertEquals(2, emitted.size());
        assertEquals(CommandType.ATTACK, emitted.get(0).type());
        assertEquals(enemyUnit, emitted.get(0).secondaryTargetId());

        // 6. Hotkey 'A' arms ATTACK_MOVE, right click cancels back to NORMAL, then 'A' + left click
        // issues ATTACK_MOVE
        emitted.clear();
        controller.handle(
                new WindowInputEvent.Key(KeyCodes.A, true, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                600_000_000L,
                sink);
        assertEquals(TacticalInputController.CommandMode.ATTACK_MOVE, controller.commandMode());
        controller.handle(
                new WindowInputEvent.MouseButton(KeyCodes.MOUSE_RIGHT, true, groundX, groundY, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                610_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.MouseButton(KeyCodes.MOUSE_RIGHT, false, groundX, groundY, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                615_000_000L,
                sink);
        assertEquals(TacticalInputController.CommandMode.NORMAL, controller.commandMode());
        assertTrue(emitted.isEmpty());

        controller.handle(
                new WindowInputEvent.Key(KeyCodes.A, true, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                620_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.MouseButton(KeyCodes.MOUSE_LEFT, true, groundX, groundY, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                625_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.MouseButton(KeyCodes.MOUSE_LEFT, false, groundX, groundY, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                630_000_000L,
                sink);
        assertEquals(CommandType.ATTACK_MOVE, emitted.get(0).type());
        assertEquals(TacticalInputController.CommandMode.NORMAL, controller.commandMode());

        // 7. Hotkeys S, G, D emit STOP, GUARD, DEPLOY; X on unit doesn't sell, X on building sells
        emitted.clear();
        controller.handle(
                new WindowInputEvent.Key(KeyCodes.S, true, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                640_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.Key(KeyCodes.G, true, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                650_000_000L,
                sink);
        controller.handle(
                new WindowInputEvent.Key(KeyCodes.D, true, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                660_000_000L,
                sink);
        assertFalse(
                controller.handle(
                        new WindowInputEvent.Key(KeyCodes.X, true, 0),
                        null,
                        view,
                        1.0f,
                        worldWidth,
                        height,
                        670_000_000L,
                        sink));
        assertEquals(6, emitted.size());
        assertEquals(CommandType.STOP, emitted.get(0).type());
        assertEquals(CommandType.GUARD, emitted.get(2).type());
        assertEquals(CommandType.DEPLOY, emitted.get(4).type());

        selection.selectSingle(friendlyBuilding, false);
        emitted.clear();
        assertTrue(
                controller.handle(
                        new WindowInputEvent.Key(KeyCodes.X, true, 0),
                        null,
                        view,
                        1.0f,
                        worldWidth,
                        height,
                        680_000_000L,
                        sink));
        assertEquals(1, emitted.size());
        assertEquals(CommandType.SELL, emitted.get(0).type());
        assertEquals(friendlyBuilding, emitted.get(0).primaryTargetId());

        // 8. H centers on friendly structure, Esc clears selection
        camera.lookAt(14.0f, 14.0f, 0);
        float beforeOriginX = camera.originX();
        controller.handle(
                new WindowInputEvent.Key(KeyCodes.H, true, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                690_000_000L,
                sink);
        assertTrue(camera.originX() != beforeOriginX);
        controller.handle(
                new WindowInputEvent.Key(KeyCodes.ESCAPE, true, 0),
                null,
                view,
                1.0f,
                worldWidth,
                height,
                700_000_000L,
                sink);
        assertTrue(selection.isEmpty());
    }

    @Test
    void classicSchemeUsesLeftClickToCommandAndRightClickToDeselectAndMovesRealSessionUnit() {
        PlayableScenario scenario = twoPlayerScenario();
        RecordingAudioEngine audio = new RecordingAudioEngine();
        try (RealtimeGameSession session = new RealtimeGameSession(scenario, audio, true)) {
            WorldView view = session.sampleRenderState(System.nanoTime()).current();
            int worldWidth = 800 - scenario.sidebarSkin().width();
            int height = 600;
            Camera camera = Camera.classicRa2(worldWidth, height);
            CameraController camCtrl = new CameraController(camera);
            camCtrl.lookAt(6.0f, 5.0f, 0);

            TacticalInputController controller =
                    new TacticalInputController(
                            ControlScheme.CLASSIC, scenario, camCtrl, new SelectionManager());

            int friendlyId = -1;
            int enemyId = -1;
            for (int id : view.entityIds()) {
                if (view.entity(id).ownerId() == 0) {
                    friendlyId = id;
                } else {
                    enemyId = id;
                }
            }
            EntityView friendly = view.entity(friendlyId);
            int initialX = friendly.occupiedCellX();
            int initialY = friendly.occupiedCellY();
            ScreenPoint fScr = camera.worldToScreen(initialX, initialY, 0);

            // Empty selection -> left click selects unit
            controller.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_LEFT, true, fScr.x(), fScr.y(), 0),
                    null,
                    view,
                    1.0f,
                    worldWidth,
                    height,
                    100_000_000L,
                    session::submitCommand);
            controller.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_LEFT, false, fScr.x(), fScr.y(), 0),
                    null,
                    view,
                    1.0f,
                    worldWidth,
                    height,
                    110_000_000L,
                    session::submitCommand);
            assertEquals(List.of(friendlyId), controller.selection().selectedIds());

            // Selected -> left click ground (initialX + 2, initialY) moves real unit via
            // RealtimeGameSession
            int targetX = initialX + 2;
            ScreenPoint gTop = camera.worldToScreen(targetX, initialY, 0);
            float gx = gTop.x();
            float gy = gTop.y() + camera.tileHeight() * 0.5f * camera.zoom();
            controller.handle(
                    new WindowInputEvent.MouseButton(KeyCodes.MOUSE_LEFT, true, gx, gy, 0),
                    null,
                    view,
                    1.0f,
                    worldWidth,
                    height,
                    200_000_000L,
                    session::submitCommand);
            controller.handle(
                    new WindowInputEvent.MouseButton(KeyCodes.MOUSE_LEFT, false, gx, gy, 0),
                    null,
                    view,
                    1.0f,
                    worldWidth,
                    height,
                    210_000_000L,
                    session::submitCommand);
            // 原版风格指令实线：下令后从单位连向目的格，不再生成落点准星。
            List<TacticalInputController.OrderLine> lines =
                    controller.activeOrderLines(view, 220_000_000L);
            assertEquals(1, lines.size());
            assertEquals(friendlyId, lines.get(0).unitId());
            assertEquals(targetX, lines.get(0).targetCellX());
            assertTrue(controller.activeOrderMarkers(220_000_000L).isEmpty());

            for (int step = 0; step < 90; step++) {
                session.stepOnceForTesting();
            }
            WorldView after = session.sampleRenderState(System.nanoTime()).current();
            assertEquals(targetX, after.entity(friendlyId).occupiedCellX());
            assertEquals(initialY, after.entity(friendlyId).occupiedCellY());
            // 单位抵达目的格后连线自动消失。
            assertTrue(controller.activeOrderLines(after, 230_000_000L).isEmpty());

            // Selected -> left click enemy issues ATTACK
            List<Command> emitted = new ArrayList<>();
            EntityView enemy = after.entity(enemyId);
            ScreenPoint eScr = camera.worldToScreen(enemy.x().toInt(), enemy.y().toInt(), 0);
            controller.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_LEFT, true, eScr.x(), eScr.y(), 0),
                    null,
                    after,
                    1.0f,
                    worldWidth,
                    height,
                    300_000_000L,
                    f -> emitted.add(f.create(1)));
            controller.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_LEFT, false, eScr.x(), eScr.y(), 0),
                    null,
                    after,
                    1.0f,
                    worldWidth,
                    height,
                    310_000_000L,
                    f -> emitted.add(f.create(1)));
            assertEquals(CommandType.ATTACK, emitted.get(0).type());
            assertEquals(enemyId, emitted.get(0).secondaryTargetId());

            // Right-click deselects in CLASSIC
            controller.handle(
                    new WindowInputEvent.MouseButton(KeyCodes.MOUSE_RIGHT, true, gx, gy, 0),
                    null,
                    after,
                    1.0f,
                    worldWidth,
                    height,
                    400_000_000L,
                    f -> {});
            controller.handle(
                    new WindowInputEvent.MouseButton(KeyCodes.MOUSE_RIGHT, false, gx, gy, 0),
                    null,
                    after,
                    1.0f,
                    worldWidth,
                    height,
                    410_000_000L,
                    f -> {});
            assertTrue(controller.selection().isEmpty());
        }
    }

    @Test
    void classicSchemeGroundClickWithOnlyBuildingSelectedDeselectsInsteadOfMoving() {
        PlayableScenario scenario = twoPlayerScenario();
        RecordingAudioEngine audio = new RecordingAudioEngine();
        try (RealtimeGameSession session = new RealtimeGameSession(scenario, audio, true)) {
            session.submitCommand(
                    tick ->
                            ScenarioCommands.produce(
                                    tick, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 1));
            for (int step = 0; step < SyntheticRules.POWER_PLANT_PRODUCTION_TICKS + 2; step++) {
                session.stepOnceForTesting();
            }
            session.submitCommand(
                    tick ->
                            ScenarioCommands.place(
                                    tick, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 6, 6));
            session.stepOnceForTesting();
            WorldView view = session.sampleRenderState(System.nanoTime()).current();
            int buildingId = -1;
            for (int id : view.entityIds()) {
                if (view.entity(id).typeId() == SyntheticRules.POWER_PLANT_TYPE_ID) {
                    buildingId = id;
                }
            }
            assertTrue(buildingId >= 0, "测试前置：电厂应已放置");

            int worldWidth = 800 - scenario.sidebarSkin().width();
            int height = 600;
            Camera camera = Camera.classicRa2(worldWidth, height);
            CameraController camCtrl = new CameraController(camera);
            camCtrl.lookAt(6.0f, 6.0f, 0);
            SelectionManager selection = new SelectionManager();
            selection.selectSingle(buildingId, false);
            TacticalInputController controller =
                    new TacticalInputController(
                            ControlScheme.CLASSIC, scenario, camCtrl, selection);

            ScreenPoint ground = camera.worldToScreen(12.5f, 12.5f, 0);
            List<Command> emitted = new ArrayList<>();
            for (boolean pressed : new boolean[] {true, false}) {
                controller.handle(
                        new WindowInputEvent.MouseButton(
                                KeyCodes.MOUSE_LEFT, pressed, ground.x(), ground.y(), 0),
                        null,
                        view,
                        1.0f,
                        worldWidth,
                        height,
                        pressed ? 100_000_000L : 110_000_000L,
                        f -> emitted.add(f.create(1)));
            }
            assertTrue(emitted.isEmpty(), "仅选中建筑时左键地面不得向建筑下达移动指令");
            assertTrue(selection.isEmpty());
            assertTrue(controller.activeOrderLines(view, 120_000_000L).isEmpty());
        }
    }

    @Test
    void placementClickSurvivesPerEventSidebarSyncAndSubmitsPlaceCommand() {
        PlayableScenario scenario = twoPlayerScenario();
        RecordingAudioEngine audio = new RecordingAudioEngine();
        try (RealtimeGameSession session = new RealtimeGameSession(scenario, audio, true)) {
            session.submitCommand(
                    tick ->
                            ScenarioCommands.produce(
                                    tick, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 1));
            for (int step = 0; step < SyntheticRules.POWER_PLANT_PRODUCTION_TICKS + 2; step++) {
                session.stepOnceForTesting();
            }
            WorldView view = session.sampleRenderState(System.nanoTime()).current();
            int worldWidth = 800 - scenario.sidebarSkin().width();
            int height = 600;
            Camera camera = Camera.classicRa2(worldWidth, height);
            CameraController camCtrl = new CameraController(camera);
            camCtrl.lookAt(5.0f, 5.0f, 0);
            SidebarState sidebar = new SidebarState();
            sidebar.startPlacing(SyntheticRules.POWER_PLANT_TYPE_ID);
            TacticalInputController controller =
                    new TacticalInputController(
                            ControlScheme.CLASSIC,
                            scenario,
                            camCtrl,
                            new SelectionManager(),
                            sidebar);
            controller.syncWithSidebar();
            assertEquals(
                    TacticalInputController.CommandMode.PLACE_BUILDING, controller.commandMode());

            ScreenPoint cell = camera.worldToScreen(5.5f, 5.5f, 0);
            List<Command> emitted = new ArrayList<>();
            for (boolean pressed : new boolean[] {true, false}) {
                controller.handle(
                        new WindowInputEvent.MouseButton(
                                KeyCodes.MOUSE_LEFT, pressed, cell.x(), cell.y(), 0),
                        null,
                        view,
                        1.0f,
                        worldWidth,
                        height,
                        pressed ? 100_000_000L : 110_000_000L,
                        f -> emitted.add(f.create(1)));
                // 与 DesktopGameApplication 主循环一致：每个输入事件之后都会同步侧边栏模式。
                controller.syncWithSidebar();
            }
            assertEquals(1, emitted.size(), "放置模式下的左键点击必须提交 PLACE 指令");
            assertEquals(CommandType.PLACE, emitted.get(0).type());
            assertEquals(5, emitted.get(0).cellX());
            assertEquals(5, emitted.get(0).cellY());
            assertFalse(sidebar.isPlacing());
        }
    }

    @Test
    void placementOriginCentersEvenFootprintOnCursorInsteadOfNorthwestCell() {
        assertEquals(4, TacticalInputController.placementOriginX(4.5f, 2));
        assertEquals(4, TacticalInputController.placementOriginY(4.5f, 2));
        assertEquals(4, TacticalInputController.placementOriginX(5.0f, 3));
        assertEquals(3, TacticalInputController.placementOriginX(4.6f, 4));
    }
}
