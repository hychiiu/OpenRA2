package org.openra2.assets.retail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class RetailMixLibraryTest {

    @Test
    void loadsTemperateTilesPalettesAndSpritesFromOriginalMixes() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版 MIX 校验");
        RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
        RetailMixLibrary.LocatedEntry unitPal = library.require("unittem.pal");
        assertEquals("cache.mix", unitPal.archiveName());
        assertEquals(768, unitPal.size());
        PalFile palette = PalFile.parse(AssetId.of(AssetKind.PAL, "unittem.pal"), unitPal.bytes());
        assertTrue(palette.sixBitSource());

        RetailMixLibrary.LocatedEntry terrainPal = library.require("isotem.pal");
        assertEquals("cache.mix", terrainPal.archiveName());
        PalFile terrain =
                PalFile.parse(AssetId.of(AssetKind.PAL, "isotem.pal"), terrainPal.bytes());
        assertTrue(terrain.sixBitSource());

        RetailMixLibrary.LocatedEntry clear = library.require("clear01.tem");
        assertEquals("isotemp.mix", clear.archiveName());
        TmpFile tiles = TmpFile.parse(AssetId.of(AssetKind.TMP, "clear01.tem"), clear.bytes());
        assertEquals(60, tiles.tileWidth());
        assertEquals(30, tiles.tileHeight());
        assertTrue(tiles.tileAt(0, 0).isPresent());
        assertTrue(hasOpaqueTile(tiles));

        RetailMixLibrary.LocatedEntry gi = library.require("gi.shp");
        assertEquals("conquer.mix", gi.archiveName());
        ShpFile soldier = ShpFile.parse(AssetId.of(AssetKind.SHP, "gi.shp"), gi.bytes());
        assertEquals(78, soldier.canvasWidth());
        assertEquals(66, soldier.canvasHeight());
        assertTrue(soldier.frameCount() > 1);
        assertTrue(hasOpaqueSprite(soldier, 0));

        RetailMixLibrary.LocatedEntry plant = library.require("gtpowrmk.shp");
        assertEquals("isotemp.mix", plant.archiveName());
        ShpFile buildup = ShpFile.parse(AssetId.of(AssetKind.SHP, "gtpowrmk.shp"), plant.bytes());
        assertTrue(buildup.frameCount() > 1);
        assertTrue(
                hasOpaqueSprite(buildup, buildup.frameCount() - 1) || hasOpaqueSprite(buildup, 0));
        assertTrue(library.require("gtpilemk.shp").archiveName().equals("isotemp.mix"));

        RetailMixLibrary.LocatedEntry idlePlant = library.require("ggpowr.shp");
        assertEquals("generic.mix", idlePlant.archiveName());
        ShpFile idle = ShpFile.parse(AssetId.of(AssetKind.SHP, "ggpowr.shp"), idlePlant.bytes());
        assertEquals(142, idle.canvasWidth());
        assertEquals(110, idle.canvasHeight());
        assertEquals(6, idle.frameCount());
        assertTrue(hasOpaqueSprite(idle, 0));
        assertTrue(opaqueCount(idle, 0) > opaqueCount(buildup, buildup.frameCount() - 1));
        assertEquals("generic.mix", library.require("ggpile.shp").archiveName());
        assertTrue(library.find("gtpowr.shp").isEmpty());
        assertTrue(library.find("gtpile.shp").isEmpty());
        assertEquals("local.mix", library.require("rules.ini").archiveName());
        assertEquals("local.mix", library.require("art.ini").archiveName());
        assertEquals("expandmd01.mix", library.require("rulesmd.ini").archiveName());
        assertEquals("localmd.mix", library.require("artmd.ini").archiveName());
        assertTrue(library.openedArchiveNames().contains("generic.mix"));

        assertTrue(library.openedArchiveNames().contains("local.mix"));
        assertTrue(library.openedArchiveNames().contains("temperat.mix"));
        RetailMixLibrary.LocatedEntry tree = library.require("tree21.tem");
        assertEquals("temperat.mix", tree.archiveName());
        ShpFile treeSprite = ShpFile.parse(AssetId.of(AssetKind.SHP, "tree21.tem"), tree.bytes());
        assertEquals(2, treeSprite.frameCount());
        assertTrue(hasOpaqueSprite(treeSprite, 0));
    }

    @Test
    void loadsAlliedSidebarChromeCameosAndFontsFromOriginalMixes() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版界面 MIX 校验");
        RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
        assertTrue(library.openedArchiveNames().contains("sidec01.mix"));
        assertFalse(library.openedArchiveNames().contains("sidec02.mix"));
        assertTrue(library.openedArchiveNames().contains("language.mix/cameo.mix"));

        RetailMixLibrary.LocatedEntry palette = library.require("sidebar.pal");
        assertEquals("sidec01.mix", palette.archiveName());
        PalFile.parse(AssetId.of(AssetKind.PAL, "sidebar.pal"), palette.bytes());
        assertEquals(768, palette.size());

        RetailMixLibrary.LocatedEntry cameoPal = library.require("cameo.pal");
        assertEquals("cache.mix", cameoPal.archiveName());
        PalFile.parse(AssetId.of(AssetKind.PAL, "cameo.pal"), cameoPal.bytes());

        RetailMixLibrary.LocatedEntry side1 = library.require("side1.shp");
        assertEquals("sidec01.mix", side1.archiveName());
        ShpFile chrome = ShpFile.parse(AssetId.of(AssetKind.SHP, "side1.shp"), side1.bytes());
        assertEquals(168, chrome.canvasWidth());
        assertTrue(hasOpaqueSprite(chrome, 0));
        assertEquals(
                168,
                ShpFile.parse(
                                AssetId.of(AssetKind.SHP, "credits.shp"),
                                library.require("credits.shp").bytes())
                        .canvasWidth());
        assertEquals(
                168,
                ShpFile.parse(
                                AssetId.of(AssetKind.SHP, "radar.shp"),
                                library.require("radar.shp").bytes())
                        .canvasWidth());

        RetailMixLibrary.LocatedEntry cameo = library.require("powricon.shp");
        assertEquals("language.mix/cameo.mix", cameo.archiveName());
        ShpFile icon = ShpFile.parse(AssetId.of(AssetKind.SHP, "powricon.shp"), cameo.bytes());
        assertEquals(60, icon.canvasWidth());
        assertEquals(48, icon.canvasHeight());
        assertTrue(hasOpaqueSprite(icon, 0));
        assertEquals("language.mix/cameo.mix", library.require("brrkicon.shp").archiveName());
        assertEquals("language.mix/cameo.mix", library.require("giicon.shp").archiveName());
        assertTrue(library.find("12metfnt.fnt").isPresent());
        assertTrue(library.find("grad6fnt.fnt").isPresent());
        // 温带验收不得误开苏联侧栏或雪地调色盘条目作为默认界面。
        assertTrue(library.find("unittem.pal").isPresent());
    }

    @Test
    void loadsUrbanSnowAndExpansionTheaterIniPalettesAndTilesFromRa2AndRa2md() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版 MIX 校验");
        RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
        assertTrue(library.openedArchiveNames().contains("isourb.mix"));
        assertTrue(library.openedArchiveNames().contains("isosnow.mix"));
        assertTrue(library.openedArchiveNames().contains("isoubn.mix"));
        assertTrue(library.openedArchiveNames().contains("isodes.mix"));
        assertTrue(library.openedArchiveNames().contains("isolun.mix"));
        assertTrue(library.openedArchiveNames().contains("localmd.mix"));
        assertTrue(library.openedArchiveNames().contains("cachemd.mix"));
        // 扩展包里的 rulesmd.ini 必须仍优先于 localmd.mix 中未打补丁的副本。
        assertEquals("expandmd01.mix", library.require("rulesmd.ini").archiveName());
        assertEquals("localmd.mix", library.require("urbannmd.ini").archiveName());
        assertEquals("localmd.mix", library.require("urbanmd.ini").archiveName());
        assertEquals("localmd.mix", library.require("desertmd.ini").archiveName());
        assertEquals("localmd.mix", library.require("lunarmd.ini").archiveName());
        assertEquals("localmd.mix", library.require("snowmd.ini").archiveName());
        assertEquals("local.mix", library.require("urban.ini").archiveName());
        assertEquals("isourb.mix", library.require("clear01.urb").archiveName());
        assertEquals("isosnow.mix", library.require("clear01.sno").archiveName());
        assertEquals("isoubn.mix", library.require("clear01.ubn").archiveName());
        assertEquals("isodes.mix", library.require("clear01.des").archiveName());
        assertEquals("isolun.mix", library.require("clear01.lun").archiveName());
        assertEquals("cachemd.mix", library.require("isoubn.pal").archiveName());
        assertEquals("cachemd.mix", library.require("isodes.pal").archiveName());
        assertEquals("cachemd.mix", library.require("isolun.pal").archiveName());
        assertEquals("cache.mix", library.require("isourb.pal").archiveName());
        PalFile urbanIso =
                PalFile.parse(
                        AssetId.of(AssetKind.PAL, "isoubn.pal"),
                        library.require("isoubn.pal").bytes());
        assertTrue(urbanIso.sixBitSource());
        TmpFile urban =
                TmpFile.parse(
                        AssetId.of(AssetKind.TMP, "clear01.ubn"),
                        library.require("clear01.ubn").bytes());
        assertEquals(60, urban.tileWidth());
        assertEquals(30, urban.tileHeight());
        assertTrue(urban.tileAt(0, 0).isPresent());
        assertTrue(hasOpaqueTile(urban));
    }

    @Test
    void opensExpansionObjectMixesAndResolvesGenericTheaterPyramids() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版 MIX 校验");
        RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
        assertTrue(library.openedArchiveNames().contains("isogen.mix"));
        assertTrue(library.openedArchiveNames().contains("isogenmd.mix"));
        assertTrue(library.openedArchiveNames().contains("conqmd.mix"));
        assertTrue(library.openedArchiveNames().contains("genermd.mix"));
        RetailMixLibrary.LocatedEntry pyramid = library.require("cgegyp01.shp");
        assertEquals("isogenmd.mix", pyramid.archiveName());
        ShpFile sprite = ShpFile.parse(AssetId.of(AssetKind.SHP, "cgegyp01.shp"), pyramid.bytes());
        assertEquals(8, sprite.frameCount());
        assertEquals(540, sprite.canvasWidth());
        assertEquals(256, sprite.canvasHeight());
        assertTrue(hasOpaqueSprite(sprite, 0));
        RetailMixLibrary.LocatedEntry second = library.require("cgegyp04.shp");
        assertEquals("isogenmd.mix", second.archiveName());
        ShpFile great = ShpFile.parse(AssetId.of(AssetKind.SHP, "cgegyp04.shp"), second.bytes());
        assertEquals(370, great.canvasWidth());
        assertEquals(438, great.canvasHeight());
    }

    private static int opaqueCount(ShpFile sprite, int frame) {

        int width = sprite.width(frame);
        int height = sprite.height(frame);
        int count = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (sprite.colorIndex(frame, x, y) != 0) {
                    count++;
                }
            }
        }
        return count;
    }

    private static boolean hasOpaqueTile(TmpFile tiles) {
        return tiles.tileAt(0, 0)
                .map(
                        tile -> {
                            for (int y = 0; y < tile.height(); y++) {
                                for (int x = 0; x < tile.width(); x++) {
                                    if (tile.colorIndex(x, y) != 0) {
                                        return true;
                                    }
                                }
                            }
                            return false;
                        })
                .orElse(false);
    }

    private static boolean hasOpaqueSprite(ShpFile sprite, int frame) {
        int width = sprite.width(frame);
        int height = sprite.height(frame);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (sprite.colorIndex(frame, x, y) != 0) {
                    return true;
                }
            }
        }
        return false;
    }
}
