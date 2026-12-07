package org.openra2.renderer.scene;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.FogView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.FixedConversions;
import org.openra2.renderer.voxel.VoxelAtlasCache;

/**
 * 把只读 {@link WorldView} 转成等距场景描述。
 *
 * <p>本类型只依赖核心快照契约与渲染资源标识，不引用 {@code openra2-simulation} 的实现。地形使用单元格上的 {@link MapView#terrainId(int,
 * int)} 映射到模板列。1×1 存活实体放到其定点世界坐标对应的浮点位置上。实时窗口路径可调用 {@link #fromVisible}
 * 按当前摄像机反算可见单元格与实体，避免对大地图执行全图遍历；并可叠加每玩家战争迷雾、黑幕/迷雾边缘过渡以及逐格 {@code [Lighting]}/{@code LightPost} 染色。
 */
public final class WorldViewIsoScene {

    private static final float SHROUD_EDGE_OPACITY = 0.85f;
    private static final float FOG_EDGE_OPACITY = 0.30f;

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
                CellLightingMap.NEUTRAL);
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
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(binding, "binding");
        Objects.requireNonNull(fogOptions, "fogOptions");
        Objects.requireNonNull(lightingMap, "lightingMap");
        return assembleInterpolated(
                previous, current, alpha, binding, terrain, camera, fogOptions, lightingMap);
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
            int direction256 = (entity.heading().toBrads() >> 8) & 0xFF;
            addEntitySprites(
                    builder,
                    world,
                    entity,
                    FixedConversions.toFloat(entity.x()),
                    FixedConversions.toFloat(entity.y()),
                    direction256,
                    binding,
                    terrain,
                    cullingCamera,
                    fogOptions,
                    lightingMap);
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
                    projectileChoice,
                    projectileChoice.frame(),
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
            CellLightingMap lightingMap) {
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
                    interpolated.direction256(),
                    binding,
                    terrain,
                    cullingCamera,
                    fogOptions,
                    lightingMap);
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
                    projectileChoice,
                    projectileChoice.frame(),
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
            FogView fog = world.fog();
            int shroudMask =
                    FogVisibility.shroudNeighborMask(
                            fog, viewer, map.width(), map.height(), cellX, cellY);
            if (shroudMask != 0) {
                builder.addSprite(
                        new SpritePlacement(
                                placement.cellX(),
                                placement.cellY(),
                                ShroudOverlayAssets.SHROUD_EDGE_SPRITE_ID,
                                shroudMask,
                                ShroudOverlayAssets.SHROUD_EDGE_Z,
                                ShroudOverlayAssets.SHROUD_PALETTE_ID,
                                placement.elevation(),
                                0,
                                ShroudOverlayAssets.SHROUD_SCREEN_OFFSET_Y,
                                0,
                                BlendMode.ALPHA,
                                SHROUD_EDGE_OPACITY,
                                RgbTint.NEUTRAL,
                                null));
            } else if (visible) {
                int fogMask =
                        FogVisibility.fogNeighborMask(
                                fog, viewer, map.width(), map.height(), cellX, cellY);
                if (fogMask != 0) {
                    builder.addSprite(
                            new SpritePlacement(
                                    placement.cellX(),
                                    placement.cellY(),
                                    ShroudOverlayAssets.SHROUD_EDGE_SPRITE_ID,
                                    fogMask,
                                    ShroudOverlayAssets.FOG_EDGE_Z,
                                    ShroudOverlayAssets.SHROUD_PALETTE_ID,
                                    placement.elevation(),
                                    0,
                                    ShroudOverlayAssets.SHROUD_SCREEN_OFFSET_Y,
                                    0,
                                    BlendMode.ALPHA,
                                    FOG_EDGE_OPACITY,
                                    RgbTint.NEUTRAL,
                                    null));
                }
            }
        }
    }

    /** 处理半格地形、悬崖立面或垫底图块的迷雾显隐与逐格染色。 */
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
        MapView map = world.map();
        int cx =
                clampInt(
                        Math.round(terrain.cellXFromWorld(extra.cellX(), extra.cellY())),
                        0,
                        map.width() - 1);
        int cy =
                clampInt(
                        Math.round(terrain.cellYFromWorld(extra.cellX(), extra.cellY())),
                        0,
                        map.height() - 1);
        int viewer = fogOptions.viewerPlayerId();
        boolean explored = FogVisibility.isCellExplored(world, viewer, cx, cy);
        if (!explored) {
            if (!extra.extraOnly()) {
                emitShroudDiamond(builder, extra.cellX(), extra.cellY(), extra.elevation());
            }
            return;
        }
        boolean visible = FogVisibility.isCellVisible(world, viewer, cx, cy);
        RgbTint tint = lightingMap.tintAt(extra.cellX(), extra.cellY(), extra.elevation());
        if (!visible) {
            tint = tint.multiply(RgbTint.FOG_DIM);
        }
        builder.addCell(extra.withTint(tint));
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

    /** 为存活实体追加精灵：按战争迷雾规则隐藏未看见的敌方机动单位、为迷雾下的已探索建筑叠加半暗染色、并应用多朝向离散转向与局部光照染色。 */
    private static void addEntitySprites(
            IsoScene.Builder builder,
            WorldView world,
            EntityView entity,
            float worldCellX,
            float worldCellY,
            int direction256,
            IsoSceneBinding binding,
            CellTerrainAppearance terrain,
            Camera cullingCamera,
            FogRenderOptions fogOptions,
            CellLightingMap lightingMap) {
        boolean isStructure =
                fogOptions.enabled() && fogOptions.isStructureType().test(entity.typeId());
        if (fogOptions.enabled()
                && !FogVisibility.isEntityVisible(
                        world, fogOptions.viewerPlayerId(), entity, isStructure)) {
            return;
        }
        IsoSceneBinding.SpriteChoice choice = binding.choiceFor(entity);
        int bodyFrame =
                choice.facingCount() > 1
                        ? VoxelAtlasCache.quantizeFacing(direction256, choice.facingCount())
                        : choice.frame();
        boolean fogDimmed =
                fogOptions.enabled()
                        && FogVisibility.isEntityDimmedUnderFog(
                                world, fogOptions.viewerPlayerId(), entity, isStructure);

        int width = entity.footprintWidth();
        int height = entity.footprintHeight();
        if (width == 1 && height == 1) {
            RgbTint tint = entityTintAt(worldCellX, worldCellY, terrain, lightingMap, fogDimmed);
            addChoice(
                    builder,
                    worldCellX,
                    worldCellY,
                    choice,
                    bodyFrame,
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
            addChoice(builder, worldX, worldY, choice, bodyFrame, tint, terrain, cullingCamera);
            return;
        }
        for (int cellY = originY; cellY < originY + height; cellY++) {
            for (int cellX = originX; cellX < originX + width; cellX++) {
                RgbTint tint = entityTintAt(cellX, cellY, terrain, lightingMap, fogDimmed);
                addChoice(
                        builder,
                        (float) cellX,
                        (float) cellY,
                        choice,
                        bodyFrame,
                        tint,
                        terrain,
                        cullingCamera);
            }
        }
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

    /** 在矩形网格坐标对应的绘制世界位置叠画主体与可选的活动动画；提供裁剪摄像机时跳过视口外精灵。 */
    private static void addChoice(
            IsoScene.Builder builder,
            float cellX,
            float cellY,
            IsoSceneBinding.SpriteChoice choice,
            int bodyFrame,
            RgbTint tint,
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
                        bodyFrame,
                        1,
                        choice.palette(),
                        elevation,
                        0,
                        0,
                        0,
                        BlendMode.OPAQUE,
                        1.0f,
                        tint,
                        null));
        if (choice.hasOverlay()) {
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

    /** 把整数坐标钳制到闭区间 {@code [min, max]}。 */
    private static int clampInt(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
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
