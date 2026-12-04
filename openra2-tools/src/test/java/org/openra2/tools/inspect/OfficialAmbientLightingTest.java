package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.yr.ini.IniSection;

/** 校验官方 Ambient 加光量化与对象盘跳过区间。 */
final class OfficialAmbientLightingTest {

    @Test
    void quantizeTsIntensityMatchesOfficialSteps() {
        assertEquals(1.0, OfficialAmbientLighting.quantizeTsIntensity(1.0), 1e-12);
        assertEquals(37 / 31.0, OfficialAmbientLighting.quantizeTsIntensity(1.2), 1e-12);
        assertEquals(0.0, OfficialAmbientLighting.quantizeTsIntensity(0.0), 0.0);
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
        OfficialAmbientLighting lighting =
                OfficialAmbientLighting.of(1.0, 0.0, 0.0, 1.0, 1.0, 1.0, 0.2, 0.2);
        PalFile lit =
                lighting.apply(
                        source, AssetId.of(AssetKind.PAL, "lit.pal"), lighting.extraUnitLight(), 0);
        double factor = 37 / 31.0;
        assertEquals(OfficialAmbientLighting.scaleChannel(100, factor), lit.red(10));
        assertEquals(OfficialAmbientLighting.scaleChannel(80, factor), lit.green(10));
        assertEquals(OfficialAmbientLighting.scaleChannel(60, factor), lit.blue(10));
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
        OfficialAmbientLighting flat = OfficialAmbientLighting.of(1, 0, 0, 1, 1, 1, 0.2, 0.2);
        OfficialAmbientLighting graded =
                OfficialAmbientLighting.of(1, 0.05, 0.008, 1, 1, 1, 0.2, 0.2);
        assertFalse(flat.usesLevel());
        assertTrue(graded.usesLevel());
        assertEquals(flat.paletteId("Neutral", 0.2, 0), flat.paletteId("Neutral", 0.2, 7));
        assertTrue(
                !graded.paletteId("Neutral", 0.2, 0)
                        .name()
                        .equals(graded.paletteId("Neutral", 0.2, 7).name()));
    }

    @Test
    void fromSectionsReadsLightingAndExtraLights() {
        IniSection lighting = new IniSection("Lighting");
        lighting.put("Ambient", "1.0");
        lighting.put("Ground", "0.05");
        lighting.put("Level", "0.008");
        IniSection audio = new IniSection("AudioVisual");
        audio.put("ExtraUnitLight", "0.2");
        audio.put("ExtraAircraftLight", "0.25");
        OfficialAmbientLighting parsed =
                OfficialAmbientLighting.fromSections(Optional.of(lighting), Optional.of(audio));
        assertEquals(0.2, parsed.extraUnitLight(), 0.0);
        assertEquals(0.25, parsed.extraAircraftLight(), 0.0);
        assertTrue(parsed.usesLevel());
        OfficialAmbientLighting missing =
                OfficialAmbientLighting.fromSections(Optional.empty(), Optional.empty());
        assertEquals(0.0, missing.extraUnitLight(), 0.0);
        assertEquals(0.0, missing.extraAircraftLight(), 0.0);
        assertFalse(missing.usesLevel());
    }
}
