package org.openra2.renderer.scene;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.WorldView;
import org.openra2.core.math.Angle;
import org.openra2.renderer.api.FixedConversions;

/**
 * 在两帧确定性模拟快照 {@code (prevWorldView, currWorldView, alpha)} 之间执行纯渲染侧视觉插值。
 *
 * <p>所有插值结果仅保存在轻量值对象与浮点渲染坐标中，严禁写回模拟状态。新生成实体、死亡实体与跨距超过传送阈值（默认 {@value
 * #DEFAULT_TELEPORT_THRESHOLD_CELLS} 格，如超时空传送）的单位直接对齐到当前帧坐标；朝向角度按最短有符号弧段插值并处理 65536 环绕。
 */
public final class WorldViewInterpolator {

    /** 默认瞬移检测阈值（单元格）：单帧位移超过该阈值时不做线性拉扯，直接落位到当前位置。 */
    public static final float DEFAULT_TELEPORT_THRESHOLD_CELLS = 4.0f;

    /** 禁止实例化。 */
    private WorldViewInterpolator() {}

    /**
     * 使用默认瞬移阈值插值当前帧中的存活实体位置与朝向。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}（此时直接取当前帧状态）
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，必须位于 {@code [0, 1]}
     * @return 按当前帧升序实体标识排列的插值结果列表，永不为 {@code null}
     * @throws NullPointerException 若 {@code current} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code alpha} 不在 {@code [0, 1]}
     */
    public static List<InterpolatedEntity> interpolateEntities(
            WorldView previous, WorldView current, float alpha) {
        return interpolateEntities(previous, current, alpha, DEFAULT_TELEPORT_THRESHOLD_CELLS);
    }

