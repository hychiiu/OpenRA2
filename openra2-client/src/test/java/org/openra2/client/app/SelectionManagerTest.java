package org.openra2.client.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.scene.IsoScenePicker;
import org.openra2.renderer.scene.SyntheticIsoScenes;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class SelectionManagerTest {

    @Test
    void singleToggleMarqueeDoubleClickGroupsAndPruningWorkWithRealSimulation() {
        DeterministicSimulation sim = new DeterministicSimulation();
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        AssetId.of(org.openra2.core.api.AssetKind.TMP, "selection-test"),
                        14,
                        14,
                        new int[] {0, 1},
                        new int[] {2, 11},
                        new int[] {2, 11},
                        SyntheticWorldSpec.DEFAULT_SEED,
                        10_000,
                        new int[0],
                        new int[0]);
        sim.load(spec, SyntheticRules.placement());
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
                                        placeTick, 0, SyntheticRules.POWER_PLANT_TYPE_ID, 3, 2),
                                ScenarioCommands.produce(
                                        placeTick, 0, SyntheticRules.UNIT_TYPE_ID, 1))));
        for (int i = 0; i < 40; i++) {
            int t = (int) sim.view().tick();
            sim.step(CommandBatch.empty(t));
        }

        WorldView view = sim.view();
        SelectionManager manager = new SelectionManager();
        int firstOwnedUnit = -1;
        int secondOwnedUnit = -1;
        int ownedBuilding = -1;
        int enemyEntity = -1;
        for (int id : view.entityIds()) {
            EntityView entity = view.entity(id);
            if (entity.ownerId() == 0) {
                if (SyntheticRules.placement().unit(entity.typeId()).isStructure()) {
                    ownedBuilding = id;
                } else if (firstOwnedUnit < 0) {
                    firstOwnedUnit = id;
                } else {
                    secondOwnedUnit = id;
                }
            } else {
                enemyEntity = id;
            }
        }
        assertTrue(firstOwnedUnit >= 0);
        assertTrue(secondOwnedUnit >= 0);
        assertTrue(ownedBuilding >= 0);
        assertTrue(enemyEntity >= 0);

        // Single & additive shift toggle
        manager.selectSingle(firstOwnedUnit, false);
        assertEquals(List.of(firstOwnedUnit), manager.selectedIds());
        manager.selectSingle(secondOwnedUnit, true);
        assertEquals(List.of(firstOwnedUnit, secondOwnedUnit), manager.selectedIds());
        manager.selectSingle(firstOwnedUnit, true);
        assertEquals(List.of(secondOwnedUnit), manager.selectedIds());
        manager.clear();
        assertTrue(manager.isEmpty());

        Camera camera = Camera.classicRa2(800, 600);
        camera.lookAt(4.0f, 3.0f, 0);
        List<IsoScenePicker.EntityScreenBounds> projected =
                IsoScenePicker.projectEntities(
                        null,
                        view,
                        1.0f,
                        camera,
                        org.openra2.renderer.scene.IsoSceneBinding.uniform(
                                SyntheticIsoScenes.TILESET_ID,
                                SyntheticIsoScenes.PALETTE_ID,
                                SyntheticIsoScenes.SPRITE_ID),
                        SyntheticIsoScenes.assets(),
                        null);

        // Marquee over entire map prefers mobile owned units over building and ignores enemy
        manager.selectMarquee(
                view, SyntheticRules.placement(), projected, 0, 0, 0, 800, 600, false);
        assertEquals(List.of(firstOwnedUnit, secondOwnedUnit), manager.selectedIds());
        assertFalse(manager.isSelected(ownedBuilding));
        assertFalse(manager.isSelected(enemyEntity));

        // Assign control group 1 and verify double-tap centers camera cleanly
        manager.assignGroup(1, view, 0);
        assertEquals(List.of(firstOwnedUnit, secondOwnedUnit), manager.groupIds(1));
        manager.clear();
        SelectionManager.RecallResult firstTap =
                manager.recallGroup(1, view, false, 1_000_000_000L);
        assertFalse(firstTap.doubleTapCenter());
        assertEquals(List.of(firstOwnedUnit, secondOwnedUnit), firstTap.selectedIds());

        SelectionManager.RecallResult secondTap =
                manager.recallGroup(1, view, false, 1_100_000_000L);
        assertTrue(secondTap.doubleTapCenter());

        // Select all visible of type selects both mobile units
        manager.clear();
        manager.selectAllVisibleOfType(
                view, projected, 0, SyntheticRules.UNIT_TYPE_ID, 800, 600, false);
        assertEquals(List.of(firstOwnedUnit, secondOwnedUnit), manager.selectedIds());
    }
}
