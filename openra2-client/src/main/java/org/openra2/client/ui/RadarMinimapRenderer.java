package org.openra2.client.ui;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.client.app.SelectionManager;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.FogView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.FixedConversions;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.DynamicSceneAssets;
import org.openra2.renderer.scene.FogVisibility;
import org.openra2.renderer.scene.RgbTint;
import org.openra2.renderer.scene.SceneAssets;
import org.openra2.sim.world.GridGameMap;

/**
 * 侧边栏内置实时雷达小地图光栅化与提交器。
 *
 * <p>每帧复用单块调色盘索引像素缓冲区，结合 {@link FogView} 黑幕/迷雾、{@link TmpTile} 雷达地形色、可见单位/建筑亮点以及当前 {@link Camera}
 * 世界视口白框更新动态 {@link ShpFile}，并通过 {@link DynamicSceneAssets} 递交至图集原位刷新，避免每帧分配新图集区域。
 */
public final class RadarMinimapRenderer {

    /** 雷达绘制深度：高于侧边栏底框（{@link RetailSidebarSkin#UI_Z}），低于弹窗或按钮高亮。 */
    public static final int RADAR_Z = RetailSidebarSkin.UI_Z + 12;

    private static final float HALF_TILE_W = Camera.CLASSIC_TILE_WIDTH * 0.5f;
    private static final float HALF_TILE_H = Camera.CLASSIC_TILE_HEIGHT * 0.5f;
    private static final int INNER_PADDING = 2;

    private byte[] buffer = new byte[0];
    private MapView cachedMap;
    private int cachedWidth = -1;
    private int cachedHeight = -1;
    private byte[] visibleTerrainColors = new byte[0];
    private byte[] fogTerrainColors = new byte[0];

    /**
     * 屏幕雷达像素反算得到的地图落点与世界聚焦坐标。
     *
     * @param cellX 逻辑网格 X
     * @param cellY 逻辑网格 Y
     * @param worldX 等距绘制世界 X
     * @param worldY 等距绘制世界 Y
     * @param elevation 该格地形高度等级
     */
    public record RadarPoint(int cellX, int cellY, float worldX, float worldY, int elevation) {}

    /** 小地图在缩放 1 下的等距投影与内框仿射参数。 */
    private record Layout(
            float minSX,
            float minSY,
            float scale,
            float offsetX,
            float offsetY,
            int innerLeft,
            int innerTop,
            int innerRight,
            int innerBottom) {}

    /** 构造实时雷达小地图渲染器。 */
    public RadarMinimapRenderer() {}

    /**
     * 更新实时雷达图像至 {@code dynamicUiAssets} 并在侧边栏可见雷达区提交一条绘制指令。
     *
     * @param builder UI 绘制计划构建器，不得为 {@code null}
     * @param dynamicUiAssets 动态 UI 资产表，不得为 {@code null}
     * @param current 当前逻辑帧世界快照，不得为 {@code null}
     * @param camera 当前主视口摄像机，不得为 {@code null}
     * @param scenario 可玩场景，不得为 {@code null}
     * @param selection 本地单位选择管理器，不得为 {@code null}
     * @param skin 当前侧边栏皮肤，不得为 {@code null}
     * @param worldViewportWidth 世界视口宽度（侧边栏左边界）
     * @param viewportHeight 窗口高度
     * @throws NullPointerException 若任一必选对象为 {@code null}
     */
    public void contribute(
            DrawPlan.Builder builder,
            DynamicSceneAssets dynamicUiAssets,
            WorldView current,
            Camera camera,
            PlayableScenario scenario,
            SelectionManager selection,
            SidebarSkin skin,
            int worldViewportWidth,
            int viewportHeight) {
        Objects.requireNonNull(skin, "skin");
        contribute(
                builder,
                dynamicUiAssets,
                current,
                camera,
                scenario,
                selection,
                skin.radarRect(worldViewportWidth, viewportHeight));
    }

