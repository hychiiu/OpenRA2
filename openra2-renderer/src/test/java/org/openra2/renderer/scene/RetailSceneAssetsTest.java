package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.Palette;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;

final class RetailSceneAssetsTest {

    @Test
    void loadsOriginalTilesSpritesAndRendersThemWithRetailPalettes() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版渲染校验");
        RetailSceneAssets.Bundle bundle = RetailSceneAssets.load(RetailPaths.require());
        assertTrue(containsEntry(bundle, "cache.mix", "unittem.pal"));
        assertTrue(containsEntry(bundle, "cache.mix", "isotem.pal"));
        assertTrue(containsEntry(bundle, "isotemp.mix", "clear01.tem"));
        assertTrue(containsEntry(bundle, "isotemp.mix", "green01.tem"));
        assertTrue(containsEntry(bundle, "isotemp.mix", "ruff01.tem"));
        assertTrue(containsEntry(bundle, "conquer.mix", "gi.shp"));
        assertTrue(containsEntry(bundle, "generic.mix", "ggpowr.shp"));
        assertTrue(containsEntry(bundle, "generic.mix", "ggpile.shp"));
        assertTrue(bundle.powerPlant().completedIdle());
        assertTrue(bundle.barracks().completedIdle());
        assertEquals("ggpowr.shp", bundle.powerPlant().entryName());
        assertEquals("ggpile.shp", bundle.barracks().entryName());
        assertTrue(bundle.powerPlant().overlay() != null);
        assertTrue(bundle.barracks().overlay() != null);
        assertFalse(containsEntry(bundle, "snow.mix", "gapowr.shp"));
        assertFalse(containsEntry(bundle, "snow.mix", "gapile.shp"));

        TmpFile tileset = bundle.assets().tileset(RetailSceneAssets.TILESET_ID);
        assertEquals(60, tileset.tileWidth());
        assertEquals(30, tileset.tileHeight());
        assertEquals(3, tileset.tilesX());
        Palette terrainPalette = bundle.assets().palette(RetailSceneAssets.TERRAIN_PALETTE_ID);
        Palette unitPalette = bundle.assets().palette(RetailSceneAssets.UNIT_PALETTE_ID);
        ShpSprite gi = bundle.assets().sprite(RetailSceneAssets.GI_SPRITE_ID);
        ShpSprite plant = bundle.assets().sprite(RetailSceneAssets.POWER_PLANT_SPRITE_ID);
        assertTrue(bundle.powerPlantFrame() >= 0 && bundle.powerPlantFrame() < plant.frameCount());
        assertTrue(bundle.barracksFrame() >= 0);
        assertTrue(hasOpaqueSprite(gi, 0));
        assertTrue(hasOpaqueSprite(plant, bundle.powerPlantFrame()));

        IsoSceneBinding binding = bundle.binding();
        assertEquals(
                RetailSceneAssets.GI_SPRITE_ID,
                binding.choiceFor(RetailSceneAssets.SOLDIER_TYPE_ID).sprite());
        assertEquals(
                RetailSceneAssets.POWER_PLANT_SPRITE_ID,
                binding.choiceFor(RetailSceneAssets.POWER_PLANT_TYPE_ID).sprite());
        assertEquals(
                RetailSceneAssets.BARRACKS_SPRITE_ID,
                binding.choiceFor(RetailSceneAssets.BARRACKS_TYPE_ID).sprite());
        assertTrue(binding.singleSpriteBuildings());
        assertEquals(RetailSceneAssets.BLOCKED_COLUMN, binding.tileColumn(2));

