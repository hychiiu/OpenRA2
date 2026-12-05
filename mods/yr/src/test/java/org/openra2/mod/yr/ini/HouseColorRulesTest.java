package org.openra2.mod.yr.ini;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import org.junit.jupiter.api.Test;

final class HouseColorRulesTest {

    @Test
    void parsesValidHsvAndRejectsOutOfRangeValues() {
        assertEquals(
                new HouseColorRules.HsvColor(168, 224, 240),
                HouseColorRules.parseHsv("168, 224, 240").orElseThrow());
        assertTrue(HouseColorRules.parseHsv("256,0,0").isEmpty());
        assertTrue(HouseColorRules.parseHsv("10,-1,0").isEmpty());
        assertTrue(HouseColorRules.parseHsv("10,20").isEmpty());
        assertTrue(HouseColorRules.parseHsv("not-a-number").isEmpty());
    }

    @Test
    void neutralAndSpecialIgnoreCountryColorAndUseLightGrey() throws IOException {
        IniDocument rules =
                IniParser.parse(
                        new StringReader(
                                """
                                [Colors]
                                Crimson=0,255,220
                                LightGrey=0,0,210
                                [Americans]
                                Color=Crimson
                                [Neutral]
                                Color=Crimson
                                [Special]
                                Color=Crimson
                                """));
        assertEquals(
                new HouseColorRules.HsvColor(0, 255, 220),
                HouseColorRules.houseColor(rules, "Americans"));
        assertEquals(
                new HouseColorRules.HsvColor(0, 0, 210),
                HouseColorRules.houseColor(rules, "Neutral"));
        assertEquals(
                new HouseColorRules.HsvColor(0, 0, 210),
                HouseColorRules.houseColor(rules, "Special"));
        assertEquals(
                HouseColorRules.LIGHT_GREY_FALLBACK, HouseColorRules.houseColor(null, "Neutral"));
    }

    @Test
    void isRemappableDisablesWhenTerrainOrAnimPaletteEnabled() throws IOException {
        IniDocument art =
                IniParser.parse(
                        new StringReader(
                                """
                                [TANK]
                                Voxel=yes
                                [TERRAIN_PROP]
                                TerrainPalette=yes
                                [ANIM_PROP]
                                AnimPalette=yes
                                """));
        assertTrue(HouseColorRules.isRemappable(art, "TANK", "TANK"));
        assertFalse(HouseColorRules.isRemappable(art, "TERRAIN_PROP", "TERRAIN_PROP"));
        assertFalse(HouseColorRules.isRemappable(art, "ANIM_PROP", "ANIM_PROP"));
        assertTrue(HouseColorRules.isRemappable(null, "UNKNOWN", "UNKNOWN"));
    }
}
