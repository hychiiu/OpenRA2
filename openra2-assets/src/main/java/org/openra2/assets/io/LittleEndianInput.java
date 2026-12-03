package org.openra2.assets.io;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.core.api.AssetBytes;

/**
 * 面向只读字节缓冲的小端读取器。
 *
 * <p>越界读取会抛出 {@link AssetFormatException}，以便解析器把截断文件报告为明确的格式错误。
 */
public final class LittleEndianInput {

    private final byte[] data;
    private int position;

    /**
     * 从资源字节构造读取器，起始位置为 0。
     *
     * <p>{@link AssetBytes} 本身不可变，因此这里直接借用其内部数组，避免再复制一份同等大小的缓冲。
     *
     * @param bytes 资源字节，不得为 {@code null}
     * @throws NullPointerException 若 {@code bytes} 为 {@code null}
     */
    public LittleEndianInput(AssetBytes bytes) {
        Objects.requireNonNull(bytes, "bytes");
        this.data = bytes.readonlyBytes();
        this.position = 0;
    }

    /**
     * 从字节数组构造读取器，起始位置为 0。
     *
     * <p>构造时复制入参，后续修改原数组不会影响本读取器。
     *
     * @param data 原始字节，不得为 {@code null}
     * @throws NullPointerException 若 {@code data} 为 {@code null}
     */
    public LittleEndianInput(byte[] data) {
        Objects.requireNonNull(data, "data");
        this.data = data.clone();
        this.position = 0;
    }

    /**
     * 返回当前读取位置。
     *
     * @return 从 0 起算的下标
     */
    public int position() {
        return position;
    }

    /**
     * 返回全部字节长度。
     *
     * @return 字节数，恒为非负
     */
    public int size() {
        return data.length;
    }

    /**
     * 返回尚未读取的字节数。
     *
     * @return 剩余字节数，恒为非负
     */
    public int remaining() {
        return data.length - position;
    }

    /**
     * 判断是否还有未读字节。
     *
     * @return 若还有剩余返回 {@code true}
     */
    public boolean hasRemaining() {
        return position < data.length;
    }

    /**
     * 将读取位置移到指定下标。
     *
     * @param newPosition 目标下标，必须位于 {@code [0, size()]}
     * @throws AssetFormatException 若下标越界
     */
    public void seek(int newPosition) {
        if (newPosition < 0 || newPosition > data.length) {
            throw new AssetFormatException("无法定位到偏移 " + newPosition + "，文件长度为 " + data.length);
        }
        this.position = newPosition;
    }

    /**
     * 跳过指定数量的字节。
     *
     * @param count 跳过的字节数，必须为非负
     * @throws AssetFormatException 若 {@code count} 为负或超出剩余长度
     */
    public void skip(int count) {
        if (count < 0) {
            throw new AssetFormatException("跳过的字节数不能为负: " + count);
        }
        require(count);
        position += count;
    }

    /**
     * 读取一个无符号字节。
     *
     * @return 位于 {@code [0, 255]} 的值
     * @throws AssetFormatException 若已到达文件末尾
     */
    public int readU8() {
        require(1);
        return data[position++] & 0xFF;
    }

    /**
     * 读取一个有符号字节。
     *
     * @return 位于 {@code [-128, 127]} 的值
     * @throws AssetFormatException 若已到达文件末尾
     */
    public byte readI8() {
        require(1);
        return data[position++];
    }

    /**
     * 读取一个小端无符号 16 位整数。
     *
     * @return 位于 {@code [0, 65535]} 的值
     * @throws AssetFormatException 若剩余字节不足 2
     */
    public int readU16() {
        require(2);
        int low = data[position++] & 0xFF;
        int high = data[position++] & 0xFF;
        return low | (high << 8);
    }

    /**
     * 读取一个小端有符号 16 位整数。
     *
     * @return 位于 {@code [-32768, 32767]} 的值
     * @throws AssetFormatException 若剩余字节不足 2
     */
    public short readI16() {
        return (short) readU16();
    }

    /**
     * 读取一个小端有符号 32 位整数。
     *
     * @return 32 位有符号值
     * @throws AssetFormatException 若剩余字节不足 4
     */
    public int readI32() {
        return (int) readU32();
    }

