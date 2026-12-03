package org.openra2.assets.tmp;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class IsoDiamondLayoutTest {

    @Test
    void packsAndUnpacksRa2AndTsDiamonds() {
        assertDiamond(60, 30);
        assertDiamond(48, 24);
        assertEquals(0, IsoDiamondLayout.rowWidth(29, 60, 30));
        assertEquals(60, IsoDiamondLayout.rowWidth(14, 60, 30));
        assertEquals(56, IsoDiamondLayout.rowWidth(15, 60, 30));
        assertEquals(0, IsoDiamondLayout.rowStartX(14, 60, 30));
    }

    @Test
    void rejectsNonIsometricDimensions() {
        assertThrows(IllegalArgumentException.class, () -> IsoDiamondLayout.packedLength(30, 30));
        assertThrows(IllegalArgumentException.class, () -> IsoDiamondLayout.packedLength(59, 30));
    }

    private static void assertDiamond(int width, int height) {
        byte[] rectangle = new byte[width * height];
        byte value = 1;
        for (int row = 0; row < height; row++) {
            int span = IsoDiamondLayout.rowWidth(row, width, height);
            int startX = IsoDiamondLayout.rowStartX(row, width, height);
            for (int x = 0; x < span; x++) {
                rectangle[row * width + startX + x] = value++;
            }
        }
        byte[] packed = IsoDiamondLayout.pack(rectangle, width, height);
        assertEquals((width * height) / 2, packed.length);
        assertArrayEquals(rectangle, IsoDiamondLayout.unpack(packed, width, height));
    }
}
