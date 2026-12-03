package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.FixedConversions;

/**
 * 把只读 {@link WorldView} 转成等距场景描述。
 *
 * <p>本类型只依赖核心快照契约与渲染资源标识，不引用 {@code openra2-simulation} 的实现。地形使用单元格上的 {@link MapView#terrainId(int,
 * int)} 作为模板列下标；1×1 存活实体放到其定点世界坐标对应的浮点位置上，多格建筑则在占地矩形的每一个单元格上各放一个精灵。尚未命中的弹道同样使用定点世界坐标。
 */
public final class WorldViewIsoScene {

    /** 禁止实例化。 */
    private WorldViewIsoScene() {}

    /**
     * 用给定的地形模板、调色盘和单位精灵装配场景。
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
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(tileset, "tileset");
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(unitSprite, "unitSprite");
        IsoScene.Builder builder = IsoScene.builder();
        MapView map = world.map();
        for (int cellY = 0; cellY < map.height(); cellY++) {
            for (int cellX = 0; cellX < map.width(); cellX++) {
                int terrainId = map.terrainId(cellX, cellY);
                int tileColumn = terrainId < 0 ? 0 : terrainId;
                builder.addCell(
                        new CellPlacement(cellX, cellY, tileset, tileColumn, 0, 0, palette));
            }
        }
        int[] entityIds = world.entityIds();
        for (int i = 0; i < entityIds.length; i++) {
            EntityView entity = world.entity(entityIds[i]);
            if (!entity.isAlive()) {
                continue;
            }
            addEntitySprites(builder, entity, unitSprite, palette);
        }
        int[] projectileIds = world.projectileIds();
        for (int i = 0; i < projectileIds.length; i++) {
            ProjectileView projectile = world.projectile(projectileIds[i]);
            builder.addSprite(
                    new SpritePlacement(
                            FixedConversions.toFloat(projectile.x()),
                            FixedConversions.toFloat(projectile.y()),
                            unitSprite,
                            0,
                            1,
                            palette));
        }
        return builder.build();
    }

    /**
     * 为存活实体追加精灵：1×1 单位使用当前世界坐标，多格建筑覆盖整个占地矩形。
     *
     * @param builder 场景构建器
     * @param entity 实体
     * @param unitSprite 精灵标识
     * @param palette 调色盘标识
     */
    private static void addEntitySprites(
            IsoScene.Builder builder, EntityView entity, AssetId unitSprite, AssetId palette) {
        int width = entity.footprintWidth();
        int height = entity.footprintHeight();
        if (width == 1 && height == 1) {
            builder.addSprite(
                    new SpritePlacement(
                            FixedConversions.toFloat(entity.x()),
                            FixedConversions.toFloat(entity.y()),
                            unitSprite,
                            0,
                            1,
                            palette));
            return;
        }
        int originX = entity.occupiedCellX();
        int originY = entity.occupiedCellY();
        for (int cellY = originY; cellY < originY + height; cellY++) {
            for (int cellX = originX; cellX < originX + width; cellX++) {
                builder.addSprite(
                        new SpritePlacement(
                                (float) cellX, (float) cellY, unitSprite, 0, 1, palette));
            }
        }
    }
}
