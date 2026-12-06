package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.client.retail.RetailMapLoader;
import org.openra2.client.retail.RetailMapSession;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.IsoScene;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/**
 * 在本机有游戏目录时，实际加载零售地图并断言单元格高度会改变屏幕绘制位置。
 *
 * <p>不把原版像素或地图文件当作测试向量入库。
 */
final class RetailMapElevationTest {

    @Test
    void retailMapHeightChangesScreenYForCellsInTheSameColumn() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版游戏目录（例如 GitHub CI 无 /workspace/yr-retail），跳过地图高度抬升校验");
        Path directory = RetailPaths.require();
        RetailMixLibrary library = RetailMixLibrary.open(directory);
        RetailSceneAssets.Bundle bundle = RetailSceneAssets.load(library);
        MemorySceneAssets.Builder mapAssets = bundle.assets().toBuilder();
        RetailMapSession session =
                RetailMapLoader.load(
                        library, directory, "RiverRam", SyntheticWorldSpec.standard(), mapAssets);
        MemorySceneAssets assets = mapAssets.build();
        IsoScene.Builder scene = IsoScene.builder();
        List<CellPlacement> cells = new ArrayList<>();
        int mapWidth = session.map().width();
        int mapHeight = session.map().height();
        for (int y = 0; y < mapHeight; y++) {
            for (int x = 0; x < mapWidth; x++) {
                Optional<CellPlacement> placement = session.appearance().placement(x, y);
                if (placement.isEmpty()) {
                    continue;
                }
                CellPlacement cell = placement.get();
                scene.addCell(cell);
                cells.add(cell);
            }
        }
        assertTrue(session.mapObjects().size() > 0, "RiverRam 应当带有覆层或地形物件");
        List<SpritePlacement> objects = session.mapObjects();
        for (int i = 0; i < objects.size(); i++) {
            scene.addSprite(objects.get(i));
        }
        Pair pair = findSameColumnPair(cells);
        assertNotNull(pair, "RiverRam 应当存在同一列上高度不同的单元格");
        CellPlacement low = pair.low;
        CellPlacement high = pair.high;
        assertTrue(high.elevation() > low.elevation());
        assertEquals(low.cellX() - low.cellY(), high.cellX() - high.cellY());

        Camera camera = Camera.classicRa2(2000, 2000);
        camera.setZoom(1.0f);
        DrawPlan plan = IsoSceneBuilder.buildCentered(camera, scene.build(), assets);
        ScreenPoint lowTop = camera.worldToScreen(low.cellX(), low.cellY(), low.elevation());
        ScreenPoint highTop = camera.worldToScreen(high.cellX(), high.cellY(), high.elevation());
        ScreenPoint highFlat = camera.worldToScreen(high.cellX(), high.cellY(), 0);
        float step = camera.pixelsPerHeightLevel();
        assertEquals(lowTop.x(), highTop.x(), 0.01f);
        assertEquals(highFlat.y() - high.elevation() * step, highTop.y(), 0.01f);
        assertNotEquals(highFlat.y(), highTop.y());
        TerrainDraw lowDraw = terrainAt(plan, lowTop);
        TerrainDraw highDraw = terrainAt(plan, highTop);
        assertEquals(lowDraw.screenX(), highDraw.screenX(), 0.01f);
        assertEquals(highTop.y(), highDraw.screenY(), 0.01f);
        assertNotEquals(lowDraw.screenY(), highDraw.screenY());
        assertEquals(high.elevation() * step, highDraw.sortY() - highDraw.screenY(), 0.01f);

        SpritePlacement elevatedObject = null;
        for (int i = 0; i < objects.size(); i++) {
            SpritePlacement candidate = objects.get(i);
            if (candidate.elevation() > 0 && candidate.screenOffsetY() == 0) {
                elevatedObject = candidate;
                break;
            }
        }
        assertNotNull(elevatedObject, "RiverRam 的树木或其他无额外屏幕偏移的物件应当落在非零高度的格子上");
        SpriteDraw objectDraw = spriteAt(plan, elevatedObject, assets, camera);
        ShpSprite sprite = assets.sprite(elevatedObject.sprite());
        ScreenPoint flatTop =
                camera.worldToScreen(elevatedObject.worldX(), elevatedObject.worldY(), 0);
        float flatAnchorY =
                flatTop.y() - sprite.height(elevatedObject.frame()) * camera.zoom() / 2.0f;
        assertEquals(
                (float) elevatedObject.elevation() * camera.pixelsPerHeightLevel(),
                flatAnchorY - objectDraw.screenY(),
                0.01f);
    }

    private static Pair findSameColumnPair(List<CellPlacement> cells) {
        Map<Integer, CellPlacement> firstByColumn = new HashMap<>();
        for (int i = 0; i < cells.size(); i++) {
            CellPlacement cell = cells.get(i);
            int column = Math.round(cell.cellX() - cell.cellY());
            CellPlacement previous = firstByColumn.get(column);
            if (previous == null) {
                firstByColumn.put(column, cell);
                continue;
            }
            if (previous.elevation() != cell.elevation()) {
                if (cell.elevation() > previous.elevation()) {
                    return new Pair(previous, cell);
                }
                return new Pair(cell, previous);
            }
        }
        return null;
    }

    private static TerrainDraw terrainAt(DrawPlan plan, ScreenPoint top) {
        float expectedX = top.x() - Camera.CLASSIC_TILE_WIDTH / 2.0f;
        List<TerrainDraw> terrain = plan.terrain();
        for (int i = 0; i < terrain.size(); i++) {
            TerrainDraw draw = terrain.get(i);
            if (Math.abs(draw.screenX() - expectedX) < 0.05f
                    && Math.abs(draw.screenY() - top.y()) < 0.05f) {
                return draw;
            }
        }
        throw new AssertionError("没有找到屏幕位置 " + top.x() + "," + top.y() + " 的地形绘制项");
    }

    private static SpriteDraw spriteAt(
            DrawPlan plan, SpritePlacement placement, MemorySceneAssets assets, Camera camera) {
        ShpSprite sprite = assets.sprite(placement.sprite());
        ScreenPoint top =
                camera.worldToScreen(placement.worldX(), placement.worldY(), placement.elevation());
        float zoom = camera.zoom();
        float expectedX = top.x() - (sprite.width(placement.frame()) * zoom) / 2.0f;
        float expectedY =
                top.y()
                        - (sprite.height(placement.frame()) * zoom) / 2.0f
                        + placement.screenOffsetY() * zoom;
        List<SpriteDraw> sprites = plan.sprites();
        for (int i = 0; i < sprites.size(); i++) {
            SpriteDraw draw = sprites.get(i);
            if (draw.sprite().equals(placement.sprite())
                    && draw.frame() == placement.frame()
                    && Math.abs(draw.screenX() - expectedX) < 0.05f
                    && Math.abs(draw.screenY() - expectedY) < 0.05f) {
                return draw;
            }
        }
        throw new AssertionError("没有找到已抬升的物件绘制项 " + placement.sprite());
    }

    private record Pair(CellPlacement low, CellPlacement high) {}
}
