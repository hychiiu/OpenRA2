package org.openra2.core.math;

import java.util.Objects;

/**
 * 16.16 有符号定点数（I16F16）。
 *
 * <p>内部以 32 位有符号整数存储，高 16 位为整数部分，低 16 位为小数部分。可表示范围为 {@link #MIN_VALUE} 到 {@link #MAX_VALUE}，最小精度为
 * {@code 1/65536}。
 *
 * <p>全部运算只使用整数，跨平台结果一致。乘法与除法采用「四舍五入，半分远离零」（round half away from zero）。结果超出可表示范围或除数为零时抛出 {@link
 * ArithmeticException}，以便确定性模拟及早暴露错误。
 *
 * <p>本类型是不可变的。逻辑路径不得将本类型转换为 {@code float} 或 {@code double}；与屏幕坐标的转换只允许发生在渲染层。
 */
public final class Fixed16 implements Comparable<Fixed16> {

    /** 小数部分占用的位数。 */
    public static final int FRACTION_BITS = 16;

    /** 单位 1.0 对应的底层整数，即 {@code 1 << FRACTION_BITS}。 */
    public static final int UNIT = 1 << FRACTION_BITS;

    /** 值为 0 的常量。 */
    public static final Fixed16 ZERO = fromRaw(0);

    /** 值为 1 的常量。 */
    public static final Fixed16 ONE = fromRaw(UNIT);

    /** 可表示的最小值为 {@code -32768.0}。 */
    public static final Fixed16 MIN_VALUE = fromRaw(Integer.MIN_VALUE);

    /** 可表示的最大值，等于 {@code 32767 + 65535/65536}。 */
    public static final Fixed16 MAX_VALUE = fromRaw(Integer.MAX_VALUE);

    private final int raw;

    private Fixed16(int raw) {
        this.raw = raw;
    }

    /**
     * 用底层 16.16 位模式构造定点数。
     *
     * @param raw 底层位模式
     * @return 对应的定点数，永不为 {@code null}
     */
    public static Fixed16 fromRaw(int raw) {
        return new Fixed16(raw);
    }

    /**
     * 用整数构造定点数，小数部分为零。
     *
     * @param value 整数部分，必须位于 {@code [-32768, 32767]}
     * @return 对应的定点数，永不为 {@code null}
     * @throws ArithmeticException 若 {@code value} 超出 16 位有符号整数范围
     */
    public static Fixed16 fromInt(int value) {
        if (value < Short.MIN_VALUE || value > Short.MAX_VALUE) {
            throw new ArithmeticException("Fixed16.fromInt 超出范围: " + value);
        }
        return new Fixed16(value * UNIT);
    }

    /**
     * 用整数比值构造定点数，等价于 {@code numerator / denominator} 并按本类型规则四舍五入。
     *
     * @param numerator 分子
     * @param denominator 分母
     * @return 对应的定点数，永不为 {@code null}
     * @throws ArithmeticException 若分母为零或结果溢出
     */
    public static Fixed16 fromRatio(int numerator, int denominator) {
        if (denominator == 0) {
            throw new ArithmeticException("Fixed16.fromRatio 分母为零");
        }
        return fromRaw(numerator).divide(fromRaw(denominator));
    }

    /**
     * 返回底层 16.16 位模式。
     *
     * @return 底层整数
     */
    public int raw() {
        return raw;
    }

    /**
     * 向零截取整数部分。
     *
     * <p>例如 {@code 1.9} 得到 {@code 1}，{@code -1.9} 得到 {@code -1}。
     *
     * @return 向零截取后的整数部分
     */
    public int toInt() {
        return raw / UNIT;
    }

    /**
     * 当且仅当小数部分为零时返回整数部分。
     *
     * @return 精确的整数部分
     * @throws ArithmeticException 若存在非零小数部分
     */
    public int toIntExact() {
        if (raw % UNIT != 0) {
            throw new ArithmeticException("Fixed16 带有小数部分，无法精确转为整数: " + this);
        }
        return raw / UNIT;
    }

