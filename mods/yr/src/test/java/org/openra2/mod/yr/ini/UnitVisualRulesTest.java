package org.openra2.mod.yr.ini;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class UnitVisualRulesTest {

    @Test
    void resolvesUnitImageVoxelFlagAndShadowIndex() throws IOException {
        IniDocument rules =
                IniParser.parse(
                        new StringReader(
                                """
                                [BUS]
                                Image=SCHOOLBUS
                                """));
        IniDocument art =
                IniParser.parse(
                        new StringReader(
                                """
                                [SCHOOLBUS]
                                Image=SBUS
                                [SBUS]
                                Voxel=yes
                                ShadowIndex=2
                                """));
        String image = UnitVisualRules.unitImageName("BUS", rules, art);
        assertEquals("SBUS", image);
        assertTrue(UnitVisualRules.unitIsVoxel("BUS", image, art));
        assertEquals(2, UnitVisualRules.voxelShadowSection(art, "BUS", image));
        assertFalse(UnitVisualRules.unitIsVoxel("INF", "E1", art));
        assertEquals(0, UnitVisualRules.voxelShadowSection(art, "INF", "E1"));
    }

    @Test
    void parsesDirectionOnBridgeAndShpVehicleFrames() throws IOException {
        String[] fields = {"Neutral", "CAR", "256", "20", "30", "64", "Guard", "0", "0", "1", "1"};
        assertEquals(64, UnitVisualRules.parseUnitDirection(fields));
        assertTrue(UnitVisualRules.unitOnBridge(fields));
        assertFalse(UnitVisualRules.unitOnBridge(new String[] {"Neutral", "CAR"}));

        IniDocument art =
                IniParser.parse(
                        new StringReader(
                                """
                                [TRUCK]
                                Facings=8
                                StartStandFrame=0
                                StandingFrames=1
                                [HARV]
                                Facings=32
                                StartStandFrame=10
                                StandingFrames=2
                                """));
        assertEquals(
                3,
                UnitVisualRules.shpVehicleFrame(
                        Optional.of(art.section("TRUCK").orElseThrow()), 64, 16));
        assertEquals(
                10 + (13 * 2),
                UnitVisualRules.shpVehicleFrame(
                        Optional.of(art.section("HARV").orElseThrow()), 64, 100));
    }
}
