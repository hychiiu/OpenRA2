package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;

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