    /**
     * 返回与 {@code other} 的和。
     *
     * @param other 右侧操作数，不得为 {@code null}
     * @return 和，永不为 {@code null}
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     * @throws ArithmeticException 若结果溢出
     */
    public Fixed16 add(Fixed16 other) {
        Objects.requireNonNull(other, "other");
        int result = raw + other.raw;
        // 两加数同号而结果异号，说明有符号加法溢出。
        if (((raw ^ result) & (other.raw ^ result)) < 0) {
            throw new ArithmeticException("Fixed16 加法溢出: " + this + " + " + other);
        }
        return fromRaw(result);
    }

    /**
     * 返回与 {@code other} 的差，即 {@code this - other}。
     *
     * @param other 右侧操作数，不得为 {@code null}
     * @return 差，永不为 {@code null}
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     * @throws ArithmeticException 若结果溢出
     */
    public Fixed16 subtract(Fixed16 other) {
        Objects.requireNonNull(other, "other");
        int result = raw - other.raw;
        // 被减数与减数异号，且结果与被减数异号，说明有符号减法溢出。
        if (((raw ^ other.raw) & (raw ^ result)) < 0) {
            throw new ArithmeticException("Fixed16 减法溢出: " + this + " - " + other);
        }
        return fromRaw(result);
    }

    /**
     * 返回相反数。
     *
     * @return 相反数，永不为 {@code null}
     * @throws ArithmeticException 若对本类型最小值取反（该值没有对应的正数表示）
     */
    public Fixed16 negate() {
        if (raw == Integer.MIN_VALUE) {
            throw new ArithmeticException("Fixed16 取反溢出: " + this);
        }
        return fromRaw(-raw);
    }

    /**
     * 返回绝对值。
     *
     * @return 绝对值，永不为 {@code null}
     * @throws ArithmeticException 若对本类型最小值取绝对值
     */
    public Fixed16 abs() {
        if (raw >= 0) {
            return this;
        }
        return negate();
    }

    /**
     * 返回与 {@code other} 的乘积，按半分远离零的规则舍入到 16.16。
     *
     * @param other 右侧操作数，不得为 {@code null}
     * @return 乘积，永不为 {@code null}
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     * @throws ArithmeticException 若结果溢出
     */
    public Fixed16 multiply(Fixed16 other) {
        Objects.requireNonNull(other, "other");
        // 先用向零取整的整除得到商，再按余数落实「半分远离零」。
        // 不能先加半分再做算术右移：右移对负数向负无穷截断，会把 -0.5 * 0.5 错成比 -0.25 更小的值。
        long product = (long) raw * (long) other.raw;
        long quotient = product / UNIT;
        long remainder = product % UNIT;
        long absRemainder = remainder >= 0 ? remainder : -remainder;
        if (absRemainder * 2L >= UNIT) {
            quotient += product >= 0 ? 1L : -1L;
        }
        if (quotient > Integer.MAX_VALUE || quotient < Integer.MIN_VALUE) {
            throw new ArithmeticException("Fixed16 乘法溢出: " + this + " * " + other);
        }
        return fromRaw((int) quotient);
    }

    /**
     * 返回与 {@code other} 的商，按半分远离零的规则舍入到 16.16。
     *
     * @param other 除数，不得为 {@code null}
     * @return 商，永不为 {@code null}
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     * @throws ArithmeticException 若除数为零或结果溢出
     */
    public Fixed16 divide(Fixed16 other) {
        Objects.requireNonNull(other, "other");
        if (other.raw == 0) {
            throw new ArithmeticException("Fixed16 除数为零");
        }
        long dividend = ((long) raw) << FRACTION_BITS;
        long divisor = other.raw;
        long quotient = dividend / divisor;
        long remainder = dividend % divisor;
        long absRemainder = remainder >= 0 ? remainder : -remainder;
        long absDivisor = divisor >= 0 ? divisor : -divisor;
        // 余数绝对值至少为除数一半时，向远离零的方向进一，以落实「半分远离零」。
        if (absRemainder * 2L >= absDivisor) {
            boolean sameSign = (dividend >= 0) == (divisor >= 0);
            quotient += sameSign ? 1L : -1L;
        }
        if (quotient > Integer.MAX_VALUE || quotient < Integer.MIN_VALUE) {
            throw new ArithmeticException("Fixed16 除法溢出: " + this + " / " + other);
        }
        return fromRaw((int) quotient);
    }

