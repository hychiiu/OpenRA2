package org.openra2.sim.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Simulation;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

final class InProcessLockstepSessionTest {

    @Test
    void identicalSequencesKeepBothSimulationsInSync() {
        LockstepMatch match =
                LockstepMatch.twoPlayers(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        assertEquals(match.simulation(0).checksum(), match.simulation(1).checksum());
        int entityId = match.simulation(0).view().entityIds()[0];
        match.submit(0, CommandBatch.of(0, List.of(ScenarioCommands.move(0, 0, entityId, 3, 3))));
        match.submit(1, CommandBatch.empty(0));
        assertTrue(match.tryAdvance());
        for (int frame = 1; frame < 30; frame++) {
            match.submit(0, CommandBatch.empty(frame));
            match.submit(1, CommandBatch.empty(frame));
            assertTrue(match.tryAdvance());
        }
        Simulation left = match.simulation(0);
        Simulation right = match.simulation(1);
        assertEquals(30L, left.view().tick());
        assertEquals(left.checksum(), right.checksum());
        assertEquals(left.view().entity(entityId).x(), right.view().entity(entityId).x());
        assertEquals(left.view().entity(entityId).y(), right.view().entity(entityId).y());
        assertEquals(left.checksum(), match.session(0).remoteChecksum(30, 1));
    }

    @Test
    void lateCommandsKeepTickUnreadyAndDoNotAdvance() {
        LockstepMatch match =
                LockstepMatch.twoPlayers(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        long checksum = match.checksum();
        int entityId = match.simulation(0).view().entityIds()[0];
        match.submit(0, CommandBatch.of(0, List.of(ScenarioCommands.move(0, 0, entityId, 3, 3))));
        assertFalse(match.session(0).isTickReady(0));
        assertFalse(match.tryAdvance());
        assertEquals(0L, match.simulation(0).view().tick());
        assertEquals(0L, match.simulation(1).view().tick());
        assertEquals(checksum, match.simulation(0).checksum());
        assertEquals(checksum, match.simulation(1).checksum());
    }

    @Test
    void checksumMismatchIsDetected() {
        InProcessLockstepHub hub = new InProcessLockstepHub(new int[] {0, 1});
        InProcessLockstepSession left = hub.session(0);
        InProcessLockstepSession right = hub.session(1);
        left.reportChecksum(0, 1L);
        LockstepDesyncException exception =
                assertThrows(LockstepDesyncException.class, () -> right.reportChecksum(0, 2L));
        assertEquals(0, exception.tick());
        assertEquals(LockstepEndReason.DESYNC, hub.endReason());
    }

    @Test
    void duplicateSubmitIsRejected() {
        InProcessLockstepHub hub = new InProcessLockstepHub(new int[] {0, 1});
        InProcessLockstepSession left = hub.session(0);
        left.submitLocal(CommandBatch.empty(0));
        assertThrows(IllegalArgumentException.class, () -> left.submitLocal(CommandBatch.empty(0)));
        assertFalse(left.isTickReady(0));
    }

    @Test
    void timeoutEndsTheSessionWithoutSteppingAnIncompleteTick() {
        LockstepMatch match =
                LockstepMatch.twoPlayers(SyntheticWorldSpec.standard(), SyntheticRules.standard());
        match.submit(0, CommandBatch.empty(0));
        assertFalse(match.session(0).isTickReady(0));
        match.hub().end(LockstepEndReason.TIMED_OUT);
        assertEquals(LockstepEndReason.TIMED_OUT, match.hub().endReason());
        assertFalse(match.session(0).isTickReady(0));
        assertThrows(IllegalStateException.class, () -> match.submit(1, CommandBatch.empty(0)));
        assertEquals(0L, match.simulation(0).view().tick());
    }
}
