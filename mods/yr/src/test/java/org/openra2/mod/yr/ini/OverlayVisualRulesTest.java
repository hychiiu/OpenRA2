package org.openra2.mod.yr.ini;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class OverlayVisualRulesTest {

    @Test
    void overlayTypeNamesUsesDenseDeclarationOrderIgnoringKeyGaps() throws IOException {
        IniDocument rules =
                IniParser.parse(
                        new StringReader(
                                """
                                [OverlayTypes]
                                1=GASAND
                                5=LOBRDG01
                                6=
                                7=TIB01
                                [LOBRDG01]
                                Land=Road
                                [VEINHOLE]
                                Tiberium=yes
                                [TREESPAWN]
                                SpawnsTiberium=yes
                                """));
        Map<Integer, String> names = OverlayVisualRules.overlayTypeNames(rules);
        assertEquals("GASAND", names.get(0));
        assertEquals("LOBRDG01", names.get(1));
        assertEquals("TIB01", names.get(2));
        assertTrue(OverlayVisualRules.isRoadLand(rules, "LOBRDG01"));
        assertFalse(OverlayVisualRules.isRoadLand(rules, "GASAND"));
        assertTrue(OverlayVisualRules.isSpawnsTiberium(rules, "TREESPAWN"));
        assertTrue(OverlayVisualRules.isTiberiumOverlay(102, "TIB01", rules));
        assertTrue(OverlayVisualRules.isTiberiumOverlay(27, "GEM01", rules));
        assertTrue(OverlayVisualRules.isTiberiumOverlay(999, "VEINHOLE", rules));
    }

    @Test
    void bridgesAndTiberiumPoolsFollowRules() {
        assertTrue(OverlayVisualRules.isHighBridge("BRIDGE01"));
        assertFalse(OverlayVisualRules.isHighBridge("LOBRDG01"));
        assertFalse(OverlayVisualRules.isHighBridge("BRIDGEL1"));
        assertTrue(OverlayVisualRules.isLowWoodenBridge("LOBRDG01"));
        assertEquals(2, OverlayVisualRules.highBridgeFrame(0, 2, 0));
        assertEquals(11, OverlayVisualRules.highBridgeFrame(9, 2, 0));
        assertEquals(5, OverlayVisualRules.highBridgeFrame(5, 2, 0));

        assertEquals("TIB01", OverlayVisualRules.tiberiumPoolImage(102, "TIB01", null, 0, 1, 0));
        assertEquals("TIB14", OverlayVisualRules.tiberiumPoolImage(102, "TIB01", null, 1, 1, 1));
        assertEquals("TIB03", OverlayVisualRules.tiberiumStoredImage(104, "TIB03", null));
        assertEquals("GEM02", OverlayVisualRules.tiberiumStoredImage(28, "GEM02", null));
    }
}