    /**
     * 更新实时雷达图像至 {@code dynamicUiAssets} 并按给定缩放/屏幕雷达矩形提交绘制指令。
     *
     * @param builder UI 绘制计划构建器，不得为 {@code null}
     * @param dynamicUiAssets 动态 UI 资产表，不得为 {@code null}
     * @param current 当前逻辑帧世界快照，不得为 {@code null}
     * @param camera 当前主视口摄像机，不得为 {@code null}
     * @param scenario 可玩场景，不得为 {@code null}
     * @param selection 本地单位选择管理器，不得为 {@code null}
     * @param optRect 可选屏幕雷达矩形热区，不得为 {@code null}
     * @throws NullPointerException 若任一必选对象为 {@code null}
     */
    public void contribute(
            DrawPlan.Builder builder,
            DynamicSceneAssets dynamicUiAssets,
            WorldView current,
            Camera camera,
            PlayableScenario scenario,
            SelectionManager selection,
            Optional<SidebarSkin.RadarRect> optRect) {
        Objects.requireNonNull(builder, "builder");
        Objects.requireNonNull(dynamicUiAssets, "dynamicUiAssets");
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(scenario, "scenario");
        Objects.requireNonNull(selection, "selection");
        Objects.requireNonNull(optRect, "optRect");

        if (optRect.isEmpty()) {
            return;
        }
        SidebarSkin.RadarRect targetRect = optRect.get();
        int width = RadarMinimapAssets.DEFAULT_WIDTH;
        int height = RadarMinimapAssets.DEFAULT_HEIGHT;
        float spriteScale = 1.0f;
        SidebarSkin.RadarRect renderRect = targetRect;
        if (targetRect.width() != width || targetRect.height() != height) {
            spriteScale =
                    Math.min(
                            (float) targetRect.width() / width,
                            (float) targetRect.height() / height);
            renderRect = new SidebarSkin.RadarRect(targetRect.x(), targetRect.y(), width, height);
        }
        int size = width * height;
        if (buffer.length != size) {
            buffer = new byte[size];
        }

        MapView map = current.map();
        CellTerrainAppearance terrain = scenario.terrainAppearance();
        ensureTerrainColors(map, terrain, scenario.worldAssets());
        Layout layout = computeLayout(renderRect, map, terrain);

        Arrays.fill(buffer, (byte) RadarMinimapAssets.INDEX_BACKGROUND);
        drawBorder(width, height, (byte) RadarMinimapAssets.INDEX_BORDER);

        FogView fog = current.fog();
        int localPlayerId = scenario.localPlayerId();
        int mapW = map.width();
        int mapH = map.height();
        float invScale = 1.0f / layout.scale();
        for (int ly = layout.innerTop(); ly < layout.innerBottom(); ly++) {
            float sy = layout.minSY() + (ly + 0.5f - layout.offsetY()) * invScale;
            float syTerm = sy / HALF_TILE_H;
            int rowOffset = ly * width;
            for (int lx = layout.innerLeft(); lx < layout.innerRight(); lx++) {
                float sx = layout.minSX() + (lx + 0.5f - layout.offsetX()) * invScale;
                float sxTerm = sx / HALF_TILE_W;
                float wx = 0.5f * (sxTerm + syTerm);
                float wy = 0.5f * (syTerm - sxTerm);
                int cellX;
                int cellY;
                if (terrain == null) {
                    cellX = (int) Math.floor(wx);
                    cellY = (int) Math.floor(wy);
                } else {
                    cellX = Math.round(terrain.cellXFromWorld(wx - 0.5f, wy - 0.5f));
                    cellY = Math.round(terrain.cellYFromWorld(wx - 0.5f, wy - 0.5f));
                }
                if (cellX < 0 || cellX >= mapW || cellY < 0 || cellY >= mapH) {
                    continue;
                }
                if (!fog.isExplored(localPlayerId, cellX, cellY)) {
                    buffer[rowOffset + lx] = (byte) RadarMinimapAssets.INDEX_SHROUD;
                } else if (fog.isVisible(localPlayerId, cellX, cellY)) {
                    buffer[rowOffset + lx] = visibleTerrainColors[cellY * mapW + cellX];
                } else {
                    buffer[rowOffset + lx] = fogTerrainColors[cellY * mapW + cellX];
                }
            }
        }

        Rules rules = scenario.rules();
        int[] entityIds = current.entityIds();
        for (int i = 0; i < entityIds.length; i++) {
            EntityView entity = current.entity(entityIds[i]);
            boolean isStructure =
                    rules.hasUnit(entity.typeId()) && rules.unit(entity.typeId()).isStructure();
            if (!FogVisibility.isEntityVisible(current, localPlayerId, entity, isStructure)) {
                continue;
            }
            int fpW = entity.footprintWidth();
            int fpH = entity.footprintHeight();
            float gx =
                    (fpW == 1 && fpH == 1)
                            ? FixedConversions.toFloat(entity.x())
                            : entity.occupiedCellX() + (fpW - 1) * 0.5f;
            float gy =
                    (fpW == 1 && fpH == 1)
                            ? FixedConversions.toFloat(entity.y())
                            : entity.occupiedCellY() + (fpH - 1) * 0.5f;
            float wx = (terrain == null ? gx : terrain.displayX(gx, gy)) + 0.5f;
            float wy = (terrain == null ? gy : terrain.displayY(gx, gy)) + 0.5f;
            float sx = (wx - wy) * HALF_TILE_W;
            float sy = (wx + wy) * HALF_TILE_H;
            int px = Math.round(layout.offsetX() + (sx - layout.minSX()) * layout.scale());
            int py = Math.round(layout.offsetY() + (sy - layout.minSY()) * layout.scale());
            byte color;
            if (entity.ownerId() == localPlayerId) {
                color =
                        selection.isSelected(entity.id())
                                ? (byte) RadarMinimapAssets.INDEX_FRIENDLY_SELECTED
                                : (byte) RadarMinimapAssets.INDEX_FRIENDLY;
            } else {
                color = (byte) RadarMinimapAssets.INDEX_ENEMY;
            }
            stampDot(width, layout, px, py, color);
        }

        drawViewportFrame(width, layout, camera);

        ShpFile radarSprite =
                ShpFile.ofFrames(
                        RadarMinimapAssets.RADAR_SPRITE_ID, width, height, List.of(buffer));
        dynamicUiAssets.putDynamicSprite(radarSprite);
        builder.addSprite(
                new SpriteDraw(
                        RadarMinimapAssets.RADAR_SPRITE_ID,
                        0,
                        (float) targetRect.x(),
                        (float) targetRect.y(),
                        RADAR_Z,
                        RadarMinimapAssets.RADAR_PALETTE_ID,
                        SpriteDraw.NO_FACTION_COLOR,
                        (float) targetRect.y(),
                        BlendMode.OPAQUE,
                        1.0f,
                        RgbTint.NEUTRAL,
                        spriteScale));
    }

