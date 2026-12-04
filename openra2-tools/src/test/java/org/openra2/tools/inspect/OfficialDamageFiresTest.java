package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniSection;

/** 校验损坏火焰的开关、轮转类型和战术坐标投影。 */
final class OfficialDamageFiresTest {

    @Test
    void onFireUsesRedForOccupiedAndYellowOtherwiseAndSkipsRubble() {
        assertFalse(OfficialDamageFires.isOnFire(256, false, false, 128, 64));
        assertTrue(OfficialDamageFires.isOnFire(128, false, false, 128, 64));
        assertTrue(OfficialDamageFires.isOnFire(64, false, false, 128, 64));
        // 可驻守建筑只在红线及以下冒火。
        assertFalse(OfficialDamageFires.isOnFire(100, false, true, 128, 64));
        assertTrue(OfficialDamageFires.isOnFire(64, false, true, 128, 64));
        assertFalse(OfficialDamageFires.isOnFire(0, true, false, 128, 64));
        // health==0 但未走 8 帧废墟路径时，官方仍会点燃火焰（如 CATEXS06）。
        assertTrue(OfficialDamageFires.isOnFire(0, false, true, 128, 64));
        assertFalse(RetailOfficialMapSupport.isOfficialRubble(0, 7));
        assertTrue(RetailOfficialMapSupport.isOfficialRubble(0, 8));
        assertTrue(RetailOfficialMapSupport.isOfficialRubble(0, 16));
        assertFalse(RetailOfficialMapSupport.isOfficialRubble(1, 16));
        assertEquals(4, RetailOfficialMapSupport.structureBodyFrameCount(8));
        // 4 主体 + 4 阴影仍应点燃火焰（CATEXS06）。
        assertFalse(RetailOfficialMapSupport.skipsDamageFires(0, 8));
        assertTrue(RetailOfficialMapSupport.skipsDamageFires(0, 16));
        assertFalse(RetailOfficialMapSupport.skipsDamageFires(1, 16));
    }

    @Test
    void loopFrameUsesMidpointOfOfficialLoopRange() {
        // 未写 LoopEnd 时按主体帧数取区间，中点才是可见火焰（FIRE01 共 30 帧时应为 15）。
        assertEquals(5, OfficialDamageFires.loopFrame(null, 10));
        assertEquals(15, OfficialDamageFires.loopFrame(null, 30));
        IniSection firstOnly = new IniSection("FIRE01");
        firstOnly.put("LoopStart", "0");
        firstOnly.put("LoopEnd", "1");
        assertEquals(0, OfficialDamageFires.loopFrame(firstOnly, 20));
        IniSection fire = new IniSection("FIRE01");
        fire.put("LoopStart", "0");
        fire.put("LoopEnd", "13");
        // 官方 LoopFrameDecider 在 [0, 13) 上随机；中点 6 是确定且可见的一帧。
        assertEquals(6, OfficialDamageFires.loopFrame(fire, 20));
        assertEquals(6, OfficialDamageFires.loopFrame(fire, 7));
        fire.put("LoopStart", "13");
        fire.put("LoopEnd", "0");
        // LoopEnd 非正则退回主体帧数 20；与 LoopStart=13 组成 [13, 20)，中点 16。
        assertEquals(16, OfficialDamageFires.loopFrame(fire, 20));
        assertEquals(0, OfficialDamageFires.loopFrame(fire, 0));
        IniSection missing = new IniSection("FIRE01");
        missing.put("Rate", "450");
        assertEquals(15, OfficialDamageFires.loopFrame(missing, 30));
    }

    @Test
    void fireTypesDefaultAndCycleFromPinnedStart() {
        assertEquals(
                List.of("FIRE01", "FIRE02", "FIRE03"), OfficialDamageFires.fireTypeNames(null));
        IniDocument rules = new IniDocument();
        IniSection audio = new IniSection("AudioVisual");
        audio.put("DamageFireTypes", "FIRE01,FIRE02,FIRE03");
        rules.put(audio);
        List<String> names = OfficialDamageFires.fireTypeNames(rules);
        assertEquals("FIRE01", OfficialDamageFires.fireTypeAt(names, 0, 0));
        assertEquals("FIRE02", OfficialDamageFires.fireTypeAt(names, 0, 1));
        assertEquals("FIRE03", OfficialDamageFires.fireTypeAt(names, 0, 2));
        assertEquals("FIRE01", OfficialDamageFires.fireTypeAt(names, 0, 3));
    }

    @Test
    void offsetsStopAtFirstMissingKeyAndProjectThroughOfficialMatrix() {
        IniSection art = new IniSection("CAHSE01");
        art.put("DamageFireOffset0", "-29,40");
        art.put("DamageFireOffset1", "85,48");
        List<OfficialDamageFires.Offset> offsets = OfficialDamageFires.offsets(art);
        assertEquals(2, offsets.size());
        assertEquals(-29, offsets.get(0).artX());
        assertEquals(40, offsets.get(0).artY());
        // 相对单元格顶点（尚未加 TileWidth/2）。(0,0) 上 -29,40 为 (-29,39)。
        assertArrayEquals(new int[] {-29, 39}, OfficialDamageFires.screenOffset(0, 0, -29, 40));
        assertArrayEquals(new int[] {85, 47}, OfficialDamageFires.screenOffset(0, 0, 85, 48));
        // 整数除法保留单元格项后，部分格子会比“先消原点”偏 1 像素。
        assertArrayEquals(new int[] {-30, 39}, OfficialDamageFires.screenOffset(36, 24, -29, 40));
        assertArrayEquals(new int[] {86, 47}, OfficialDamageFires.screenOffset(10, 20, 85, 48));
        // 本引擎画布已对在单元格顶点，placementOffset 不再额外加 TileWidth/2。
        assertArrayEquals(new int[] {-29, 39}, OfficialDamageFires.placementOffset(0, 0, -29, 40));
        assertArrayEquals(
                new int[] {-30, 39}, OfficialDamageFires.placementOffset(36, 24, -29, 40));
        assertArrayEquals(new int[] {0, 0}, OfficialDamageFires.placementOffset(0, 0, 0, 0));
        assertArrayEquals(new int[] {0, 0}, OfficialDamageFires.screenOffset(0, 0, 0, 0));
    }

    @Test
    void parseFoundationReadsWxH() {
        assertArrayEquals(new int[] {4, 4}, OfficialDamageFires.parseFoundation("4x4"));
        assertArrayEquals(new int[] {4, 2}, OfficialDamageFires.parseFoundation("4,2"));
        assertArrayEquals(new int[] {1, 1}, OfficialDamageFires.parseFoundation(""));
    }
}
