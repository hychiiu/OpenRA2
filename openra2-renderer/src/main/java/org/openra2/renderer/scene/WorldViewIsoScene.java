package org.openra2.renderer.scene;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.FixedConversions;

/**
 * 把只读 {@link WorldView} 转成等距场景描述。
 *
 * <p>本类型只依赖核心快照契约与渲染资源标识，不引用 {@code openra2-simulation} 的实现。地形使用单元格上的 {@link MapView#terrainId(int,
 * int)} 映射到模板列。1×1 存活实体放到其定点世界坐标对应的浮点位置上。实时窗口路径可调用 {@link #fromVisible}
 * 按当前摄像机反算可见单元格与实体，避免对大地图执行全图遍历。
 */
public final class WorldViewIsoScene {

    /** 禁止实例化。 */
    private WorldViewIsoScene() {}

    /**
     * 用给定的地形模板、调色盘和单位精灵装配完整场景。
     *
     * @param world 只读快照，不得为 {@code null}
     * @param tileset 地形模板标识，不得为 {@code null}
     * @param palette 调色盘标识，不得为 {@code null}
     * @param unitSprite 单位精灵标识，不得为 {@code null}
     * @return 场景，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static IsoScene from(
            WorldView world, AssetId tileset, AssetId palette, AssetId unitSprite) {
        return from(world, IsoSceneBinding.uniform(tileset, palette, unitSprite));
    }

    /**
     * 用绑定中的地形、调色盘和按类型精灵装配完整场景。
     *
     * @param world 只读快照，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @return 场景，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static IsoScene from(WorldView world, IsoSceneBinding binding) {
        return from(world, binding, null);
    }

    /**
     * 用绑定中的单位精灵和可选的逐格地形外观装配完整场景。
     *
     * <p>当 {@code terrain} 为 {@code null} 时，地形仍按 {@link MapView#terrainId(int, int)}
     * 映射到绑定中的默认模板列。否则使用调用方提供的模板与子图块，以便铺上从零售地图解码出的原版 TMP。
     *
     * @param world 只读快照，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @param terrain 逐格地形外观；为 {@code null} 时回退到绑定中的默认模板
     * @return 场景，永不为 {@code null}
     * @throws NullPointerException 若 {@code world} 或 {@code binding} 为 {@code null}
     */
    public static IsoScene from(
            WorldView world, IsoSceneBinding binding, CellTerrainAppearance terrain) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(binding, "binding");
        return assemble(world, binding, terrain, null);
    }

    /**
     * 仅围绕 {@code camera} 视口覆盖范围装配可见地形、实体与弹道，用于实时大地图渲染避免全图遍历。
     *
     * @param world 只读快照，不得为 {@code null}
     * @param camera 已定位的摄像机，不得为 {@code null}
     * @param tileset 地形模板标识，不得为 {@code null}
     * @param palette 调色盘标识，不得为 {@code null}
     * @param unitSprite 单位精灵标识，不得为 {@code null}
     * @return 视口内可见的场景，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static IsoScene fromVisible(
            WorldView world, Camera camera, AssetId tileset, AssetId palette, AssetId unitSprite) {
        Objects.requireNonNull(camera, "camera");
        return fromVisible(world, camera, IsoSceneBinding.uniform(tileset, palette, unitSprite));
    }

    /**
     * 仅围绕 {@code camera} 视口覆盖范围装配可见地形、实体与弹道，用于实时大地图渲染避免全图遍历。
     *
     * @param world 只读快照，不得为 {@code null}
     * @param camera 已定位的摄像机，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @return 视口内可见的场景，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static IsoScene fromVisible(WorldView world, Camera camera, IsoSceneBinding binding) {
        return fromVisible(world, camera, binding, null);
    }

    /**
     * 仅围绕 {@code camera} 视口覆盖范围装配可见地形（含扩展高度与额外衔接立面）、实体与弹道。
     *
     * @param world 只读快照，不得为 {@code null}
     * @param camera 已定位的摄像机，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @param terrain 逐格地形外观；为 {@code null} 时回退到绑定中的默认模板
     * @return 视口内可见的场景，永不为 {@code null}
     * @throws NullPointerException 若 {@code world}、{@code camera} 或 {@code binding} 为 {@code null}
     */
    public static IsoScene fromVisible(
            WorldView world,
            Camera camera,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(binding, "binding");
        return assemble(world, binding, terrain, camera);
    }

    /**
     * 在两份只读快照之间按 {@code alpha} 执行插值并装配完整等距场景。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，位于 {@code [0, 1]}
     * @param binding 资源绑定，不得为 {@code null}
     * @return 插值后的等距场景，永不为 {@code null}
     * @throws NullPointerException 若 {@code current} 或 {@code binding} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code alpha} 不在 {@code [0, 1]}
     */
    public static IsoScene fromInterpolated(
            WorldView previous, WorldView current, float alpha, IsoSceneBinding binding) {
        return fromInterpolated(previous, current, alpha, binding, null);
    }

    /**
     * 在两份只读快照之间按 {@code alpha} 执行插值并结合逐格地形外观装配完整等距场景。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，位于 {@code [0, 1]}
     * @param binding 资源绑定，不得为 {@code null}
     * @param terrain 可选逐格地形外观
     * @return 插值后的等距场景，永不为 {@code null}
     * @throws NullPointerException 若 {@code current} 或 {@code binding} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code alpha} 不在 {@code [0, 1]}
     */
    public static IsoScene fromInterpolated(
            WorldView previous,
            WorldView current,
            float alpha,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(binding, "binding");
        return assembleInterpolated(previous, current, alpha, binding, terrain, null);
    }

    /**
     * 仅围绕 {@code camera} 视口覆盖范围，在两份快照之间按 {@code alpha} 执行插值并装配可见场景。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，位于 {@code [0, 1]}
     * @param camera 已定位的摄像机，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @return 视口内插值场景，永不为 {@code null}
     * @throws NullPointerException 若 {@code current}、{@code camera} 或 {@code binding} 为 {@code
     *     null}
     * @throws IllegalArgumentException 若 {@code alpha} 不在 {@code [0, 1]}
     */
    public static IsoScene fromVisibleInterpolated(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            IsoSceneBinding binding) {
        return fromVisibleInterpolated(previous, current, alpha, camera, binding, null);
    }

    /**
     * 仅围绕 {@code camera} 视口覆盖范围，在两份快照之间按 {@code alpha} 执行插值并结合逐格地形外观装配可见场景。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，位于 {@code [0, 1]}
     * @param camera 已定位的摄像机，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @param terrain 可选逐格地形外观
     * @return 视口内插值场景，永不为 {@code null}
     * @throws NullPointerException 若 {@code current}、{@code camera} 或 {@code binding} 为 {@code
     *     null}
     * @throws IllegalArgumentException 若 {@code alpha} 不在 {@code [0, 1]}
     */
    public static IsoScene fromVisibleInterpolated(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(binding, "binding");
        return assembleInterpolated(previous, current, alpha, binding, terrain, camera);
    }

    /**
     * 统一装配全图场景或经视口粗筛的可见场景。
     *
     * @param world 只读快照
     * @param binding 资源绑定
     * @param terrain 可选逐格地形外观
     * @param cullingCamera 可选裁剪摄像机；为 {@code null} 时收集全图
     * @return 场景
     */
    private static IsoScene assemble(
            WorldView world,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            Camera cullingCamera) {
        IsoScene.Builder builder = IsoScene.builder();
        addTerrainCells(builder, world.map(), binding, terrain, cullingCamera);
        int[] entityIds = world.entityIds();
        for (int i = 0; i < entityIds.length; i++) {
            EntityView entity = world.entity(entityIds[i]);
            if (!entity.isAlive()) {
                continue;
            }
            addEntitySprites(
                    builder,
                    entity,
                    FixedConversions.toFloat(entity.x()),
                    FixedConversions.toFloat(entity.y()),
                    binding,
                    terrain,
                    cullingCamera);
        }
        int[] projectileIds = world.projectileIds();
        IsoSceneBinding.SpriteChoice projectileChoice = binding.choiceFor(-1);
        for (int i = 0; i < projectileIds.length; i++) {
            ProjectileView projectile = world.projectile(projectileIds[i]);
            float cellX = FixedConversions.toFloat(projectile.x());
            float cellY = FixedConversions.toFloat(projectile.y());
            addChoice(builder, cellX, cellY, projectileChoice, terrain, cullingCamera);
        }
        return builder.build();
    }

    /**
     * 在两份快照间插值并统一装配全图或视口可见场景。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照
     * @param alpha 插值系数
     * @param binding 资源绑定
     * @param terrain 可选逐格地形外观
     * @param cullingCamera 可选裁剪摄像机
     * @return 场景
     */
    private static IsoScene assembleInterpolated(
            WorldView previous,
            WorldView current,
            float alpha,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            Camera cullingCamera) {
        List<WorldViewInterpolator.InterpolatedEntity> entities =
                WorldViewInterpolator.interpolateEntities(previous, current, alpha);
        List<WorldViewInterpolator.InterpolatedProjectile> projectiles =
                WorldViewInterpolator.interpolateProjectiles(previous, current, alpha);
        IsoScene.Builder builder = IsoScene.builder();
        addTerrainCells(builder, current.map(), binding, terrain, cullingCamera);
        for (int i = 0; i < entities.size(); i++) {
            WorldViewInterpolator.InterpolatedEntity interpolated = entities.get(i);
            addEntitySprites(
                    builder,
                    interpolated.entity(),
                    interpolated.x(),
                    interpolated.y(),
                    binding,
                    terrain,
                    cullingCamera);
        }
        IsoSceneBinding.SpriteChoice projectileChoice = binding.choiceFor(-1);
        for (int i = 0; i < projectiles.size(); i++) {
            WorldViewInterpolator.InterpolatedProjectile interpolated = projectiles.get(i);
            addChoice(
                    builder,
                    interpolated.x(),
                    interpolated.y(),
                    projectileChoice,
                    terrain,
                    cullingCamera);
        }
        return builder.build();
    }

    /**
     * 按绑定或逐格外观写入地形单元格；提供 {@code cullingCamera} 时只遍历视口区间。
     *
     * @param builder 场景构建器
     * @param map 地图视图
     * @param binding 资源绑定
     * @param terrain 可选的逐格外观
     * @param cullingCamera 可选的裁剪摄像机
     */
    private static void addTerrainCells(
            IsoScene.Builder builder,
            MapView map,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            Camera cullingCamera) {
        if (cullingCamera == null) {
            for (int cellY = 0; cellY < map.height(); cellY++) {
                for (int cellX = 0; cellX < map.width(); cellX++) {
                    addCell(builder, map, binding, terrain, cellX, cellY);
                }
            }
            if (terrain != null) {
                List<CellPlacement> extras = terrain.extraPlacements();
                for (int i = 0; i < extras.size(); i++) {
                    builder.addCell(extras.get(i));
                }
            }
            return;
        }

        VisibleCellRange range =
                terrain != null
                        ? terrain.visibleCellRange(
                                cullingCamera,
                                map.width(),
                                map.height(),
                                IsoViewportCuller.DEFAULT_TERRAIN_MARGIN_PIXELS)
                        : IsoViewportCuller.diamondCellRange(
                                cullingCamera,
                                map.width(),
                                map.height(),
                                0,
                                IsoViewportCuller.DEFAULT_TERRAIN_MARGIN_PIXELS);
        if (!range.isEmpty()) {
            for (int cellY = range.minCellY(); cellY <= range.maxCellY(); cellY++) {
                int startX = range.rowMinX(cellY);
                int endX = range.rowMaxX(cellY);
                for (int cellX = startX; cellX <= endX; cellX++) {
                    addCell(builder, map, binding, terrain, cellX, cellY);
                }
            }
        }
        if (terrain != null) {
            List<CellPlacement> extras = terrain.extraPlacements();
            for (int i = 0; i < extras.size(); i++) {
                CellPlacement extra = extras.get(i);
                if (IsoViewportCuller.isWorldPointVisible(
                        cullingCamera,
                        extra.cellX(),
                        extra.cellY(),
                        extra.elevation(),
                        IsoViewportCuller.DEFAULT_TERRAIN_MARGIN_PIXELS)) {
                    builder.addCell(extra);
                }
            }
        }
    }

    /**
     * 追加单个整数单元格的地形放置。
     *
     * @param builder 场景构建器
     * @param map 地图视图
     * @param binding 资源绑定
     * @param terrain 可选逐格外观
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     */
    private static void addCell(
            IsoScene.Builder builder,
            MapView map,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            int cellX,
            int cellY) {
        if (terrain != null) {
            Optional<CellPlacement> placement = terrain.placement(cellX, cellY);
            if (placement.isPresent()) {
                builder.addCell(placement.get());
            }
            return;
        }
        int tileColumn = binding.tileColumn(map.terrainId(cellX, cellY));
        builder.addCell(
                new CellPlacement(
                        cellX,
                        cellY,
                        binding.tileset(),
                        tileColumn,
                        0,
                        0,
                        binding.terrainPalette()));
    }

    /**
     * 为存活实体追加精灵：1×1 单位使用给定的浮点世界坐标；多格建筑按绑定选择按格盖章或只在占地中心放一个 SHP。
     *
     * @param builder 场景构建器
     * @param entity 实体
     * @param worldCellX 实体中心 X 格坐标（可为帧间插值坐标）
     * @param worldCellY 实体中心 Y 格坐标（可为帧间插值坐标）
     * @param binding 资源绑定
     * @param terrain 可选的逐格外观，用于读取所在格高度
     * @param cullingCamera 可选裁剪摄像机
     */
    private static void addEntitySprites(
            IsoScene.Builder builder,
            EntityView entity,
            float worldCellX,
            float worldCellY,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            Camera cullingCamera) {
        IsoSceneBinding.SpriteChoice choice = binding.choiceFor(entity);
        int width = entity.footprintWidth();
        int height = entity.footprintHeight();
        if (width == 1 && height == 1) {
            addChoice(builder, worldCellX, worldCellY, choice, terrain, cullingCamera);
            return;
        }
        int originX = entity.occupiedCellX();
        int originY = entity.occupiedCellY();
        if (binding.singleSpriteBuildings()) {
            float worldX = originX + (width - 1) * 0.5f;
            float worldY = originY + (height - 1) * 0.5f;
            addChoice(builder, worldX, worldY, choice, terrain, cullingCamera);
            return;
        }
        for (int cellY = originY; cellY < originY + height; cellY++) {
            for (int cellX = originX; cellX < originX + width; cellX++) {
                addChoice(builder, (float) cellX, (float) cellY, choice, terrain, cullingCamera);
            }
        }
    }

    /**
     * 在矩形网格坐标对应的绘制世界位置叠画主体与可选的活动动画；提供裁剪摄像机时跳过视口外精灵。
     *
     * @param builder 场景构建器
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @param choice 精灵选择
     * @param terrain 可选的逐格外观，用于读取所在格高度并换算世界坐标
     * @param cullingCamera 可选裁剪摄像机
     */
    private static void addChoice(
            IsoScene.Builder builder,
            float cellX,
            float cellY,
            IsoSceneBinding.SpriteChoice choice,
            CellTerrainAppearance terrain,
            Camera cullingCamera) {
        float worldX = displayX(terrain, cellX, cellY);
        float worldY = displayY(terrain, cellX, cellY);
        int elevation = elevationAt(terrain, cellX, cellY);
        if (cullingCamera != null
                && !IsoViewportCuller.isWorldPointVisible(
                        cullingCamera,
                        worldX,
                        worldY,
                        elevation,
                        IsoViewportCuller.DEFAULT_SPRITE_MARGIN_PIXELS)) {
            return;
        }
        builder.addSprite(
                new SpritePlacement(
                        worldX,
                        worldY,
                        choice.sprite(),
                        choice.frame(),
                        1,
                        choice.palette(),
                        elevation));
        if (choice.hasOverlay()) {
            builder.addSprite(
                    new SpritePlacement(
                            worldX,
                            worldY,
                            choice.overlay(),
                            choice.overlayFrame(),
                            1,
                            choice.palette(),
                            elevation));
        }
    }

    /**
     * 把矩形网格坐标换成用于绘制的世界 X。
     *
     * @param terrain 可空的逐格外观
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @return 世界 X
     */
    private static float displayX(CellTerrainAppearance terrain, float cellX, float cellY) {
        return terrain == null ? cellX : terrain.displayX(cellX, cellY);
    }

    /**
     * 把矩形网格坐标换成用于绘制的世界 Y。
     *
     * @param terrain 可空的逐格外观
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @return 世界 Y
     */
    private static float displayY(CellTerrainAppearance terrain, float cellX, float cellY) {
        return terrain == null ? cellY : terrain.displayY(cellX, cellY);
    }

    /**
     * 读取矩形网格坐标所在格的高度；没有逐格外观或该格没有放置时为 0。
     *
     * <p>半格位置取最近的整数格。
     *
     * @param terrain 可空的逐格外观
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @return 高度等级，缺省为 0
     */
    private static int elevationAt(CellTerrainAppearance terrain, float cellX, float cellY) {
        if (terrain == null) {
            return 0;
        }
        return terrain.placement(Math.round(cellX), Math.round(cellY))
                .map(CellPlacement::elevation)
                .orElse(0);
    }
}