        IsoScene scene =
                IsoScene.builder()
                        .addCell(
                                new CellPlacement(
                                        1,
                                        1,
                                        RetailSceneAssets.TILESET_ID,
                                        RetailSceneAssets.CLEAR_COLUMN,
                                        0,
                                        0,
                                        RetailSceneAssets.TERRAIN_PALETTE_ID))
                        .addCell(
                                new CellPlacement(
                                        2,
                                        1,
                                        RetailSceneAssets.TILESET_ID,
                                        RetailSceneAssets.GREEN_COLUMN,
                                        0,
                                        0,
                                        RetailSceneAssets.TERRAIN_PALETTE_ID))
                        .addCell(
                                new CellPlacement(
                                        3,
                                        1,
                                        RetailSceneAssets.TILESET_ID,
                                        RetailSceneAssets.BLOCKED_COLUMN,
                                        0,
                                        0,
                                        RetailSceneAssets.TERRAIN_PALETTE_ID))
                        .addSprite(
                                new SpritePlacement(
                                        1.0f,
                                        1.0f,
                                        RetailSceneAssets.GI_SPRITE_ID,
                                        0,
                                        1,
                                        RetailSceneAssets.UNIT_PALETTE_ID))
                        .addSprite(
                                new SpritePlacement(
                                        2.5f,
                                        1.5f,
                                        RetailSceneAssets.POWER_PLANT_SPRITE_ID,
                                        bundle.powerPlantFrame(),
                                        1,
                                        RetailSceneAssets.UNIT_PALETTE_ID))
                        .build();
        int width = 640;
        int height = 480;
        Camera camera = SyntheticIsoScenes.camera(width, height, 1.0f);
        DrawPlan plan = IsoSceneBuilder.buildCentered(camera, scene, bundle.assets());
        IsoRenderRequest request =
                new IsoRenderRequest(
                        plan,
                        bundle.assets(),
                        width,
                        height,
                        SyntheticIsoScenes.DEFAULT_BACKGROUND,
                        1.0f);
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage image = renderer.render(request);
            assertEquals(width, image.width());
            assertEquals(height, image.height());
            assertNotEquals(0L, image.checksum());
            assertFalse(isUniform(image, SyntheticIsoScenes.DEFAULT_BACKGROUND));
            TmpTile clear =
                    tileset.tileAt(RetailSceneAssets.CLEAR_COLUMN, 0)
                            .orElseThrow(() -> new AssertionError("缺少清地图块"));
            assertTrue(
                    imageContainsPaletteColors(image, terrainPalette, clearPixels(clear)),
                    "画面中应出现 isotem.pal 根据 clear01.tem 算出的颜色");
            TmpTile rough =
                    tileset.tileAt(RetailSceneAssets.BLOCKED_COLUMN, 0)
                            .orElseThrow(() -> new AssertionError("缺少崎岖图块"));
            assertTrue(
                    imageContainsPaletteColors(image, terrainPalette, clearPixels(rough)),
                    "画面中应出现 isotem.pal 根据 ruff01.tem 算出的颜色");
            assertTrue(
                    imageContainsPaletteColors(image, unitPalette, spritePixels(gi, 0)),
                    "画面中应出现 unittem.pal 根据 gi.shp 算出的颜色");
            assertTrue(
                    imageContainsPaletteColors(
                            image, unitPalette, spritePixels(plant, bundle.powerPlantFrame())),
                    "画面中应出现 unittem.pal 根据 ggpowr.shp 完成态算出的颜色");
            assertFalse(isOnlySyntheticDemoColors(image), "原版预览不得只由合成绿格子或红色标记组成");
        }
    }

    private static boolean containsEntry(
            RetailSceneAssets.Bundle bundle, String archive, String name) {
        for (RetailMixLibrary.LocatedEntry entry : bundle.entries()) {
            if (archive.equals(entry.archiveName()) && name.equals(entry.entryName())) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasOpaqueSprite(ShpSprite sprite, int frame) {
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

    private static int[] clearPixels(TmpTile tile) {
        int[] colors = new int[tile.width() * tile.height()];
        int count = 0;
        for (int y = 0; y < tile.height(); y++) {
            for (int x = 0; x < tile.width(); x++) {
                int index = tile.colorIndex(x, y);
                if (index != 0) {
                    colors[count++] = index;
                }
            }
        }
        return trim(colors, count);
    }

    private static int[] spritePixels(ShpSprite sprite, int frame) {
        int width = sprite.width(frame);
        int height = sprite.height(frame);
        int[] colors = new int[width * height];
        int count = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = sprite.colorIndex(frame, x, y);
                if (index != 0) {
                    colors[count++] = index;
                }
            }
        }
        return trim(colors, count);
    }

    private static int[] trim(int[] values, int count) {
        int[] result = new int[count];
        System.arraycopy(values, 0, result, 0, count);
        return result;
    }

    private static boolean imageContainsPaletteColors(
            ArgbImage image, Palette palette, int[] indices) {
        Set<Integer> expected = new HashSet<>();
        for (int i = 0; i < indices.length; i++) {
            int index = indices[i];
            int argb =
                    0xFF000000
                            | (palette.red(index) << 16)
                            | (palette.green(index) << 8)
                            | palette.blue(index);
            expected.add(argb);
        }
        if (expected.isEmpty()) {
            return false;
        }
        for (int y = 0; y < image.height(); y++) {
            for (int x = 0; x < image.width(); x++) {
                if (expected.contains(image.pixel(x, y))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isUniform(ArgbImage image, int argb) {
        for (int y = 0; y < image.height(); y++) {
            for (int x = 0; x < image.width(); x++) {
                if (image.pixel(x, y) != argb) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isOnlySyntheticDemoColors(ArgbImage image) {
        int background = SyntheticIsoScenes.DEFAULT_BACKGROUND;
        int light = SyntheticIsoScenes.LIGHT_GRASS_ARGB;
        int dark = SyntheticIsoScenes.DARK_GRASS_ARGB;
        int marker = SyntheticIsoScenes.MARKER_ARGB;
        for (int y = 0; y < image.height(); y++) {
            for (int x = 0; x < image.width(); x++) {
                int pixel = image.pixel(x, y);
                if (pixel != background && pixel != light && pixel != dark && pixel != marker) {
                    return false;
                }
            }
        }
        return true;
    }
}
