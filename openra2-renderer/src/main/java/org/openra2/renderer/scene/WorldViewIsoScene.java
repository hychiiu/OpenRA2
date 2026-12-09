package org.openra2.renderer.scene;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.FixedConversions;
import org.openra2.renderer.palette.ShadowPalette;
import org.openra2.renderer.voxel.VoxelAtlasCache;

/**
 * 把只读 {@link WorldView} 转成等距场景描述。
 *
 * <p>本类型只依赖核心快照契约与渲染资源标识，不引用 {@code openra2-simulation} 的实现。地形使用单元格上的 {@link MapView#terrainId(int,
 * int)} 映射到模板列。1×1 存活实体放到其定点世界坐标对应的浮点位置上。实时窗口路径可调用 {@link #fromVisible}
 * 按当前摄像机反算可见单元格与实体，避免对大地图执行全图遍历；并可叠加每玩家战争迷雾、黑幕/迷雾边缘过渡以及逐格 {@code [Lighting]}/{@code LightPost} 染色。
 */
public final class WorldViewIsoScene {

    /**
     * 单格实体（步兵、载具、抛射体）从格顶点移到 TMP 菱形中心所需的绘制世界坐标偏移。
     *
     * <p>地形图块以 {@code worldToScreen(display(x, y))} 为菱形顶点绘制，而原版单位精灵帧中心对齐的是格中心，因此单格实体需在绘制世界 X/Y
     * 上各加半格，才能与所占地块、点击拾取格及指令连线终点重合。
     */
    public static final float UNIT_DISPLAY_CENTRE_OFFSET = 0.5f;

