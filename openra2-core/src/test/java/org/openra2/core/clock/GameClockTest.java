package org.openra2.core.clock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class GameClockTest {

    @Test
    void defaultRateIsThirtyHertzStartingAtZero() {
        GameClock clock = new GameClock();
        assertEquals(GameClock.DEFAULT_TICKS_PER_SECOND, clock.ticksPerSecond());
        assertEquals(30, clock.ticksPerSecond());
        assertEquals(0L, clock.tick());
        assertEquals(33_333_333L, clock.nanosPerTick());
    }

    @Test
    void advanceIncrementsTickByOne() {
        GameClock clock = new GameClock(15);
        clock.advance();
        clock.advance();
        assertEquals(2L, clock.tick());
        assertEquals(15, clock.ticksPerSecond());
        assertEquals(66_666_666L, clock.nanosPerTick());
    }

    @Test
    void canBeRestoredFromASavedTick() {
        GameClock clock = new GameClock(30, 42L);
        assertEquals(42L, clock.tick());
        clock.advance();
        assertEquals(43L, clock.tick());
    }

    @Test
    void rejectsNonPositiveRateAndNegativeTick() {
        assertThrows(IllegalArgumentException.class, () -> new GameClock(0));
        assertThrows(IllegalArgumentException.class, () -> new GameClock(-1));
        assertThrows(IllegalArgumentException.class, () -> new GameClock(30, -1L));
    }

    @Test
    void advanceRejectsOverflow() {
        GameClock clock = new GameClock(30, Long.MAX_VALUE);
        assertThrows(ArithmeticException.class, clock::advance);
        assertEquals(Long.MAX_VALUE, clock.tick());
    }
}