    /**
     * 返回本值的符号：负数为 {@code -1}，零为 {@code 0}，正数为 {@code 1}。
     *
     * @return 符号
     */
    public int signum() {
        if (raw < 0) {
            return -1;
        }
        if (raw > 0) {
            return 1;
        }
        return 0;
    }

    /**
     * 判断是否为零。
     *
     * @return 若为零返回 {@code true}
     */
    public boolean isZero() {
        return raw == 0;
    }

    /**
     * 判断是否为正数。
     *
     * @return 若严格大于零返回 {@code true}
     */
    public boolean isPositive() {
        return raw > 0;
    }

    /**
     * 判断是否为负数。
     *
     * @return 若严格小于零返回 {@code true}
     */
    public boolean isNegative() {
        return raw < 0;
    }

    /**
     * 返回两个定点数中的较小者。
     *
     * @param a 第一个操作数，不得为 {@code null}
     * @param b 第二个操作数，不得为 {@code null}
     * @return 较小者；相等时返回 {@code a}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static Fixed16 min(Fixed16 a, Fixed16 b) {
        Objects.requireNonNull(a, "a");
        Objects.requireNonNull(b, "b");
        return a.raw <= b.raw ? a : b;
    }

    /**
     * 返回两个定点数中的较大者。
     *
     * @param a 第一个操作数，不得为 {@code null}
     * @param b 第二个操作数，不得为 {@code null}
     * @return 较大者；相等时返回 {@code a}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static Fixed16 max(Fixed16 a, Fixed16 b) {
        Objects.requireNonNull(a, "a");
        Objects.requireNonNull(b, "b");
        return a.raw >= b.raw ? a : b;
    }

    /**
     * 按数值比较两个定点数。
     *
     * @param other 另一个定点数，不得为 {@code null}
     * @return 负、零或正，含义与 {@link Integer#compare(int, int)} 相同
     * @throws NullPointerException 若 {@code other} 为 {@code null}
     */
    @Override
    public int compareTo(Fixed16 other) {
        Objects.requireNonNull(other, "other");
        return Integer.compare(raw, other.raw);
    }

    /**
     * 判断是否与 {@code obj} 表示同一数值。
     *
     * @param obj 另一个对象，可以为 {@code null}
     * @return 当且仅当是相等的 {@code Fixed16} 时返回 {@code true}
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof Fixed16 other)) {
            return false;
        }
        return raw == other.raw;
    }

    /**
     * 返回基于底层位模式的哈希码。
     *
     * @return 哈希码
     */
    @Override
    public int hashCode() {
        return raw;
    }

    /**
     * 返回十进制文本，不含浮点运算。
     *
     * <p>小数部分最多保留 8 位，并去掉末尾多余的零。负数零整数部分仍保留负号，例如 {@code -0.5}。
     *
     * @return 十进制表示，永不为 {@code null}
     */
    @Override
    public String toString() {
        if (raw == 0) {
            return "0";
        }
        boolean negative = raw < 0;
        long abs = raw == Integer.MIN_VALUE ? 1L << 31 : (negative ? -((long) raw) : raw);
        long integer = abs / UNIT;
        long fraction = abs % UNIT;
        if (fraction == 0) {
            return negative ? "-" + integer : Long.toString(integer);
        }
        long scale = 100_000_000L;
        long digits = (fraction * scale + (UNIT / 2)) / UNIT;
        if (digits == scale) {
            integer++;
            digits = 0;
            if (digits == 0) {
                return negative ? "-" + integer : Long.toString(integer);
            }
        }
        StringBuilder fractionText = new StringBuilder(8);
        String padded = Long.toString(digits + scale);
        fractionText.append(padded, 1, padded.length());
        while (fractionText.length() > 1 && fractionText.charAt(fractionText.length() - 1) == '0') {
            fractionText.deleteCharAt(fractionText.length() - 1);
        }
        String sign = negative ? "-" : "";
        return sign + integer + "." + fractionText;
    }
}
