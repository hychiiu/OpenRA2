package org.openra2.mod.yr.ini;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import org.junit.jupiter.api.Test;

final class DamageFireRulesTest {

    @Test
    void thresholdUsesRedForOccupiableAndSkipsRubble() {
        assertTrue(DamageFireRules.isOnFire(100, false, false, 128, 64));
        assertFalse(DamageFireRules.isOnFire(129, false, false, 128, 64));
        assertFalse(DamageFireRules.isOnFire(100, true, false, 128, 64));
        assertFalse(DamageFireRules.isOnFire(100, false, true, 128, 64));
        assertTrue(DamageFireRules.isOnFire(64, false, true, 128, 64));
    }

    @Test
    void fireTypesOffsetsAndLoopFrameMatchRules() throws IOException {
        IniDocument rules =
                IniParser.parse(
                        new StringReader(
                                """
                                [AudioVisual]
                                DamageFireTypes=FIRE01,FIRE02,FIRE04
                                """));
        List<String> types = DamageFireRules.fireTypeNames(rules);
        assertEquals(List.of("FIRE01", "FIRE02", "FIRE04"), types);
        assertEquals("FIRE02", DamageFireRules.fireTypeAt(types, 0, 1));
        assertEquals("FIRE01", DamageFireRules.fireTypeAt(types, 2, 1));
        assertEquals(DamageFireRules.DEFAULT_FIRE_TYPES, DamageFireRules.fireTypeNames(null));

        IniDocument art =
                IniParser.parse(
                        new StringReader(
                                """
                                [BLDG]
                                DamageFireOffset0=10,-20
                                DamageFireOffset1=-5.15
                                [FIRE01]
                                LoopStart=2
                                LoopEnd=6
                                Shadow=yes
                                """));
        List<DamageFireRules.Offset> offsets =
                DamageFireRules.offsets(art.section("BLDG").orElseThrow());
        assertEquals(2, offsets.size());
        assertEquals(new DamageFireRules.Offset(10, -20), offsets.get(0));
        assertEquals(new DamageFireRules.Offset(-5, 15), offsets.get(1));
        assertEquals(4, DamageFireRules.loopFrame(art.section("FIRE01").orElseThrow(), 16));
        assertArrayEquals(new int[] {3, 2}, DamageFireRules.parseFoundation("3x2"));
        assertArrayEquals(new int[] {1, 1}, DamageFireRules.parseFoundation("bad"));
    }
}
