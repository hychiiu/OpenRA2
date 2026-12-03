package org.openra2.assets.mix;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.zip.CRC32;

/**
 * MIX 条目标识所用的文件名哈希。
 *
 * <p>文件本身不存储文件名，也不标明使用哪一种哈希。TD/RA1 使用循环左移累加；TS/RA2 使用带特殊填充的 CRC-32。本引擎以 RA2 为目标，默认使用 {@link
 * #CRC32}。
 */
public enum MixNameHash {

    /**
     * TD/RA1 使用的循环左移累加哈希。
     *
     * <p>文件名先转为 ASCII 大写，再按 4 字节一组以小端整数读取，不足 4 字节的尾组以 0 补齐；每组执行 {@code id = rotateLeft(id, 1) +
     * group}。
     */
    CLASSIC,

    /**
     * TS/RA2 使用的 CRC-32 哈希。
     *
     * <p>文件名先转为 ASCII 大写。若长度不是 4 的倍数，先追加一个值为 {@code length % 4} 的字节，再用该不完整组的第一个字符补齐到 4 的倍数，然后计算与
     * ZIP 相同的 CRC-32。
     */
    CRC32;

    /**
     * 计算指定文件名在本算法下的条目标识。
     *
     * @param fileName 逻辑文件名，不得为 {@code null} 或空白
     * @return 32 位标识，以无符号 {@code long} 返回
     * @throws NullPointerException 若 {@code fileName} 为 {@code null}
     * @throws IllegalArgumentException 若文件名为空白或含非 ASCII 字符
     */
    public long hash(String fileName) {
        byte[] upper = toUpperAscii(fileName);
        return switch (this) {
            case CLASSIC -> hashClassic(upper);
            case CRC32 -> hashCrc32(upper);
        };
    }

    /**
     * 把文件名转为 ASCII 大写字节。
     *
     * @param fileName 文件名
     * @return 大写字节
     */
    static byte[] toUpperAscii(String fileName) {
        Objects.requireNonNull(fileName, "fileName");
        if (fileName.isBlank()) {
            throw new IllegalArgumentException("MIX 文件名不能为空白");
        }
        for (int i = 0; i < fileName.length(); i++) {
            if (fileName.charAt(i) > 0x7F) {
                throw new IllegalArgumentException("MIX 文件名必须是 ASCII: " + fileName);
            }
        }
        return fileName.toUpperCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
    }

    /**
     * 计算循环左移累加哈希。
     *
     * @param upper 已大写的 ASCII 字节
     * @return 标识
     */
    private static long hashClassic(byte[] upper) {
        int id = 0;
        int index = 0;
        while (index < upper.length) {
            int group = 0;
            for (int part = 0; part < 4; part++) {
                group >>>= 8;
                if (index < upper.length) {
                    group |= (upper[index] & 0xFF) << 24;
                    index++;
                }
            }
            id = Integer.rotateLeft(id, 1) + group;
        }
        return id & 0xFFFFFFFFL;
    }

    /**
     * 计算带 TS/RA2 填充的 CRC-32。
     *
     * @param upper 已大写的 ASCII 字节
     * @return 标识
     */
    private static long hashCrc32(byte[] upper) {
        byte[] padded = padCrc32Name(upper);
        CRC32 crc = new CRC32();
        crc.update(padded);
        return crc.getValue();
    }

    /**
     * 按 TS/RA2 规则把文件名补齐到 4 字节对齐。
     *
     * @param upper 已大写的 ASCII 字节
     * @return 可能更长的字节数组
     */
    private static byte[] padCrc32Name(byte[] upper) {
        int remainder = upper.length & 3;
        if (remainder == 0) {
            return upper;
        }
        int aligned = upper.length & ~3;
        byte[] padded = new byte[aligned + 4];
        System.arraycopy(upper, 0, padded, 0, upper.length);
        padded[upper.length] = (byte) remainder;
        for (int i = upper.length + 1; i < padded.length; i++) {
            padded[i] = upper[aligned];
        }
        return padded;
    }
}