    /**
     * 使用自定义瞬移阈值插值当前帧中的存活实体位置与朝向。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}（此时直接取当前帧状态）
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，必须位于 {@code [0, 1]}
     * @param teleportThresholdCells 瞬移判断阈值（单元格），必须为正的有限值
     * @return 按当前帧升序实体标识排列的插值结果列表，永不为 {@code null}
     * @throws NullPointerException 若 {@code current} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code alpha} 或阈值不合法
     */
    public static List<InterpolatedEntity> interpolateEntities(
            WorldView previous, WorldView current, float alpha, float teleportThresholdCells) {
        Objects.requireNonNull(current, "current");
        requireAlpha(alpha);
        requirePositiveThreshold(teleportThresholdCells);

        int[] currentIds = current.entityIds();
        int[] previousIds = previous == null ? null : previous.entityIds();
        List<InterpolatedEntity> result = new ArrayList<>(currentIds.length);
        for (int i = 0; i < currentIds.length; i++) {
            int entityId = currentIds[i];
            EntityView curr = current.entity(entityId);
            if (!curr.isAlive()) {
                continue;
            }
            float currX = FixedConversions.toFloat(curr.x());
            float currY = FixedConversions.toFloat(curr.y());
            float currBrads = curr.heading().toBrads();

            EntityView prev = findPreviousEntity(previous, previousIds, entityId);
            boolean moving = curr.isMoving();
            boolean multiCell = curr.footprintWidth() > 1 || curr.footprintHeight() > 1;
            if (prev == null || !prev.isAlive() || multiCell) {
                result.add(
                        new InterpolatedEntity(
                                curr,
                                currX,
                                currY,
                                currBrads,
                                bradsToDirection256(currBrads),
                                moving));
                continue;
            }

            float prevX = FixedConversions.toFloat(prev.x());
            float prevY = FixedConversions.toFloat(prev.y());
            float dx = currX - prevX;
            float dy = currY - prevY;
            if (Math.abs(dx) > teleportThresholdCells || Math.abs(dy) > teleportThresholdCells) {
                result.add(
                        new InterpolatedEntity(
                                curr,
                                currX,
                                currY,
                                currBrads,
                                bradsToDirection256(currBrads),
                                moving));
                continue;
            }

            float x = prevX + dx * alpha;
            float y = prevY + dy * alpha;
            float headingBrads = interpolateHeadingBrads(prev.heading(), curr.heading(), alpha);
            result.add(
                    new InterpolatedEntity(
                            curr, x, y, headingBrads, bradsToDirection256(headingBrads), moving));
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * 使用默认瞬移阈值插值当前帧中的弹道位置。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，必须位于 {@code [0, 1]}
     * @return 按当前帧升序弹道标识排列的插值结果列表，永不为 {@code null}
     * @throws NullPointerException 若 {@code current} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code alpha} 不在 {@code [0, 1]}
     */
    public static List<InterpolatedProjectile> interpolateProjectiles(
            WorldView previous, WorldView current, float alpha) {
        return interpolateProjectiles(previous, current, alpha, DEFAULT_TELEPORT_THRESHOLD_CELLS);
    }

    /**
     * 使用自定义瞬移阈值插值当前帧中的弹道位置。
     *
     * @param previous 上一逻辑帧快照；可为 {@code null}
     * @param current 当前逻辑帧快照，不得为 {@code null}
     * @param alpha 帧间插值系数，必须位于 {@code [0, 1]}
     * @param teleportThresholdCells 瞬移判断阈值（单元格），必须为正的有限值
     * @return 按当前帧升序弹道标识排列的插值结果列表，永不为 {@code null}
     * @throws NullPointerException 若 {@code current} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code alpha} 或阈值不合法
     */
    public static List<InterpolatedProjectile> interpolateProjectiles(
            WorldView previous, WorldView current, float alpha, float teleportThresholdCells) {
        Objects.requireNonNull(current, "current");
        requireAlpha(alpha);
        requirePositiveThreshold(teleportThresholdCells);

        int[] currentIds = current.projectileIds();
        int[] previousIds = previous == null ? null : previous.projectileIds();
        List<InterpolatedProjectile> result = new ArrayList<>(currentIds.length);
        for (int i = 0; i < currentIds.length; i++) {
            int projectileId = currentIds[i];
            ProjectileView curr = current.projectile(projectileId);
            float currX = FixedConversions.toFloat(curr.x());
            float currY = FixedConversions.toFloat(curr.y());

            ProjectileView prev = findPreviousProjectile(previous, previousIds, projectileId);
            if (prev == null) {
                result.add(new InterpolatedProjectile(curr, currX, currY));
                continue;
            }
            float prevX = FixedConversions.toFloat(prev.x());
            float prevY = FixedConversions.toFloat(prev.y());
            float dx = currX - prevX;
            float dy = currY - prevY;
            if (Math.abs(dx) > teleportThresholdCells || Math.abs(dy) > teleportThresholdCells) {
                result.add(new InterpolatedProjectile(curr, currX, currY));
                continue;
            }
            result.add(new InterpolatedProjectile(curr, prevX + dx * alpha, prevY + dy * alpha));
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * 按最短有符号角增量在两个 {@link Angle} 之间插值，并把结果规范到 {@code [0, 65536)} 等分。
     *
     * @param previous 起始角度，不得为 {@code null}
     * @param current 目标角度，不得为 {@code null}
     * @param alpha 插值系数，位于 {@code [0, 1]}
     * @return 规范化到 {@code [0, 65536)} 的插值等分角度
     * @throws NullPointerException 若任一角度为 {@code null}
     * @throws IllegalArgumentException 若 {@code alpha} 不在 {@code [0, 1]}
     */
    public static float interpolateHeadingBrads(Angle previous, Angle current, float alpha) {
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(current, "current");
        requireAlpha(alpha);
        int delta = previous.shortestDeltaTo(current);
        float raw = previous.toBrads() + delta * alpha;
        float wrapped = raw % Angle.FULL_TURN;
        if (wrapped < 0.0f) {
            wrapped += Angle.FULL_TURN;
        }
        if (wrapped >= Angle.FULL_TURN) {
            return 0.0f;
        }
        return wrapped;
    }

    /**
     * 把 {@code [0, 65536)} 等分角度四舍五入并环绕映射到 0–255 地图方向。
     *
     * @param brads 等分角度，必须为有限值
     * @return 位于 {@code [0, 255]} 的地图方向
     * @throws IllegalArgumentException 若 {@code brads} 不是有限值
     */
    public static int bradsToDirection256(float brads) {
        if (!Float.isFinite(brads)) {
            throw new IllegalArgumentException("角度必须是有限值: " + brads);
        }
        float normalized = brads % Angle.FULL_TURN;
        if (normalized < 0.0f) {
            normalized += Angle.FULL_TURN;
        }
        return Math.round(normalized * 256.0f / Angle.FULL_TURN) & 0xFF;
    }

    /**
     * 通过二分查找在上一帧实体的有序标识表中定位同标识实体快照。
     *
     * @param previous 上一 tick 的世界快照，可为 {@code null}
     * @param previousIds 上一 tick 按升序排列的实体标识数组，可为 {@code null}
     * @param entityId 目标实体标识
     * @return 找到的上一 tick 实体快照；不存在或输入为空时返回 {@code null}
     */
    private static EntityView findPreviousEntity(
            WorldView previous, int[] previousIds, int entityId) {
        if (previous == null || previousIds == null || previousIds.length == 0) {
            return null;
        }
        int index = Arrays.binarySearch(previousIds, entityId);
        return index >= 0 ? previous.entity(entityId) : null;
    }

    /**
     * 通过二分查找在上一帧抛射物的有序标识表中定位同标识抛射物快照。
     *
     * @param previous 上一 tick 的世界快照，可为 {@code null}
     * @param previousIds 上一 tick 按升序排列的抛射物标识数组，可为 {@code null}
     * @param projectileId 目标抛射物标识
     * @return 找到的上一 tick 抛射物快照；不存在或输入为空时返回 {@code null}
     */
    private static ProjectileView findPreviousProjectile(
            WorldView previous, int[] previousIds, int projectileId) {
        if (previous == null || previousIds == null || previousIds.length == 0) {
            return null;
        }
        int index = Arrays.binarySearch(previousIds, projectileId);
        return index >= 0 ? previous.projectile(projectileId) : null;
    }

    /**
     * 校验插值系数 {@code alpha} 必须为 {@code [0, 1]} 内的有限浮点数。
     *
     * @param alpha 待校验的插值系数
     * @throws IllegalArgumentException 当 {@code alpha} 非有限数或超出 {@code [0, 1]} 时抛出
     */
    private static void requireAlpha(float alpha) {
        if (!Float.isFinite(alpha) || alpha < 0.0f || alpha > 1.0f) {
            throw new IllegalArgumentException("插值系数 alpha 必须位于 [0, 1]: " + alpha);
        }
    }

    /**
     * 校验瞬移检测阈值必须为正的有限浮点数。
     *
     * @param threshold 待校验的瞬移阈值（单元格）
     * @throws IllegalArgumentException 当阈值非正或为无穷大/NaN 时抛出
     */
    private static void requirePositiveThreshold(float threshold) {
        if (!(threshold > 0.0f) || Float.isInfinite(threshold)) {
            throw new IllegalArgumentException("瞬移阈值必须是正的有限值: " + threshold);
        }
    }

    /**
     * 单帧插值后的存活实体视觉状态。
     *
     * @param entity 当前帧的只读实体视图，不得为 {@code null}
     * @param x 插值后世界 X（单元格）
     * @param y 插值后世界 Y（单元格）
     * @param headingBrads 插值后朝向等分值 {@code [0, 65536)}
     * @param direction256 插值后 0–255 离散方向
     * @param moving 当前实体是否处于移动行进状态
     */
    public record InterpolatedEntity(
            EntityView entity,
            float x,
            float y,
            float headingBrads,
            int direction256,
            boolean moving) {

        /**
         * 构造默认静止状态的插值实体。
         *
         * @param entity 当前帧的只读实体视图，不得为 {@code null}
         * @param x 插值后世界 X（单元格）
         * @param y 插值后世界 Y（单元格）
         * @param headingBrads 插值后朝向等分值 {@code [0, 65536)}
         * @param direction256 插值后 0–255 离散方向
         */
        public InterpolatedEntity(
                EntityView entity, float x, float y, float headingBrads, int direction256) {
            this(entity, x, y, headingBrads, direction256, false);
        }

        /**
         * 校验插值实体。
         *
         * @throws NullPointerException 若 {@code entity} 为 {@code null}
         * @throws IllegalArgumentException 若坐标、朝向或方向不合法
         */
        public InterpolatedEntity {
            Objects.requireNonNull(entity, "entity");
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(headingBrads)) {
                throw new IllegalArgumentException("插值实体坐标与朝向必须是有限值");
            }
            if (direction256 < 0 || direction256 > 255) {
                throw new IllegalArgumentException("离散方向必须位于 [0, 255]: " + direction256);
            }
        }
    }

    /**
     * 单帧插值后的弹道视觉状态。
     *
     * @param projectile 当前帧的只读弹道视图，不得为 {@code null}
     * @param x 插值后世界 X（单元格）
     * @param y 插值后世界 Y（单元格）
     */
    public record InterpolatedProjectile(ProjectileView projectile, float x, float y) {

        /**
         * 校验插值弹道。
         *
         * @throws NullPointerException 若 {@code projectile} 为 {@code null}
         * @throws IllegalArgumentException 若坐标非有限值
         */
        public InterpolatedProjectile {
            Objects.requireNonNull(projectile, "projectile");
            if (!Float.isFinite(x) || !Float.isFinite(y)) {
                throw new IllegalArgumentException("插值弹道坐标必须是有限值: " + x + "," + y);
            }
        }
    }
}
