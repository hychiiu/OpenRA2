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
 * 根据摄像机和资源，把 {@link IsoScene} 转成已经投影并经过视口裁剪的 {@link DrawPlan}。
 *
 * <p>地形图块的屏幕坐标是单元格菱形顶点再向左偏移半个图块宽度后的位图左上角。精灵把画布中心对齐到单元格菱形顶点（原版落点 Dx×30、(Dy-高度)×15），与原版 SHP
 * 绘制一致。树木等大画布物件的像素往往只在画布上半，若把画布底边对到菱形中心，树脚会偏离所在格，看起来像种进水里；低桥 180×120 画布也会错位留出空隙。单元格高度按半个图块高度抬升屏幕
 * Y，地表、覆层、阴影、单位和建筑都使用所在格的高度；精灵遮挡排序以单元格脚点 {@code top.y() + elevationOffset - zAdjust * zoom}
 * 为基准，避免高画布精灵反而在同格或前排矮精灵之后绘制。
 */
public final class IsoSceneBuilder {

    /** 禁止实例化。 */
    private IsoSceneBuilder() {}

    /**
     * 按摄像机当前原点、缩放与视口尺寸把场景投影并裁剪成绘制计划，不修改摄像机状态。支持空白或全被裁剪的场景（返回空计划）。
     *
     * @param camera 摄像机，不得为 {@code null}
     * @param scene 场景，不得为 {@code null}
     * @param assets 资源表，不得为 {@code null}
     * @return 绘制计划，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws RenderException 若引用的资源或图块不存在
     */
    public static DrawPlan build(Camera camera, IsoScene scene, SceneAssets assets) {
        return build(camera, scene, assets, 0.0);
    }

    /**
     * 按摄像机当前状态与单调时钟秒数投影裁剪场景：若 {@link SpritePlacement} 绑定了 {@link SpriteAnimation}，则由 {@code
     * elapsedSeconds} 自动推进循环帧。
     *
     * @param camera 摄像机，不得为 {@code null}
     * @param scene 场景，不得为 {@code null}
     * @param assets 资源表，不得为 {@code null}
     * @param elapsedSeconds 自对局渲染开始以来的单调经过秒数
     * @return 绘制计划，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws RenderException 若引用的资源或图块不存在
     */
    public static DrawPlan build(
            Camera camera, IsoScene scene, SceneAssets assets, double elapsedSeconds) {
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(scene, "scene");
        Objects.requireNonNull(assets, "assets");
        if (scene.cells().isEmpty() && scene.sprites().isEmpty()) {
            return DrawPlan.builder().build();
        }
        DrawPlan.Builder plan = DrawPlan.builder();
        collectTerrain(camera, scene, assets, plan, null, true);
        collectSprites(camera, scene, assets, plan, null, true, elapsedSeconds);
        return plan.build();
    }

