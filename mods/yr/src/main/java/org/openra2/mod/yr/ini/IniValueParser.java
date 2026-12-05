package org.openra2.mod.yr.ini;

import java.util.Locale;
import java.util.OptionalInt;

/**
 * 原版 INI 字段的整数、布尔、千分定点数与占地解析。
 *
 * <p>全部换算均使用整数算术，不引入浮点。
 */
public final class IniValueParser {

    /** 禁止实例化。 */
    private IniValueParser() {}

    /**
     * 把文本解析为整数，允许前导正负号，忽略周围空白。
     *
     * @param raw 原始文本，可为 {@code null}
     * @return 整数值；无法解析或为 {@code null} 时为空
     */
    public static OptionalInt parseInt(String raw) {
        if (raw == null) {
            return OptionalInt.empty();
        }
        String trimmed = raw.strip();
        if (trimmed.isEmpty()) {
            return OptionalInt.empty();
        }
        int start = 0;
        boolean negative = false;
        char first = trimmed.charAt(0);
        if (first == '+' || first == '-') {
            negative = first == '-';
            start = 1;
        }
        if (start >= trimmed.length()) {
            return OptionalInt.empty();
        }
        long value = 0;
        for (int i = start; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (ch < '0' || ch > '9') {
                return OptionalInt.empty();
            }
            value = value * 10 + (ch - '0');
            if (value > (long) Integer.MAX_VALUE + 1) {
                return OptionalInt.empty();
            }
        }
        if (negative) {
            if (value > (long) Integer.MAX_VALUE + 1) {
                return OptionalInt.empty();
            }
            if (value == (long) Integer.MAX_VALUE + 1) {
                return OptionalInt.of(Integer.MIN_VALUE);
            }
            return OptionalInt.of((int) -value);
        }
        if (value > Integer.MAX_VALUE) {
            return OptionalInt.empty();
        }
        return OptionalInt.of((int) value);
    }

    /**
     * 把形如 {@code 0.7}、{@code .7}、{@code 1} 的十进制文本解析为千分之一单位的整数。
     *
     * <p>例如 {@code 0.7} 与 {@code .7} 均得到 700，{@code 1} 得到 1000。超过三位小数时向零截断。
     *
     * @param raw 原始文本，可为 {@code null}
     * @return 千分之一单位；无法解析时为空
     */
    public static OptionalInt parseMilli(String raw) {
        if (raw == null) {
            return OptionalInt.empty();
        }
        String trimmed = raw.strip();
        if (trimmed.isEmpty()) {
            return OptionalInt.empty();
        }
        int start = 0;
        boolean negative = false;
        char first = trimmed.charAt(0);
        if (first == '+' || first == '-') {
            negative = first == '-';
            start = 1;
        }
        int whole = 0;
        int frac = 0;
        int fracDigits = 0;
        boolean seenDot = false;
        boolean seenDigit = false;
        for (int i = start; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (ch == '.') {
                if (seenDot) {
                    return OptionalInt.empty();
                }
                seenDot = true;
                continue;
            }
            if (ch < '0' || ch > '9') {
                return OptionalInt.empty();
            }
            seenDigit = true;
            if (seenDot) {
                if (fracDigits < 3) {
                    frac = frac * 10 + (ch - '0');
                    fracDigits++;
                }
            } else {
                whole = whole * 10 + (ch - '0');
                if (whole > 2_000_000) {
                    return OptionalInt.empty();
                }
            }
        }
        if (!seenDigit) {
            return OptionalInt.empty();
        }
        while (fracDigits < 3) {
            frac *= 10;
            fracDigits++;
        }
        int milli = whole * 1000 + frac;
        return OptionalInt.of(negative ? -milli : milli);
    }

    /**
     * 解析 yes/no、true/false、1/0、on/off 布尔值。
     *
     * @param raw 原始文本，可为 {@code null}
     * @param defaultValue 无法识别时的缺省值
     * @return 布尔值
     */
    public static boolean parseBoolean(String raw, boolean defaultValue) {
        if (raw == null) {
            return defaultValue;
        }
        String folded = raw.strip().toLowerCase(Locale.ROOT);
        if (folded.equals("yes")
                || folded.equals("true")
                || folded.equals("1")
                || folded.equals("on")) {
            return true;
        }
        if (folded.equals("no")
                || folded.equals("false")
                || folded.equals("0")
                || folded.equals("off")) {
            return false;
        }
        return defaultValue;
    }

    /**
     * 解析 {@code 3x2} 形式的占地，宽和高都必须为正。
     *
     * @param raw 原始文本，可为 {@code null}
     * @return 长度为 2 的数组 {@code {宽, 高}}；无法解析时为空数组
     */
    public static int[] parseFoundation(String raw) {
        if (raw == null) {
            return new int[0];
        }
        String trimmed = raw.strip().toLowerCase(Locale.ROOT);
        int separator = trimmed.indexOf('x');
        if (separator <= 0 || separator == trimmed.length() - 1) {
            return new int[0];
        }
        OptionalInt width = parseInt(trimmed.substring(0, separator));
        OptionalInt height = parseInt(trimmed.substring(separator + 1));
        if (width.isEmpty() || height.isEmpty()) {
            return new int[0];
        }
        if (width.getAsInt() <= 0 || height.getAsInt() <= 0) {
            return new int[0];
        }
        return new int[] {width.getAsInt(), height.getAsInt()};
    }
}
