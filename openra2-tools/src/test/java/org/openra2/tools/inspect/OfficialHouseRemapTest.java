package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.yr.ini.IniDocument;
import org.openra2.mod.yr.ini.IniSection;

/** 校验官方阵营色查找与 16–31 色阶重映射。 */
final class OfficialHouseRemapTest {

    @Test
    void neutralAndSpecialUseLightGreyEvenIfCountryColorDiffers() {
        IniDocument rules = new IniDocument();
        IniSection colors = new IniSection("Colors");
        colors.put("LightGrey", "0,0,240");
        colors.put("DarkRed", "0,255,200");
        rules.put(colors);
        IniSection neutral = new IniSection("Neutral");
        neutral.put("Color", "DarkRed");
        rules.put(neutral);
        OfficialHouseRemap.Hsv grey = OfficialHouseRemap.houseColor(rules, "Neutral");
        assertEquals(0, grey.hue());
        assertEquals(0, grey.saturation());
        assertEquals(240, grey.value());
        assertEquals(grey, OfficialHouseRemap.houseColor(rules, "Special"));
        assertTrue(OfficialHouseRemap.isNeutralHouse("Neutral"));
        assertTrue(OfficialHouseRemap.isNeutralHouse("special"));
    }

    @Test
    void namedCountryUsesColorsSection() {
        IniDocument rules = new IniDocument();
        IniSection colors = new IniSection("Colors");
        colors.put("LightGrey", "0,0,240");
        colors.put("AlliedBlue", "150,200,220");
        rules.put(colors);
        IniSection americans = new IniSection("Americans");
        americans.put("Color", "AlliedBlue");
        rules.put(americans);
        OfficialHouseRemap.Hsv color = OfficialHouseRemap.houseColor(rules, "Americans");
        assertEquals(150, color.hue());
        assertEquals(200, color.saturation());
        assertEquals(220, color.value());
    }

    @Test
    void remapReplacesIndices16To31AndLeavesTheRest() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[10] = 40;
        greens[10] = 50;
        blues[10] = 60;
        for (int i = 16; i < 32; i++) {
            reds[i] = 200;
            greens[i] = 10;
            blues[i] = 10;
        }
        PalFile source =
                PalFile.ofRgb(AssetId.of(AssetKind.PAL, "unittem.pal"), reds, greens, blues);
        PalFile remapped =
                OfficialHouseRemap.remap(
                        source,
                        OfficialHouseRemap.LIGHT_GREY_FALLBACK,
                        OfficialHouseRemap.paletteId("Neutral"));
        assertEquals("openra2-house:neutral.pal", remapped.id().name());
        assertEquals(40, remapped.red(10));
        assertEquals(50, remapped.green(10));
        assertEquals(60, remapped.blue(10));
        for (int i = 16; i < 32; i++) {
            int r = remapped.red(i);
            int g = remapped.green(i);
            int b = remapped.blue(i);
            int spread = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            assertTrue(spread <= 4, "LightGrey 色阶 " + i + " 应接近灰色，实际 " + r + "," + g + "," + b);
            assertFalse(r > g + 30 && r > b + 30, "不得留下默认红色: " + r + "," + g + "," + b);
        }
        // 最深一档应接近黑色（官方 shade 15 的明度余弦到 0）。
        assertTrue(remapped.red(31) <= 16 && remapped.green(31) <= 16 && remapped.blue(31) <= 16);
    }

    @Test
    void terrainOrAnimPaletteDisablesRemap() {
        IniDocument art = new IniDocument();
        IniSection terrain = new IniSection("TREE01");
        terrain.put("TerrainPalette", "yes");
        art.put(terrain);
        IniSection anim = new IniSection("FIRE01");
        anim.put("AnimPalette", "yes");
        art.put(anim);
        IniSection building = new IniSection("CAHSE01");
        building.put("Remapable", "no");
        art.put(building);
        assertFalse(OfficialHouseRemap.isRemappable(art, "TREE01", "TREE01"));
        assertFalse(OfficialHouseRemap.isRemappable(art, "FIRE01", "FIRE01"));
        // RA2 忽略 Remapable=no，默认建筑仍可重映射。
        assertTrue(OfficialHouseRemap.isRemappable(art, "CAHSE01", "CAHSE01"));
    }
}
