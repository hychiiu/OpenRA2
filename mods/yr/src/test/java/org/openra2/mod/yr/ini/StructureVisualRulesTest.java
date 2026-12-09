package org.openra2.mod.yr.ini;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class StructureVisualRulesTest {

    @Test
    void healthThresholdsAndRubbleStatesMatchRules() throws IOException {
        IniDocument rules =
                IniParser.parse(
                        new StringReader(
                                """
                                [AudioVisual]
                                ConditionYellow=50%
                                ConditionRed=25%
                                [CIVHUT]
                                CanBeOccupied=yes
                                TechLevel=0
                                """));
        assertEquals(256, StructureVisualRules.parseStructureHealth(new String[] {"A", "B"}));
        assertEquals(
                80, StructureVisualRules.parseStructureHealth(new String[] {"A", "B", "80", "1"}));
        assertEquals(128, StructureVisualRules.conditionThreshold(rules, "ConditionYellow", 100));
        assertEquals(64, StructureVisualRules.conditionThreshold(rules, "ConditionRed", 50));

        assertTrue(StructureVisualRules.isRubbleSprite(0, 8));
        assertFalse(StructureVisualRules.isRubbleSprite(0, 6));
        assertFalse(StructureVisualRules.skipsDamageFires(0, 8));
        assertTrue(StructureVisualRules.skipsDamageFires(0, 16));
        assertEquals(4, StructureVisualRules.structureBodyFrameCount(8));
        assertEquals(7, StructureVisualRules.structureRubbleFrame(16));

        assertFalse(StructureVisualRules.isStructureDamaged(100, 128, 64, true, 0));
        assertTrue(StructureVisualRules.isStructureDamaged(64, 128, 64, true, 0));
        assertTrue(StructureVisualRules.isStructureDamaged(100, 128, 64, false, 0));
        assertEquals(1, StructureVisualRules.structureBodyFrame(4, true));
        assertEquals(0, StructureVisualRules.structureBodyFrame(4, false));
    }

    @Test
    void structureImagesAndAnimZAdjustFollowDamagedAndRubbleRules() throws IOException {
        IniDocument rules =
                IniParser.parse(
                        new StringReader(
                                """
                                [GAPILE]
                                TechLevel=1
                                """));
        IniDocument art =
                IniParser.parse(
                        new StringReader(
                                """
                                [GAPILE]
                                Image=GAPILE
                                ActiveAnim=GAPILE_A
                                ActiveAnimDamaged=GAPILE_AD
                                ActiveAnimZAdjust=-12
                                [GAPILE_AD]
                                ZAdjust=-4
                                """));
        assertEquals(
                List.of("GAPILE", "GAPILE_A"),
                StructureVisualRules.structureImages("GAPILE", rules, art, false, false));
        assertEquals(
                List.of("GAPILE", "GAPILE_AD"),
                StructureVisualRules.structureImages("GAPILE", rules, art, true, false));
        assertEquals(
                List.of("GAPILE"),
                StructureVisualRules.structureImages("GAPILE", rules, art, true, true));
        assertEquals(-12, StructureVisualRules.structureAnimZAdjust(art, "GAPILE", "GAPILE_A"));
        assertEquals(-4, StructureVisualRules.structureAnimZAdjust(art, "GAPILE", "GAPILE_AD"));
    }

    @Test
    void animLoopStopsBeforeDamagedFramesAndHonorsPingPong() throws IOException {
        IniDocument art =
                IniParser.parse(
                        new StringReader(
                                """
                                [GARADR]
                                ActiveAnim=GARADR_A
                                ActiveAnimYSort=0
                                [GARADR_A]
                                LoopStart=0
                                LoopEnd=14
                                PingPong=yes
                                [NAWEAP_A]
                                LoopStart=0
                                LoopEnd=12
                                Shadow=yes
                                """));
        StructureVisualRules.AnimLoop radar =
                StructureVisualRules.animLoop(art.section("GARADR_A").orElseThrow(), 30);
        assertEquals(0, radar.start());
        assertEquals(14, radar.length());
        assertTrue(radar.pingPong());
        StructureVisualRules.AnimLoop door =
                StructureVisualRules.animLoop(art.section("NAWEAP_A").orElseThrow(), 60);
        assertEquals(12, door.length());
        assertFalse(door.pingPong());
        assertEquals(0, StructureVisualRules.structureAnimYSort(art, "GARADR", "GARADR_A"));
    }

    @Test
    void bibShapeIsReadFromTheStructureArtSectionOrItsRulesImageAlias() throws IOException {
        IniDocument rules =
                IniParser.parse(
                        new StringReader(
                                """
                                [YAWEAP]
                                Image=NAWEAP
                                [NAHAND]
                                TechLevel=1
                                """));
        IniDocument art =
                IniParser.parse(
                        new StringReader(
                                """
                                [NAWEAP]
                                Foundation=5x3
                                ActiveAnim=NAWEAP_A
                                BibShape= NAWEAPBB
                                [NAHAND]
                                Foundation=2x2
                                [EMPTYBIB]
                                BibShape=
                                """));
        assertEquals(
                Optional.of("NAWEAPBB"),
                StructureVisualRules.structureBibShape("NAWEAP", rules, art));
        assertEquals(
                Optional.of("NAWEAPBB"),
                StructureVisualRules.structureBibShape("YAWEAP", rules, art));
        assertEquals(
                Optional.empty(), StructureVisualRules.structureBibShape("NAHAND", rules, art));
        assertEquals(
                Optional.empty(), StructureVisualRules.structureBibShape("EMPTYBIB", rules, art));
        assertEquals(
                Optional.empty(), StructureVisualRules.structureBibShape("NAWEAP", rules, null));
        // 地基不是活动动画：不得混入叠加动画列表。
        assertEquals(
                List.of("NAWEAP", "NAWEAP_A"),
                StructureVisualRules.structureImages("NAWEAP", rules, art, false, false));
    }
}
