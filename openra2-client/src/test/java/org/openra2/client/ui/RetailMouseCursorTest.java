package org.openra2.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.openra2.client.app.TacticalInputController.CommandMode;
import org.openra2.client.ui.RetailMouseCursor.Kind;

/** 原版光标帧、热点和上下文选择。 */
final class RetailMouseCursorTest {

    @Test
    void animationAdvancesOnTheRetailRateAndHotspotUsesFrameCenter() {
        assertEquals(31, Kind.MOVE.frameAt(0L, 517));
        assertEquals(32, Kind.MOVE.frameAt(64_000_000L, 517));
        assertEquals(31, Kind.MOVE.frameAt(640_000_000L, 517));
        assertEquals(0, Kind.DEFAULT.frameAt(1_000_000_000L, 517));
        assertEquals(27, Kind.hotspotPixel(12345, 55));
        assertEquals(54, Kind.hotspotPixel(54321, 55));
        assertEquals(0, Kind.hotspotPixel(0, 55));
    }

    @Test
    void selectedUnitsShowMoveAttackOrBlockedInsteadOfTheArrow() {
        assertEquals(
                Kind.MOVE,
                RetailMouseCursor.choose(
                        CommandMode.NORMAL, 0, 0, true, false, false, false, false, true));
        assertEquals(
                Kind.MOVE_BLOCKED,
                RetailMouseCursor.choose(
                        CommandMode.NORMAL, 0, 0, true, false, false, false, false, false));
        assertEquals(
                Kind.ATTACK,
                RetailMouseCursor.choose(
                        CommandMode.NORMAL, 0, 0, true, true, false, false, false, true));
        assertEquals(
                Kind.SELECT,
                RetailMouseCursor.choose(
                        CommandMode.NORMAL, 0, 0, true, false, true, false, false, true));
        assertEquals(
                Kind.SELL,
                RetailMouseCursor.choose(
                        CommandMode.SELL_MODE, 1, 0, false, false, true, false, true, true));
        assertEquals(
                Kind.SCROLL_E,
                RetailMouseCursor.choose(
                        CommandMode.NORMAL, 1, 0, true, false, false, false, false, true));
    }
}
