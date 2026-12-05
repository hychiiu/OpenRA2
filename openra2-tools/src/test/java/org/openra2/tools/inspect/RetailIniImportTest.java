package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.StringReader;
import org.junit.jupiter.api.Test;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.core.api.UnitRules;
import org.openra2.mod.yr.ini.ArtEntry;
import org.openra2.mod.yr.ini.CompositeIniSource;
import org.openra2.mod.yr.ini.ImportedIniContent;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniParser;
import org.openra2.mod.yr.ini.IniSection;
import org.openra2.mod.yr.ini.IniValueParser;

final class RetailIniImportTest {

    @Test
    void importsLiveRetailRulesAndTemperateArtNames() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版规则导入校验");
        RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
        ImportedIniContent imported = RetailIniDocuments.load(library);
        IniDocument rules = mergedRules(library);
        IniDocument art = parseEntry(library, "art.ini");

        assertTrue(imported.loadedDocuments().contains("rules.ini"));
        assertTrue(imported.loadedDocuments().contains("rulesmd.ini"));
        assertTrue(imported.loadedDocuments().contains("art.ini"));
        assertFalse(imported.loadedDocuments().contains("RA2MD.INI"));
        assertTrue(
                imported.skippedDocuments().contains("RA2MD.INI")
                        || library.findLooseFile("RA2MD.INI").isEmpty());

        assertUnitMatches(imported, rules, art, "GAPOWR", true);
        assertUnitMatches(imported, rules, art, "GAPILE", true);
        assertUnitMatches(imported, rules, art, "E1", false);

        UnitRules first = imported.rules().unit(imported.rules().unitTypeIds()[0]);
        assertFalse(first.isStructure());
        assertEquals(1, first.footprintWidth());
        assertEquals(1, first.footprintHeight());

        ArtEntry plantArt = imported.art("GAPOWR");
        assertEquals("gtpowr.shp", plantArt.temperateIdleNames().get(0));
        assertEquals("ggpowr.shp", plantArt.temperateIdleNames().get(1));
        assertFalse(plantArt.temperateIdleNames().contains("gapowr.shp"));
        assertEquals("gtpile.shp", imported.art("GAPILE").temperateIdleNames().get(0));
        assertEquals("ggpile.shp", imported.art("GAPILE").temperateIdleNames().get(1));
        assertTrue(library.find("gtpowr.shp").isEmpty());
        assertTrue(library.find("ggpowr.shp").isPresent());
        assertTrue(library.find("ggpile.shp").isPresent());
        assertCameoMatches(imported, art, library, "GAPOWR");
        assertCameoMatches(imported, art, library, "GAPILE");
        assertCameoMatches(imported, art, library, "E1");
    }

    private static void assertUnitMatches(
            ImportedIniContent imported,
            IniDocument rules,
            IniDocument art,
            String logicalId,
            boolean structure) {
        UnitRules unit = imported.rules().unit(logicalId);
        IniSection section = rules.section(logicalId).orElseThrow();
        assertEquals(section.getInt("Cost", 0), unit.cost(), logicalId + " cost");
        int strength = section.getInt("Strength", 1);
        if (strength <= 0) {
            strength = 1;
        }
        assertEquals(strength, unit.maxHealth(), logicalId);
        int power = section.getInt("Power", 0);
        if (power >= 0) {
            assertEquals(power, unit.powerSupplied(), logicalId + " power supplied");
            assertEquals(0, unit.powerConsumed(), logicalId + " power consumed");
        } else {
            assertEquals(0, unit.powerSupplied(), logicalId + " power supplied");
            assertEquals(-power, unit.powerConsumed(), logicalId + " power consumed");
        }
        assertEquals(structure, unit.isStructure(), logicalId + " structure");
        IniSection artSection =
                art.section(section.get("Image").orElse(logicalId))
                        .or(() -> art.section(logicalId))
                        .orElse(null);
        if (artSection != null && artSection.get("Foundation").isPresent()) {
            int[] foundation =
                    IniValueParser.parseFoundation(artSection.get("Foundation").orElseThrow());
            assertEquals(foundation[0], unit.footprintWidth(), logicalId + " width");
            assertEquals(foundation[1], unit.footprintHeight(), logicalId + " height");
        } else if (!structure) {
            assertEquals(1, unit.footprintWidth());
            assertEquals(1, unit.footprintHeight());
        }
    }

    private static IniDocument mergedRules(RetailMixLibrary library) throws IOException {
        IniDocument document = parseEntry(library, "rules.ini");
        if (library.find("rulesmd.ini").isPresent()) {
            document = document.merge(parseEntry(library, "rulesmd.ini"));
        }
        return document;
    }

    private static IniDocument parseEntry(RetailMixLibrary library, String name)
            throws IOException {
        String text = CompositeIniSource.latin1Text(library.require(name).bytes().toByteArray());
        return IniParser.parse(new StringReader(text));
    }

    private static void assertCameoMatches(
            ImportedIniContent imported,
            IniDocument art,
            RetailMixLibrary library,
            String logicalId) {
        ArtEntry entry = imported.art(logicalId);
        IniSection section =
                art.section(entry.image()).or(() -> art.section(logicalId)).orElseThrow();
        String expected = section.get("Cameo").orElse("").strip();
        assertEquals(expected, entry.cameo(), logicalId + " cameo");
        if (!expected.isBlank()) {
            assertEquals(entry.cameoFileName(), fileName(expected));
            assertTrue(library.find(entry.cameoFileName()).isPresent(), logicalId + " cameo file");
        }
        assertEquals(
                section.get("AltCameo").orElse("").strip(), entry.altCameo(), logicalId + " alt");
    }

    private static String fileName(String logical) {
        String folded = logical.toLowerCase(java.util.Locale.ROOT);
        if (folded.endsWith(".shp")) {
            return folded;
        }
        return folded + ".shp";
    }
}
