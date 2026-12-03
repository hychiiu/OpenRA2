package org.openra2.assets.io;

import java.util.Arrays;
import java.util.Objects;

/** 可扩容的小端字节写出器，用于生成合成夹具和写出合法资源文件。 */
public final class LittleEndianOutput {

    private byte[] data;
    private int size;

    /** 构造初始容量为 32 字节的写出器。 */
    public LittleEndianOutput() {
        this(32);
    }

    /**
     * 构造指定初始容量的写出器。
     *
     * @param initialCapacity 初始容量，必须为正
     * @throws IllegalArgumentException 若初始容量不是正数
     */
    public LittleEndianOutput(int initialCapacity) {
        if (initialCapacity <= 0) {
            throw new IllegalArgumentException("初始容量必须为正: " + initialCapacity);
        }
        this.data = new byte[initialCapacity];
        this.size = 0;
    }

    /**
     * 返回已经写出的字节数。
     *
     * @return 字节数，恒为非负
     */
    public int size() {
        return size;
    }

    /**
     * 写出一个无符号字节。
     *
     * @param value 值，只有低 8 位有效
     */
    public void writeU8(int value) {
        ensure(1);
        data[size++] = (byte) value;
    }

    /**
     * 写出一个小端无符号 16 位整数。
     *
     * @param value 值，只有低 16 位有效
     */
    public void writeU16(int value) {
        ensure(2);
        data[size++] = (byte) value;
        data[size++] = (byte) (value >>> 8);
    }

    /**
     * 写出一个小端有符号 32 位整数。
     *
     * @param value 值
     */
    public void writeI32(int value) {
        writeU32(value & 0xFFFFFFFFL);
    }

    /**
     * 写出一个小端无符号 32 位整数。
     *
     * @param value 值，只有低 32 位有效
     */
    public void writeU32(long value) {
        ensure(4);
        data[size++] = (byte) value;
        data[size++] = (byte) (value >>> 8);
        data[size++] = (byte) (value >>> 16);
        data[size++] = (byte) (value >>> 24);
    }

    /**
     * 写出一个小端有符号 64 位整数。
     *
     * @param value 值
     */
    public void writeI64(long value) {
        writeU32(value & 0xFFFFFFFFL);
        writeU32(value >>> 32);
    }

    /**
     * 写出全部给定字节。
     *
     * @param bytes 字节，不得为 {@code null}
     * @throws NullPointerException 若 {@code bytes} 为 {@code null}
     */
    public void writeBytes(byte[] bytes) {
        Objects.requireNonNull(bytes, "bytes");
        writeBytes(bytes, 0, bytes.length);
    }

    /**
     * 写出给定区间的字节。
     *
     * @param bytes 字节，不得为 {@code null}
     * @param offset 起始下标
     * @param length 长度
     * @throws NullPointerException 若 {@code bytes} 为 {@code null}
     * @throws IndexOutOfBoundsException 若区间不合法
     */
    public void writeBytes(byte[] bytes, int offset, int length) {
        Objects.requireNonNull(bytes, "bytes");
        if (offset < 0 || length < 0 || offset > bytes.length - length) {
            throw new IndexOutOfBoundsException(
                    "非法字节区间: offset=" + offset + ", length=" + length + ", size=" + bytes.length);
        }
        ensure(length);
        System.arraycopy(bytes, offset, data, size, length);
        size += length;
    }

    /**
     * 写出 4 个 ASCII 标识字符。
     *
     * @param tag 恰好 4 个 ASCII 字符的标识，不得为 {@code null}
     * @throws NullPointerException 若 {@code tag} 为 {@code null}
     * @throws IllegalArgumentException 若长度不是 4
     */
    public void writeFourCc(String tag) {
        Objects.requireNonNull(tag, "tag");
        if (tag.length() != 4) {
            throw new IllegalArgumentException("FourCC 必须恰好为 4 个字符: " + tag);
        }
        for (int i = 0; i < 4; i++) {
            char ch = tag.charAt(i);
            if (ch > 0xFF) {
                throw new IllegalArgumentException("FourCC 含有非 ASCII 字符: " + tag);
            }
            writeU8(ch);
        }
    }

    /**
     * 写出一个小端 IEEE 754 单精度浮点数。
     *
     * @param value 浮点值
     */
    public void writeF32(float value) {
        writeI32(Float.floatToIntBits(value));
    }

    /**
     * 把字符串写成固定长度的 ISO-8859-1 字段，并以 0 填充剩余字节。
     *
     * <p>若字符串本身含有 0，则只写入 0 之前的部分。剩余字节填 0。字符串长度可以等于字段长度，此时不写终止符。
     *
     * @param value 字符串，不得为 {@code null}
     * @param length 字段长度，必须为非负
     * @throws NullPointerException 若 {@code value} 为 {@code null}
     * @throws IllegalArgumentException 若长度非法、字符串过长，或含有非 Latin-1 字符
     */
    public void writeAsciiZ(String value, int length) {
        Objects.requireNonNull(value, "value");
        if (length < 0) {
            throw new IllegalArgumentException("字段长度不能为负: " + length);
        }
        int end = value.length();
        int zero = value.indexOf('\0');
        if (zero >= 0) {
            end = zero;
        }
        if (end > length) {
            throw new IllegalArgumentException(
                    "字符串长度为 " + end + "，无法放入长度为 " + length + " 的字段: " + value);
        }
        byte[] field = new byte[length];
        for (int i = 0; i < end; i++) {
            char ch = value.charAt(i);
            if (ch > 0xFF) {
                throw new IllegalArgumentException("字符串含有非 Latin-1 字符: " + value);
            }
            field[i] = (byte) ch;
        }
        writeBytes(field);
    }

    /**
     * 将当前内容复制为新的字节数组。
     *
     * @return 已写出字节的副本，永不为 {@code null}
     */
    public byte[] toByteArray() {
        return Arrays.copyOf(data, size);
    }

    /**
     * 确保内部缓冲区还能再容纳指定数量的字节。
     *
     * @param additional 额外需要的字节数
     */
    private void ensure(int additional) {
        int required = size + additional;
        if (required < 0) {
            throw new IllegalStateException("写出长度溢出");
        }
        if (required <= data.length) {
            return;
        }
        int newCapacity = data.length;
        while (newCapacity < required) {
            newCapacity *= 2;
            if (newCapacity < 0) {
                newCapacity = required;
                break;
            }
        }
        data = Arrays.copyOf(data, newCapacity);
    }
}
