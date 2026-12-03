package org.openra2.core.math;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class DeterministicRngTest {

    @Test
    void sameSeedProducesIdenticalSequences() {
        DeterministicRng first = new DeterministicRng(123456789L);
        DeterministicRng second = new DeterministicRng(123456789L);
        for (int i = 0; i < 10_000; i++) {
            assertEquals(first.nextLong(), second.nextLong());
        }
    }

    @Test
    void differentSeedsDiverge() {
        DeterministicRng first = new DeterministicRng(1L);
        DeterministicRng second = new DeterministicRng(2L);
        boolean diverged = false;
        for (int i = 0; i < 16; i++) {
            if (first.nextLong() != second.nextLong()) {
                diverged = true;
                break;
            }
        }
        assertTrue(diverged);
    }

    @Test
    void stateCanBeRestored() {
        DeterministicRng original = new DeterministicRng(99L);
        for (int i = 0; i < 50; i++) {
            original.nextInt();
        }
        DeterministicRng restored = new DeterministicRng(original.state0(), original.state1());
        for (int i = 0; i < 200; i++) {
            assertEquals(original.nextLong(), restored.nextLong());
            assertEquals(original.nextInt(17), restored.nextInt(17));
            assertEquals(original.nextBoolean(), restored.nextBoolean());
            assertEquals(original.nextFixed16(), restored.nextFixed16());
        }
    }

    @Test
    void zeroSeedIsLegalAndNotAFixedPoint() {
        DeterministicRng rng = new DeterministicRng(0L);
        long first = rng.nextLong();
        long second = rng.nextLong();
        assertNotEquals(0L, first);
        assertNotEquals(first, second);
    }

    @Test
    void rejectsAllZeroState() {
        assertThrows(IllegalArgumentException.class, () -> new DeterministicRng(0L, 0L));
    }

    @Test
    void nextIntBoundStaysInRangeAndRejectsNonPositive() {
        DeterministicRng rng = new DeterministicRng(7L);
        for (int i = 0; i < 10_000; i++) {
            int value = rng.nextInt(10);
            assertTrue(value >= 0 && value < 10);
        }
        assertEquals(0, rng.nextInt(1));
        assertThrows(IllegalArgumentException.class, () -> rng.nextInt(0));
        assertThrows(IllegalArgumentException.class, () -> rng.nextInt(-3));
    }

    @Test
    void nextFixed16StaysInHalfOpenUnitInterval() {
        DeterministicRng rng = new DeterministicRng(11L);
        for (int i = 0; i < 1_000; i++) {
            Fixed16 value = rng.nextFixed16();
            assertTrue(value.raw() >= 0 && value.raw() < Fixed16.UNIT);
        }
    }
}
