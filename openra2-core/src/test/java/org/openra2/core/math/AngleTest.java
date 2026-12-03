package org.openra2.core.math;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class AngleTest {

    @Test
    void fromDegreesHitsCardinalDirections() {
        assertEquals(0, Angle.fromDegrees(0).toBrads());
        assertEquals(Angle.FULL_TURN / 4, Angle.fromDegrees(90).toBrads());
        assertEquals(Angle.FULL_TURN / 2, Angle.fromDegrees(180).toBrads());
        assertEquals(0, Angle.fromDegrees(360).toBrads());
        assertEquals(Angle.fromDegrees(270), Angle.fromDegrees(-90));
    }

    @Test
    void additionWrapsAround() {
        assertEquals(Angle.ZERO, Angle.THREE_QUARTERS.add(Angle.QUARTER));
        assertEquals(Angle.QUARTER, Angle.ZERO.subtract(Angle.THREE_QUARTERS));
        assertEquals(Angle.HALF, Angle.ZERO.opposite());
    }

    @Test
    void shortestDeltaPicksTheShortestSignedTurn() {
        assertEquals(Angle.FULL_TURN / 4, Angle.ZERO.shortestDeltaTo(Angle.QUARTER));
        assertEquals(-(Angle.FULL_TURN / 4), Angle.QUARTER.shortestDeltaTo(Angle.ZERO));
        assertEquals(Angle.FULL_TURN / 2, Angle.ZERO.shortestDeltaTo(Angle.HALF));
        assertEquals(1, Angle.fromBrads(0).shortestDeltaTo(Angle.fromBrads(1)));
        assertEquals(-1, Angle.fromBrads(0).shortestDeltaTo(Angle.fromBrads(Angle.FULL_TURN - 1)));
    }

    @Test
    void fromBradsNormalizesNegativeAndOverflowValues() {
        assertEquals(Angle.QUARTER, Angle.fromBrads(Angle.FULL_TURN + Angle.FULL_TURN / 4));
        assertEquals(Angle.THREE_QUARTERS, Angle.fromBrads(-Angle.FULL_TURN / 4));
    }

    @Test
    void addRejectsNull() {
        assertThrows(NullPointerException.class, () -> Angle.ZERO.add(null));
    }
}
