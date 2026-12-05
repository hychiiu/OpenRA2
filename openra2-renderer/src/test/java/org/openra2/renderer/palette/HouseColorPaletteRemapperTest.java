package org.openra2.renderer.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/** 校验阵营调色盘重映射与 HSV 解析。 */
final class HouseColorPaletteRemapperTest {

    @Test
    void parsesValidHsvAndRejectsInvalidRanges() {
        HouseColorHsv parsed = HouseColorHsv.parse("150, 200, 220").orElseThrow();
        assertEquals(150, parsed.hue());
        assertEquals(200, parsed.saturation());
        assertEquals(220, parsed.value());
        assertTrue(HouseColorHsv.parse("0,0").isEmpty());
        assertTrue(HouseColorHsv.parse("256,0,0").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new HouseColorHsv(-1, 0, 0));
    }

    @Test
    void remapReplacesIndices16To31AndLeavesTheRest() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[10] = 40;
        greens[10] = 50;
        blues[10] = 60;
        for (int i = 16; i < 32; i++) {
            reds[i] = 200;
            greens[i] = 10;
            blues[i] = 10;
        }
        PalFile source =
                PalFile.ofRgb(AssetId.of(AssetKind.PAL, "unittem.pal"), reds, greens, blues);
        PalFile remapped =
                HouseColorPaletteRemapper.remap(
                        source,
                        HouseColorHsv.LIGHT_GREY_FALLBACK,
                        HouseColorPaletteRemapper.paletteId("Neutral"));
        assertEquals("openra2-house:neutral.pal", remapped.id().name());
        assertEquals(40, remapped.red(10));
        assertEquals(50, remapped.green(10));
        assertEquals(60, remapped.blue(10));
        for (int i = 16; i < 32; i++) {
            int r = remapped.red(i);
            int g = remapped.green(i);
            int b = remapped.blue(i);
            int spread = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            assertTrue(spread <= 4, "LightGrey 色阶 " + i + " 应接近灰色，实际 " + r + "," + g + "," + b);
            assertFalse(r > g + 30 && r > b + 30, "不得留下默认红色: " + r + "," + g + "," + b);
        }
        assertTrue(remapped.red(31) <= 16 && remapped.green(31) <= 16 && remapped.blue(31) <= 16);
    }
}
