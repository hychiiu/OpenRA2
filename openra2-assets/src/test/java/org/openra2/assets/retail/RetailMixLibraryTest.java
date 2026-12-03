package org.openra2.assets.retail;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        assertTrue(library.find("artmd.ini").isEmpty());
        assertTrue(library.openedArchiveNames().contains("generic.mix"));
        assertTrue(library.openedArchiveNames().contains("local.mix"));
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
