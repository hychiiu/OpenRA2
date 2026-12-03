package org.openra2.sim.pathfinding;

import java.util.Objects;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;

/**
 * 格子移动共用的定点运算。
 *
 * <p>这些运算只使用整数与 {@link Fixed16}，供寻路跟随、单位移动和弹道推进复用。
 */
public final class MovementMath {

    /** 禁止实例化。 */
    private MovementMath() {}

    /**
     * 把一个坐标向目标靠近，最多移动 {@code limit}。剩余距离不超过步长时直接贴合，以免舍入误差阻止到达。
     *
     * @param current 当前值，不得为 {@code null}
     * @param target 目标值，不得为 {@code null}
     * @param limit 最大步长，不得为 {@code null}，且必须非负
     * @return 新的坐标，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若步长为负
     */
    public static Fixed16 approach(Fixed16 current, Fixed16 target, Fixed16 limit) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(limit, "limit");
        if (limit.isNegative()) {
            throw new IllegalArgumentException("步长必须非负: " + limit);
        }
        Fixed16 remaining = target.subtract(current);
        if (remaining.abs().compareTo(limit) <= 0) {
            return target;
        }
        if (remaining.isNegative()) {
            return current.subtract(limit);
        }
        return current.add(limit);
    }

    /**
     * 把本帧位移的符号映射为八方向朝向：0 度指向 +X，90 度指向 +Y。
     *
     * @param signX X 方向符号
     * @param signY Y 方向符号
     * @return 朝向，永不为 {@code null}
     * @throws IllegalArgumentException 若两个符号都为 0
     */
    public static Angle headingFor(int signX, int signY) {
        if (signX == 0 && signY == 0) {
            throw new IllegalArgumentException("零位移没有朝向");
        }
        if (signX > 0 && signY == 0) {
            return Angle.ZERO;
        }
        if (signX > 0 && signY > 0) {
            return Angle.fromDegrees(45);
        }
        if (signX == 0 && signY > 0) {
            return Angle.QUARTER;
        }
        if (signX < 0 && signY > 0) {
            return Angle.fromDegrees(135);
        }
        if (signX < 0 && signY == 0) {
            return Angle.HALF;
        }
        if (signX < 0 && signY < 0) {
            return Angle.fromDegrees(225);
        }
        if (signX == 0 && signY < 0) {
            return Angle.THREE_QUARTERS;
        }
        return Angle.fromDegrees(315);
    }

    /**
     * 把「每秒单元格」换算成每一逻辑帧的位移上限。
     *
     * @param cellsPerSecond 每秒速度，不得为 {@code null}，且必须非负
     * @param ticksPerSecond 逻辑帧率，必须为正
     * @return 每帧位移，永不为 {@code null}
     * @throws NullPointerException 若速度为 {@code null}
     * @throws IllegalArgumentException 若速度为负或帧率不是正数
     */
    public static Fixed16 speedPerTick(Fixed16 cellsPerSecond, int ticksPerSecond) {
        Objects.requireNonNull(cellsPerSecond, "cellsPerSecond");
        if (cellsPerSecond.isNegative()) {
            throw new IllegalArgumentException("速度必须非负: " + cellsPerSecond);
        }
        if (ticksPerSecond <= 0) {
            throw new IllegalArgumentException("逻辑帧率必须为正: " + ticksPerSecond);
        }
        return cellsPerSecond.divide(Fixed16.fromInt(ticksPerSecond));
    }

    /**
     * 用平方距离判断两点是否位于射程内，从而避免开方。
     *
     * @param fromX 起点 X，不得为 {@code null}
     * @param fromY 起点 Y，不得为 {@code null}
     * @param toX 终点 X，不得为 {@code null}
     * @param toY 终点 Y，不得为 {@code null}
     * @param range 射程，不得为 {@code null}，且必须非负
     * @return 若平方距离不超过射程平方返回 {@code true}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若射程为负
     */
    public static boolean inRange(
            Fixed16 fromX, Fixed16 fromY, Fixed16 toX, Fixed16 toY, Fixed16 range) {
        Objects.requireNonNull(fromX, "fromX");
        Objects.requireNonNull(fromY, "fromY");
        Objects.requireNonNull(toX, "toX");
        Objects.requireNonNull(toY, "toY");
        Objects.requireNonNull(range, "range");
        if (range.isNegative()) {
            throw new IllegalArgumentException("射程必须非负: " + range);
        }
        Fixed16 deltaX = toX.subtract(fromX);
        Fixed16 deltaY = toY.subtract(fromY);
        return deltaX.multiply(deltaX).add(deltaY.multiply(deltaY)).compareTo(range.multiply(range))
                <= 0;
    }
}