    /**
     * 读取一个小端无符号 32 位整数，以 {@code long} 返回以免符号扩展。
     *
     * @return 位于 {@code [0, 2^32-1]} 的值
     * @throws AssetFormatException 若剩余字节不足 4
     */
    public long readU32() {
        require(4);
        long b0 = data[position++] & 0xFFL;
        long b1 = data[position++] & 0xFFL;
        long b2 = data[position++] & 0xFFL;
        long b3 = data[position++] & 0xFFL;
        return b0 | (b1 << 8) | (b2 << 16) | (b3 << 24);
    }

    /**
     * 读取一个小端有符号 64 位整数。
     *
     * @return 值
     * @throws AssetFormatException 若剩余字节不足 8
     */
    public long readI64() {
        long low = readU32();
        long high = readU32();
        return (high << 32) | low;
    }

    /**
     * 读取固定长度的字节，并复制到新数组。
     *
     * @param length 长度，必须为非负
     * @return 新的字节数组，永不为 {@code null}
     * @throws AssetFormatException 若长度为负或剩余字节不足
     */
    public byte[] readBytes(int length) {
        if (length < 0) {
            throw new AssetFormatException("读取长度不能为负: " + length);
        }
        require(length);
        byte[] copy = new byte[length];
        System.arraycopy(data, position, copy, 0, length);
        position += length;
        return copy;
    }

    /**
     * 读取固定长度的字节并封装为 {@link AssetBytes}。
     *
     * @param length 长度，必须为非负
     * @return 只读字节视图，永不为 {@code null}
     * @throws AssetFormatException 若长度为负或剩余字节不足
     */
    public AssetBytes readAssetBytes(int length) {
        byte[] copy = readBytes(length);
        return new AssetBytes(copy);
    }

    /**
     * 读取 4 个 ASCII 标识字节并返回字符串。
     *
     * @return 4 个字符的字符串，永不为 {@code null}
     * @throws AssetFormatException 若剩余字节不足 4
     */
    public String readFourCc() {
        byte[] tag = readBytes(4);
        char[] chars = new char[4];
        for (int i = 0; i < 4; i++) {
            chars[i] = (char) (tag[i] & 0xFF);
        }
        return new String(chars);
    }

    /**
     * 读取一个小端 IEEE 754 单精度浮点数。
     *
     * <p>本方法只还原文件中的位模式。资源逻辑不应把结果送进模拟；需要参与逻辑时，应立即转换为 {@code Fixed16}。
     *
     * @return 浮点值
     * @throws AssetFormatException 若剩余字节不足 4
     */
    public float readF32() {
        return Float.intBitsToFloat(readI32());
    }

    /**
     * 读取固定长度的字节，并按 ISO-8859-1 解释为以 0 结尾的字符串。
     *
     * <p>第一个 0 之后的填充会被忽略。若字段中没有 0，则返回全部 {@code length} 个字符。
     *
     * @param length 字段长度，必须为非负
     * @return 去掉终止符后的字符串，永不为 {@code null}
     * @throws AssetFormatException 若长度为负或剩余字节不足
     */
    public String readAsciiZ(int length) {
        byte[] raw = readBytes(length);
        int end = 0;
        while (end < raw.length && raw[end] != 0) {
            end++;
        }
        return new String(raw, 0, end, StandardCharsets.ISO_8859_1);
    }

    /**
     * 读取固定长度的字节，并按 ISO-8859-1 解释为字符串，不去掉尾部空白或 0。
     *
     * @param length 字段长度，必须为非负
     * @return 长度为 {@code length} 的字符串，永不为 {@code null}
     * @throws AssetFormatException 若长度为负或剩余字节不足
     */
    public String readFixedAscii(int length) {
        byte[] raw = readBytes(length);
        return new String(raw, 0, raw.length, StandardCharsets.ISO_8859_1);
    }

    /**
     * 若剩余字节不足所需长度，则抛出带偏移信息的格式错误。
     *
     * @param length 需要的字节数
     * @throws AssetFormatException 若剩余不足
     */
    private void require(int length) {
        if (length > data.length - position) {
            throw new AssetFormatException(
                    "在偏移 "
                            + position
                            + " 处需要 "
                            + length
                            + " 字节，但文件只剩 "
                            + (data.length - position)
                            + " 字节（总长 "
                            + data.length
                            + "）");
        }
    }
}
