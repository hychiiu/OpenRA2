package org.openra2.renderer.software;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;
import org.openra2.renderer.palette.ShadowPalette;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoSceneFrames;
import org.openra2.renderer.scene.MemorySceneAssets;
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

    @Test
    void shadowPaletteDarkensDestinationByHalf() {
        AssetId spriteId = AssetId.of(AssetKind.SHP, "shadow-mask.shp");
        byte[] frame = new byte[16];
        for (int i = 0; i < frame.length; i++) {
            frame[i] = 1;
        }
        ShpFile sprite = ShpFile.ofFrames(spriteId, 4, 4, List.of(frame));
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = 255;
        PalFile shadowPal = PalFile.ofRgb(ShadowPalette.ID, reds, greens, blues);
        AssetId solidId = AssetId.of(AssetKind.PAL, "solid.pal");
        PalFile solidPal = PalFile.ofRgb(solidId, reds, greens, blues);
        MemorySceneAssets assets =
                new MemorySceneAssets.Builder()
                        .addPalette(shadowPal)
                        .addPalette(solidPal)
                        .addSprite(sprite)
                        .build();
        int background = 0xFF80C040;
        DrawPlan shadowPlan =
                DrawPlan.builder()
                        .addSprite(
                                new SpriteDraw(
                                        spriteId,
                                        0,
                                        2.0f,
                                        2.0f,
                                        0,
                                        ShadowPalette.ID,
                                        SpriteDraw.NO_FACTION_COLOR))
                        .build();
        DrawPlan solidPlan =
                DrawPlan.builder()
                        .addSprite(
                                new SpriteDraw(
                                        spriteId,
                                        0,
                                        2.0f,
                                        2.0f,
                                        0,
                                        solidId,
                                        SpriteDraw.NO_FACTION_COLOR))
                        .build();
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage darkened =
                    renderer.render(
                            new IsoRenderRequest(shadowPlan, assets, 8, 8, background, 1.0f));
            assertEquals(background, darkened.pixel(0, 0), "遮罩外应保持背景");
            int expected = 0xFF000000 | (0x80 / 2) << 16 | (0xC0 / 2) << 8 | (0x40 / 2);
            assertEquals(expected, darkened.pixel(2, 2), "阴影应把目标 RGB 整除 2");
            assertEquals(expected, darkened.pixel(5, 5));
            ArgbImage covered =
                    renderer.render(
                            new IsoRenderRequest(solidPlan, assets, 8, 8, background, 1.0f));
            assertEquals(0xFFFF0000, covered.pixel(2, 2), "非阴影调色盘仍应不透明覆盖");
        }
    }

    @Test
    void darkenPixelByHalfKeepsAlphaAndClampsToCanvas() {
        ArgbImage image = new ArgbImage(2, 2, 0xFF030507);
        image.darkenPixelByHalfIfVisible(0, 0);
        assertEquals(0xFF010203, image.pixel(0, 0));
        image.darkenPixelByHalfIfVisible(1, 0);
        assertEquals(0xFF010203, image.pixel(1, 0));
        image.darkenPixelByHalfIfVisible(-1, 0);
        image.darkenPixelByHalfIfVisible(0, 2);
        assertEquals(0xFF030507, image.pixel(0, 1), "越界不得改写其他像素");
    }

    @Test
    void renderWithOverlayClipsWorldViewportAndBypassesDepthTest() {
        AssetId worldSpriteId = AssetId.of(AssetKind.SHP, "world-box.shp");
        AssetId uiSpriteId = AssetId.of(AssetKind.SHP, "ui-box.shp");
        byte[] worldPixels = new byte[8 * 4];
        byte[] uiPixels = new byte[4 * 4];
        for (int i = 0; i < worldPixels.length; i++) {
            worldPixels[i] = 1;
        }
        for (int i = 0; i < uiPixels.length; i++) {
            uiPixels[i] = 2;
        }
        AssetId palId = AssetId.of(AssetKind.PAL, "overlay-clip.pal");
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = 220;
        greens[2] = 240;
        MemorySceneAssets assets =
                new MemorySceneAssets.Builder()
                        .addSprite(ShpFile.ofFrames(worldSpriteId, 8, 4, List.of(worldPixels)))
                        .addSprite(ShpFile.ofFrames(uiSpriteId, 4, 4, List.of(uiPixels)))
                        .addPalette(PalFile.ofRgb(palId, reds, greens, blues))
                        .build();
        // 世界精灵横向跨越 x=4..12，世界裁剪线在 x=8；同时在深度更浅的 z=10 处测试叠加层不会被世界深度挡住。
        DrawPlan worldPlan =
                DrawPlan.builder()
                        .addSprite(
                                new SpriteDraw(
                                        worldSpriteId,
                                        0,
                                        4.0f,
                                        4.0f,
                                        10,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        100.0f))
                        .build();
        DrawPlan overlayPlan =
                DrawPlan.builder()
                        .addSprite(
                                new SpriteDraw(
                                        uiSpriteId,
                                        0,
                                        5.0f,
                                        4.0f,
                                        0,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        0.0f))
                        .addSprite(
                                new SpriteDraw(
                                        uiSpriteId,
                                        0,
                                        10.0f,
                                        4.0f,
                                        0,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        0.0f))
                        .build();
        int background = 0xFF101010;
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage image =
                    renderer.renderWithOverlay(
                            new IsoRenderRequest(worldPlan, assets, 16, 12, background, 1.0f),
                            org.openra2.renderer.scene.OverlayRenderPass.unscaled(
                                    overlayPlan, assets),
                            8);
            assertEquals(0xFFDC0000, image.pixel(4, 4), "世界视口内未被界面遮挡的像素应为红色");
            assertEquals(0xFF00F000, image.pixel(5, 4), "叠加层应忽略世界深度并覆盖世界像素");
            assertEquals(background, image.pixel(9, 4), "世界精灵超过 worldViewportWidth=8 的部分必须被裁剪");
            assertEquals(0xFF00F000, image.pixel(10, 4), "叠加层应能在侧边栏全画布区域正常绘制");
        }
    }
}
