package org.openra2.mod.yr.map;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.AssetBytes;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniParser;

final class MapLightingSpecTest {

    @Test
    void parsesMapDocumentAndReadsLightingWithDefaultsAndOverrides() throws IOException {
        String mapText =
                """
                [Map]
                Theater=TEMPERATE
                Size=0,0,10,12
                LocalSize=1,1,8,10
                [Lighting]
                Ambient=0.85
                Ground=0.10
                Level=0.05
                Red=1.10
                Green=0.95
                Blue=0.80
                [IsoMapPack5]
                1=AAAA
                """;
        MapDocument document =
                MapDocumentReader.parse(
                        "TestMap",
                        "maps/testmap.mpr",
                        new AssetBytes(mapText.getBytes(StandardCharsets.ISO_8859_1)));
        assertEquals("TestMap", document.logicalName());
        assertEquals(TheaterProfile.TEMPERATE, document.theaterProfile());
        assertEquals(10, document.size().width());
        assertEquals(8, document.localSize().width());

        IniDocument rules =
                IniParser.parse(
                        new StringReader(
                                """
                                [AudioVisual]
                                ExtraUnitLight=0.15
                                ExtraAircraftLight=0.25
                                """));
        MapLightingSpec spec = MapLightingSpec.from(document, rules);
        assertEquals(0.85, spec.ambient(), 1e-9);
        assertEquals(0.10, spec.ground(), 1e-9);
        assertEquals(0.05, spec.level(), 1e-9);
        assertEquals(1.10, spec.red(), 1e-9);
        assertEquals(0.95, spec.green(), 1e-9);
        assertEquals(0.80, spec.blue(), 1e-9);
        assertEquals(0.15, spec.extraUnitLight(), 1e-9);
        assertEquals(0.25, spec.extraAircraftLight(), 1e-9);

        MapLightingSpec defaults = MapLightingSpec.fromSections(Optional.empty(), Optional.empty());
        assertEquals(1.0, defaults.ambient(), 1e-9);
        assertEquals(0.0, defaults.ground(), 1e-9);
        assertEquals(0.0, defaults.level(), 1e-9);
        assertEquals(1.0, defaults.red(), 1e-9);
    }
}
