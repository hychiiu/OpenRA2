package org.openra2.core.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

final class CommandBatchTest {

    @Test
    void emptyBatchHasZeroSize() {
        CommandBatch batch = CommandBatch.empty(4);
        assertEquals(4, batch.tick());
        assertTrue(batch.isEmpty());
        assertEquals(0, batch.size());
    }

    @Test
    void commandsAreSortedByDeterministicOrder() {
        Command laterPlayer = Command.of(3, 2, CommandType.STOP);
        Command earlierPlayer = Command.of(3, 1, CommandType.MOVE);
        Command samePlayerAttack = Command.of(3, 1, CommandType.ATTACK);
        CommandBatch batch =
                CommandBatch.of(3, List.of(laterPlayer, samePlayerAttack, earlierPlayer));
        assertEquals(List.of(earlierPlayer, samePlayerAttack, laterPlayer), batch.commands());
    }

    @Test
    void storedListIsUnmodifiableAndIsolatedFromCaller() {
        Command move = Command.of(1, 0, CommandType.MOVE);
        java.util.ArrayList<Command> source = new java.util.ArrayList<>();
        source.add(move);
        CommandBatch batch = CommandBatch.of(1, source);
        source.add(Command.of(1, 1, CommandType.STOP));
        assertEquals(1, batch.size());
        assertThrows(UnsupportedOperationException.class, () -> batch.commands().add(move));
    }

    @Test
    void rejectsMismatchedTickNegativeTickAndNulls() {
        assertThrows(
                IllegalArgumentException.class,
                () -> CommandBatch.of(1, List.of(Command.of(2, 0, CommandType.STOP))));
        assertThrows(IllegalArgumentException.class, () -> CommandBatch.empty(-1));
        assertThrows(NullPointerException.class, () -> CommandBatch.of(0, null));
        assertThrows(NullPointerException.class, () -> Command.of(0, 0, null));
        assertThrows(IllegalArgumentException.class, () -> Command.of(-1, 0, CommandType.STOP));
        assertThrows(IllegalArgumentException.class, () -> Command.of(0, -1, CommandType.STOP));
    }
}