    /**
     * 生成绘制计划，把摄像机原点调整到让场景包围盒位于视口中心，并对超出视口的图元执行裁剪。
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
        collectTerrain(camera, scene, assets, null, bounds, false);
        collectSprites(camera, scene, assets, null, bounds, false, 0.0);
        camera.centerScreenBounds(bounds.minX, bounds.minY, bounds.maxX, bounds.maxY);
        DrawPlan.Builder plan = DrawPlan.builder();
        collectTerrain(camera, scene, assets, plan, null, true);
        collectSprites(camera, scene, assets, plan, null, true, 0.0);
        return plan.build();
    }

    /**
     * 生成绘制计划，把摄像机原点调整到让指定世界坐标（含高度）的菱形中心位于视口中心，并只保留与视口相交的地形与精灵。
     *
     * <p>不改变缩放，也不把整张地图缩小后塞进窗口。窗口比场景小时，只提交落在视口内的部分。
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
        collectTerrain(camera, scene, assets, plan, null, true);
        collectSprites(camera, scene, assets, plan, null, true, 0.0);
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
        collectTerrain(camera, scene, assets, null, bounds, false);
        collectSprites(camera, scene, assets, null, bounds, false, 0.0);
        return new ScreenBounds(bounds.minX, bounds.minY, bounds.maxX, bounds.maxY);
    }

    /**
     * 收集地形绘制项，按需执行视口 AABB 裁剪、更新包围盒并写入绘制计划。
     *
     * @param camera 摄像机
     * @param scene 场景
     * @param assets 资源
     * @param plan 可空的计划构建器
     * @param bounds 可空的包围盒
     * @param cullToViewport 是否按视口剔除不可见图块
     */
    private static void collectTerrain(
            Camera camera,
            IsoScene scene,
            SceneAssets assets,
            DrawPlan.Builder plan,
            Bounds bounds,
            boolean cullToViewport) {
        float zoom = camera.zoom();
        int viewportWidth = camera.viewportWidth();
        int viewportHeight = camera.viewportHeight();
        float[] rect = new float[4];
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
            tileScreenBounds(tile, cell.extraOnly(), screenX, screenY, zoom, rect);
            if (cullToViewport
                    && !IsoViewportCuller.intersectsViewport(
                            rect[0], rect[1], rect[2], rect[3], viewportWidth, viewportHeight)) {
                continue;
            }
            if (plan != null) {
                float sortY = screenY + camera.elevationOffset(cell.elevation());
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
                                cell.extraOnly(),
                                cell.tint()));
            }
            if (bounds != null) {
                bounds.include(rect[0], rect[1], rect[2], rect[3]);
            }
        }
    }

    /**
     * 计算与 {@link IndexedBitmap#fromTile(TmpTile, org.openra2.core.api.AssetId, boolean)}
     * 完全一致的屏幕覆盖矩形，避免在收集阶段分配像素数组。
     *
     * @param tile TMP 图块
     * @param extraOnly 是否只画附加立面
     * @param screenX 图块锚点屏幕 X
     * @param screenY 图块锚点屏幕 Y
     * @param zoom 缩放
     * @param out 长度为 4 的输出数组 {@code [left, top, width, height]}
     */
    private static void tileScreenBounds(
            TmpTile tile,
            boolean extraOnly,
            float screenX,
            float screenY,
            float zoom,
            float[] out) {
        if (extraOnly) {
            int originX = tile.extraX() - tile.cellX();
            int originY = tile.extraY() - tile.cellY();
            int width = Math.max(1, tile.extraWidth());
            int height = Math.max(1, tile.extraHeight());
            out[0] = screenX + originX * zoom;
            out[1] = screenY + originY * zoom;
            out[2] = width * zoom;
            out[3] = height * zoom;
            return;
        }
        int minX = 0;
        int minY = 0;
        int maxX = tile.width();
        int maxY = tile.height();
        if (tile.hasExtraGraphics()) {
            int relExtraX = tile.extraX() - tile.cellX();
            int relExtraY = tile.extraY() - tile.cellY();
            minX = Math.min(minX, relExtraX);
            minY = Math.min(minY, relExtraY);
            maxX = Math.max(maxX, relExtraX + tile.extraWidth());
            maxY = Math.max(maxY, relExtraY + tile.extraHeight());
        }
        out[0] = screenX + minX * zoom;
        out[1] = screenY + minY * zoom;
        out[2] = (maxX - minX) * zoom;
        out[3] = (maxY - minY) * zoom;
    }

    /**
     * 收集精灵绘制项，按需执行视口 AABB 裁剪、更新包围盒并写入绘制计划。
     *
     * @param camera 摄像机
     * @param scene 场景
     * @param assets 资源
     * @param plan 可空的计划构建器
     * @param bounds 可空的包围盒
     * @param cullToViewport 是否按视口剔除不可见精灵
     * @param elapsedSeconds 动画时钟经过秒数
     */
    private static void collectSprites(
            Camera camera,
            IsoScene scene,
            SceneAssets assets,
            DrawPlan.Builder plan,
            Bounds bounds,
            boolean cullToViewport,
            double elapsedSeconds) {
        float zoom = camera.zoom();
        boolean snapToPixels = zoom == Math.rint(zoom);
        int viewportWidth = camera.viewportWidth();
        int viewportHeight = camera.viewportHeight();
        for (SpritePlacement placement : scene.sprites()) {
            ShpSprite sprite = assets.sprite(placement.sprite());
            int frame =
                    placement.animation() != null
                            ? placement.animation().frameAt(elapsedSeconds, sprite.frameCount())
                            : placement.frame();
            float width = sprite.width(frame) * zoom;
            float height = sprite.height(frame) * zoom;
            ScreenPoint top =
                    camera.worldToScreen(
                            placement.worldX(), placement.worldY(), placement.elevation());
            float anchorX =
                    pixelStableComponent(
                            top.x(), width, placement.screenOffsetX(), zoom, snapToPixels);
            float anchorY =
                    pixelStableComponent(
                            top.y(), height, placement.screenOffsetY(), zoom, snapToPixels);
            if (cullToViewport
                    && !IsoViewportCuller.intersectsViewport(
                            anchorX, anchorY, width, height, viewportWidth, viewportHeight)) {
                continue;
            }
            if (plan != null) {
                float sortY =
                        top.y()
                                + camera.elevationOffset(placement.elevation())
                                - placement.zAdjust() * zoom;
                plan.addSprite(
                        new SpriteDraw(
                                placement.sprite(),
                                frame,
                                anchorX,
                                anchorY,
                                placement.z(),
                                placement.palette(),
                                SpriteDraw.NO_FACTION_COLOR,
                                sortY,
                                placement.blendMode(),
                                placement.opacity(),
                                placement.tint()));
            }
            if (bounds != null) {
                bounds.include(anchorX, anchorY, width, height);
            }
        }
    }

    /**
     * 计算精灵锚点：整数缩放只取整奇数尺寸造成的半纹素偏差，并保留屏幕坐标的小数部分。
     *
     * <p>摄像机原点已经对齐整数像素。若再把插值后的锚点四舍五入，慢速单位会连续数帧停在同一像素再跳 1px。非整数缩放保持亚像素，避免相邻黑幕拼出缝。
     *
     * @param screen 投影后的屏幕坐标分量
     * @param extent 该轴缩放后的精灵尺寸
     * @param screenOffset 额外屏幕偏移
     * @param zoom 缩放
     * @param snapToPixels 是否处于整数缩放
     * @return 绘制用锚点分量
     */
    static float pixelStableComponent(
            float screen, float extent, float screenOffset, float zoom, boolean snapToPixels) {
        if (!snapToPixels) {
            return screen - extent / 2.0f + screenOffset * zoom;
        }
        float fraction = screen - (float) Math.floor(screen);
        float aligned = (float) Math.floor(screen) - extent / 2.0f + screenOffset * zoom;
        return Math.round(aligned) + fraction;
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