    private static final float SHROUD_EDGE_OPACITY = 1.0f;
    private static final float FOG_EDGE_OPACITY = 0.50f;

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
        return from(world, binding, terrain, FogRenderOptions.disabled(), CellLightingMap.NEUTRAL);
    }

    /**
     * 用可选的逐格地形外观、战争迷雾策略与逐格照明模型装配完整等距场景。
     *
     * @param world 只读快照，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @param terrain 逐格地形外观，可为 {@code null}
     * @param fogOptions 战争迷雾渲染策略，不得为 {@code null}
     * @param lightingMap 逐格环境光与点光源模型，不得为 {@code null}
     * @return 场景，永不为 {@code null}
     * @throws NullPointerException 若必选参数为 {@code null}
     */
    public static IsoScene from(
            WorldView world,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            FogRenderOptions fogOptions,
            CellLightingMap lightingMap) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(binding, "binding");
        Objects.requireNonNull(fogOptions, "fogOptions");
        Objects.requireNonNull(lightingMap, "lightingMap");
        return assemble(world, binding, terrain, null, fogOptions, lightingMap);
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
        return assemble(
                world,
                binding,
                terrain,
                camera,
                FogRenderOptions.disabled(),
                CellLightingMap.NEUTRAL);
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
        return assembleInterpolated(
                previous,
                current,
                alpha,
                binding,
                terrain,
                null,
                FogRenderOptions.disabled(),
                CellLightingMap.NEUTRAL,
                EntityAnimContext.EMPTY);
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
        return fromVisibleInterpolated(
                previous,
                current,
                alpha,
                camera,
                binding,
                terrain,
                FogRenderOptions.disabled(),
                CellLightingMap.NEUTRAL);
    }

    /**
     * 围绕 {@code camera} 视口覆盖范围执行帧间插值装配，并叠加每玩家战争迷雾（黑幕、半暗探索与边缘过渡）、隐蔽敌军裁剪及逐格动态照明。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，位于 {@code [0, 1]}
     * @param camera 已定位的摄像机，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @param terrain 可选逐格地形外观
     * @param fogOptions 战争迷雾可视化策略，不得为 {@code null}
     * @param lightingMap 逐格动态照明与点光源模型，不得为 {@code null}
     * @return 视口内插值场景，永不为 {@code null}
     * @throws NullPointerException 若必选参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code alpha} 不在 {@code [0, 1]}
     */
    public static IsoScene fromVisibleInterpolated(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            FogRenderOptions fogOptions,
            CellLightingMap lightingMap) {
        return fromVisibleInterpolated(
                previous,
                current,
                alpha,
                camera,
                binding,
                terrain,
                fogOptions,
                lightingMap,
                EntityAnimContext.EMPTY);
    }

    /**
     * 围绕 {@code camera} 视口覆盖范围执行帧间插值装配，支持实体视觉时间线（步兵行进与建筑建造动画）、每玩家战争迷雾、隐蔽敌军裁剪及逐格动态照明。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，位于 {@code [0, 1]}
     * @param camera 已定位的摄像机，不得为 {@code null}
     * @param binding 资源绑定，不得为 {@code null}
     * @param terrain 可选逐格地形外观
     * @param fogOptions 战争迷雾可视化策略，不得为 {@code null}
     * @param lightingMap 逐格动态照明与点光源模型，不得为 {@code null}
     * @param animContext 实体动画时间线查询上下文，不得为 {@code null}
     * @return 视口内插值场景，永不为 {@code null}
     * @throws NullPointerException 若必选参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code alpha} 不在 {@code [0, 1]}
     */
    public static IsoScene fromVisibleInterpolated(
            WorldView previous,
            WorldView current,
            float alpha,
            Camera camera,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            FogRenderOptions fogOptions,
            CellLightingMap lightingMap,
            EntityAnimContext animContext) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(binding, "binding");
        Objects.requireNonNull(fogOptions, "fogOptions");
        Objects.requireNonNull(lightingMap, "lightingMap");
        Objects.requireNonNull(animContext, "animContext");
        return assembleInterpolated(
                previous,
                current,
                alpha,
                binding,
                terrain,
                camera,
                fogOptions,
                lightingMap,
                animContext);
    }

    /**
     * 统一装配全图场景或经视口粗筛的可见场景。
     *
     * @param world 只读快照
     * @param binding 资源绑定
     * @param terrain 可选逐格地形外观
     * @param cullingCamera 可选裁剪摄像机；为 {@code null} 时收集全图
     * @param fogOptions 战争迷雾策略
     * @param lightingMap 逐格照明模型
     * @return 场景
     */
    private static IsoScene assemble(
            WorldView world,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            Camera cullingCamera,
            FogRenderOptions fogOptions,
            CellLightingMap lightingMap) {
        IsoScene.Builder builder = IsoScene.builder();
        addTerrainCells(builder, world, binding, terrain, cullingCamera, fogOptions, lightingMap);
        int[] entityIds = world.entityIds();
        for (int i = 0; i < entityIds.length; i++) {
            EntityView entity = world.entity(entityIds[i]);
            if (!entity.isAlive()) {
                continue;
            }
            int headingBrads = entity.heading().toBrads();
            int direction256 = (headingBrads >> 8) & 0xFF;
            addEntitySprites(
                    builder,
                    world,
                    entity,
                    FixedConversions.toFloat(entity.x()),
                    FixedConversions.toFloat(entity.y()),
                    (float) headingBrads,
                    direction256,
                    entity.isMoving(),
                    binding,
                    terrain,
                    cullingCamera,
                    fogOptions,
                    lightingMap,
                    EntityAnimContext.EMPTY);
        }
        int[] projectileIds = world.projectileIds();
        IsoSceneBinding.SpriteChoice projectileChoice = binding.choiceFor(-1);
        for (int i = 0; i < projectileIds.length; i++) {
            ProjectileView projectile = world.projectile(projectileIds[i]);
            float cellX = FixedConversions.toFloat(projectile.x());
            float cellY = FixedConversions.toFloat(projectile.y());
            if (fogOptions.enabled()
                    && !FogVisibility.isProjectileVisible(
                            world, fogOptions.viewerPlayerId(), cellX, cellY)) {
                continue;
            }
            addChoice(
                    builder,
                    cellX,
                    cellY,
                    UNIT_DISPLAY_CENTRE_OFFSET,
                    projectileChoice,
                    projectileChoice.frame(),
                    -1,
                    RgbTint.NEUTRAL,
                    terrain,
                    cullingCamera);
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
     * @param fogOptions 战争迷雾策略
     * @param lightingMap 逐格照明模型
     * @param animContext 实体动画时间线查询上下文
     * @return 场景
     */
    private static IsoScene assembleInterpolated(
            WorldView previous,
            WorldView current,
            float alpha,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            Camera cullingCamera,
            FogRenderOptions fogOptions,
            CellLightingMap lightingMap,
            EntityAnimContext animContext) {
        List<WorldViewInterpolator.InterpolatedEntity> entities =
                WorldViewInterpolator.interpolateEntities(previous, current, alpha);
        List<WorldViewInterpolator.InterpolatedProjectile> projectiles =
                WorldViewInterpolator.interpolateProjectiles(previous, current, alpha);
        IsoScene.Builder builder = IsoScene.builder();
        addTerrainCells(builder, current, binding, terrain, cullingCamera, fogOptions, lightingMap);
        for (int i = 0; i < entities.size(); i++) {
            WorldViewInterpolator.InterpolatedEntity interpolated = entities.get(i);
            addEntitySprites(
                    builder,
                    current,
                    interpolated.entity(),
                    interpolated.x(),
                    interpolated.y(),
                    interpolated.headingBrads(),
                    interpolated.direction256(),
                    interpolated.moving(),
                    binding,
                    terrain,
                    cullingCamera,
                    fogOptions,
                    lightingMap,
                    animContext);
        }
        IsoSceneBinding.SpriteChoice projectileChoice = binding.choiceFor(-1);
        for (int i = 0; i < projectiles.size(); i++) {
            WorldViewInterpolator.InterpolatedProjectile interpolated = projectiles.get(i);
            if (fogOptions.enabled()
                    && !FogVisibility.isProjectileVisible(
                            current,
                            fogOptions.viewerPlayerId(),
                            interpolated.x(),
                            interpolated.y())) {
                continue;
            }
            addChoice(
                    builder,
                    interpolated.x(),
                    interpolated.y(),
                    UNIT_DISPLAY_CENTRE_OFFSET,
                    projectileChoice,
                    projectileChoice.frame(),
                    -1,
                    RgbTint.NEUTRAL,
                    terrain,
                    cullingCamera);
        }
        return builder.build();
    }

    /** 按绑定或逐格外观写入地形单元格、黑幕、迷雾半暗、边缘遮罩与照明染色；提供 {@code cullingCamera} 时只遍历视口区间。 */
    private static void addTerrainCells(
            IsoScene.Builder builder,
            WorldView world,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            Camera cullingCamera,
            FogRenderOptions fogOptions,
            CellLightingMap lightingMap) {
        MapView map = world.map();
        if (cullingCamera == null) {
            for (int cellY = 0; cellY < map.height(); cellY++) {
                for (int cellX = 0; cellX < map.width(); cellX++) {
                    addCell(
                            builder,
                            world,
                            binding,
                            terrain,
                            cellX,
                            cellY,
                            fogOptions,
                            lightingMap);
                }
            }
            if (terrain != null) {
                List<CellPlacement> extras = terrain.extraPlacements();
                for (int i = 0; i < extras.size(); i++) {
                    addExtraCell(builder, world, terrain, extras.get(i), fogOptions, lightingMap);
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
                    addCell(
                            builder,
                            world,
                            binding,
                            terrain,
                            cellX,
                            cellY,
                            fogOptions,
                            lightingMap);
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
                    addExtraCell(builder, world, terrain, extra, fogOptions, lightingMap);
                }
            }
        }
    }

    /** 追加单个整数单元格的地形放置，并按迷雾状态裁剪未探索格、叠加黑幕与边缘过渡及动态光照染色。 */
    private static void addCell(
            IsoScene.Builder builder,
            WorldView world,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            int cellX,
            int cellY,
            FogRenderOptions fogOptions,
            CellLightingMap lightingMap) {
        MapView map = world.map();
        CellPlacement placement;
        if (terrain != null) {
            Optional<CellPlacement> found = terrain.placement(cellX, cellY);
            if (found.isEmpty()) {
                if (fogOptions.enabled()
                        && !FogVisibility.isCellExplored(
                                world, fogOptions.viewerPlayerId(), cellX, cellY)) {
                    emitShroudDiamond(
                            builder,
                            displayX(terrain, cellX, cellY),
                            displayY(terrain, cellX, cellY),
                            0);
                }
                return;
            }
            placement = found.get();
        } else {
            int tileColumn = binding.tileColumn(map.terrainId(cellX, cellY));
            placement =
                    new CellPlacement(
                            cellX,
                            cellY,
                            binding.tileset(),
                            tileColumn,
                            0,
                            0,
                            binding.terrainPalette());
        }

        if (!fogOptions.enabled()) {
            RgbTint tint =
                    lightingMap.isNeutral()
                            ? RgbTint.NEUTRAL
                            : lightingMap.tintAt(
                                    placement.cellX(), placement.cellY(), placement.elevation());
            builder.addCell(placement.withTint(tint));
            return;
        }

        int viewer = fogOptions.viewerPlayerId();
        boolean explored = FogVisibility.isCellExplored(world, viewer, cellX, cellY);
        if (!explored) {
            if (!placement.extraOnly()) {
                emitShroudDiamond(
                        builder, placement.cellX(), placement.cellY(), placement.elevation());
            }
            return;
        }

        boolean visible = FogVisibility.isCellVisible(world, viewer, cellX, cellY);
        RgbTint tint =
                lightingMap.tintAt(placement.cellX(), placement.cellY(), placement.elevation());
        if (!visible) {
            tint = tint.multiply(RgbTint.FOG_DIM);
        }
        builder.addCell(placement.withTint(tint));

        if (!placement.extraOnly() && viewer >= 0 && viewer < world.playerCount()) {
            emitWorldEdgeMasks(
                    builder,
                    world,
                    terrain,
                    viewer,
                    placement.cellX(),
                    placement.cellY(),
                    placement.elevation(),
                    visible);
        }
    }

    /** 处理半格地形、悬崖立面或垫底图块的迷雾显隐、逐格染色及半格平滑迷雾边缘。 */
    private static void addExtraCell(
            IsoScene.Builder builder,
            WorldView world,
            CellTerrainAppearance terrain,
            CellPlacement extra,
            FogRenderOptions fogOptions,
            CellLightingMap lightingMap) {
        if (!fogOptions.enabled()) {
            RgbTint tint =
                    lightingMap.isNeutral()
                            ? RgbTint.NEUTRAL
                            : lightingMap.tintAt(extra.cellX(), extra.cellY(), extra.elevation());
            builder.addCell(extra.withTint(tint));
            return;
        }
        int viewer = fogOptions.viewerPlayerId();
        boolean explored =
                FogVisibility.isWorldExplored(world, terrain, viewer, extra.cellX(), extra.cellY());
        if (!explored) {
            if (!extra.extraOnly()) {
                emitShroudDiamond(builder, extra.cellX(), extra.cellY(), extra.elevation());
            }
            return;
        }
        boolean visible =
                FogVisibility.isWorldVisible(world, terrain, viewer, extra.cellX(), extra.cellY());
        RgbTint tint = lightingMap.tintAt(extra.cellX(), extra.cellY(), extra.elevation());
        if (!visible) {
            tint = tint.multiply(RgbTint.FOG_DIM);
        }
        builder.addCell(extra.withTint(tint));
        if (!extra.extraOnly() && viewer >= 0 && viewer < world.playerCount()) {
            emitWorldEdgeMasks(
                    builder,
                    world,
                    terrain,
                    viewer,
                    extra.cellX(),
                    extra.cellY(),
                    extra.elevation(),
                    visible);
        }
    }

    /** 按世界 8 邻域探测并叠画平滑圆角黑幕边缘与半暗迷雾边缘（{@link BlendMode#ALPHA_IMAGE}）。 */
    private static void emitWorldEdgeMasks(
            IsoScene.Builder builder,
            WorldView world,
            CellTerrainAppearance terrain,
            int viewer,
            float worldX,
            float worldY,
            int elevation,
            boolean visible) {
        if (visible) {
            int fogMask = FogVisibility.fogWorldMask(world, terrain, viewer, worldX, worldY);
            if (fogMask != 0) {
                int fogFrame = ShroudOverlayAssets.edgeFrameForMask(fogMask);
                if (fogFrame > 0) {
                    builder.addSprite(
                            new SpritePlacement(
                                    worldX,
                                    worldY,
                                    ShroudOverlayAssets.SHROUD_EDGE_SPRITE_ID,
                                    fogFrame,
                                    ShroudOverlayAssets.FOG_EDGE_Z,
                                    ShroudOverlayAssets.SHROUD_PALETTE_ID,
                                    elevation,
                                    0,
                                    ShroudOverlayAssets.SHROUD_SCREEN_OFFSET_Y,
                                    0,
                                    BlendMode.ALPHA_IMAGE,
                                    FOG_EDGE_OPACITY,
                                    RgbTint.NEUTRAL,
                                    null));
                }
            }
        }
        int shroudMask = FogVisibility.shroudWorldMask(world, terrain, viewer, worldX, worldY);
        if (shroudMask != 0) {
            int shroudFrame = ShroudOverlayAssets.edgeFrameForMask(shroudMask);
            if (shroudFrame > 0) {
                builder.addSprite(
                        new SpritePlacement(
                                worldX,
                                worldY,
                                ShroudOverlayAssets.SHROUD_EDGE_SPRITE_ID,
                                shroudFrame,
                                ShroudOverlayAssets.SHROUD_EDGE_Z,
                                ShroudOverlayAssets.SHROUD_PALETTE_ID,
                                elevation,
                                0,
                                ShroudOverlayAssets.SHROUD_SCREEN_OFFSET_Y,
                                0,
                                BlendMode.ALPHA_IMAGE,
                                SHROUD_EDGE_OPACITY,
                                RgbTint.NEUTRAL,
                                null));
            }
        }
    }

    /** 在指定世界位置放置一枚纯黑 60×30 未探索黑幕菱形遮罩。 */
    private static void emitShroudDiamond(
            IsoScene.Builder builder, float worldX, float worldY, int elevation) {
        builder.addSprite(
                new SpritePlacement(
                        worldX,
                        worldY,
                        ShroudOverlayAssets.SHROUD_SPRITE_ID,
                        0,
                        ShroudOverlayAssets.SHROUD_Z,
                        ShroudOverlayAssets.SHROUD_PALETTE_ID,
                        elevation,
                        0,
                        ShroudOverlayAssets.SHROUD_SCREEN_OFFSET_Y,
                        0,
                        BlendMode.OPAQUE,
                        1.0f,
                        RgbTint.NEUTRAL,
                        null));
    }

    /** 为存活实体追加精灵：按战争迷雾规则裁剪/半暗化，并在建造期间播放部署动画，随后切换步兵 8 向序列、载具多朝向、阴影与局部光照染色。 */
    private static void addEntitySprites(
            IsoScene.Builder builder,
            WorldView world,
            EntityView entity,
            float worldCellX,
            float worldCellY,
            float headingBrads,
            int direction256,
            boolean moving,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            Camera cullingCamera,
            FogRenderOptions fogOptions,
            CellLightingMap lightingMap,
            EntityAnimContext animContext) {
        boolean isStructure =
                fogOptions.enabled() && fogOptions.isStructureType().test(entity.typeId());
        if (fogOptions.enabled()
                && !FogVisibility.isEntityVisible(
                        world, fogOptions.viewerPlayerId(), entity, isStructure)) {
            return;
        }
        IsoSceneBinding.SpriteChoice choice = binding.choiceFor(entity);
        boolean fogDimmed =
                fogOptions.enabled()
                        && FogVisibility.isEntityDimmedUnderFog(
                                world, fogOptions.viewerPlayerId(), entity, isStructure);

        int width = entity.footprintWidth();
        int height = entity.footprintHeight();
        if (choice.buildupAnim() != null) {
            IsoSceneBinding.BuildupAnimSpec buildup = choice.buildupAnim();
            double buildupElapsed =
                    animContext.buildupElapsedSeconds(entity.id(), buildup.durationSeconds());
            if (buildupElapsed >= 0.0 && buildupElapsed < buildup.durationSeconds()) {
                int originX = entity.occupiedCellX();
                int originY = entity.occupiedCellY();
                float centerX = originX + (width - 1) * 0.5f;
                float centerY = originY + (height - 1) * 0.5f;
                int buildupFrame =
                        Math.min(
                                buildup.frameCount() - 1,
                                Math.max(0, (int) Math.floor(buildupElapsed * buildup.fps())));
                int buildupShadow =
                        buildup.shadowFrameOffset() > 0
                                ? buildupFrame + buildup.shadowFrameOffset()
                                : -1;
                RgbTint tint = entityTintAt(centerX, centerY, terrain, lightingMap, fogDimmed);
                if (width == 1 && height == 1) {
                    addSpriteAndShadow(
                            builder,
                            centerX,
                            centerY,
                            UNIT_DISPLAY_CENTRE_OFFSET,
                            buildup.sprite(),
                            buildupFrame,
                            buildupShadow,
                            choice.palette(),
                            tint,
                            terrain,
                            cullingCamera);
                    return;
                }
                addStructureSprites(
                        builder,
                        originX,
                        originY,
                        width,
                        height,
                        buildup.sprite(),
                        buildupFrame,
                        buildupShadow,
                        null,
                        choice,
                        tint,
                        terrain,
                        cullingCamera);
                return;
            }
        }

        int bodyFrame;
        int shadowFrame = -1;
        if (choice.infantryAnim() != null) {
            IsoSceneBinding.InfantryAnimSpec spec = choice.infantryAnim();
            int facing8 = screenFacing8(headingBrads, terrain);
            double unitSec = Math.max(0.0, animContext.unitAnimSeconds(entity.id(), moving));
            int rawFrame;
            if (moving) {
                int step =
                        Math.floorMod((int) Math.floor(unitSec * spec.walkFps()), spec.walkCount());
                rawFrame = spec.walkStart() + facing8 * spec.walkFacingStride() + step;
            } else {
                rawFrame = spec.readyStart() + facing8 * spec.readyFacingStride();
            }
            bodyFrame = Math.min(Math.max(rawFrame, 0), spec.bodyFrameCount() - 1);
            if (spec.shadowFrameOffset() > 0) {
                shadowFrame = bodyFrame + spec.shadowFrameOffset();
            }
        } else if (choice.facingCount() > 1) {
            int effectiveDir =
                    terrain == null ? direction256 : screenVxlDirection256(headingBrads, terrain);
            bodyFrame = VoxelAtlasCache.quantizeFacing(effectiveDir, choice.facingCount());
            if (choice.shadowFrameOffset() > 0) {
                shadowFrame = bodyFrame + choice.shadowFrameOffset();
            }
        } else {
            bodyFrame = choice.frame();
            if (choice.shadowFrameOffset() > 0) {
                shadowFrame = bodyFrame + choice.shadowFrameOffset();
            }
        }

        if (width == 1 && height == 1) {
            RgbTint tint = entityTintAt(worldCellX, worldCellY, terrain, lightingMap, fogDimmed);
            addChoice(
                    builder,
                    worldCellX,
                    worldCellY,
                    UNIT_DISPLAY_CENTRE_OFFSET,
                    choice,
                    bodyFrame,
                    shadowFrame,
                    tint,
                    terrain,
                    cullingCamera);
            return;
        }
        int originX = entity.occupiedCellX();
        int originY = entity.occupiedCellY();
        if (binding.singleSpriteBuildings()) {
            float worldX = originX + (width - 1) * 0.5f;
            float worldY = originY + (height - 1) * 0.5f;
            RgbTint tint = entityTintAt(worldX, worldY, terrain, lightingMap, fogDimmed);
            addStructureSprites(
                    builder,
                    originX,
                    originY,
                    width,
                    height,
                    choice.sprite(),
                    bodyFrame,
                    shadowFrame,
                    choice,
                    choice,
                    tint,
                    terrain,
                    cullingCamera);
            return;
        }
        for (int cellY = originY; cellY < originY + height; cellY++) {
            for (int cellX = originX; cellX < originX + width; cellX++) {
                RgbTint tint = entityTintAt(cellX, cellY, terrain, lightingMap, fogDimmed);
                addChoice(
                        builder,
                        (float) cellX,
                        (float) cellY,
                        0.0f,
                        choice,
                        bodyFrame,
                        shadowFrame,
                        tint,
                        terrain,
                        cullingCamera);
            }
        }
    }

    /**
     * 发射一个多格建筑的全部精灵：地基、阴影、主体与活动动画图层。
     *
     * <p>锚点约定：全部图层的画布中心对齐占地中心格（{@code origin + (size - 1) / 2}）的菱形顶点，再叠加 {@link
     * IsoSceneBinding.SpriteChoice#screenOffsetX()}/{@link
     * IsoSceneBinding.SpriteChoice#screenOffsetY()}
     * 屏幕偏移。深度约定：主体与阴影的排序脚点移到占地最前（右下）格的菱形顶点，使占地区域内及其后方的覆层、地形物件与迷雾边缘不会再按中心格深度切掉建筑下半部；
     * 地基压在阴影之下，活动动画按原版 {@code *ZAdjust}（相对占地左上后缘格）且至少比主体靠前一像素叠画。
     *
     * @param builder 场景构建器
     * @param originX 占地左上格 X
     * @param originY 占地左上格 Y
     * @param width 占地宽度（格）
     * @param height 占地高度（格）
     * @param sprite 主体（或建造动画）精灵
     * @param bodyFrame 主体帧
     * @param shadowFrame 阴影帧；无阴影为 {@code -1}
     * @param layerSource 提供叠加层与附加图层的选择；建造动画期间为 {@code null}（不叠画图层）
     * @param choice 提供调色盘与屏幕偏移的选择
     * @param tint 照明与迷雾组合染色
     * @param terrain 可空逐格地形外观
     * @param cullingCamera 可空裁剪摄像机
     */
    private static void addStructureSprites(
            IsoScene.Builder builder,
            int originX,
            int originY,
            int width,
            int height,
            AssetId sprite,
            int bodyFrame,
            int shadowFrame,
            IsoSceneBinding.SpriteChoice layerSource,
            IsoSceneBinding.SpriteChoice choice,
            RgbTint tint,
            CellTerrainAppearance terrain,
            Camera cullingCamera) {
        float centerX = originX + (width - 1) * 0.5f;
        float centerY = originY + (height - 1) * 0.5f;
        float worldX = displayX(terrain, centerX, centerY);
        float worldY = displayY(terrain, centerX, centerY);
        int elevation = elevationAt(terrain, centerX, centerY);
        if (cullingCamera != null
                && !IsoViewportCuller.isWorldPointVisible(
                        cullingCamera,
                        worldX,
                        worldY,
                        elevation,
                        IsoViewportCuller.DEFAULT_SPRITE_MARGIN_PIXELS)) {
            return;
        }
        float halfTile = Camera.CLASSIC_TILE_HEIGHT / 2.0f;
        float anchorDepth = worldX + worldY;
        int lastX = originX + width - 1;
        int lastY = originY + height - 1;
        float frontDy =
                (displayX(terrain, lastX, lastY) + displayY(terrain, lastX, lastY) - anchorDepth)
                        * halfTile;
        float backDy =
                (displayX(terrain, originX, originY)
                                + displayY(terrain, originX, originY)
                                - anchorDepth)
                        * halfTile;
        int bodyZAdjust = -Math.round(frontDy);
        int backZAdjust = -Math.round(backDy);
        int offsetX = choice.screenOffsetX();
        int offsetY = choice.screenOffsetY();
        AssetId palette = choice.palette();

        if (layerSource != null) {
            List<IsoSceneBinding.StructureLayer> layers = layerSource.layers();
            for (int i = 0; i < layers.size(); i++) {
                IsoSceneBinding.StructureLayer layer = layers.get(i);
                if (layer.belowBody()) {
                    builder.addSprite(
                            structureSprite(
                                    worldX,
                                    worldY,
                                    layer.sprite(),
                                    layer.frame(),
                                    0,
                                    palette,
                                    elevation,
                                    offsetX,
                                    offsetY,
                                    bodyZAdjust + 1,
                                    tint,
                                    layer.animation()));
                }
            }
        }
        if (shadowFrame >= 0) {
            builder.addSprite(
                    new SpritePlacement(
                            worldX,
                            worldY,
                            sprite,
                            shadowFrame,
                            0,
                            ShadowPalette.ID,
                            elevation,
                            offsetX,
                            offsetY,
                            bodyZAdjust,
                            BlendMode.SHADOW,
                            1.0f,
                            RgbTint.NEUTRAL,
                            null));
        }
        builder.addSprite(
                structureSprite(
                        worldX,
                        worldY,
                        sprite,
                        bodyFrame,
                        1,
                        palette,
                        elevation,
                        offsetX,
                        offsetY,
                        bodyZAdjust,
                        tint,
                        null));
        if (layerSource == null) {
            return;
        }
        if (layerSource.hasOverlay()) {
            builder.addSprite(
                    structureSprite(
                            worldX,
                            worldY,
                            layerSource.overlay(),
                            layerSource.overlayFrame(),
                            1,
                            palette,
                            elevation,
                            offsetX,
                            offsetY,
                            bodyZAdjust - 1,
                            tint,
                            layerSource.overlayAnimation()));
        }
        List<IsoSceneBinding.StructureLayer> layers = layerSource.layers();
        for (int i = 0; i < layers.size(); i++) {
            IsoSceneBinding.StructureLayer layer = layers.get(i);
            if (layer.belowBody()) {
                continue;
            }
            int layerZAdjust =
                    Math.min(bodyZAdjust - 1, backZAdjust + layer.zAdjust()) - layer.ySort();
            builder.addSprite(
                    structureSprite(
                            worldX,
                            worldY,
                            layer.sprite(),
                            layer.frame(),
                            1,
                            palette,
                            elevation,
                            offsetX,
                            offsetY,
                            layerZAdjust,
                            tint,
                            layer.animation()));
        }
    }

    /** 构造一条不透明建筑图层精灵放置。 */
    private static SpritePlacement structureSprite(
            float worldX,
            float worldY,
            AssetId sprite,
            int frame,
            int z,
            AssetId palette,
            int elevation,
            int offsetX,
            int offsetY,
            int zAdjust,
            RgbTint tint,
            SpriteAnimation animation) {
        return new SpritePlacement(
                worldX,
                worldY,
                sprite,
                frame,
                z,
                palette,
                elevation,
                offsetX,
                offsetY,
                zAdjust,
                BlendMode.OPAQUE,
                1.0f,
                tint,
                animation);
    }

    /** 将模拟世界航向角转换为屏幕空间 8 向步兵帧朝向（Westwood 约定：0=北，逆时针递增至 7=东北）。 */
    private static int screenFacing8(float headingBrads, CellTerrainAppearance terrain) {
        double rad = headingBrads * (2.0 * Math.PI / 65536.0);
        float dx = (float) Math.cos(rad);
        float dy = (float) Math.sin(rad);
        float dwx = terrain == null ? dx : terrain.displayX(dx, dy) - terrain.displayX(0.0f, 0.0f);
        float dwy = terrain == null ? dy : terrain.displayY(dx, dy) - terrain.displayY(0.0f, 0.0f);
        double sxIso = dwx - dwy;
        double syIso = dwx + dwy;
        double ccwFromNorth = Math.atan2(-sxIso, -syIso);
        if (ccwFromNorth < 0.0) {
            ccwFromNorth += 2.0 * Math.PI;
        }
        return ((int) Math.round(ccwFromNorth * 8.0 / (2.0 * Math.PI))) & 7;
    }

    /** 将模拟世界航向角转换为体素光栅器使用的屏幕方向编码（0=东北，顺时针 256 等分）。 */
    private static int screenVxlDirection256(float headingBrads, CellTerrainAppearance terrain) {
        double rad = headingBrads * (2.0 * Math.PI / 65536.0);
        float dx = (float) Math.cos(rad);
        float dy = (float) Math.sin(rad);
        float dwx = terrain.displayX(dx, dy) - terrain.displayX(0.0f, 0.0f);
        float dwy = terrain.displayY(dx, dy) - terrain.displayY(0.0f, 0.0f);
        double sxIso = dwx - dwy;
        double syIso = dwx + dwy;
        double cwFromNe = Math.atan2(syIso, sxIso) + Math.PI * 0.25;
        if (cwFromNe < 0.0) {
            cwFromNe += 2.0 * Math.PI;
        }
        return ((int) Math.round(cwFromNe * 256.0 / (2.0 * Math.PI))) & 0xFF;
    }

    /** 计算实体在给定矩形坐标处的照明与迷雾组合染色。 */
    private static RgbTint entityTintAt(
            float cellX,
            float cellY,
            CellTerrainAppearance terrain,
            CellLightingMap lightingMap,
            boolean fogDimmed) {
        RgbTint tint =
                lightingMap.isNeutral()
                        ? RgbTint.NEUTRAL
                        : lightingMap.tintAt(
                                displayX(terrain, cellX, cellY),
                                displayY(terrain, cellX, cellY),
                                elevationAt(terrain, cellX, cellY));
        return fogDimmed ? tint.multiply(RgbTint.FOG_DIM) : tint;
    }

    /** 在矩形网格坐标对应的绘制世界位置叠画阴影、主体与可选的活动动画；提供裁剪摄像机时跳过视口外精灵。 */
    private static void addChoice(
            IsoScene.Builder builder,
            float cellX,
            float cellY,
            float displayOffset,
            IsoSceneBinding.SpriteChoice choice,
            int bodyFrame,
            int shadowFrame,
            RgbTint tint,
            CellTerrainAppearance terrain,
            Camera cullingCamera) {
        if (!addSpriteAndShadow(
                builder,
                cellX,
                cellY,
                displayOffset,
                choice.sprite(),
                bodyFrame,
                shadowFrame,
                choice.palette(),
                tint,
                terrain,
                cullingCamera)) {
            return;
        }
        if (choice.hasOverlay()) {
            float worldX = displayX(terrain, cellX, cellY) + displayOffset;
            float worldY = displayY(terrain, cellX, cellY) + displayOffset;
            int elevation = elevationAt(terrain, cellX, cellY);
            builder.addSprite(
                    new SpritePlacement(
                            worldX,
                            worldY,
                            choice.overlay(),
                            choice.overlayFrame(),
                            1,
                            choice.palette(),
                            elevation,
                            0,
                            0,
                            0,
                            BlendMode.OPAQUE,
                            1.0f,
                            tint,
                            choice.overlayAnimation()));
        }
    }

    /** 发射单帧本体及其可选阴影精灵；若被摄像机视口裁剪则返回 {@code false}。 */
    private static boolean addSpriteAndShadow(
            IsoScene.Builder builder,
            float cellX,
            float cellY,
            float displayOffset,
            AssetId sprite,
            int bodyFrame,
            int shadowFrame,
            AssetId palette,
            RgbTint tint,
            CellTerrainAppearance terrain,
            Camera cullingCamera) {
        float worldX = displayX(terrain, cellX, cellY) + displayOffset;
        float worldY = displayY(terrain, cellX, cellY) + displayOffset;
        int elevation = elevationAt(terrain, cellX, cellY);
        if (cullingCamera != null
                && !IsoViewportCuller.isWorldPointVisible(
                        cullingCamera,
                        worldX,
                        worldY,
                        elevation,
                        IsoViewportCuller.DEFAULT_SPRITE_MARGIN_PIXELS)) {
            return false;
        }
        if (shadowFrame >= 0) {
            builder.addSprite(
                    new SpritePlacement(
                            worldX,
                            worldY,
                            sprite,
                            shadowFrame,
                            0,
                            ShadowPalette.ID,
                            elevation,
                            0,
                            0,
                            0,
                            BlendMode.SHADOW,
                            1.0f,
                            RgbTint.NEUTRAL,
                            null));
        }
        builder.addSprite(
                new SpritePlacement(
                        worldX,
                        worldY,
                        sprite,
                        bodyFrame,
                        1,
                        palette,
                        elevation,
                        0,
                        0,
                        0,
                        BlendMode.OPAQUE,
                        1.0f,
                        tint,
                        null));
        return true;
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
