package org.openra2.core.math;

import java.util.Objects;

/**
 * 以 65536 等分为一周的确定性角度。
 *
 * <p>底层以 {@code 0} 到 {@code 65535} 的整数存储，{@code 0} 表示 0 度，{@code 16384} 表示 90
 * 度。全部运算自动环绕，不使用浮点或三角函数。正弦、余弦等查表运算不在本类型范围内，将由后续完整实现单独提供。
 *
 * <p>本类型是不可变的。
 */
public final class Angle implements Comparable<Angle> {

    /** 一周对应的等分数，也是角度的模。 */
    public static final int FULL_TURN = 65536;

    /** 0 度。 */
    public static final Angle ZERO = fromBrads(0);

    /** 90 度。 */
    public static final Angle QUARTER = fromBrads(FULL_TURN / 4);

    /** 180 度。 */
    public static final Angle HALF = fromBrads(FULL_TURN / 2);

    /** 270 度。 */
    public static final Angle THREE_QUARTERS = fromBrads((FULL_TURN / 4) * 3);

    private final int brads;

    private Angle(int brads) {
        this.brads = brads;
    }

    /**
     * 用等分值构造角度，并归一化到 {@code [0, 65535]}。
     *
     * @param brads 任意整数等分值，可超出一周或为负
     * @return 归一化后的角度，永不为 {@code null}
     */
    public static Angle fromBrads(int brads) {
        return new Angle(normalize(brads));
    }

    /**
     * 用整数度数构造角度，并按半分远离零的规则舍入到最近等分。
     *
     * @param degrees 度数，可以为任意整数
     * @return 对应角度，永不为 {@code null}
     */
    public static Angle fromDegrees(int degrees) {
        long numerator = (long) degrees * (long) FULL_TURN;
        long quotient = numerator / 360L;
        long remainder = numerator % 360L;
        long absRemainder = remainder >= 0 ? remainder : -remainder;
        if (absRemainder * 2L >= 360L) {
            quotient += numerator >= 0 ? 1L : -1L;
        }
        return fromBrads((int) quotient);
    }

    /**
     * 返回归一化后的等分值，位于 {@code [0, 65535]}。
     *
     * @return 等分值
     */
    public int toBrads() {
        return brads;
    }

    /**
     * 返回与 {@code other} 之和，并环绕一周。
     *
     * @param other 右侧角度，不得为 {@code null}
     * @return 和，永不为 {@code null}
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     */
    public Angle add(Angle other) {
        Objects.requireNonNull(other, "other");
        return fromBrads(brads + other.brads);
    }

    /**
     * 返回与 {@code other} 之差，并环绕一周。
     *
     * @param other 被减去的角度，不得为 {@code null}
     * @return 差，永不为 {@code null}
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     */
    public Angle subtract(Angle other) {
        Objects.requireNonNull(other, "other");
        return fromBrads(brads - other.brads);
    }

    /**
     * 返回相反方向，即增加半周。
     *
     * @return 相反方向，永不为 {@code null}
     */
    public Angle opposite() {
        return fromBrads(brads + HALF.brads);
    }

    /**
     * 返回从本角转到 {@code other} 的最短有符号增量。
     *
     * <p>结果位于 {@code (-32768, 32768]}，正值表示按等分增大的方向。180 度时约定取正半周。
     *
     * @param other 目标角度，不得为 {@code null}
     * @return 最短有符号增量，单位为等分
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     */
    public int shortestDeltaTo(Angle other) {
        Objects.requireNonNull(other, "other");
        int rawDelta = other.brads - brads;
        return normalizeSigned(rawDelta);
    }

    /**
     * 按等分值比较两个角度的归一化表示。
     *
     * @param other 另一个角度，不得为 {@code null}
     * @return 负、零或正，含义与 {@link Integer#compare(int, int)} 相同
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     */
    @Override
    public int compareTo(Angle other) {
        Objects.requireNonNull(other, "other");
        return Integer.compare(brads, other.brads);
    }

    /**
     * 判断是否与 {@code obj} 表示同一归一化角度。
     *
     * @param obj 另一个对象，可以为 {@code null}
     * @return 当且仅当是相等的 {@code Angle} 时返回 {@code true}
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof Angle other)) {
            return false;
        }
        return brads == other.brads;
    }

    /**
     * 返回基于归一化等分值的哈希码。
     *
     * @return 哈希码
     */
    @Override
    public int hashCode() {
        return brads;
    }

    /**
     * 返回形如 {@code 16384/65536} 的文本表示。
     *
     * @return 文本表示，永不为 {@code null}
     */
    @Override
    public String toString() {
        return brads + "/" + FULL_TURN;
    }

    /**
     * 将任意等分值归一化到 {@code [0, FULL_TURN)}。
     *
     * @param value 任意整数
     * @return 归一化结果
     */
    private static int normalize(int value) {
        int modulo = value % FULL_TURN;
        if (modulo < 0) {
            modulo += FULL_TURN;
        }
        return modulo;
    }

    /**
     * 将差值归一化到最短有符号区间 {@code (-FULL_TURN/2, FULL_TURN/2]}。
     *
     * @param value 原始差值
     * @return 最短有符号增量
     */
    private static int normalizeSigned(int value) {
        int modulo = normalize(value);
        if (modulo > FULL_TURN / 2) {
            return modulo - FULL_TURN;
        }
        return modulo;
    }
}
