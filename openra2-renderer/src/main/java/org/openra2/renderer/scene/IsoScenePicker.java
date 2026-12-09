package org.openra2.renderer.scene;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.WorldPoint;

/**
 * 纯只读等距场景拾取与实体屏幕投影工具。
 *
 * <p>支持基于高度等级的高原/悬崖逆投影单元格拾取、插值实体屏幕包围框计算，以及结合 SHP 非透明像素命中和前后遮挡深度排序（Painter's order）的实体精准点选。不引用
 * {@code openra2-simulation} 或任何窗口实现。
 */
public final class IsoScenePicker {

    private static final float SORT_Y_TIE_EPSILON_PIXELS = 2.0f;

    /** 禁止实例化。 */
    private IsoScenePicker() {}

    /**
     * 高度感知单元格拾取结果。
     *
     * @param cellX 逻辑网格 X 坐标
     * @param cellY 逻辑网格 Y 坐标
     * @param elevation 该单元格的高度等级
     */
    public record PickedCell(int cellX, int cellY, int elevation) {}

    /**
     * 光标所在的连续格坐标，整数落在该格菱形中心。
     *
     * <p>放置预览要用小数而不是先取整再减半宽，否则偶数占地的中心永远偏在光标东南。
     *
     * @param cellX 连续矩形网格 X，整数表示该格菱形中心
     * @param cellY 连续矩形网格 Y，整数表示该格菱形中心
     * @param elevation 命中平面的高度等级
     */
    public record CursorCell(float cellX, float cellY, int elevation) {}

    /**
     * 实体在当前视口内的屏幕空间包围盒与排序锚点。
     *
     * @param left 包围盒左边界（像素）
     * @param top 包围盒上边界（像素）
     * @param width 包围盒宽度（像素），非负
     * @param height 包围盒高度（像素），非负
     * @param centerX 中心 X（像素）
     * @param centerY 中心 Y（像素）
     * @param sortY 用于前景优先判定的脚点屏幕排序 Y
     */
    public record ScreenBox(
            float left,
            float top,
            float width,
            float height,
            float centerX,
            float centerY,
            float sortY) {

        /**
         * 校验尺寸与有限数值约束。
         *
         * @throws IllegalArgumentException 若宽高为负或存在非有限值
         */
        public ScreenBox {
            if (!Float.isFinite(left)
                    || !Float.isFinite(top)
                    || !Float.isFinite(width)
                    || !Float.isFinite(height)
                    || !Float.isFinite(centerX)
                    || !Float.isFinite(centerY)
                    || !Float.isFinite(sortY)
                    || width < 0.0f
                    || height < 0.0f) {
                throw new IllegalArgumentException(
                        "无效屏幕包围盒: " + left + "," + top + " " + width + "x" + height);
            }
        }

        /**
         * 判断指定屏幕坐标是否落入本包围盒（闭区间）。
         *
         * @param x 屏幕 X
         * @param y 屏幕 Y
         * @return 若命中返回 {@code true}
         */
        public boolean contains(float x, float y) {
            return x >= left && x <= left + width && y >= top && y <= top + height;
        }

        /**
         * 判断本包围盒是否与给定规范化矩形相交。
         *
         * @param minX 矩形左缘
         * @param minY 矩形上缘
         * @param maxX 矩形右缘
         * @param maxY 矩形下缘
         * @return 若存在交集返回 {@code true}
         */
        public boolean intersects(float minX, float minY, float maxX, float maxY) {
            return left + width >= minX && left <= maxX && top + height >= minY && top <= maxY;
        }
    }

    /**
     * 存活实体的屏幕投影信息，用于框选、点击拾取与 HUD 选框/血条绘制。
     *
     * @param entityId 实体标识
     * @param ownerId 所属玩家标识
     * @param typeId 单位类型标识
     * @param health 当前生命值
     * @param maxHealth 生命值上限
     * @param box 屏幕包围盒，不得为 {@code null}
     */
    public record EntityScreenBounds(
            int entityId, int ownerId, int typeId, int health, int maxHealth, ScreenBox box) {

        /**
         * 校验包围盒非空。
         *
         * @throws NullPointerException 若 {@code box} 为 {@code null}
         */
        public EntityScreenBounds {
            Objects.requireNonNull(box, "box");
        }
    }

    /** 带渲染帧矩形及占格矩形的内部投影项。 */
    private record ProjectedSprite(
            EntityScreenBounds bounds,
            ShpSprite sprite,
            int frame,
            float spriteLeft,
            float spriteTop,
            float spriteWidth,
            float spriteHeight,
            boolean multiCell,
            int originX,
            int originY,
            int fpWidth,
            int fpHeight) {}

