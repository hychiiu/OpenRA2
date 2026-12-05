package org.openra2.renderer.palette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/** 校验 Ambient 加光量化、高度变化标识与对象保留段跳过区间。 */
final class AmbientPaletteLightingTest {

    @Test
    void quantizeIntensityMatchesDiscreteSteps() {
        assertEquals(1.0, AmbientPaletteLighting.quantizeIntensity(1.0), 1e-12);
        assertEquals(37 / 31.0, AmbientPaletteLighting.quantizeIntensity(1.2), 1e-12);
        assertEquals(0.0, AmbientPaletteLighting.quantizeIntensity(0.0), 0.0);
    }

    @Test
    void applyExtraUnitLightBrightensOrdinaryColorsAndSkipsObjectRange() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[10] = 100;
        greens[10] = 80;
        blues[10] = 60;
        reds[240] = 12;
        greens[240] = 34;
        blues[240] = 56;
        reds[254] = 21;
        greens[254] = 43;
        blues[254] = 65;
        PalFile source =
                PalFile.ofRgb(AssetId.of(AssetKind.PAL, "unittem.pal"), reds, greens, blues);
        AmbientPaletteLighting lighting =
                AmbientPaletteLighting.of(1.0, 0.0, 0.0, 1.0, 1.0, 1.0, 0.2, 0.2);
        PalFile lit =
                lighting.apply(
                        source, AssetId.of(AssetKind.PAL, "lit.pal"), lighting.extraUnitLight(), 0);
        double factor = 37 / 31.0;
        assertEquals(AmbientPaletteLighting.scaleChannel(100, factor), lit.red(10));
        assertEquals(AmbientPaletteLighting.scaleChannel(80, factor), lit.green(10));
        assertEquals(AmbientPaletteLighting.scaleChannel(60, factor), lit.blue(10));
        assertEquals(12, lit.red(240));
        assertEquals(34, lit.green(240));
        assertEquals(56, lit.blue(240));
        assertEquals(21, lit.red(254));
        assertEquals(43, lit.green(254));
        assertEquals(65, lit.blue(254));
        assertFalse(lighting.usesLevel());
    }

    @Test
    void usesLevelWhenMapLevelIsNonZeroAndPaletteIdIgnoresZOtherwise() {
        AmbientPaletteLighting flat = AmbientPaletteLighting.of(1, 0, 0, 1, 1, 1, 0.2, 0.2);
        AmbientPaletteLighting graded =
                AmbientPaletteLighting.of(1, 0.05, 0.008, 1, 1, 1, 0.2, 0.2);
        assertFalse(flat.usesLevel());
        assertTrue(graded.usesLevel());
        assertEquals(flat.paletteId("Neutral", 0.2, 0), flat.paletteId("Neutral", 0.2, 7));
        assertNotEquals(
                graded.paletteId("Neutral", 0.2, 0).name(),
                graded.paletteId("Neutral", 0.2, 7).name());
    }
}