    /**
     * 将屏幕坐标按给定雷达热区映射回地图单元格与世界聚焦位置。
     *
     * @param rect 雷达绘制热区，不得为 {@code null}
     * @param map 地图视图，不得为 {@code null}
     * @param terrain 可选逐格地形外观
     * @param screenX 屏幕 X 坐标（像素）
     * @param screenY 屏幕 Y 坐标（像素）
     * @param clampToBounds 为 {@code true} 时将落点钳制至地图合法格范围
     * @return 映射落点；若未钳制且超出地图界限则返回空
     * @throws NullPointerException 若 {@code rect} 或 {@code map} 为 {@code null}
     */
    public static Optional<RadarPoint> screenToMap(
            SidebarSkin.RadarRect rect,
            MapView map,
            CellTerrainAppearance terrain,
            float screenX,
            float screenY,
            boolean clampToBounds) {
        Objects.requireNonNull(rect, "rect");
        Objects.requireNonNull(map, "map");
        Layout layout = computeLayout(rect, map, terrain);
        float localX = screenX - rect.x();
        float localY = screenY - rect.y();
        if (clampToBounds) {
            localX =
                    clamp(
                            localX,
                            layout.innerLeft(),
                            Math.max(layout.innerLeft(), layout.innerRight() - 0.001f));
            localY =
                    clamp(
                            localY,
                            layout.innerTop(),
                            Math.max(layout.innerTop(), layout.innerBottom() - 0.001f));
        }
        float sx = layout.minSX() + (localX - layout.offsetX()) / layout.scale();
        float sy = layout.minSY() + (localY - layout.offsetY()) / layout.scale();
        float wx = 0.5f * (sx / HALF_TILE_W + sy / HALF_TILE_H);
        float wy = 0.5f * (sy / HALF_TILE_H - sx / HALF_TILE_W);
        int cellX;
        int cellY;
        if (terrain == null) {
            cellX = (int) Math.floor(wx);
            cellY = (int) Math.floor(wy);
        } else {
            cellX = Math.round(terrain.cellXFromWorld(wx - 0.5f, wy - 0.5f));
            cellY = Math.round(terrain.cellYFromWorld(wx - 0.5f, wy - 0.5f));
        }
        if (clampToBounds) {
            cellX = Math.max(0, Math.min(map.width() - 1, cellX));
            cellY = Math.max(0, Math.min(map.height() - 1, cellY));
        } else if (!map.inBounds(cellX, cellY)) {
            return Optional.empty();
        }
        float worldX = terrain == null ? cellX : terrain.displayX(cellX, cellY);
        float worldY = terrain == null ? cellY : terrain.displayY(cellX, cellY);
        int elevation =
                terrain == null
                        ? 0
                        : terrain.placement(cellX, cellY).map(CellPlacement::elevation).orElse(0);
        return Optional.of(new RadarPoint(cellX, cellY, worldX, worldY, elevation));
    }

