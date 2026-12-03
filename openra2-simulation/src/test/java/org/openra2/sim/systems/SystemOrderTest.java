package org.openra2.sim.systems;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

final class SystemOrderTest {

    @Test
    void phasesMatchTheEnumDeclarationExactlyOnce() {
        List<SystemPhase> phases = SystemOrder.phases();
        assertEquals(List.of(SystemPhase.values()), phases);
        assertEquals(
                List.of(
                        SystemPhase.APPLY_COMMANDS,
                        SystemPhase.MOVEMENT,
                        SystemPhase.ATTACK,
                        SystemPhase.PROJECTILES,
                        SystemPhase.PRODUCTION,
                        SystemPhase.TRIGGERS,
                        SystemPhase.SETTLEMENT),
                phases);
    }

    @Test
    void phaseListIsUnmodifiable() {
        assertThrows(
                UnsupportedOperationException.class,
                () -> SystemOrder.phases().add(SystemPhase.MOVEMENT));
    }
}
