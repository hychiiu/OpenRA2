package org.openra2.renderer.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 校验等距地图边界与显示网格原始坐标换算。 */
final class IsoGridBoundsTest {

    @Test
    void validatesPositiveSizeAndComputesRawDimensionsAndWorldCoords() {
        IsoGridBounds bounds = new IsoGridBounds(1, 2, 89, 88);
        assertEquals(177, bounds.rawWidth());
        assertEquals(176, bounds.rawHeight());
        assertTrue(bounds.rawInRange(1, 175));
        assertFalse(bounds.rawInRange(0, 175));
        assertFalse(bounds.rawInRange(1, 176));
        assertEquals(0.0f, bounds.worldXFromRect(1.0f, 2.0f));
        assertEquals(0.0f, bounds.worldYFromRect(1.0f, 2.0f));
        assertEquals(23.0f, IsoGridBounds.worldXFromRaw(12, 34));
        assertEquals(11.0f, IsoGridBounds.worldYFromRaw(12, 34));
        assertThrows(IllegalArgumentException.class, () -> new IsoGridBounds(-1, 0, 4, 4));
        assertThrows(IllegalArgumentException.class, () -> new IsoGridBounds(0, 0, 0, 4));
    }
}
