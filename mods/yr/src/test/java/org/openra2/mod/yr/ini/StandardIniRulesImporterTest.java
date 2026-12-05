package org.openra2.mod.yr.ini;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.UnitRules;
import org.openra2.core.math.Fixed16;

final class StandardIniRulesImporterTest {

    @Test
    void importsSyntheticRulesAndArtFromSingleDocument() throws IOException {
        String text =
                """
                [General]
                BuildSpeed=.7
                [InfantryTypes]
                1=SCOUT
                [BuildingTypes]
                1=PLANT
                2=HALL
                [SCOUT]
                Strength=40
                Cost=100
                Speed=4
                Primary=RIFLE
                Armor=none
                [PLANT]
                Strength=400
                Cost=200
                Power=80
                Armor=wood
                [HALL]
                Strength=300
                Cost=150
                Power=-20
                Armor=steel
                [RIFLE]
                Damage=8
                ROF=10
                Range=3
                Speed=0
                [PLANT]
                Foundation=2x2
                NewTheater=yes
                Image=GAPLANT
                Buildup=GAPLANTMK
                ActiveAnim=GAPLANT_A
                Cameo=POWRICON
                [HALL]
                Foundation=3x2
                NewTheater=yes
                Image=GAHALL
                Buildup=GAHALLMK
                ActiveAnim=GAHALL_A
                """;
        ImportedIniContent content =
                new StandardIniRulesImporter().importAll(CompositeIniSource.single(text));
        IniRuleSet rules = content.rules();
        UnitRules scout = rules.unit("SCOUT");
        assertEquals(1, scout.typeId());
        assertFalse(scout.isStructure());
        assertEquals(40, scout.maxHealth());
        assertEquals(100, scout.cost());
        assertEquals(1, scout.footprintWidth());
        assertEquals(Fixed16.fromRatio(4 * 15, 256).raw(), scout.maxSpeed().raw());
        assertTrue(scout.weaponTypeId() != UnitRules.NO_WEAPON);
        assertEquals(8, rules.weapon(scout.weaponTypeId()).damage());
        assertEquals(20, rules.weapon(scout.weaponTypeId()).cooldownTicks());
        assertEquals(3, rules.weapon(scout.weaponTypeId()).range().toInt());

        UnitRules plant = rules.unit("PLANT");
        assertTrue(plant.isStructure());
        assertEquals(200, plant.cost());
        assertEquals(80, plant.powerSupplied());
        assertEquals(0, plant.powerConsumed());
        assertEquals(2, plant.footprintWidth());
        assertEquals(2, plant.footprintHeight());
        assertEquals(0, plant.maxSpeed().raw());
        assertEquals(RuleUnitConversions.productionTicks(200, 700), plant.productionTicks());

        UnitRules hall = rules.unit("HALL");
        assertEquals(3, hall.footprintWidth());
        assertEquals(2, hall.footprintHeight());
        assertEquals(20, hall.powerConsumed());
        assertEquals(0, hall.powerSupplied());

        ArtEntry plantArt = content.art("PLANT");
        assertEquals("GAPLANT", plantArt.image());
        assertTrue(plantArt.newTheater());
        assertEquals("gtplant.shp", plantArt.temperateIdleNames().get(0));
        assertEquals("ggplant.shp", plantArt.temperateIdleNames().get(1));
        assertEquals("gtplantmk.shp", plantArt.temperateBuildupNames().get(0));
        assertEquals("gtplant_a.shp", plantArt.temperateActiveAnimNames().get(0));
        assertFalse(plantArt.temperateIdleNames().contains("gaplant.shp"));
        assertEquals("POWRICON", plantArt.cameo());
        assertEquals("powricon.shp", plantArt.cameoFileName());
        assertEquals("", plantArt.altCameo());
        assertEquals("", content.art("HALL").cameoFileName());
        assertEquals("", content.art("SCOUT").cameoFileName());
    }

    @Test
    void laterRulesDocumentOverridesAndConfigFileIsSkipped() throws IOException {
        LinkedHashMap<String, String> documents = new LinkedHashMap<>();
        documents.put(
                "rules.ini",
                """
                [InfantryTypes]
                1=SCOUT
                [BuildingTypes]
                1=PLANT
                [SCOUT]
                Strength=10
                Cost=50
                Speed=2
                [PLANT]
                Strength=100
                Cost=80
                Power=30
                """);
        documents.put(
                "rulesmd.ini",
                """
                [InfantryTypes]
                1=SCOUT
                [BuildingTypes]
                1=PLANT
                [SCOUT]
                Strength=12
                Cost=50
                Speed=2
                [PLANT]
                Strength=100
                Cost=90
                Power=30
                """);
        documents.put(
                "art.ini",
                """
                [PLANT]
                Foundation=2x2
                NewTheater=yes
                """);
        documents.put("RA2MD.INI", "[Video]\nScreenWidth=800\n");
        ImportedIniContent content =
                new StandardIniRulesImporter().importAll(new CompositeIniSource(documents));
        assertEquals(12, content.rules().unit("SCOUT").maxHealth());
        assertEquals(90, content.rules().unit("PLANT").cost());
        assertEquals(2, content.rules().unit("PLANT").footprintWidth());
        assertTrue(content.loadedDocuments().contains("rules.ini"));
        assertTrue(content.loadedDocuments().contains("rulesmd.ini"));
        assertTrue(content.loadedDocuments().contains("art.ini"));
        assertTrue(content.skippedDocuments().contains("RA2MD.INI"));
    }
}
