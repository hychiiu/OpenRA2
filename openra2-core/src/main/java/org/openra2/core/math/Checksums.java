package org.openra2.core.math;

import java.util.Objects;

/**
 * FNV-1a 64 位校验和的纯函数入口。
 *
 * <p>字节序固定为小端。同一输入序列在任意平台上得到同一 64 位结果，用于锁步对账与回放校验。本类不使用 {@link
 * Object#hashCode()}，以免与身份哈希或未规范的哈希实现耦合。
 */
public final class Checksums {

    /** FNV-1a 64 位偏移基数。 */
    public static final long OFFSET = 0xCBF29CE484222325L;

    /** FNV-1a 64 位质数。 */
    public static final long PRIME = 0x100000001B3L;

    /** 禁止实例化。 */
    private Checksums() {}

    /**
     * 返回空输入对应的校验和，即 FNV-1a 偏移基数。
     *
     * @return 空输入的校验和
     */
    public static long empty() {
        return OFFSET;
    }

    /**
     * 将一个无符号字节混入当前校验和。
     *
     * @param current 当前校验和
     * @param value 待混入的字节，仅低 8 位有效
     * @return 更新后的校验和
     */
    public static long updateByte(long current, int value) {
        return (current ^ (value & 0xFFL)) * PRIME;
    }

    /**
     * 按小端序将 32 位整数的四个字节混入当前校验和。
     *
     * @param current 当前校验和
     * @param value 待混入的整数
     * @return 更新后的校验和
     */
    public static long updateInt(long current, int value) {
        long next = current;
        next = updateByte(next, value);
        next = updateByte(next, value >>> 8);
        next = updateByte(next, value >>> 16);
        next = updateByte(next, value >>> 24);
        return next;
    }

    /**
     * 按小端序将 64 位整数的八个字节混入当前校验和。
     *
     * @param current 当前校验和
     * @param value 待混入的整数
     * @return 更新后的校验和
     */
    public static long updateLong(long current, long value) {
        long next = updateInt(current, (int) value);
        return updateInt(next, (int) (value >>> 32));
    }

    /**
     * 将定点数的底层位模式混入当前校验和。
     *
     * @param current 当前校验和
     * @param value 待混入的定点数，不得为 {@code null}
     * @return 更新后的校验和
     * @throws NullPointerException 若 {@code value} 为 {@code null}
     */
    public static long updateFixed16(long current, Fixed16 value) {
        Objects.requireNonNull(value, "value");
        return updateInt(current, value.raw());
    }

    /**
     * 按数组顺序将一段字节混入当前校验和。
     *
     * @param current 当前校验和
     * @param data 字节数组，不得为 {@code null}
     * @param offset 起始下标，必须落在数组范围内
     * @param length 长度，必须非负且 {@code offset + length} 不超过数组长度
     * @return 更新后的校验和
     * @throws NullPointerException 若 {@code data} 为 {@code null}
     * @throws IndexOutOfBoundsException 若区间不合法
     */
    public static long updateBytes(long current, byte[] data, int offset, int length) {
        Objects.requireNonNull(data, "data");
        if (offset < 0 || length < 0 || offset > data.length - length) {
            throw new IndexOutOfBoundsException(
                    "非法字节区间: offset=" + offset + ", length=" + length + ", size=" + data.length);
        }
        long next = current;
        int end = offset + length;
        for (int i = offset; i < end; i++) {
            next = updateByte(next, data[i]);
        }
        return next;
    }

    /**
     * 计算整段字节数组的校验和。
     *
     * @param data 字节数组，不得为 {@code null}
     * @return 校验和
     * @throws NullPointerException 若 {@code data} 为 {@code null}
     */
    public static long ofBytes(byte[] data) {
        Objects.requireNonNull(data, "data");
        return updateBytes(empty(), data, 0, data.length);
    }

    /**
     * 计算单个整数的校验和。
     *
     * @param value 整数
     * @return 校验和
     */
    public static long ofInt(int value) {
        return updateInt(empty(), value);
    }

    /**
     * 计算单个长整数的校验和。
     *
     * @param value 长整数
     * @return 校验和
     */
    public static long ofLong(long value) {
        return updateLong(empty(), value);
    }

    /**
     * 计算单个定点数的校验和。
     *
     * @param value 定点数，不得为 {@code null}
     * @return 校验和
     * @throws NullPointerException 若 {@code value} 为 {@code null}
     */
    public static long ofFixed16(Fixed16 value) {
        return updateFixed16(empty(), value);
    }
}