    /** 懒加载并缓存整张地图的视野内/迷雾态雷达地形调色盘索引。 */
    private void ensureTerrainColors(
            MapView map, CellTerrainAppearance terrain, SceneAssets worldAssets) {
        int mapW = map.width();
        int mapH = map.height();
        if (cachedMap == map && cachedWidth == mapW && cachedHeight == mapH) {
            return;
        }
        int total = mapW * mapH;
        visibleTerrainColors = new byte[total];
        fogTerrainColors = new byte[total];
        for (int cy = 0; cy < mapH; cy++) {
            for (int cx = 0; cx < mapW; cx++) {
                int idx = cy * mapW + cx;
                int terrainId = map.terrainId(cx, cy);
                if (terrainId == GridGameMap.ORE_TERRAIN_ID) {
                    visibleTerrainColors[idx] = (byte) RadarMinimapAssets.INDEX_ORE_VISIBLE;
                    fogTerrainColors[idx] = (byte) RadarMinimapAssets.INDEX_ORE_FOG;
                    continue;
                }
                byte vis = 0;
                byte fogCol = 0;
                if (terrain != null) {
                    Optional<CellPlacement> placement = terrain.placement(cx, cy);
                    if (placement.isPresent()) {
                        CellPlacement p = placement.get();
                        Optional<TmpTile> tile =
                                lookupTile(worldAssets, p.tileset(), p.tileColumn(), p.tileRow());
                        if (tile.isPresent()) {
                            TmpTile t = tile.get();
                            int r = (t.radarLeftRed() + t.radarRightRed()) >>> 1;
                            int g = (t.radarLeftGreen() + t.radarRightGreen()) >>> 1;
                            int b = (t.radarLeftBlue() + t.radarRightBlue()) >>> 1;
                            if (r + g + b > 0) {
                                vis = RadarMinimapAssets.quantizeRgb(r, g, b);
                                fogCol =
                                        RadarMinimapAssets.quantizeRgb(
                                                (r * 55) / 100, (g * 55) / 100, (b * 55) / 100);
                            }
                        }
                    }
                }
                if (vis == 0) {
                    if (terrainId == GridGameMap.BLOCKED_TERRAIN_ID) {
                        vis = (byte) RadarMinimapAssets.INDEX_BLOCKED_VISIBLE;
                        fogCol = (byte) RadarMinimapAssets.INDEX_BLOCKED_FOG;
                    } else {
                        vis = (byte) RadarMinimapAssets.INDEX_CLEAR_VISIBLE;
                        fogCol = (byte) RadarMinimapAssets.INDEX_CLEAR_FOG;
                    }
                }
                visibleTerrainColors[idx] = vis;
                fogTerrainColors[idx] = fogCol;
            }
        }
        cachedMap = map;
        cachedWidth = mapW;
        cachedHeight = mapH;
    }

    /** 安全读取地形图块信息；缺失模板时不抛出异常以便测试与回退地形正常工作。 */
    private static Optional<TmpTile> lookupTile(
            SceneAssets assets, AssetId tilesetId, int column, int row) {
        try {
            TmpFile tmp = assets.tileset(tilesetId);
            if (column >= 0 && column < tmp.tilesX() && row >= 0 && row < tmp.tilesY()) {
                return tmp.tileAt(column, row);
            }
            return Optional.empty();
        } catch (RenderException exception) {
            return Optional.empty();
        }
    }

    /** 按地图四角计算等距雷达包络及适配内框的均匀缩放和居中偏移。 */
    private static Layout computeLayout(
            SidebarSkin.RadarRect rect, MapView map, CellTerrainAppearance terrain) {
        int maxW = Math.max(0, map.width() - 1);
        int maxH = Math.max(0, map.height() - 1);
        int[] cornerX = {0, maxW, 0, maxW};
        int[] cornerY = {0, 0, maxH, maxH};
        float minSX = Float.POSITIVE_INFINITY;
        float minSY = Float.POSITIVE_INFINITY;
        float maxSX = Float.NEGATIVE_INFINITY;
        float maxSY = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; i++) {
            float wx =
                    (terrain == null ? cornerX[i] : terrain.displayX(cornerX[i], cornerY[i]))
                            + 0.5f;
            float wy =
                    (terrain == null ? cornerY[i] : terrain.displayY(cornerX[i], cornerY[i]))
                            + 0.5f;
            float sx = (wx - wy) * HALF_TILE_W;
            float sy = (wx + wy) * HALF_TILE_H;
            minSX = Math.min(minSX, sx);
            maxSX = Math.max(maxSX, sx);
            minSY = Math.min(minSY, sy);
            maxSY = Math.max(maxSY, sy);
        }
        minSX -= HALF_TILE_W;
        maxSX += HALF_TILE_W;
        minSY -= HALF_TILE_H;
        maxSY += HALF_TILE_H;

