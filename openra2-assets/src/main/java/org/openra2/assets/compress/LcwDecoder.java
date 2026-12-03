package org.openra2.assets.compress;

import java.util.Objects;
import org.openra2.assets.AssetFormatException;

/**
 * Westwood LCW（亦称 Format80）流的独立解压器。
 *
 * <p>命令集依据公开的格式说明：短距相对拷贝、字面量、中距拷贝、长距填充和长距拷贝，并以 {@code 0x80} 结束。若载荷以 {@code 0x00}
 * 开头，则跳过该字节，并把中距、长距拷贝的偏移视为相对当前写指针；否则这些偏移从输出缓冲区起点计算。短距拷贝始终使用相对偏移。本类型不复制其他引擎的源码，也不把原版压缩块当作测试向量入库。
 */
public final class LcwDecoder {

    /** 禁止实例化。 */
    private LcwDecoder() {}

    /**
     * 把一段 LCW 压缩数据解压到给定长度的缓冲区。
     *
     * @param source 压缩字节，不得为 {@code null}
     * @param offset 起始偏移，必须落在数组范围内
     * @param length 压缩长度，必须为非负且不超过剩余字节
     * @param expectedSize 解压后的准确长度，必须为正
     * @return 解压字节，长度恰好等于 {@code expectedSize}，永不为 {@code null}
     * @throws NullPointerException 若 {@code source} 为 {@code null}
     * @throws IllegalArgumentException 若偏移、长度或期望长度不合法
     * @throws AssetFormatException 若比特流损坏、越界或解压长度与期望不符
     */
    public static byte[] decompress(byte[] source, int offset, int length, int expectedSize) {
        Objects.requireNonNull(source, "source");
        if (offset < 0 || length < 0 || offset > source.length - length) {
            throw new IllegalArgumentException(
                    "压缩区间越界: offset="
                            + offset
                            + ", length="
                            + length
                            + ", source="
                            + source.length);
        }
        if (expectedSize <= 0) {
            throw new IllegalArgumentException("解压长度必须为正: " + expectedSize);
        }
        byte[] output = new byte[expectedSize];
        int written = inflate(source, offset, offset + length, output);
        if (written != expectedSize) {
            throw new AssetFormatException(
                    "LCW 解压长度是 " + written + "，与声明的 " + expectedSize + " 不符");
        }
        return output;
    }

    /**
     * 执行 LCW 解压循环。
     *
     * @param in 压缩字节
     * @param ip 起始读指针
     * @param inEnd 结束读指针（不含）
     * @param out 输出缓冲区
     * @return 写入的字节数
     */
    private static int inflate(byte[] in, int ip, int inEnd, byte[] out) {
        int op = 0;
        int outEnd = out.length;
        boolean relative = false;
        if (ip < inEnd && (in[ip] & 0xFF) == 0x00) {
            relative = true;
            ip++;
        }
        while (ip < inEnd) {
            int cmd = in[ip++] & 0xFF;
            if (cmd < 0x80) {
                if (ip >= inEnd) {
                    throw new AssetFormatException("LCW 短距拷贝在偏移 " + (ip - 1) + " 被截断");
                }
                int count = ((cmd & 0x70) >> 4) + 3;
                int distance = ((cmd & 0x0F) << 8) | (in[ip++] & 0xFF);
                op = copyRelative(out, op, outEnd, count, distance);
            } else if (cmd < 0xC0) {
                int count = cmd & 0x3F;
                if (count == 0) {
                    break;
                }
                if (ip > inEnd - count) {
                    throw new AssetFormatException(
                            "LCW 字面量在偏移 " + (ip - 1) + " 越界: count=" + count);
                }
                if (op > outEnd - count) {
                    throw new AssetFormatException("LCW 字面量输出越界: count=" + count + ", out=" + op);
                }
                System.arraycopy(in, ip, out, op, count);
                ip += count;
                op += count;
            } else if (cmd < 0xFE) {
                int count = (cmd & 0x3F) + 3;
                int pos = readU16(in, ip, inEnd, "中距拷贝");
                ip += 2;
                op = copyAt(out, op, outEnd, count, pos, relative);
            } else if (cmd == 0xFE) {
                int count = readU16(in, ip, inEnd, "长距填充");
                ip += 2;
                if (ip >= inEnd) {
                    throw new AssetFormatException("LCW 长距填充在偏移 " + ip + " 缺少填充值");
                }
                byte value = in[ip++];
                if (op > outEnd - count || count < 0) {
                    throw new AssetFormatException("LCW 长距填充输出越界: count=" + count + ", out=" + op);
                }
                for (int i = 0; i < count; i++) {
                    out[op++] = value;
                }
            } else {
                int count = readU16(in, ip, inEnd, "长距拷贝");
                ip += 2;
                int pos = readU16(in, ip, inEnd, "长距拷贝偏移");
                ip += 2;
                op = copyAt(out, op, outEnd, count, pos, relative);
            }
        }
        return op;
    }