    /**
     * 从最高可能海拔向下扫描，反投屏幕坐标至对应的地图单元格，避免被前景高地遮挡的后方低地误抢命中。
     *
     * @param camera 已定位摄像机，不得为 {@code null}
     * @param map 地图只读视图，不得为 {@code null}
     * @param terrain 可选逐格地形外观；为 {@code null} 时使用直接平地网格映射
     * @param screenX 屏幕 X 坐标
     * @param screenY 屏幕 Y 坐标
     * @return 命中的单元格与高度；未命中任何有效图内格时为空
     * @throws NullPointerException 若 {@code camera} 或 {@code map} 为 {@code null}
     */
    public static Optional<PickedCell> pickCell(
            Camera camera,
            MapView map,
            CellTerrainAppearance terrain,
            float screenX,
            float screenY) {
        return cursorCell(camera, map, terrain, screenX, screenY)
                .map(
                        cursor ->
                                new PickedCell(
                                        Math.round(cursor.cellX()),
                                        Math.round(cursor.cellY()),
                                        cursor.elevation()));
    }

    /**
     * 从最高可能海拔向下扫描，反投屏幕坐标至连续格坐标。
     *
     * <p>与 {@link #pickCell} 使用同一高度扫描。整数部分是菱形中心所在格，小数保留光标在格内的位置，供偶数占地把预览中心对准光标。
     *
     * @param camera 已定位摄像机，不得为 {@code null}
     * @param map 地图只读视图，不得为 {@code null}
     * @param terrain 可选逐格地形外观；为 {@code null} 时使用直接平地网格映射
     * @param screenX 屏幕 X 坐标
     * @param screenY 屏幕 Y 坐标
     * @return 命中的连续格坐标与高度；未命中任何有效图内格时为空
     * @throws NullPointerException 若 {@code camera} 或 {@code map} 为 {@code null}
     */
    public static Optional<CursorCell> cursorCell(
            Camera camera,
            MapView map,
            CellTerrainAppearance terrain,
            float screenX,
            float screenY) {
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(map, "map");
        int maxElevation = terrain == null ? 0 : terrain.maxElevation();
        ScreenPoint screen = new ScreenPoint(screenX, screenY);
        for (int elevation = maxElevation; elevation >= 0; elevation--) {
            WorldPoint world = camera.screenToWorld(screen, elevation);
            float cellX;
            float cellY;
            if (terrain == null) {
                cellX = world.x() - 0.5f;
                cellY = world.y() - 0.5f;
            } else {
                cellX = terrain.cellXFromWorld(world.x() - 0.5f, world.y() - 0.5f);
                cellY = terrain.cellYFromWorld(world.x() - 0.5f, world.y() - 0.5f);
            }
            int snappedX = Math.round(cellX);
            int snappedY = Math.round(cellY);
            if (map.inBounds(snappedX, snappedY)) {
                int cellElevation = elevationAt(terrain, snappedX, snappedY);
                if (cellElevation >= elevation) {
                    return Optional.of(new CursorCell(cellX, cellY, cellElevation));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * 计算两帧插值下所有存活实体的屏幕包围盒，供框选与 HUD 叠加层复用（不按迷雾裁剪）。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 插值系数，位于 {@code [0, 1]}
     * @param camera 已定位摄像机，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @param assets 场景资产表，不得为 {@code null}
     * @param terrain 可选逐格地形外观
     * @return 按快照实体遍历顺序返回的投影列表，永不为 {@code null}
     * @throws NullPointerException 若必选参数为 {@code null}
     */
    public static List<EntityScreenBounds> projectEntities(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            IsoSceneBinding binding,
            SceneAssets assets,
            CellTerrainAppearance terrain) {
        return projectEntities(
                previous,
                current,
                alpha,
                camera,
                binding,
                assets,
                terrain,
                FogRenderOptions.disabled());
    }

    /**
     * 计算两帧插值下对观察者可见的存活实体屏幕包围盒，供迷雾感知框选与 HUD 叠加层复用。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 插值系数，位于 {@code [0, 1]}
     * @param camera 已定位摄像机，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @param assets 场景资产表，不得为 {@code null}
     * @param terrain 可选逐格地形外观
     * @param fogOptions 可选迷雾过滤策略；为 {@code null} 或未启用时保留全部实体
     * @return 按快照实体遍历顺序返回的可见实体投影列表，永不为 {@code null}
     * @throws NullPointerException 若必选参数为 {@code null}
     */
    public static List<EntityScreenBounds> projectEntities(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            IsoSceneBinding binding,
            SceneAssets assets,
            CellTerrainAppearance terrain,
            FogRenderOptions fogOptions) {
        List<ProjectedSprite> projected =
                computeProjectedSprites(
                        previous, current, alpha, camera, binding, assets, terrain, fogOptions);
        List<EntityScreenBounds> result = new ArrayList<>(projected.size());
        for (int i = 0; i < projected.size(); i++) {
            result.add(projected.get(i).bounds());
        }
        return List.copyOf(result);
    }

    /**
     * 按屏幕上指定点拾取最靠前的存活实体；优先比对包围盒与 SHP 非透明像素，未直接命中时回退到所在单元格占用者。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 插值系数，位于 {@code [0, 1]}
     * @param camera 已定位摄像机，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @param assets 场景资产表，不得为 {@code null}
     * @param terrain 可选逐格地形外观
     * @param screenX 屏幕 X 坐标
     * @param screenY 屏幕 Y 坐标
     * @return 命中的实体标识；未命中任何实体时为空
     * @throws NullPointerException 若必选参数为 {@code null}
     */
    public static OptionalInt pickEntity(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            IsoSceneBinding binding,
            SceneAssets assets,
            CellTerrainAppearance terrain,
            float screenX,
            float screenY) {
        return pickEntity(
                previous,
                current,
                alpha,
                camera,
                binding,
                assets,
                terrain,
                FogRenderOptions.disabled(),
                screenX,
                screenY);
    }

    /**
     * 按屏幕上指定点在观察者迷雾可见范围内拾取最靠前的存活实体；被战争迷雾或黑幕遮蔽的非己方可移动目标不会被命中。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 插值系数，位于 {@code [0, 1]}
     * @param camera 已定位摄像机，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @param assets 场景资产表，不得为 {@code null}
     * @param terrain 可选逐格地形外观
     * @param fogOptions 可选迷雾过滤策略；为 {@code null} 或未启用时不按迷雾过滤
     * @param screenX 屏幕 X 坐标
     * @param screenY 屏幕 Y 坐标
     * @return 命中的实体标识；未命中任何可见实体时为空
     * @throws NullPointerException 若必选参数为 {@code null}
     */
    public static OptionalInt pickEntity(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            IsoSceneBinding binding,
            SceneAssets assets,
            CellTerrainAppearance terrain,
            FogRenderOptions fogOptions,
            float screenX,
            float screenY) {
        List<ProjectedSprite> projected =
                computeProjectedSprites(
                        previous, current, alpha, camera, binding, assets, terrain, fogOptions);
        Optional<PickedCell> cellHit = pickCell(camera, current.map(), terrain, screenX, screenY);
        ProjectedSprite best = null;
        float bestDistSq = Float.POSITIVE_INFINITY;
        for (int i = 0; i < projected.size(); i++) {
            ProjectedSprite candidate = projected.get(i);
            if (!hitsCandidate(candidate, cellHit, screenX, screenY)) {
                continue;
            }
            ScreenBox box = candidate.bounds().box();
            float dx = screenX - box.centerX();
            float dy = screenY - box.centerY();
            float distSq = dx * dx + dy * dy;
            if (isBetterHit(candidate, distSq, best, bestDistSq)) {
                best = candidate;
                bestDistSq = distSq;
            }
        }
        if (best != null) {
            return OptionalInt.of(best.bounds().entityId());
        }
        if (cellHit.isPresent()) {
            PickedCell picked = cellHit.get();
            if (current.map().isOccupied(picked.cellX(), picked.cellY())) {
                int occupantId = current.map().occupantId(picked.cellX(), picked.cellY());
                if (occupantId != MapView.NO_ENTITY
                        && Arrays.binarySearch(current.entityIds(), occupantId) >= 0) {
                    EntityView occupant = current.entity(occupantId);
                    if (occupant.isAlive() && isEntityVisible(current, occupant, fogOptions)) {
                        return OptionalInt.of(occupantId);
                    }
                }
            }
        }
        return OptionalInt.empty();
    }

    /** 计算全部可见存活实体的屏幕框及 SHP 像素绘制框。 */
    private static List<ProjectedSprite> computeProjectedSprites(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            IsoSceneBinding binding,
            SceneAssets assets,
            CellTerrainAppearance terrain,
            FogRenderOptions fogOptions) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(binding, "binding");
        Objects.requireNonNull(assets, "assets");
        List<WorldViewInterpolator.InterpolatedEntity> interpolated =
                WorldViewInterpolator.interpolateEntities(previous, current, alpha);
        List<ProjectedSprite> projected = new ArrayList<>(interpolated.size());
        float zoom = camera.zoom();
        for (int i = 0; i < interpolated.size(); i++) {
            WorldViewInterpolator.InterpolatedEntity item = interpolated.get(i);
            EntityView entity = item.entity();
            if (!isEntityVisible(current, entity, fogOptions)) {
                continue;
            }
            int fpWidth = entity.footprintWidth();
            int fpHeight = entity.footprintHeight();
            float rectX =
                    (fpWidth == 1 && fpHeight == 1)
                            ? item.x()
                            : entity.occupiedCellX() + (fpWidth - 1) * 0.5f;
            float rectY =
                    (fpWidth == 1 && fpHeight == 1)
                            ? item.y()
                            : entity.occupiedCellY() + (fpHeight - 1) * 0.5f;
            // 单格实体与渲染端一致地绘制在所占菱形中心，多格建筑沿用占地中心格顶点约定。
            float centreOffset =
                    (fpWidth == 1 && fpHeight == 1)
                            ? WorldViewIsoScene.UNIT_DISPLAY_CENTRE_OFFSET
                            : 0.0f;
            float worldX =
                    (terrain == null ? rectX : terrain.displayX(rectX, rectY)) + centreOffset;
            float worldY =
                    (terrain == null ? rectY : terrain.displayY(rectX, rectY)) + centreOffset;
            int elevation = elevationAt(terrain, Math.round(rectX), Math.round(rectY));
            ScreenPoint anchor = camera.worldToScreen(worldX, worldY, elevation);
            float sortY = anchor.y() + camera.elevationOffset(elevation);

            IsoSceneBinding.SpriteChoice choice = binding.choiceFor(entity);
            ShpSprite sprite = assets.sprite(choice.sprite());
            int frame = Math.min(choice.frame(), Math.max(0, sprite.frameCount() - 1));
            float spriteWidth = sprite.width(frame) * zoom;
            float spriteHeight = sprite.height(frame) * zoom;
            // 多格建筑与 WorldViewIsoScene 一致：画布中心在占地中心格菱形顶点，再叠加该类型屏幕偏移。
            boolean multiCellSprite = fpWidth > 1 || fpHeight > 1;
            float spriteLeft =
                    anchor.x()
                            - spriteWidth / 2.0f
                            + (multiCellSprite ? choice.screenOffsetX() * zoom : 0.0f);
            float spriteTop =
                    anchor.y()
                            - spriteHeight / 2.0f
                            + (multiCellSprite ? choice.screenOffsetY() * zoom : 0.0f);

            ScreenBox box =
                    computeSelectionBox(
                            entity, fpWidth, fpHeight, elevation, anchor, sortY, camera, terrain);
            EntityScreenBounds bounds =
                    new EntityScreenBounds(
                            entity.id(),
                            entity.ownerId(),
                            entity.typeId(),
                            entity.health(),
                            entity.maxHealth(),
                            box);
            projected.add(
                    new ProjectedSprite(
                            bounds,
                            sprite,
                            frame,
                            spriteLeft,
                            spriteTop,
                            spriteWidth,
                            spriteHeight,
                            fpWidth > 1 || fpHeight > 1,
                            entity.occupiedCellX(),
                            entity.occupiedCellY(),
                            fpWidth,
                            fpHeight));
        }
        return projected;
    }

    /** 为单体或多格建筑计算统一而稳定易点的屏幕包围盒。 */
    private static ScreenBox computeSelectionBox(
            EntityView entity,
            int fpWidth,
            int fpHeight,
            int elevation,
            ScreenPoint anchor,
            float sortY,
            Camera camera,
            CellTerrainAppearance terrain) {
        float zoom = camera.zoom();
        if (fpWidth == 1 && fpHeight == 1) {
            float boxWidth = Math.max(18.0f, 28.0f * zoom);
            float boxHeight = Math.max(18.0f, 26.0f * zoom);
            float left = anchor.x() - boxWidth / 2.0f;
            float top = anchor.y() - boxHeight / 2.0f;
            return new ScreenBox(left, top, boxWidth, boxHeight, anchor.x(), anchor.y(), sortY);
        }
        int originX = entity.occupiedCellX();
        int originY = entity.occupiedCellY();
        int maxCornerX = originX + fpWidth - 1;
        int maxCornerY = originY + fpHeight - 1;
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        int[] cornerXs = {originX, maxCornerX, originX, maxCornerX};
        int[] cornerYs = {originY, originY, maxCornerY, maxCornerY};
        for (int i = 0; i < 4; i++) {
            float wx = terrain == null ? cornerXs[i] : terrain.displayX(cornerXs[i], cornerYs[i]);
            float wy = terrain == null ? cornerYs[i] : terrain.displayY(cornerXs[i], cornerYs[i]);
            ScreenPoint pt = camera.worldToScreen(wx, wy, elevation);
            minX = Math.min(minX, pt.x());
            minY = Math.min(minY, pt.y());
            maxX = Math.max(maxX, pt.x());
            maxY = Math.max(maxY, pt.y());
        }
        float padX = (camera.tileWidth() * 0.5f) * zoom;
        float padY = (camera.tileHeight() * 0.5f) * zoom;
        float left = minX - padX;
        float top = minY;
        float width = Math.max(36.0f * zoom, (maxX - minX) + 2.0f * padX);
        float height = Math.max(28.0f * zoom, (maxY - minY) + 2.0f * padY);
        float centerX = left + width / 2.0f;
        float centerY = top + height / 2.0f;
        return new ScreenBox(left, top, width, height, centerX, centerY, sortY);
    }

    /** 判定点选坐标是否命中候选实体：1×1 单位使用包围盒与精灵像素，多格建筑使用精灵非透明像素或占格命中以避免边角虚框抢占邻格单位。 */
    private static boolean hitsCandidate(
            ProjectedSprite candidate, Optional<PickedCell> cellHit, float screenX, float screenY) {
        if (!candidate.multiCell()) {
            return candidate.bounds().box().contains(screenX, screenY)
                    || hitsSpritePixel(candidate, screenX, screenY);
        }
        if (hitsSpritePixel(candidate, screenX, screenY)) {
            return true;
        }
        if (cellHit.isPresent()) {
            PickedCell picked = cellHit.get();
            return picked.cellX() >= candidate.originX()
                    && picked.cellX() < candidate.originX() + candidate.fpWidth()
                    && picked.cellY() >= candidate.originY()
                    && picked.cellY() < candidate.originY() + candidate.fpHeight();
        }
        return false;
    }

    /** 判定点选坐标是否落入实体精灵帧的非透明像素中。 */
    private static boolean hitsSpritePixel(
            ProjectedSprite candidate, float screenX, float screenY) {
        if (screenX < candidate.spriteLeft()
                || screenX >= candidate.spriteLeft() + candidate.spriteWidth()
                || screenY < candidate.spriteTop()
                || screenY >= candidate.spriteTop() + candidate.spriteHeight()) {
            return false;
        }
        int frameW = candidate.sprite().width(candidate.frame());
        int frameH = candidate.sprite().height(candidate.frame());
        int localX =
                (int)
                        Math.floor(
                                (screenX - candidate.spriteLeft())
                                        * frameW
                                        / candidate.spriteWidth());
        int localY =
                (int)
                        Math.floor(
                                (screenY - candidate.spriteTop())
                                        * frameH
                                        / candidate.spriteHeight());
        if (localX < 0 || localX >= frameW || localY < 0 || localY >= frameH) {
            return false;
        }
        return candidate.sprite().colorIndex(candidate.frame(), localX, localY) != 0;
    }

    /** 前景 sortY 更高者优先；相近时按中心距离平方最小、其次实体 ID 较小者胜出。 */
    private static boolean isBetterHit(
            ProjectedSprite candidate,
            float distSq,
            ProjectedSprite currentBest,
            float bestDistSq) {
        if (currentBest == null) {
            return true;
        }
        float sortDiff = candidate.bounds().box().sortY() - currentBest.bounds().box().sortY();
        if (Math.abs(sortDiff) > SORT_Y_TIE_EPSILON_PIXELS) {
            return sortDiff > 0.0f;
        }
        if (Math.abs(distSq - bestDistSq) > 0.5f) {
            return distSq < bestDistSq;
        }
        return candidate.bounds().entityId() < currentBest.bounds().entityId();
    }

    /** 判定实体在指定迷雾渲染策略下是否对当前观察者可见。 */
    private static boolean isEntityVisible(
            WorldView world, EntityView entity, FogRenderOptions fogOptions) {
        if (fogOptions == null || !fogOptions.enabled()) {
            return true;
        }
        boolean isStructure = fogOptions.isStructureType().test(entity.typeId());
        return FogVisibility.isEntityVisible(
                world, fogOptions.viewerPlayerId(), entity, isStructure);
    }

    /** 读取指定整数格的高度等级。 */
    private static int elevationAt(CellTerrainAppearance terrain, int cellX, int cellY) {
        if (terrain == null) {
            return 0;
        }
        return terrain.placement(cellX, cellY).map(CellPlacement::elevation).orElse(0);
    }
}
