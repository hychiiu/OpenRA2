package org.openra2.core.math;

import java.util.Objects;

/**
 * 可变的 FNV-1a 64 位校验和累加器。
 *
 * <p>本类型不是线程安全的，由模拟线程在一个逻辑帧内独占使用。需要冻结结果时调用 {@link #value()}。
 */
public final class Checksum {

    private long value;

    /** 构造一个处于空输入状态的累加器。 */
    public Checksum() {
        this.value = Checksums.empty();
    }

    /**
     * 用已有校验和继续累加。
     *
     * @param initial 起始校验和
     */
    public Checksum(long initial) {
        this.value = initial;
    }

    /**
     * 混入一个字节的低 8 位。
     *
     * @param value 待混入的字节
     * @return 本实例，便于链式调用，永不为 {@code null}
     */
    public Checksum updateByte(int value) {
        this.value = Checksums.updateByte(this.value, value);
        return this;
    }

    /**
     * 按小端序混入一个 32 位整数。
     *
     * @param value 待混入的整数
     * @return 本实例，便于链式调用，永不为 {@code null}
     */
    public Checksum updateInt(int value) {
        this.value = Checksums.updateInt(this.value, value);
        return this;
    }

    /**
     * 按小端序混入一个 64 位整数。
     *
     * @param value 待混入的整数
     * @return 本实例，便于链式调用，永不为 {@code null}
     */
    public Checksum updateLong(long value) {
        this.value = Checksums.updateLong(this.value, value);
        return this;
    }

    /**
     * 混入一个定点数。
     *
     * @param value 待混入的定点数，不得为 {@code null}
     * @return 本实例，便于链式调用，永不为 {@code null}
     * @throws NullPointerException 若 {@code value} 为 {@code null}
     */
    public Checksum updateFixed16(Fixed16 value) {
        this.value = Checksums.updateFixed16(this.value, value);
        return this;
    }

    /**
     * 按顺序混入一段字节。
     *
     * @param data 字节数组，不得为 {@code null}
     * @param offset 起始下标
     * @param length 长度
     * @return 本实例，便于链式调用，永不为 {@code null}
     * @throws NullPointerException 若 {@code data} 为 {@code null}
     * @throws IndexOutOfBoundsException 若区间不合法
     */
    public Checksum updateBytes(byte[] data, int offset, int length) {
        this.value = Checksums.updateBytes(this.value, data, offset, length);
        return this;
    }

    /**
     * 按顺序混入整段字节数组。
     *
     * @param data 字节数组，不得为 {@code null}
     * @return 本实例，便于链式调用，永不为 {@code null}
     * @throws NullPointerException 若 {@code data} 为 {@code null}
     */
    public Checksum updateBytes(byte[] data) {
        Objects.requireNonNull(data, "data");
        return updateBytes(data, 0, data.length);
    }

    /**
     * 返回当前校验和，不改变累加器状态。
     *
     * @return 当前校验和
     */
    public long value() {
        return value;
    }
}