    /**
     * 读取小端无符号 16 位数。
     *
     * @param in 输入
     * @param ip 偏移
     * @param inEnd 结束
     * @param label 说明
     * @return 0..65535
     */
    private static int readU16(byte[] in, int ip, int inEnd, String label) {
        if (ip > inEnd - 2) {
            throw new AssetFormatException("LCW " + label + " 在偏移 " + ip + " 被截断");
        }
        return (in[ip] & 0xFF) | ((in[ip + 1] & 0xFF) << 8);
    }

    /**
     * 从当前写指针向前 {@code distance} 字节处拷贝。
     *
     * @param out 输出
     * @param op 写指针
     * @param outEnd 容量
     * @param count 数量
     * @param distance 相对距离
     * @return 新的写指针
     */
    private static int copyRelative(byte[] out, int op, int outEnd, int count, int distance) {
        if (distance <= 0 || distance > op) {
            throw new AssetFormatException(
                    "LCW 相对拷贝距离不合法: distance=" + distance + ", out=" + op + ", count=" + count);
        }
        return copyFrom(out, op, outEnd, count, op - distance);
    }

    /**
     * 按相对或绝对模式拷贝一段已解压数据。
     *
     * @param out 输出
     * @param op 写指针
     * @param outEnd 容量
     * @param count 数量
     * @param pos 偏移
     * @param relative 是否相对当前写指针
     * @return 新的写指针
     */
    private static int copyAt(
            byte[] out, int op, int outEnd, int count, int pos, boolean relative) {
        int source = relative ? op - pos : pos;
        if (relative && (pos <= 0 || pos > op)) {
            throw new AssetFormatException(
                    "LCW 相对拷贝偏移不合法: pos=" + pos + ", out=" + op + ", count=" + count);
        }
        return copyFrom(out, op, outEnd, count, source);
    }

    /**
     * 从输出缓冲区的绝对位置逐字节拷贝，允许与目标区间重叠。
     *
     * @param out 输出
     * @param op 写指针
     * @param outEnd 容量
     * @param count 数量
     * @param source 源起点
     * @return 新的写指针
     */
    private static int copyFrom(byte[] out, int op, int outEnd, int count, int source) {
        if (count < 0 || source < 0 || source >= op) {
            throw new AssetFormatException(
                    "LCW 拷贝源不合法: source=" + source + ", out=" + op + ", count=" + count);
        }
        if (op > outEnd - count) {
            throw new AssetFormatException("LCW 拷贝输出越界: count=" + count + ", out=" + op);
        }
        for (int i = 0; i < count; i++) {
            int from = source + i;
            if (from >= op + i) {
                throw new AssetFormatException(
                        "LCW 拷贝读到尚未写入的位置: source=" + source + ", out=" + op + ", i=" + i);
            }
            out[op + i] = out[from];
        }
        return op + count;
    }
}
