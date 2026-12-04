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
 * <p>地形图块的屏幕坐标是单元格菱形顶点再向左偏移半个图块宽度后的位图左上角。精灵把画布中心对齐到单元格菱形顶点（官方落点 Dx×30、(Dy-高度)×15），与原版 SHP
 * 绘制一致。树木等大画布物件的像素往往只在画布上半，若把画布底边对到菱形中心，树脚会偏离所在格，看起来像种进水里；低桥 180×120 画布也会错位留出空隙。单元格高度按半个图块高度抬升屏幕
 * Y，地表、覆层、阴影、单位和建筑都使用所在格的高度；遮挡顺序仍按未抬升的深度 Y，以免高地格子仅仅因为上移就画到更靠前的格子前面。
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
     * 生成绘制计划，并把摄像机原点调整到让指定世界坐标（含高度）的菱形中心位于视口中心。
     *
     * <p>不改变缩放，也不把整张地图缩小后塞进窗口。窗口比场景小时，只画出落在视口内的部分。
     *
     * @param camera 摄像机，不得为 {@code null}；本方法会改写其原点
     * @param scene 场景，不得为 {@code null}
     * @param assets 资源表，不得为 {@code null}
     * @param worldX 镜头对准的世界 X
     * @param worldY 镜头对准的世界 Y
     * @param elevation 该点的高度等级
     * @return 绘制计划，永不为 {@code null}
     * @throws NullPointerException 若摄像机、场景或资源为 {@code null}
     * @throws IllegalArgumentException 若场景中没有任何绘制项
     * @throws RenderException 若引用的资源或图块不存在
     */
    public static DrawPlan buildLookingAt(
            Camera camera,
            IsoScene scene,
            SceneAssets assets,
            float worldX,
            float worldY,
            int elevation) {
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(scene, "scene");
        Objects.requireNonNull(assets, "assets");
        if (scene.cells().isEmpty() && scene.sprites().isEmpty()) {
            throw new IllegalArgumentException("不能为空白场景生成绘制计划");
        }
        camera.lookAt(worldX, worldY, elevation);
        DrawPlan.Builder plan = DrawPlan.builder();
        collectTerrain(camera, scene, assets, plan, null);
        collectSprites(camera, scene, assets, plan, null);
        return plan.build();
    }

    /**
     * 在原点为零、指定缩放时测量场景的屏幕包围盒。
     *
     * <p>用于在尚未选定画布尺寸时先量出完整地图需要的像素范围。包围盒不会拉伸或拼接地形。
     *
     * @param zoom 缩放，必须为正的有限值
     * @param scene 场景，不得为 {@code null}
     * @param assets 资源表，不得为 {@code null}
     * @return 屏幕包围盒，永不为 {@code null}
     * @throws NullPointerException 若场景或资源为 {@code null}
     * @throws IllegalArgumentException 若缩放不合法，或场景中没有任何绘制项
     * @throws org.openra2.renderer.api.RenderException 若引用的资源或图块不存在
     */
    public static ScreenBounds measure(float zoom, IsoScene scene, SceneAssets assets) {
        Objects.requireNonNull(scene, "scene");
        Objects.requireNonNull(assets, "assets");
        if (!(zoom > 0.0f) || Float.isInfinite(zoom)) {
            throw new IllegalArgumentException("缩放必须是正的有限值: " + zoom);
        }
        if (scene.cells().isEmpty() && scene.sprites().isEmpty()) {
            throw new IllegalArgumentException("不能为空白场景测量包围盒");
        }
        Camera camera = Camera.classicRa2(1, 1);
        camera.setZoom(zoom);
        camera.setOrigin(0.0f, 0.0f);
        Bounds bounds = new Bounds();
        collectTerrain(camera, scene, assets, null, bounds);
        collectSprites(camera, scene, assets, null, bounds);
        return new ScreenBounds(bounds.minX, bounds.minY, bounds.maxX, bounds.maxY);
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
            ScreenPoint top = camera.worldToScreen(cell.cellX(), cell.cellY(), cell.elevation());
            float screenX = top.x() - (tile.width() * zoom) / 2.0f;
            float screenY = top.y();
            float sortY = screenY + camera.elevationOffset(cell.elevation());
            if (plan != null) {
                plan.addTerrain(
                        new TerrainDraw(
                                cell.tileset(),
                                cell.tileColumn(),
                                cell.tileRow(),
                                screenX,
                                screenY,
                                cell.z(),
                                cell.palette(),
                                sortY,
                                cell.extraOnly()));
            }
            if (bounds != null) {
                IndexedBitmap bitmap =
                        IndexedBitmap.fromTile(tile, cell.tileset(), cell.extraOnly());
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
        for (SpritePlacement placement : scene.sprites()) {
            ShpSprite sprite = assets.sprite(placement.sprite());
            int width = sprite.width(placement.frame());
            int height = sprite.height(placement.frame());
            ScreenPoint top =
                    camera.worldToScreen(
                            placement.worldX(), placement.worldY(), placement.elevation());
            float anchorX = top.x() - (width * zoom) / 2.0f + placement.screenOffsetX() * zoom;
            float anchorY = top.y() - (height * zoom) / 2.0f + placement.screenOffsetY() * zoom;
            float sortY = anchorY + camera.elevationOffset(placement.elevation());
            if (plan != null) {
                plan.addSprite(
                        new SpriteDraw(
                                placement.sprite(),
                                placement.frame(),
                                anchorX,
                                anchorY,
                                placement.z(),
                                placement.palette(),
                                SpriteDraw.NO_FACTION_COLOR,
                                sortY));
            }
            if (bounds != null) {
                bounds.include(anchorX, anchorY, width * zoom, height * zoom);
            }
        }
    }

    /**
     * 场景在原点为零时的屏幕包围盒。
     *
     * @param minX 左缘
     * @param minY 上缘
     * @param maxX 右缘
     * @param maxY 下缘
     */
    public record ScreenBounds(float minX, float minY, float maxX, float maxY) {

        /**
         * 返回包围盒宽度。
         *
         * @return 宽度，恒为非负
         */
        public float width() {
            return maxX - minX;
        }

        /**
         * 返回包围盒高度。
         *
         * @return 高度，恒为非负
         */
        public float height() {
            return maxY - minY;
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
