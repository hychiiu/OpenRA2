package org.openra2.sim.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Rules;
import org.openra2.core.api.Simulation;
import org.openra2.core.save.GameSave;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class BinarySaveFormatTest {

    @Test
    void roundTripPreservesChecksumAndTick() throws IOException {
        Simulation simulation = advancedMove(20);
        GameSave saved = simulation.save();
        BinarySaveFormat format = new BinarySaveFormat();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        format.write(buffer, saved);
        GameSave loaded = format.read(new ByteArrayInputStream(buffer.toByteArray()));
        assertEquals(saved.tick(), loaded.tick());
        assertEquals(saved.checksum(), loaded.checksum());
        Simulation restored = new DeterministicSimulation();
        restored.loadSave(loaded, SyntheticRules.standard());
        assertEquals(simulation.view().tick(), restored.view().tick());
        assertEquals(simulation.view().checksum(), restored.view().checksum());
    }

    @Test
    void restoredGameMatchesControlAfterFurtherSteps() throws IOException {
        SyntheticWorldSpec spec = SyntheticWorldSpec.standard();
        Rules rules = SyntheticRules.standard();
        Simulation control = new DeterministicSimulation();
        control.load(spec, rules);
        int entityId = control.view().entityIds()[0];
        control.step(CommandBatch.of(0, List.of(ScenarioCommands.move(0, 0, entityId, 3, 3))));
        for (int frame = 1; frame < 15; frame++) {
            control.step(CommandBatch.empty(frame));
        }
        GameSave saved = control.save();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        new BinarySaveFormat().write(buffer, saved);
        GameSave loaded =
                new BinarySaveFormat().read(new ByteArrayInputStream(buffer.toByteArray()));
        Simulation restored = new DeterministicSimulation();
        restored.loadSave(loaded, rules);
        for (int frame = 15; frame < 40; frame++) {
            control.step(CommandBatch.empty(frame));
            restored.step(CommandBatch.empty(frame));
            assertEquals(control.view().checksum(), restored.view().checksum());
        }
    }

    @Test
    void produceAndAttackSavesRestoreQueuesAndProjectiles() throws IOException {
        Rules rules = SyntheticRules.combat();
        Simulation produce = new DeterministicSimulation();
        produce.load(SyntheticWorldSpec.withResources(SyntheticRules.SOLDIER_COST), rules);
        int producer = produce.view().entityIds()[0];
        produce.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.produce(
                                        0,
                                        produce.view().entity(producer).ownerId(),
                                        SyntheticRules.UNIT_TYPE_ID,
                                        1))));
        produce.step(CommandBatch.empty(1));
        assertTrue(produce.view().production(0).size() > 0);
        assertRestoredChecksum(produce, rules);

        Simulation attack = new DeterministicSimulation();
        attack.load(SyntheticWorldSpec.twoPlayers(), rules);
        int attacker = attack.view().entityIds()[0];
        int target = attack.view().entityIds()[1];
        attack.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.attack(
                                        0,
                                        attack.view().entity(attacker).ownerId(),
                                        attacker,
                                        target))));
        for (int frame = 1; frame < 8; frame++) {
            attack.step(CommandBatch.empty(frame));
        }
        assertRestoredChecksum(attack, rules);
    }

    @Test
    void unrecognizedOrCorruptSavesFailToRead() throws IOException {
        BinarySaveFormat format = new BinarySaveFormat();
        Simulation simulation = advancedMove(5);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        format.write(buffer, simulation.save());
        byte[] valid = buffer.toByteArray();

        byte[] badHeader = valid.clone();
        badHeader[0] = 'X';
        IOException headerError =
                assertThrows(
                        IOException.class, () -> format.read(new ByteArrayInputStream(badHeader)));
        assertTrue(headerError.getMessage().contains("无法识别的存档文件头"));

        byte[] badVersion = valid.clone();
        badVersion[4] = 99;
        IOException versionError =
                assertThrows(
                        IOException.class, () -> format.read(new ByteArrayInputStream(badVersion)));
        assertTrue(versionError.getMessage().contains("不支持的存档版本"));

        byte[] truncated = new byte[valid.length - 8];
        System.arraycopy(valid, 0, truncated, 0, truncated.length);
        assertThrows(IOException.class, () -> format.read(new ByteArrayInputStream(truncated)));

        byte[] trailing = new byte[valid.length + 1];
        System.arraycopy(valid, 0, trailing, 0, valid.length);
        trailing[trailing.length - 1] = 1;
        IOException trailingError =
                assertThrows(
                        IOException.class, () -> format.read(new ByteArrayInputStream(trailing)));
        assertTrue(trailingError.getMessage().contains("多余字节"));

        byte[] badFooter = valid.clone();
        badFooter[badFooter.length - 1] = 'X';
        IOException footerError =
                assertThrows(
                        IOException.class, () -> format.read(new ByteArrayInputStream(badFooter)));
        assertTrue(footerError.getMessage().contains("文件尾"));
    }

    /**
     * 写出再读回，并确认加载后的校验和一致。
     *
     * @param simulation 已推进的模拟
     * @param rules 规则
     * @throws IOException 若编解码失败
     */
    private static void assertRestoredChecksum(Simulation simulation, Rules rules)
            throws IOException {
        GameSave saved = simulation.save();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        new BinarySaveFormat().write(buffer, saved);
        GameSave loaded =
                new BinarySaveFormat().read(new ByteArrayInputStream(buffer.toByteArray()));
        Simulation restored = new DeterministicSimulation();
        restored.loadSave(loaded, rules);
        assertEquals(simulation.view().checksum(), restored.view().checksum());
        assertEquals(simulation.view().production(0).size(), restored.view().production(0).size());
        assertEquals(
                simulation.view().projectileIds().length, restored.view().projectileIds().length);
    }

    /**
     * 加载默认地图并发出一次移动后再推进若干帧。
     *
     * @param ticks 总帧数
     * @return 模拟
     */
    private static Simulation advancedMove(int ticks) {
        Simulation simulation = new DeterministicSimulation();
        simulation.load(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        int entityId = simulation.view().entityIds()[0];
        simulation.step(CommandBatch.of(0, List.of(ScenarioCommands.move(0, 0, entityId, 3, 3))));
        for (int frame = 1; frame < ticks; frame++) {
            simulation.step(CommandBatch.empty(frame));
        }
        return simulation;
    }
}
