package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;

/** 验证单元格高度会抬升绘制位置，且遮挡顺序仍按未抬升的深度 Y。 */
final class IsoSceneBuilderElevationTest {

    @Test
    void liftsCellsAndSpritesInTheSameColumnByHalfTileHeightPerLevel() {
        IsoScene scene =
                IsoScene.builder()
                        .addCell(cell(5, 5, 0))
                        .addCell(cell(6, 6, 4))
                        .addSprite(sprite(5.0f, 5.0f, 0))
                        .addSprite(sprite(6.0f, 6.0f, 4))
                        .build();
        Camera camera = Camera.classicRa2(800, 600);
        camera.setZoom(1.0f);
        DrawPlan plan = IsoSceneBuilder.buildCentered(camera, scene, SyntheticIsoScenes.assets());
        ScreenPoint lowTop = camera.worldToScreen(5.0f, 5.0f, 0);
        ScreenPoint highTop = camera.worldToScreen(6.0f, 6.0f, 4);
        ScreenPoint highFlat = camera.worldToScreen(6.0f, 6.0f, 0);
        float step = camera.pixelsPerHeightLevel();
        assertEquals(lowTop.x(), highTop.x(), 0.0001f);
        assertEquals(highFlat.y() - 4.0f * step, highTop.y(), 0.0001f);
        assertEquals(
                ((5.0f + 5.0f) - (6.0f + 6.0f - 4.0f)) * step, lowTop.y() - highTop.y(), 0.0001f);
        TerrainDraw lowTerrain = terrainAt(plan, lowTop);
        TerrainDraw highTerrain = terrainAt(plan, highTop);
        assertEquals(lowTerrain.screenX(), highTerrain.screenX(), 0.0001f);
        assertEquals(highTop.y(), highTerrain.screenY(), 0.0001f);
        assertEquals(lowTerrain.sortY() + 2.0f * step, highTerrain.sortY(), 0.0001f);

        SpriteDraw highSprite = spriteAt(plan, 6.0f, 6.0f, 4, camera);
        float flatAnchorY = highFlat.y() - SyntheticIsoScenes.MARKER_SIZE * camera.zoom() / 2.0f;
        assertEquals(flatAnchorY - 4.0f * step, highSprite.screenY(), 0.0001f);
        assertEquals(
                lowTop.x(), highSprite.screenX() + SyntheticIsoScenes.MARKER_SIZE / 2.0f, 0.5f);
    }

    @Test
    void keepsFrontCellsInFrontEvenWhenHeightLiftsThemAboveBackCells() {
        IsoScene scene = IsoScene.builder().addCell(cell(0, 0, 0)).addCell(cell(4, 4, 12)).build();
        Camera camera = Camera.classicRa2(800, 600);
        camera.setZoom(1.0f);
        DrawPlan plan = IsoSceneBuilder.buildCentered(camera, scene, SyntheticIsoScenes.assets());
        assertEquals(2, plan.terrainCount());
        TerrainDraw back = plan.terrain().get(0);
        TerrainDraw front = plan.terrain().get(1);
        ScreenPoint backTop = camera.worldToScreen(0.0f, 0.0f, 0);
        ScreenPoint frontTop = camera.worldToScreen(4.0f, 4.0f, 12);
        assertEquals(backTop.y(), back.screenY(), 0.0001f);
        assertEquals(frontTop.y(), front.screenY(), 0.0001f);
        assertTrue(front.screenY() < back.screenY());
        assertTrue(front.sortY() > back.sortY());
    }

    @Test
    void looksAtFocusAtNativeTileSizeInsteadOfFittingTheWholeMap() {
        IsoScene.Builder builder = IsoScene.builder();
        for (int y = 0; y < 12; y++) {
            for (int x = 0; x < 12; x++) {
                builder.addCell(cell(x, y, 0));
            }
        }
        IsoScene scene = builder.build();
        Camera camera = Camera.classicRa2(200, 150);
        camera.setZoom(1.0f);
        DrawPlan plan =
                IsoSceneBuilder.buildLookingAt(
                        camera, scene, SyntheticIsoScenes.assets(), 6.0f, 6.0f, 0);
        assertEquals(1.0f, camera.zoom());
        ScreenPoint focus = camera.worldToScreen(6.0f, 6.0f, 0);
        assertEquals(100.0f, focus.x(), 0.0001f);
        assertEquals(150.0f / 2.0f - camera.pixelsPerHeightLevel(), focus.y(), 0.0001f);
        ScreenPoint neighbor = camera.worldToScreen(7.0f, 6.0f, 0);
        assertEquals(Camera.CLASSIC_TILE_WIDTH / 2.0f, neighbor.x() - focus.x(), 0.0001f);
        assertEquals(camera.pixelsPerHeightLevel(), neighbor.y() - focus.y(), 0.0001f);
        ScreenPoint far = camera.worldToScreen(0.0f, 0.0f, 0);
        assertTrue(far.x() < 0.0f || far.y() < 0.0f);
        assertTrue(plan.terrainCount() > 0 && plan.terrainCount() < 12 * 12);
        terrainAt(plan, focus);
        assertFalse(hasTerrainAt(plan, far));
    }

    private static CellPlacement cell(int x, int y, int elevation) {
        return new CellPlacement(
                x,
                y,
                SyntheticIsoScenes.TILESET_ID,
                0,
                0,
                0,
                SyntheticIsoScenes.PALETTE_ID,
                elevation);
    }

    private static SpritePlacement sprite(float x, float y, int elevation) {
        return new SpritePlacement(
                x, y, SyntheticIsoScenes.SPRITE_ID, 0, 1, SyntheticIsoScenes.PALETTE_ID, elevation);
    }

    private static TerrainDraw terrainAt(DrawPlan plan, ScreenPoint top) {
        float expectedX = top.x() - Camera.CLASSIC_TILE_WIDTH / 2.0f;
        for (TerrainDraw draw : plan.terrain()) {
            if (Math.abs(draw.screenX() - expectedX) < 0.01f
                    && Math.abs(draw.screenY() - top.y()) < 0.01f) {
                return draw;
            }
        }
        throw new AssertionError("没有找到屏幕位置 " + top.x() + "," + top.y() + " 的地形绘制项");
    }

    private static boolean hasTerrainAt(DrawPlan plan, ScreenPoint top) {
        float expectedX = top.x() - Camera.CLASSIC_TILE_WIDTH / 2.0f;
        for (TerrainDraw draw : plan.terrain()) {
            if (Math.abs(draw.screenX() - expectedX) < 0.01f
                    && Math.abs(draw.screenY() - top.y()) < 0.01f) {
                return true;
            }
        }
        return false;
    }

    private static SpriteDraw spriteAt(
            DrawPlan plan, float worldX, float worldY, int elevation, Camera camera) {
        ScreenPoint top = camera.worldToScreen(worldX, worldY, elevation);
        float width = SyntheticIsoScenes.MARKER_SIZE * camera.zoom();
        float height = SyntheticIsoScenes.MARKER_SIZE * camera.zoom();
        float expectedX = top.x() - width / 2.0f;
        float expectedY = top.y() - height / 2.0f;
        for (SpriteDraw draw : plan.sprites()) {
            if (Math.abs(draw.screenX() - expectedX) < 0.01f
                    && Math.abs(draw.screenY() - expectedY) < 0.01f) {
                return draw;
            }
        }
        throw new AssertionError("没有找到世界坐标 " + worldX + "," + worldY + " 的精灵绘制项");
    }
}
