package org.openra2.core.api;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;

/**
 * 一段不可变的 CPU 侧字节数据。
 *
 * <p>构造时复制入参，对外只提供按索引读取和复制到调用方缓冲区，避免资源字节在模块间被意外修改。
 */
public final class AssetBytes {

    private final byte[] data;

    /**
     * 复制给定字节并构造只读视图。
     *
     * @param data 原始字节，不得为 {@code null}
     * @throws NullPointerException 若 {@code data} 为 {@code null}
     */
    public AssetBytes(byte[] data) {
        Objects.requireNonNull(data, "data");
        this.data = Arrays.copyOf(data, data.length);
    }

    /**
     * 复制给定区间并构造只读视图。
     *
     * @param data 原始字节，不得为 {@code null}
     * @param offset 起始下标
     * @param length 长度
     * @throws NullPointerException 若 {@code data} 为 {@code null}
     * @throws IndexOutOfBoundsException 若区间不合法
     */
    public AssetBytes(byte[] data, int offset, int length) {
        Objects.requireNonNull(data, "data");
        if (offset < 0 || length < 0 || offset > data.length - length) {
            throw new IndexOutOfBoundsException(
                    "非法字节区间: offset=" + offset + ", length=" + length + ", size=" + data.length);
        }
        this.data = Arrays.copyOfRange(data, offset, offset + length);
    }

    /**
     * 返回字节数。
     *
     * @return 字节数，恒为非负
     */
    public int size() {
        return data.length;
    }

    /**
     * 判断是否不含任何字节。
     *
     * @return 若长度为 0 返回 {@code true}
     */
    public boolean isEmpty() {
        return data.length == 0;
    }

    /**
     * 读取指定位置的字节。
     *
     * @param index 下标，必须位于 {@code [0, size())}
     * @return 该位置的字节
     * @throws IndexOutOfBoundsException 若下标越界
     */
    public byte get(int index) {
        if (index < 0 || index >= data.length) {
            throw new IndexOutOfBoundsException("下标越界: " + index + ", size=" + data.length);
        }
        return data[index];
    }

    /**
     * 将全部字节复制到调用方提供的缓冲区。
     *
     * @param destination 目标数组，不得为 {@code null}
     * @param offset 目标起始下标
     * @throws NullPointerException 若 {@code destination} 为 {@code null}
     * @throws IndexOutOfBoundsException 若目标区间不足以容纳全部字节
     */
    public void copyTo(byte[] destination, int offset) {
        Objects.requireNonNull(destination, "destination");
        if (offset < 0 || offset > destination.length - data.length) {
            throw new IndexOutOfBoundsException(
                    "目标区间不足: offset="
                            + offset
                            + ", need="
                            + data.length
                            + ", size="
                            + destination.length);
        }
        System.arraycopy(data, 0, destination, offset, data.length);
    }

    /**
     * 返回内容的防御性副本。
     *
     * @return 新的字节数组，永不为 {@code null}
     */
    public byte[] toByteArray() {
        return Arrays.copyOf(data, data.length);
    }

    /**
     * 复制本对象中的一段字节。
     *
     * @param offset 起始下标
     * @param length 长度
     * @return 新的只读视图，永不为 {@code null}
     * @throws IndexOutOfBoundsException 若区间不合法
     */
    public AssetBytes slice(int offset, int length) {
        return new AssetBytes(data, offset, length);
    }

    /**
     * 一次读入文件字节并接管该数组，避免再复制一份同等大小的缓冲。
     *
     * @param path 文件路径，不得为 {@code null}
     * @return 只读字节，永不为 {@code null}
     * @throws NullPointerException 若 {@code path} 为 {@code null}
     * @throws IOException 若读取失败
     */
    public static AssetBytes read(Path path) throws IOException {
        Objects.requireNonNull(path, "path");
        return adopt(Files.readAllBytes(path));
    }

    /**
     * 接管已有数组，不再复制。调用方在此后不得修改该数组。
     *
     * @param data 原始字节，不得为 {@code null}
     * @return 只读视图，永不为 {@code null}
     * @throws NullPointerException 若 {@code data} 为 {@code null}
     */
    public static AssetBytes adopt(byte[] data) {
        Objects.requireNonNull(data, "data");
        return new AssetBytes(data, false);
    }

    /**
     * 把内部数组借给只读解析器。调用方不得修改返回值。
     *
     * @return 内部数组，永不为 {@code null}
     */
    public byte[] readonlyBytes() {
        return data;
    }

    /**
     * 按需复制或直接接管数组。
     *
     * @param data 原始字节，不得为 {@code null}
     * @param copy 为 {@code true} 时复制数组，否则直接接管
     */
    private AssetBytes(byte[] data, boolean copy) {
        this.data = copy ? Arrays.copyOf(data, data.length) : data;
    }

    /**
     * 按内容比较。
     *
     * @param obj 另一个对象，可以为 {@code null}
     * @return 当且仅当是内容相同的 {@code AssetBytes} 时返回 {@code true}
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof AssetBytes other)) {
            return false;
        }
        return Arrays.equals(data, other.data);
    }

    /**
     * 返回基于内容的哈希码。
     *
     * @return 哈希码
     */
    @Override
    public int hashCode() {
        return Arrays.hashCode(data);
    }
}
