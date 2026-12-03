package org.openra2.renderer.software;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.openra2.renderer.api.TerrainDraw;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.IsoSceneFrames;
import org.openra2.renderer.scene.SyntheticIsoScenes;

final class SoftwareIsoSceneRendererTest {

    @Test
    void rendersSyntheticMapWithExpectedSizePaletteAndTransparency() {
        IsoSceneFrames.PreparedScene prepared =
                IsoSceneFrames.prepareDefault(
                        SyntheticIsoScenes.DEFAULT_WIDTH, SyntheticIsoScenes.DEFAULT_HEIGHT, 1.0f);
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage image = renderer.render(prepared.request());
            assertEquals(SyntheticIsoScenes.DEFAULT_WIDTH, image.width());
            assertEquals(SyntheticIsoScenes.DEFAULT_HEIGHT, image.height());
            assertEquals("software", renderer.backendName());
            assertEquals(false, renderer.usesGpu());
            assertEquals(SyntheticIsoScenes.DEFAULT_BACKGROUND, image.pixel(0, 0));
            TerrainDraw first = prepared.plan().terrain().get(0);
            int centerX = Math.round(first.screenX()) + 30;
            int centerY = Math.round(first.screenY()) + 14;
            int grass = image.pixel(centerX, centerY);
            assertTrue(
                    grass == SyntheticIsoScenes.LIGHT_GRASS_ARGB
                            || grass == SyntheticIsoScenes.DARK_GRASS_ARGB,
                    "菱形中心应为草地颜色，实际为 " + Integer.toHexString(grass));
            int cornerX = Math.round(first.screenX());
            int cornerY = Math.round(first.screenY());
            assertEquals(
                    SyntheticIsoScenes.DEFAULT_BACKGROUND,
                    image.pixel(cornerX, cornerY),
                    "菱形画布角落应保持透明并露出背景");
            assertTrue(prepared.plan().spriteCount() > 0);
            int spriteX = Math.round(prepared.plan().sprites().get(0).screenX()) + 8;
            int spriteY = Math.round(prepared.plan().sprites().get(0).screenY()) + 8;
            assertEquals(SyntheticIsoScenes.MARKER_ARGB, image.pixel(spriteX, spriteY));
            assertNotEquals(0L, image.checksum());
        }
    }
}
