package org.openra2.core.math;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class Fixed16Test {

    @Test
    void fromIntPreservesWholeValues() {
        assertEquals(0, Fixed16.fromInt(0).raw());
        assertEquals(Fixed16.UNIT, Fixed16.fromInt(1).raw());
        assertEquals(-2 * Fixed16.UNIT, Fixed16.fromInt(-2).raw());
        assertEquals(Short.MAX_VALUE * (long) Fixed16.UNIT, Fixed16.fromInt(Short.MAX_VALUE).raw());
        assertEquals(Integer.MIN_VALUE, Fixed16.fromInt(Short.MIN_VALUE).raw());
    }

    @Test
    void fromIntRejectsOutOfRangeValues() {
        assertThrows(ArithmeticException.class, () -> Fixed16.fromInt(Short.MAX_VALUE + 1));
        assertThrows(ArithmeticException.class, () -> Fixed16.fromInt(Short.MIN_VALUE - 1));
    }

    @Test
    void additionAndSubtractionAreExact() {
        Fixed16 left = Fixed16.fromInt(3).add(Fixed16.fromRatio(1, 2));
        Fixed16 right = Fixed16.fromRatio(1, 4);
        assertEquals(Fixed16.fromRatio(15, 4), left.add(right));
        assertEquals(Fixed16.fromRatio(13, 4), left.subtract(right));
    }

    @Test
    void additionDetectsOverflow() {
        assertThrows(ArithmeticException.class, () -> Fixed16.MAX_VALUE.add(Fixed16.fromRaw(1)));
        assertThrows(ArithmeticException.class, () -> Fixed16.MIN_VALUE.add(Fixed16.fromRaw(-1)));
    }

    @Test
    void subtractionDetectsOverflow() {
        assertThrows(ArithmeticException.class, () -> Fixed16.MIN_VALUE.subtract(Fixed16.ONE));
        assertThrows(
                ArithmeticException.class, () -> Fixed16.MAX_VALUE.subtract(Fixed16.fromRaw(-1)));
    }

    @Test
    void negateAndAbsHandleSigns() {
        assertEquals(Fixed16.fromInt(-3), Fixed16.fromInt(3).negate());
        assertEquals(Fixed16.fromInt(3), Fixed16.fromInt(-3).abs());
        assertEquals(Fixed16.ZERO, Fixed16.ZERO.negate());
        assertThrows(ArithmeticException.class, Fixed16.MIN_VALUE::negate);
        assertThrows(ArithmeticException.class, Fixed16.MIN_VALUE::abs);
    }

    @Test
    void multiplyUsesRoundHalfAwayFromZero() {
        assertEquals(Fixed16.fromInt(5), Fixed16.fromRatio(5, 2).multiply(Fixed16.fromInt(2)));
        assertEquals(
                Fixed16.fromRatio(1, 4), Fixed16.fromRatio(1, 2).multiply(Fixed16.fromRatio(1, 2)));
        assertEquals(
                Fixed16.fromRatio(-1, 4),
                Fixed16.fromRatio(-1, 2).multiply(Fixed16.fromRatio(1, 2)));
        assertEquals(
                Fixed16.fromRatio(1, 4),
                Fixed16.fromRatio(-1, 2).multiply(Fixed16.fromRatio(-1, 2)));
        // 最小正值的一半恰好位于中点，应远离零进到 1/65536。
        assertEquals(
                Fixed16.fromRaw(1), Fixed16.fromRaw(1).multiply(Fixed16.fromRaw(Fixed16.UNIT / 2)));
        // 略小于一半则舍去到 0。
        assertEquals(
                Fixed16.ZERO, Fixed16.fromRaw(1).multiply(Fixed16.fromRaw(Fixed16.UNIT / 2 - 1)));
    }

    @Test
    void divideUsesRoundHalfAwayFromZeroAndRejectsZero() {
        assertEquals(Fixed16.fromInt(2), Fixed16.fromInt(6).divide(Fixed16.fromInt(3)));
        assertEquals(Fixed16.fromRatio(-5, 2), Fixed16.fromInt(5).divide(Fixed16.fromInt(-2)));
        assertThrows(ArithmeticException.class, () -> Fixed16.ONE.divide(Fixed16.ZERO));
        assertThrows(
                ArithmeticException.class, () -> Fixed16.MIN_VALUE.divide(Fixed16.fromInt(-1)));
    }

    @Test
    void fromRatioRejectsZeroDenominator() {
        assertThrows(ArithmeticException.class, () -> Fixed16.fromRatio(1, 0));
    }

    @Test
    void toIntTruncatesTowardZero() {
        assertEquals(1, Fixed16.fromRatio(19, 10).toInt());
        assertEquals(-1, Fixed16.fromRatio(-19, 10).toInt());
        assertEquals(2, Fixed16.fromInt(2).toIntExact());
        assertThrows(ArithmeticException.class, () -> Fixed16.fromRatio(1, 2).toIntExact());
    }

    @Test
    void comparisonAndSigns() {
        assertTrue(Fixed16.ONE.compareTo(Fixed16.ZERO) > 0);
        assertTrue(Fixed16.fromInt(-1).isNegative());
        assertTrue(Fixed16.fromInt(2).isPositive());
        assertTrue(Fixed16.ZERO.isZero());
        assertEquals(-1, Fixed16.fromInt(-4).signum());
        assertEquals(Fixed16.fromInt(-3), Fixed16.min(Fixed16.fromInt(-3), Fixed16.ZERO));
        assertEquals(Fixed16.ONE, Fixed16.max(Fixed16.ZERO, Fixed16.ONE));
    }

    @Test
    void equalsAndHashCodeUseRawBits() {
        Fixed16 first = Fixed16.fromRatio(3, 2);
        Fixed16 second = Fixed16.fromRaw(first.raw());
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertFalse(first.equals(Fixed16.ONE));
    }

    @Test
    void toStringDoesNotUseFloatingPointAndFormatsFractions() {
        assertEquals("0", Fixed16.ZERO.toString());
        assertEquals("3", Fixed16.fromInt(3).toString());
        assertEquals("-3", Fixed16.fromInt(-3).toString());
        assertEquals("0.5", Fixed16.fromRatio(1, 2).toString());
        assertEquals("-0.5", Fixed16.fromRatio(-1, 2).toString());
        assertEquals("-32768", Fixed16.MIN_VALUE.toString());
    }

    @Test
    void requireNonNullOnBinaryOperations() {
        assertThrows(NullPointerException.class, () -> Fixed16.ONE.add(null));
        assertThrows(NullPointerException.class, () -> Fixed16.ONE.subtract(null));
        assertThrows(NullPointerException.class, () -> Fixed16.ONE.multiply(null));
        assertThrows(NullPointerException.class, () -> Fixed16.ONE.divide(null));
    }
}
