package org.openra2.mod.yr.ini;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import org.junit.jupiter.api.Test;

final class IniParserTest {

    @Test
    void parsesSectionsKeysAndComments() throws IOException {
        String text =
                """
                ; leading comment
                [Alpha]
                Cost=100 ; trailing
                Name=Test
                [Beta]
                Power=-10
                Enabled=yes
                """;
        IniDocument document = IniParser.parse(new StringReader(text));
        assertTrue(document.hasSection("alpha"));
        assertEquals("100", document.section("Alpha").orElseThrow().get("cost").orElseThrow());
        assertEquals(100, document.section("Alpha").orElseThrow().getInt("Cost", 0));
        assertEquals(-10, document.section("Beta").orElseThrow().getInt("Power", 0));
        assertTrue(document.section("Beta").orElseThrow().getBoolean("Enabled", false));
        assertFalse(document.hasSection("Missing"));
    }

    @Test
    void laterDocumentOverridesKeys() {
        IniDocument first = document("[Item]\nCost=1\nStrength=10\n");
        IniDocument second = document("[Item]\nCost=2\n[Other]\nCost=3\n");
        IniDocument merged = first.merge(second);
        assertEquals(2, merged.section("Item").orElseThrow().getInt("Cost", 0));
        assertEquals(10, merged.section("Item").orElseThrow().getInt("Strength", 0));
        assertEquals(3, merged.section("Other").orElseThrow().getInt("Cost", 0));
    }

    @Test
    void parseMilliAndFoundation() {
        assertEquals(700, IniValueParser.parseMilli(".7").orElseThrow());
        assertEquals(700, IniValueParser.parseMilli("0.7").orElseThrow());
        assertEquals(1000, IniValueParser.parseMilli("1").orElseThrow());
        assertEquals(60, IniValueParser.parseMilli(".06").orElseThrow());
        int[] foundation = IniValueParser.parseFoundation("3x2");
        assertEquals(3, foundation[0]);
        assertEquals(2, foundation[1]);
    }

    private static IniDocument document(String text) {
        try {
            return IniParser.parse(new StringReader(text));
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
