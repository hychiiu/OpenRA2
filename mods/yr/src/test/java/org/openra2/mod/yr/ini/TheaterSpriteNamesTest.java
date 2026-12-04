package org.openra2.mod.yr.ini;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.mod.yr.map.TheaterProfile;

/** 校验 NewTheater 查找顺序按当前剧场字母排列，且不会跨剧院回退。 */
final class TheaterSpriteNamesTest {

    @Test
    void temperateStillPrefersTThenGeneric() {
        List<String> names = TheaterSpriteNames.temperateObjectCandidates("nawall", true, ".tem");
        assertEquals("ntwall.shp", names.get(0));
        assertEquals("ngwall.shp", names.get(1));
        assertFalse(names.contains("nuwall.shp"));
        assertFalse(names.contains("nnwall.shp"));
    }

    @Test
    void urbanPrefersUThenGenericAndDoesNotUseTemperate() {
        List<String> names =
                TheaterSpriteNames.objectCandidates(
                        "CAFNCP", true, TheaterProfile.URBAN.newTheaterChar(), ".urb");
        assertEquals("cufncp.shp", names.get(0));
        assertEquals("cgfncp.shp", names.get(1));
        assertFalse(names.contains("ctfncp.shp"));
        assertFalse(names.contains("cnfncp.shp"));
    }

    @Test
    void newUrbanPrefersNThenGenericAndDoesNotUseTemperateOrUrban() {
        List<String> names =
                TheaterSpriteNames.objectCandidates(
                        "NAWALL", true, TheaterProfile.NEWURBAN.newTheaterChar(), ".ubn");
        assertEquals("nnwall.shp", names.get(0));
        assertEquals("ngwall.shp", names.get(1));
        assertFalse(names.contains("ntwall.shp"));
        assertFalse(names.contains("nuwall.shp"));
    }

    @Test
    void desertAndLunarAndSnowUseOfficialLetters() {
        assertEquals(
                "gdsand.shp",
                TheaterSpriteNames.objectCandidates(
                                "GASAND", true, TheaterProfile.DESERT.newTheaterChar(), ".des")
                        .get(0));
        assertEquals(
                "gllite.shp",
                TheaterSpriteNames.objectCandidates(
                                "GALITE", true, TheaterProfile.LUNAR.newTheaterChar(), ".lun")
                        .get(0));
        assertEquals(
                "nawall.shp",
                TheaterSpriteNames.objectCandidates(
                                "NAWALL", true, TheaterProfile.SNOW.newTheaterChar(), ".sno")
                        .get(0));
        assertEquals('n', TheaterProfile.NEWURBAN.newTheaterChar());
        assertEquals('u', TheaterProfile.URBAN.newTheaterChar());
        assertEquals('t', TheaterProfile.TEMPERATE.newTheaterChar());
        assertEquals('a', TheaterProfile.SNOW.newTheaterChar());
        assertEquals('d', TheaterProfile.DESERT.newTheaterChar());
        assertEquals('l', TheaterProfile.LUNAR.newTheaterChar());
    }

    @Test
    void officialAppliesNewTheaterIgnoresArtNoFlagAndUsesLetter() {
        assertTrue(TheaterSpriteNames.officialAppliesNewTheater("CAGARD01"));
        assertTrue(TheaterSpriteNames.officialAppliesNewTheater("cawash18"));
        assertTrue(TheaterSpriteNames.officialAppliesNewTheater("GAPOWR"));
        assertFalse(TheaterSpriteNames.officialAppliesNewTheater("E1"));
        assertFalse(TheaterSpriteNames.officialAppliesNewTheater("X"));
        assertFalse(TheaterSpriteNames.officialAppliesNewTheater(""));
        // 城市图即使艺术节写 NewTheater=no，查找顺序仍应先 u 再 g，不能先落到雪地 ca*。
        List<String> names =
                TheaterSpriteNames.objectCandidates(
                        "CAGARD01",
                        TheaterSpriteNames.officialAppliesNewTheater("CAGARD01"),
                        TheaterProfile.URBAN.newTheaterChar(),
                        ".urb");
        assertEquals("cugard01.shp", names.get(0));
        assertEquals("cggard01.shp", names.get(1));
        assertTrue(names.contains("cagard01.shp"));
        assertEquals(names.size() - 1, names.lastIndexOf("cagard01.shp"));
    }
}
