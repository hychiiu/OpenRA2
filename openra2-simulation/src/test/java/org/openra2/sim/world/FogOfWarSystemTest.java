package org.openra2.sim.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Rules;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldView;
import org.openra2.core.math.Fixed16;
import org.openra2.core.save.GameSave;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.save.BinarySaveFormat;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticArmorRules;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticUnitRules;
import org.openra2.sim.scenario.SyntheticWeaponRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class FogOfWarSystemTest {

    @Test
    void revealsAroundUnitsPersistsExploredLeavesShroudAndHidesAfterDeath() throws IOException {
        Rules rules = customSightRules(2, 2);
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        AssetId.of(AssetKind.TMP, "fog-test"),
                        12,
                        12,
                        new int[] {0, 1},
                        new int[] {1, 10},
                        new int[] {1, 4},
                        SyntheticWorldSpec.DEFAULT_SEED,
                        0,
                        new int[0],
                        new int[0]);

        Simulation sim = new DeterministicSimulation();
        sim.load(spec, rules);

        WorldView tick0 = sim.view();
        int p0Unit = findUnitOfPlayer(tick0, 0);
        int p1Unit = findUnitOfPlayer(tick0, 1);

        assertTrue(tick0.fog().isVisible(0, 1, 1));
        assertTrue(tick0.fog().isExplored(0, 3, 1));
        assertFalse(tick0.fog().isExplored(0, 8, 1));
        assertFalse(tick0.fog().isVisible(0, 10, 4));
        assertTrue(tick0.fog().isVisible(1, 10, 4));
        assertFalse(tick0.fog().isExplored(1, 1, 1));

        sim.step(CommandBatch.empty(0));
        WorldView idle1 = sim.view();
        assertSame(tick0.fog(), idle1.fog());

        sim.step(CommandBatch.of(1, List.of(ScenarioCommands.move(1, 0, p0Unit, 6, 1))));
        for (int tick = 2; tick < 80; tick++) {
            sim.step(CommandBatch.empty(tick));
        }
        WorldView moved = sim.view();
        assertNotSame(idle1.fog(), moved.fog());
        assertTrue(moved.fog().isVisible(0, 6, 1));
        assertTrue(moved.fog().isVisible(0, 8, 1));
        assertTrue(moved.fog().isExplored(0, 1, 1));
        assertFalse(moved.fog().isVisible(0, 1, 1));
        assertFalse(moved.fog().isVisible(0, 10, 4));

        // 存档往返后迷雾状态与后续步进校验和必须严格一致。
        GameSave save = sim.save();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new BinarySaveFormat().write(out, save);
        GameSave loaded = new BinarySaveFormat().read(new ByteArrayInputStream(out.toByteArray()));
        Simulation restored = new DeterministicSimulation();
        restored.loadSave(loaded, rules);
        assertEquals(moved.checksum(), restored.view().checksum());

        // 击毁 P0 单位后，P0 失去当前视野，但已探索格保持已探索状态。
        int attackTick = (int) moved.tick();
        sim.step(
                CommandBatch.of(
                        attackTick, List.of(ScenarioCommands.move(attackTick, 1, p1Unit, 8, 1))));
        restored.step(
                CommandBatch.of(
                        attackTick, List.of(ScenarioCommands.move(attackTick, 1, p1Unit, 8, 1))));
        int nextTick = attackTick + 1;
        sim.step(
                CommandBatch.of(
                        nextTick, List.of(ScenarioCommands.attack(nextTick, 1, p1Unit, p0Unit))));
        restored.step(
                CommandBatch.of(
                        nextTick, List.of(ScenarioCommands.attack(nextTick, 1, p1Unit, p0Unit))));
        for (int step = nextTick + 1; step < nextTick + 90; step++) {
            sim.step(CommandBatch.empty(step));
            restored.step(CommandBatch.empty(step));
            assertEquals(sim.view().checksum(), restored.view().checksum());
        }
        WorldView end = sim.view();
        assertFalse(end.entity(p0Unit).isAlive());
        assertFalse(end.fog().isVisible(0, 6, 1));
        assertTrue(end.fog().isExplored(0, 6, 1));
        assertTrue(end.fog().isVisible(1, 6, 1));
    }

    private static int findUnitOfPlayer(WorldView view, int playerId) {
        int[] ids = view.entityIds();
        for (int i = 0; i < ids.length; i++) {
            if (view.entity(ids[i]).ownerId() == playerId) {
                return ids[i];
            }
        }
        throw new AssertionError("找不到玩家单位: " + playerId);
    }

    private static Rules customSightRules(int sightRange, int structureSightRange) {
        SyntheticWeaponRules gun =
                new SyntheticWeaponRules(0, "gun", 120, Fixed16.fromRatio(3, 2), 1, Fixed16.ZERO);
        SyntheticArmorRules armor = SyntheticArmorRules.full(0, "none");
        SyntheticUnitRules scout =
                new SyntheticUnitRules(
                        0,
                        "scout",
                        100,
                        0,
                        200,
                        Fixed16.fromInt(4),
                        0,
                        1,
                        1,
                        5,
                        false,
                        0,
                        0,
                        sightRange);
        SyntheticUnitRules radar =
                new SyntheticUnitRules(
                        1,
                        "radar",
                        300,
                        0,
                        500,
                        Fixed16.ZERO,
                        SyntheticUnitRules.NO_WEAPON,
                        2,
                        2,
                        10,
                        true,
                        0,
                        5,
                        structureSightRange);
        return new SyntheticRules(
                new SyntheticUnitRules[] {scout, radar},
                new SyntheticWeaponRules[] {gun},
                new SyntheticArmorRules[] {armor});
    }
}
