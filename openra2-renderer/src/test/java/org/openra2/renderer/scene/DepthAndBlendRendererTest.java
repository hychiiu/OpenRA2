package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.IsoDiamondLayout;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;

/** 验证 {@code TMP.zData} 逐像素深度遮挡、全部 5 种 {@link BlendMode} 以及单页/多页批渲染结果严格一致。 */
final class DepthAndBlendRendererTest {

    @Test
    void cliffZDataOccludesBackgroundSpriteWhileForegroundSpriteDrawsOnTop() {
        AssetId tileId = AssetId.of(AssetKind.TMP, "cliff-z.tmp");
        AssetId palId = AssetId.of(AssetKind.PAL, "cliff-z.pal");
        AssetId backId = AssetId.of(AssetKind.SHP, "back-unit.shp");
        AssetId frontId = AssetId.of(AssetKind.SHP, "front-unit.shp");

        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        // 索引 1: 悬崖绿；索引 2: 背景红；索引 3: 前景蓝
        greens[1] = 200;
        reds[2] = 220;
        blues[3] = 240;

        byte[] tileColors = new byte[60 * 30];
        tileColors[14 * 60 + 28] = 1;
        tileColors[14 * 60 + 30] = 1;
        tileColors[14 * 60 + 34] = 1;

        byte[] zData = new byte[IsoDiamondLayout.packedLength(60, 30)];
        // 按 Westwood TMP 惯例，第 y=14 行的平坦地面 z = 29 - 14 = 15（不突出）；(30,14) 与 (34,14) 设为 0（<
        // 15）表示突出悬崖立面
        zData[IsoDiamondLayout.packedIndex(28, 14, 60, 30)] = 15;
        zData[IsoDiamondLayout.packedIndex(30, 14, 60, 30)] = 0;
        zData[IsoDiamondLayout.packedIndex(34, 14, 60, 30)] = 0;

        TmpTile tile =
                new TmpTile(
                        AssetId.of(AssetKind.TMP, "cliff-z.tmp#0,0"),
                        0,
                        0,
                        60,
                        30,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        TmpFile.FLAG_HAS_Z_DATA,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        tileColors,
                        null,
                        zData);
        TmpFile tileset = TmpFile.ofTiles(tileId, 1, 1, 60, 30, List.of(tile));

        byte[] backPixels = new byte[8 * 8];
        Arrays.fill(backPixels, (byte) 2);
        byte[] frontPixels = new byte[4 * 4];
        Arrays.fill(frontPixels, (byte) 3);

        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(PalFile.ofRgb(palId, reds, greens, blues))
                        .addTileset(tileset)
                        .addSprite(ShpFile.ofFrames(backId, 8, 8, List.of(backPixels)))
                        .addSprite(ShpFile.ofFrames(frontId, 4, 4, List.of(frontPixels)))
                        .build();

        DrawPlan plan =
                DrawPlan.builder()
                        .addTerrain(
                                new TerrainDraw(tileId, 0, 0, 0.0f, 0.0f, 0, palId, 20.0f, false))
                        // 背景单位 sortY=10 -> spriteScore=(10+15+4)=29 < cliffScore=(20+29)=49 ->
                        // 在悬崖处被遮挡
                        .addSprite(
                                new SpriteDraw(
                                        backId,
                                        0,
                                        27.0f,
                                        11.0f,
                                        1,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        10.0f,
                                        BlendMode.OPAQUE,
                                        1.0f))
                        // 前景单位 sortY=40 -> spriteScore=(40+15+4)=59 > cliffScore=49 -> 正确盖在悬崖上方
                        .addSprite(
                                new SpriteDraw(
                                        frontId,
                                        0,
                                        29.0f,
                                        13.0f,
                                        1,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        40.0f,
                                        BlendMode.OPAQUE,
                                        1.0f))
                        .build();

        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage singlePage =
                    renderer.render(new IsoRenderRequest(plan, assets, 64, 32, 0xFF000000, 1.0f));
            assertEquals(0xFFDC0000, singlePage.pixel(28, 14), "平地处未被遮挡，应绘制背景红单位");
            assertEquals(0xFF00C800, singlePage.pixel(34, 14), "悬崖突出 zData 像素应遮挡背后红单位");
            assertEquals(0xFF0000F0, singlePage.pixel(30, 14), "前景蓝单位深度更浅，应遮挡悬崖");

            PagedIndexAtlas atlas = new PagedIndexAtlas(128, 128);
            ResidentPaletteTable palettes = new ResidentPaletteTable(8);
            PagedSpriteBatch pagedBatch =
                    PagedSpriteBatch.pack(plan, assets, 1.0f, atlas, palettes);
            ArgbImage paged = renderer.rasterize(pagedBatch, atlas, palettes, 64, 32, 0xFF000000);
            assertEquals(singlePage.checksum(), paged.checksum());
        }
    }

    @Test
    void flatRetailGradientZDataNeverOccludesBuildingBehindForegroundCell() {
        AssetId tileId = AssetId.of(AssetKind.TMP, "flat-retail-z.tmp");
        AssetId palId = AssetId.of(AssetKind.PAL, "flat-retail-z.pal");
        AssetId buildingId = AssetId.of(AssetKind.SHP, "building.shp");

        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        greens[1] = 160;
        reds[2] = 230;

        byte[] tileColors = new byte[60 * 30];
        byte[] zData = new byte[IsoDiamondLayout.packedLength(60, 30)];
        for (int y = 0; y < 30; y++) {
            int span = IsoDiamondLayout.rowWidth(y, 60, 30);
            int startX = IsoDiamondLayout.rowStartX(y, 60, 30);
            int flatZ = 29 - y;
            for (int i = 0; i < span; i++) {
                int x = startX + i;
                tileColors[y * 60 + x] = 1;
                zData[IsoDiamondLayout.packedIndex(x, y, 60, 30)] = (byte) flatZ;
            }
        }
        TmpTile tile =
                new TmpTile(
                        AssetId.of(AssetKind.TMP, "flat-retail-z.tmp#0,0"),
                        0,
                        0,
                        60,
                        30,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        TmpFile.FLAG_HAS_Z_DATA,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        tileColors,
                        null,
                        zData);
        TmpFile tileset = TmpFile.ofTiles(tileId, 1, 1, 60, 30, List.of(tile));
        byte[] buildingPixels = solidFrame(16, 16, (byte) 2);
        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(PalFile.ofRgb(palId, reds, greens, blues))
                        .addTileset(tileset)
                        .addSprite(ShpFile.ofFrames(buildingId, 16, 16, List.of(buildingPixels)))
                        .build();

        DrawPlan plan =
                DrawPlan.builder()
                        .addTerrain(
                                new TerrainDraw(tileId, 0, 0, 0.0f, 0.0f, 0, palId, 80.0f, false))
                        .addSprite(
                                new SpriteDraw(
                                        buildingId,
                                        0,
                                        22.0f,
                                        7.0f,
                                        2,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        20.0f,
                                        BlendMode.OPAQUE,
                                        1.0f))
                        .build();

        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage singlePage =
                    renderer.render(new IsoRenderRequest(plan, assets, 64, 32, 0xFF000000, 1.0f));
            for (int py = 7; py < 23; py++) {
                for (int px = 22; px < 38; px++) {
                    assertEquals(
                            0xFFE60000,
                            singlePage.pixel(px, py),
                            "平坦地表梯度 zData 不得遮挡后方建筑 (" + px + "," + py + ")");
                }
            }
            PagedIndexAtlas atlas = new PagedIndexAtlas(128, 128);
            ResidentPaletteTable palettes = new ResidentPaletteTable(8);
            PagedSpriteBatch pagedBatch =
                    PagedSpriteBatch.pack(plan, assets, 1.0f, atlas, palettes);
            ArgbImage paged = renderer.rasterize(pagedBatch, atlas, palettes, 64, 32, 0xFF000000);
            assertEquals(singlePage.checksum(), paged.checksum());
        }
    }

    @Test
    void allFiveBlendModesProduceExpectedPixelsAndSplitDrawRuns() {
        AssetId palId = AssetId.of(AssetKind.PAL, "blend-modes.pal");
        AssetId quadId = AssetId.of(AssetKind.SHP, "quad4x4.shp");
        AssetId alphaImgId = AssetId.of(AssetKind.SHP, "alpha-img.shp");

        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        // 索引 1: 基础不透明灰蓝 (80, 120, 160)
        reds[1] = 80;
        greens[1] = 120;
        blues[1] = 160;
        // 索引 2: 加法光源色 (100, 100, 120)
        reds[2] = 100;
        greens[2] = 100;
        blues[2] = 120;
        // 索引 3: Alpha 混合色 (200, 40, 80)
        reds[3] = 200;
        greens[3] = 40;
        blues[3] = 80;

        byte[] baseFrame = solidFrame(4, 4, (byte) 1);
        byte[] addFrame = solidFrame(4, 4, (byte) 2);
        byte[] alphaFrame = solidFrame(4, 4, (byte) 3);
        byte[] modFrame = new byte[12];
        // 左侧 x=0..3: 64(0.5x)，中间 x=4..7: 128(1.0x)，右侧 x=8..11: 192(1.5x)
        Arrays.fill(modFrame, 0, 4, (byte) 64);
        Arrays.fill(modFrame, 4, 8, (byte) 128);
        Arrays.fill(modFrame, 8, 12, (byte) 192);

        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(PalFile.ofRgb(palId, reds, greens, blues))
                        .addSprite(
                                ShpFile.ofFrames(
                                        quadId, 4, 4, List.of(baseFrame, addFrame, alphaFrame)))
                        .addSprite(ShpFile.ofFrames(alphaImgId, 12, 1, List.of(modFrame)))
                        .build();

        DrawPlan plan =
                DrawPlan.builder()
                        // 0..3: 四块不透明底座
                        .addSprite(sprite(quadId, 0, 0.0f, 0.0f, 0, palId, BlendMode.OPAQUE, 1.0f))
                        .addSprite(sprite(quadId, 0, 8.0f, 0.0f, 0, palId, BlendMode.OPAQUE, 1.0f))
                        .addSprite(sprite(quadId, 0, 16.0f, 0.0f, 0, palId, BlendMode.OPAQUE, 1.0f))
                        .addSprite(sprite(quadId, 0, 24.0f, 0.0f, 0, palId, BlendMode.OPAQUE, 1.0f))
                        .addSprite(sprite(quadId, 0, 28.0f, 0.0f, 0, palId, BlendMode.OPAQUE, 1.0f))
                        .addSprite(sprite(quadId, 0, 32.0f, 0.0f, 0, palId, BlendMode.OPAQUE, 1.0f))
                        // SHADOW: 80/2=40, 120/2=60, 160/2=80
                        .addSprite(sprite(quadId, 0, 8.0f, 0.0f, 1, palId, BlendMode.SHADOW, 1.0f))
                        // ADDITIVE opacity=0.5: (80+50, 120+50, 160+60) = (130, 170, 220)
                        .addSprite(
                                sprite(quadId, 1, 16.0f, 0.0f, 2, palId, BlendMode.ADDITIVE, 0.5f))
                        // ALPHA opacity=0.5: (200*0.5+80*0.5, 40*0.5+120*0.5, 80*0.5+160*0.5) =
                        // (140, 80, 120)
                        .addSprite(sprite(quadId, 2, 24.0f, 0.0f, 3, palId, BlendMode.ALPHA, 0.5f))
                        // ALPHA_IMAGE opacity=1.0: 0.5x / 1.0x / 1.5x
                        .addSprite(
                                sprite(
                                        alphaImgId,
                                        0,
                                        24.0f,
                                        2.0f,
                                        4,
                                        palId,
                                        BlendMode.ALPHA_IMAGE,
                                        1.0f))
                        .build();

        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage image =
                    renderer.render(new IsoRenderRequest(plan, assets, 48, 8, 0xFF000000, 1.0f));
            assertEquals(0xFF5078A0, image.pixel(1, 1), "OPAQUE 基准像素");
            assertEquals(0xFF283C50, image.pixel(9, 1), "SHADOW 像素通道减半");
            assertEquals(0xFF82AADC, image.pixel(17, 1), "ADDITIVE 按 opacity 累加");
            assertEquals(0xFF8C5078, image.pixel(25, 0), "ALPHA 半透明混合");
            // ALPHA_IMAGE: y=2 覆盖 [24..35]
            assertEquals(0xFF46283C, image.pixel(25, 2), "ALPHA_IMAGE index=64 调制为 0.5x");
            assertEquals(0xFF5078A0, image.pixel(29, 2), "ALPHA_IMAGE index=128 保持 1.0x");
            assertEquals(0xFF78B4F0, image.pixel(33, 2), "ALPHA_IMAGE index=192 提亮为 1.5x");

            PagedIndexAtlas atlas = new PagedIndexAtlas(128, 128);
            ResidentPaletteTable palettes = new ResidentPaletteTable(8);
            PagedSpriteBatch batch = PagedSpriteBatch.pack(plan, assets, 1.0f, atlas, palettes);
            assertEquals(5, batch.drawRuns().size(), "连续 OPAQUE 合并为 1 段，后续 4 种 BlendMode 各独立成段");
            assertEquals(BlendMode.OPAQUE, batch.drawRuns().get(0).blendMode());
            assertEquals(6, batch.drawRuns().get(0).instanceCount());
            assertEquals(BlendMode.SHADOW, batch.drawRuns().get(1).blendMode());
            assertEquals(BlendMode.ADDITIVE, batch.drawRuns().get(2).blendMode());
            assertEquals(BlendMode.ALPHA, batch.drawRuns().get(3).blendMode());
            assertEquals(BlendMode.ALPHA_IMAGE, batch.drawRuns().get(4).blendMode());

            ArgbImage paged = renderer.rasterize(batch, atlas, palettes, 48, 8, 0xFF000000);
            assertEquals(image.checksum(), paged.checksum());
            assertTrue(image.checksum() != 0L);
        }
    }

    private static SpriteDraw sprite(
            AssetId sprite,
            int frame,
            float x,
            float y,
            int z,
            AssetId palette,
            BlendMode mode,
            float opacity) {
        return new SpriteDraw(
                sprite, frame, x, y, z, palette, SpriteDraw.NO_FACTION_COLOR, y, mode, opacity);
    }

    private static byte[] solidFrame(int width, int height, byte index) {
        byte[] data = new byte[width * height];
        Arrays.fill(data, index);
        return data;
    }
}
