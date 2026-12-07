package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;
import org.openra2.renderer.palette.ShadowPalette;

final class SpriteBatchTest {

    @Test
    void packsDefaultSceneIntoSingleAtlasAndPreservesDrawOrder() {
        IsoSceneFrames.PreparedScene prepared = IsoSceneFrames.prepareDefault(640, 480, 1.0f);
        DrawPlan plan = prepared.plan();
        SpriteBatch batch = SpriteBatch.pack(plan, prepared.assets(), 1.0f);
        assertEquals(plan.terrainCount() + plan.spriteCount(), batch.instanceCount());
        assertEquals(1, batch.palettes().paletteCount());
        assertEquals(0, batch.palettes().rowOf(SyntheticIsoScenes.PALETTE_ID));
        assertTrue(batch.atlas().regionCount() >= 3);
        // 地形先于精灵，且同一图层保持绘制计划中的顺序。
        assertEquals(plan.terrainCount(), countLeadingTerrain(batch, plan));
        SpriteInstance first = batch.instances().get(0);
        assertTrue(first.atlasWidth() == Camera.CLASSIC_TILE_WIDTH);
        assertTrue(first.atlasHeight() == Camera.CLASSIC_TILE_HEIGHT);
    }

    @Test
    void packsExtraOnlyTerrainUsingTileExtraAtlasKey() {
        AssetId tilesetId = AssetId.of(AssetKind.TMP, "cliff-extra.tmp");
        AssetId paletteId = AssetId.of(AssetKind.PAL, "cliff-extra.pal");
        byte[] basePixels = new byte[Camera.CLASSIC_TILE_WIDTH * Camera.CLASSIC_TILE_HEIGHT];
        basePixels[15 * Camera.CLASSIC_TILE_WIDTH + 30] = 1;
        int extraWidth = 12;
        int extraHeight = 8;
        byte[] extraPixels = new byte[extraWidth * extraHeight];
        for (int i = 0; i < extraPixels.length; i++) {
            extraPixels[i] = 2;
        }
        TmpTile tile =
                new TmpTile(
                        tilesetId,
                        0,
                        0,
                        Camera.CLASSIC_TILE_WIDTH,
                        Camera.CLASSIC_TILE_HEIGHT,
                        0,
                        0,
                        10,
                        -4,
                        extraWidth,
                        extraHeight,
                        TmpFile.FLAG_HAS_EXTRA,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        basePixels,
                        extraPixels,
                        null);
        TmpFile tmp =
                TmpFile.ofTiles(
                        tilesetId,
                        1,
                        1,
                        Camera.CLASSIC_TILE_WIDTH,
                        Camera.CLASSIC_TILE_HEIGHT,
                        List.of(tile));
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = 120;
        greens[2] = 200;
        PalFile pal = PalFile.ofRgb(paletteId, reds, greens, blues);
        MemorySceneAssets assets =
                new MemorySceneAssets.Builder().addTileset(tmp).addPalette(pal).build();

        // 单独绘制 extraOnly=true 必须能找到 tileExtra 键，且尺寸等于附加图形尺寸。
        DrawPlan extraOnlyPlan =
                DrawPlan.builder()
                        .addTerrain(
                                new TerrainDraw(
                                        tilesetId, 0, 0, 100.0f, 50.0f, 1, paletteId, 50.0f, true))
                        .build();
        SpriteBatch extraOnlyBatch = SpriteBatch.pack(extraOnlyPlan, assets, 1.0f);
        assertEquals(1, extraOnlyBatch.instanceCount());
        SpriteInstance extraOnlyInstance = extraOnlyBatch.instances().get(0);
        assertEquals(extraWidth, extraOnlyInstance.atlasWidth());
        assertEquals(extraHeight, extraOnlyInstance.atlasHeight());
        assertEquals(110.0f, extraOnlyInstance.destX(), 0.001f);
        assertEquals(46.0f, extraOnlyInstance.destY(), 0.001f);

        // 同格同时存在底图与 extraOnly=true 时，两个实例必须分别引用不同图集区域。
        DrawPlan combinedPlan =
                DrawPlan.builder()
                        .addTerrain(
                                new TerrainDraw(
                                        tilesetId, 0, 0, 100.0f, 50.0f, 0, paletteId, 50.0f, false))
                        .addTerrain(
                                new TerrainDraw(
                                        tilesetId, 0, 0, 100.0f, 50.0f, 1, paletteId, 50.0f, true))
                        .build();
        SpriteBatch combinedBatch = SpriteBatch.pack(combinedPlan, assets, 1.0f);
        assertEquals(2, combinedBatch.instanceCount());
        assertEquals(Camera.CLASSIC_TILE_WIDTH, combinedBatch.instances().get(0).atlasWidth());
        assertEquals(extraWidth, combinedBatch.instances().get(1).atlasWidth());
        assertEquals(extraHeight, combinedBatch.instances().get(1).atlasHeight());
    }

    @Test
    void encodesShadowDarkenFlagInInstanceBytes() {
        AssetId spriteId = AssetId.of(AssetKind.SHP, "shadow-flag.shp");
        AssetId solidPalId = AssetId.of(AssetKind.PAL, "solid-flag.pal");
        byte[] pixels = new byte[16];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = 1;
        }
        ShpFile sprite = ShpFile.ofFrames(spriteId, 4, 4, List.of(pixels));
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = 255;
        MemorySceneAssets assets =
                new MemorySceneAssets.Builder()
                        .addSprite(sprite)
                        .addPalette(PalFile.ofRgb(solidPalId, reds, greens, blues))
                        .addPalette(PalFile.ofRgb(ShadowPalette.ID, reds, greens, blues))
                        .build();
        DrawPlan plan =
                DrawPlan.builder()
                        .addSprite(
                                new SpriteDraw(
                                        spriteId,
                                        0,
                                        10.0f,
                                        10.0f,
                                        0,
                                        solidPalId,
                                        SpriteDraw.NO_FACTION_COLOR))
                        .addSprite(
                                new SpriteDraw(
                                        spriteId,
                                        0,
                                        12.0f,
                                        12.0f,
                                        1,
                                        ShadowPalette.ID,
                                        SpriteDraw.NO_FACTION_COLOR))
                        .build();

        SpriteBatch batch = SpriteBatch.pack(plan, assets, 1.0f);
        assertEquals(2, batch.instanceCount());
        assertFalse(batch.instances().get(0).darkenDestination());
        assertTrue(batch.instances().get(1).darkenDestination());

        ByteBuffer bytes = batch.instanceBytes();
        int stride = SpriteInstance.strideInBytes();
        assertEquals(72, stride);
        assertEquals(2 * stride, bytes.remaining());
        assertEquals(0, bytes.getInt(48));
        assertEquals(0, bytes.getInt(52));
        assertEquals(1.0f, bytes.getFloat(56));
        assertEquals(1, bytes.getInt(stride + 48));
        assertEquals(1, bytes.getInt(stride + 52));
    }

    private static int countLeadingTerrain(SpriteBatch batch, DrawPlan plan) {
        int count = 0;
        for (int i = 0; i < plan.terrainCount(); i++) {
            SpriteInstance instance = batch.instances().get(i);
            if (instance.atlasWidth() == Camera.CLASSIC_TILE_WIDTH
                    && instance.atlasHeight() == Camera.CLASSIC_TILE_HEIGHT) {
                count++;
            }
        }
        return count;
    }
}
