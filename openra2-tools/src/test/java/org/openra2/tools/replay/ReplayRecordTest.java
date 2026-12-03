package org.openra2.tools.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.CommandType;

final class ReplayRecordTest {

    @Test
    void acceptsStrictlyIncreasingBatches() {
        CommandBatch first = CommandBatch.empty(0);
        CommandBatch second = CommandBatch.of(2, List.of(Command.of(2, 0, CommandType.STOP)));
        ReplayRecord record = new ReplayRecord(99L, List.of(first, second));
        assertEquals(99L, record.randomSeed());
        assertEquals(2, record.size());
        assertEquals(List.of(first, second), record.batches());
    }

    @Test
    void rejectsNonIncreasingTicks() {
        CommandBatch first = CommandBatch.empty(3);
        CommandBatch second = CommandBatch.empty(3);
        assertThrows(
                IllegalArgumentException.class, () -> new ReplayRecord(1L, List.of(first, second)));
        assertThrows(NullPointerException.class, () -> new ReplayRecord(1L, null));
    }
}
