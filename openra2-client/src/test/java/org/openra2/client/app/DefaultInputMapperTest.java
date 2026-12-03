package org.openra2.client.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandType;
import org.openra2.sim.scenario.SyntheticRules;

final class DefaultInputMapperTest {

    private final DefaultInputMapper mapper = new DefaultInputMapper();

    @Test
    void keySIssuesStopForSelectedUnit() {
        Optional<Command> command =
                mapper.map(
                        new InputEvent(
                                InputEventKind.KEY,
                                KeyCodes.S,
                                InputEvent.NO_POINTER,
                                InputEvent.NO_POINTER,
                                true),
                        context(false));
        assertTrue(command.isPresent());
        assertEquals(CommandType.STOP, command.get().type());
        assertEquals(7, command.get().primaryTargetId());
    }

    @Test
    void keyPIssuesProduceWithConfiguredType() {
        Optional<Command> command =
                mapper.map(
                        new InputEvent(
                                InputEventKind.KEY,
                                KeyCodes.P,
                                InputEvent.NO_POINTER,
                                InputEvent.NO_POINTER,
                                true),
                        context(false));
        assertTrue(command.isPresent());
        assertEquals(CommandType.PRODUCE, command.get().type());
        assertEquals(SyntheticRules.UNIT_TYPE_ID, command.get().typeId());
        assertEquals(1, command.get().quantity());
    }

    @Test
    void clickIssuesMoveWhenSelected() {
        Optional<Command> command =
                mapper.map(
                        new InputEvent(
                                InputEventKind.POINTER_BUTTON, InputEvent.NO_KEY, 10, 10, true),
                        context(false));
        assertTrue(command.isPresent());
        assertEquals(CommandType.MOVE, command.get().type());
        assertEquals(3, command.get().cellX());
        assertEquals(4, command.get().cellY());
    }

    @Test
    void attackModifierClickOnEntityIssuesAttack() {
        Optional<Command> command =
                mapper.map(
                        new InputEvent(
                                InputEventKind.POINTER_BUTTON, InputEvent.NO_KEY, 10, 10, true),
                        context(true));
        assertTrue(command.isPresent());
        assertEquals(CommandType.ATTACK, command.get().type());
        assertEquals(7, command.get().primaryTargetId());
        assertEquals(9, command.get().secondaryTargetId());
    }

    @Test
    void attackModifierClickOnEmptyCellIssuesAttackMove() {
        SnapshotInputContext context =
                new SnapshotInputContext(
                        2, 0, 7, InputContext.NO_TARGET, 3, 4, true, SyntheticRules.UNIT_TYPE_ID);
        Optional<Command> command =
                mapper.map(
                        new InputEvent(
                                InputEventKind.POINTER_BUTTON, InputEvent.NO_KEY, 10, 10, true),
                        context);
        assertTrue(command.isPresent());
        assertEquals(CommandType.ATTACK_MOVE, command.get().type());
        assertEquals(3, command.get().cellX());
        assertEquals(4, command.get().cellY());
    }

    @Test
    void releaseAndPointerMoveDoNotIssueCommands() {
        assertTrue(
                mapper.map(
                                new InputEvent(
                                        InputEventKind.KEY,
                                        KeyCodes.S,
                                        InputEvent.NO_POINTER,
                                        InputEvent.NO_POINTER,
                                        false),
                                context(false))
                        .isEmpty());
        assertTrue(
                mapper.map(
                                new InputEvent(
                                        InputEventKind.POINTER_MOVE,
                                        InputEvent.NO_KEY,
                                        1,
                                        1,
                                        false),
                                context(false))
                        .isEmpty());
    }

    /**
     * 构造带选中单位、指针单元格和可选攻击目标的上下文。
     *
     * @param attack 是否按住攻击修饰键
     * @return 上下文
     */
    private static SnapshotInputContext context(boolean attack) {
        return new SnapshotInputContext(2, 0, 7, 9, 3, 4, attack, SyntheticRules.UNIT_TYPE_ID);
    }
}
