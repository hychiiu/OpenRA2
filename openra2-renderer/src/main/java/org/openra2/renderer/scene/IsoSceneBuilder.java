package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;

/**
 * 根据摄像机和资源，把 {@link IsoScene} 转成已经投影的 {@link DrawPlan}。
 *
 * <p>地形图块的屏幕坐标是单元格菱形顶点再向左偏移半个图块宽度后的位图左上角。精灵将其底部中心对齐到所在世界坐标投影点：该点取单元格坐标的菱形中心，即顶点下移半个图块高度。
 */
public final class IsoSceneBuilder {

    private IsoSceneBuilder() {}

    /**
     * 生成绘制计划，并把摄像机原点调整到让场景包围盒位于视口中心。
     *
     * @param camera 摄像机，不得为 {@code null}；本方法会改写其原点
     * @param scene 场景，不得为 {@code null}
     * @param assets 资源表，不得为 {@code null}
     * @return 绘制计划，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若场景中没有任何绘制项
     * @throws RenderException 若引用的资源或图块不存在
     */
    public static DrawPlan buildCentered(Camera camera, IsoScene scene, SceneAssets assets) {
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(scene, "scene");
        Objects.requireNonNull(assets, "assets");
        if (scene.cells().isEmpty() && scene.sprites().isEmpty()) {
            throw new IllegalArgumentException("不能为空白场景生成绘制计划");
        }
        camera.setOrigin(0.0f, 0.0f);
        Bounds bounds = new Bounds();
        collectTerrain(camera, scene, assets, null, bounds);
        collectSprites(camera, scene, assets, null, bounds);
        camera.centerScreenBounds(bounds.minX, bounds.minY, bounds.maxX, bounds.maxY);
        DrawPlan.Builder plan = DrawPlan.builder();
        collectTerrain(camera, scene, assets, plan, null);
        collectSprites(camera, scene, assets, plan, null);
        return plan.build();
    }

    /**
     * 收集地形绘制项，同时更新包围盒或写入计划。
     *
     * @param camera 摄像机
     * @param scene 场景
     * @param assets 资源
     * @param plan 可空的计划构建器
     * @param bounds 可空的包围盒
     */
    private static void collectTerrain(
            Camera camera,
            IsoScene scene,
            SceneAssets assets,
            DrawPlan.Builder plan,
            Bounds bounds) {
        float zoom = camera.zoom();
        for (CellPlacement cell : scene.cells()) {
            TmpFile tileset = assets.tileset(cell.tileset());
            TmpTile tile =
                    tileset.tileAt(cell.tileColumn(), cell.tileRow())
                            .orElseThrow(
                                    () ->
                                            new RenderException(
                                                    "地形模板 "
                                                            + cell.tileset()
                                                            + " 在 "
                                                            + cell.tileColumn()
                                                            + ","
                                                            + cell.tileRow()
                                                            + " 没有图块"));
            ScreenPoint top = camera.worldToScreen((float) cell.cellX(), (float) cell.cellY());
            float screenX = top.x() - (tile.width() * zoom) / 2.0f;
            float screenY = top.y();
            if (plan != null) {
                plan.addTerrain(
                        new TerrainDraw(
                                cell.tileset(),
                                cell.tileColumn(),
                                cell.tileRow(),
                                screenX,
                                screenY,
                                cell.z(),
                                cell.palette()));
            }
            if (bounds != null) {
                IndexedBitmap bitmap = IndexedBitmap.fromTile(tile, cell.tileset());
                bounds.include(
                        screenX + bitmap.originX() * zoom,
                        screenY + bitmap.originY() * zoom,
                        bitmap.width() * zoom,
                        bitmap.height() * zoom);
            }
        }
    }

    /**
     * 收集精灵绘制项，同时更新包围盒或写入计划。
     *
     * @param camera 摄像机
     * @param scene 场景
     * @param assets 资源
     * @param plan 可空的计划构建器
     * @param bounds 可空的包围盒
     */
    private static void collectSprites(
            Camera camera,
            IsoScene scene,
            SceneAssets assets,
            DrawPlan.Builder plan,
            Bounds bounds) {
        float zoom = camera.zoom();
        float halfTileHeight = (camera.tileHeight() * zoom) / 2.0f;
        for (SpritePlacement placement : scene.sprites()) {
            ShpSprite sprite = assets.sprite(placement.sprite());
            int width = sprite.width(placement.frame());
            int height = sprite.height(placement.frame());
            ScreenPoint top = camera.worldToScreen(placement.worldX(), placement.worldY());
            float anchorX = top.x() - (width * zoom) / 2.0f;
            float anchorY = top.y() + halfTileHeight - height * zoom;
            if (plan != null) {
                plan.addSprite(
                        new SpriteDraw(
                                placement.sprite(),
                                placement.frame(),
                                anchorX,
                                anchorY,
                                placement.z(),
                                placement.palette(),
                                SpriteDraw.NO_FACTION_COLOR));
            }
            if (bounds != null) {
                bounds.include(anchorX, anchorY, width * zoom, height * zoom);
            }
        }
    }

    /** 可变的屏幕包围盒。 */
    private static final class Bounds {
        private float minX = Float.POSITIVE_INFINITY;
        private float minY = Float.POSITIVE_INFINITY;
        private float maxX = Float.NEGATIVE_INFINITY;
        private float maxY = Float.NEGATIVE_INFINITY;

        /**
         * 把一个矩形并入包围盒。
         *
         * @param x 左
         * @param y 上
         * @param width 宽
         * @param height 高
         */
        private void include(float x, float y, float width, float height) {
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x + width);
            maxY = Math.max(maxY, y + height);
        }
    }
}