        int innerLeft = Math.min(INNER_PADDING, rect.width() / 2);
        int innerTop = Math.min(INNER_PADDING, rect.height() / 2);
        int innerRight = Math.max(innerLeft + 1, rect.width() - innerLeft);
        int innerBottom = Math.max(innerTop + 1, rect.height() - innerTop);
        int innerW = innerRight - innerLeft;
        int innerH = innerBottom - innerTop;
        float spanX = Math.max(1.0f, maxSX - minSX);
        float spanY = Math.max(1.0f, maxSY - minSY);
        float scale = Math.min(innerW / spanX, innerH / spanY);
        float offsetX = innerLeft + (innerW - spanX * scale) * 0.5f;
        float offsetY = innerTop + (innerH - spanY * scale) * 0.5f;
        return new Layout(
                minSX,
                minSY,
                scale,
                offsetX,
                offsetY,
                innerLeft,
                innerTop,
                innerRight,
                innerBottom);
    }

    /** 绘制 1 像素边框。 */
    private void drawBorder(int width, int height, byte borderColor) {
        int bottomOffset = (height - 1) * width;
        for (int x = 0; x < width; x++) {
            buffer[x] = borderColor;
            buffer[bottomOffset + x] = borderColor;
        }
        for (int y = 0; y < height; y++) {
            int row = y * width;
            buffer[row] = borderColor;
            buffer[row + width - 1] = borderColor;
        }
    }

    /** 在雷达内框绘制 2×2 实体高亮圆点（不越出内框边界）。 */
    private void stampDot(int width, Layout layout, int px, int py, byte color) {
        if (px < layout.innerLeft()
                || px >= layout.innerRight()
                || py < layout.innerTop()
                || py >= layout.innerBottom()) {
            return;
        }
        int x1 = Math.min(layout.innerRight() - 1, px + 1);
        int y1 = Math.min(layout.innerBottom() - 1, py + 1);
        buffer[py * width + px] = color;
        buffer[py * width + x1] = color;
        buffer[y1 * width + px] = color;
        buffer[y1 * width + x1] = color;
    }

    /** 绘制当前摄像机世界视口对应的 1 像素白色矩形指示框。 */
    private void drawViewportFrame(int width, Layout layout, Camera camera) {
        float zoom = camera.zoom();
        float camMinSX = camera.originX() / zoom;
        float camMinSY = camera.originY() / zoom;
        float camMaxSX = (camera.originX() + camera.viewportWidth()) / zoom;
        float camMaxSY = (camera.originY() + camera.viewportHeight()) / zoom;

        int rawLeft = Math.round(layout.offsetX() + (camMinSX - layout.minSX()) * layout.scale());
        int rawTop = Math.round(layout.offsetY() + (camMinSY - layout.minSY()) * layout.scale());
        int rawRight = Math.round(layout.offsetX() + (camMaxSX - layout.minSX()) * layout.scale());
        int rawBottom = Math.round(layout.offsetY() + (camMaxSY - layout.minSY()) * layout.scale());

        int left = clampInt(rawLeft, layout.innerLeft(), layout.innerRight() - 1);
        int top = clampInt(rawTop, layout.innerTop(), layout.innerBottom() - 1);
        int right = clampInt(Math.max(left, rawRight), layout.innerLeft(), layout.innerRight() - 1);
        int bottom =
                clampInt(Math.max(top, rawBottom), layout.innerTop(), layout.innerBottom() - 1);

        byte color = (byte) RadarMinimapAssets.INDEX_VIEWPORT;
        for (int x = left; x <= right; x++) {
            buffer[top * width + x] = color;
            buffer[bottom * width + x] = color;
        }
        for (int y = top; y <= bottom; y++) {
            int row = y * width;
            buffer[row + left] = color;
            buffer[row + right] = color;
        }
    }

    /** 钳制浮点区间。 */
    private static float clamp(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    /** 钳制整数区间。 */
    private static int clampInt(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
