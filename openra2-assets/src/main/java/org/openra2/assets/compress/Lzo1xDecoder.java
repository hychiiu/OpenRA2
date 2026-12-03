package org.openra2.assets.compress;

import java.util.Objects;
import org.openra2.assets.AssetFormatException;

/**
 * LZO1X 流的清洁室解压器。
 *
 * <p>实现依据公开的 LZO1X
 * 比特流约定：字面量与四种匹配（短距、中距、长距以及字面量后的三字节匹配）交替出现，并以零位移的长距码作为结束标记。本类型不复制任何第三方引擎源码，也不把原版压缩块当作测试向量入库。
 */
public final class Lzo1xDecoder {

    /** 禁止实例化。 */
    private Lzo1xDecoder() {}

    /**
     * 把一段 LZO1X 压缩数据解压到给定长度的缓冲区。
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
                    "LZO1X 解压长度是 " + written + "，与声明的 " + expectedSize + " 不符");
        }
        return output;
    }

    /**
     * 把一段 LZO1X 压缩数据解压，长度以输出缓冲区为准。
     *
     * @param source 压缩字节，不得为 {@code null}
     * @param output 输出缓冲区，不得为 {@code null}
     * @return 实际写入的字节数
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若比特流损坏或输出溢出
     */
    public static int decompress(byte[] source, byte[] output) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(output, "output");
        return inflate(source, 0, source.length, output);
    }

    /**
     * 执行 LZO1X 解压循环。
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
        if (ip >= inEnd) {
            throw new AssetFormatException("LZO1X 压缩数据为空");
        }
        int t = unsigned(in[ip++]);
        boolean afterLiterals = false;
        if (t > 17) {
            t -= 17;
            if (t < 4) {
                op = copyLiterals(in, ip, inEnd, out, op, outEnd, t);
                ip += t;
                t = readControl(in, ip++, inEnd, "LZO1X 流在首段短字面量后提前结束");
            } else {
                op = copyLiterals(in, ip, inEnd, out, op, outEnd, t);
                ip += t;
                afterLiterals = true;
            }
        }
        while (true) {
            if (afterLiterals) {
                afterLiterals = false;
                t = readControl(in, ip++, inEnd, "LZO1X 流在字面量后缺少控制字节");
                if (t < 16) {
                    int mPos = op - (1 + 0x0800) - (t >> 2);
                    ip = readOffsetByte(ip, inEnd, "LZO1X 短距匹配缺少位移字节");
                    mPos -= unsigned(in[ip - 1]) << 2;
                    op = copyMatch(out, mPos, op, outEnd, 3);
                    int trail = unsigned(in[ip - 2]) & 3;
                    if (trail == 0) {
                        t = readControl(in, ip++, inEnd, "LZO1X 流在匹配后提前结束");
                        continue;
                    }
                    op = copyLiterals(in, ip, inEnd, out, op, outEnd, trail);
                    ip += trail;
                    afterLiterals = true;
                    continue;
                }
            }
            if (t < 16) {
                if (t == 0) {
                    long extended = extendZeroRun(in, ip, inEnd);
                    t = (int) (extended & 0xFFFFFFFFL) + 15;
                    ip = (int) (extended >>> 32);
                }
                int literal = t + 3;
                op = copyLiterals(in, ip, inEnd, out, op, outEnd, literal);
                ip += literal;
                afterLiterals = true;
                continue;
            }
            int mPos;
            int matchLen;
            if (t >= 64) {
                ip = readOffsetByte(ip, inEnd, "LZO1X 中距匹配缺少位移字节");
                mPos = op - 1 - ((t >> 2) & 7) - (unsigned(in[ip - 1]) << 3);
                matchLen = (t >> 5) - 1 + 2;
                op = copyMatch(out, mPos, op, outEnd, matchLen);
            } else if (t >= 32) {
                int extra = t & 31;
                if (extra == 0) {
                    long extended = extendZeroRun(in, ip, inEnd);
                    extra = (int) (extended & 0xFFFFFFFFL) + 31;
                    ip = (int) (extended >>> 32);
                }
                if (ip + 1 >= inEnd) {
                    throw new AssetFormatException("LZO1X 长距匹配缺少位移字节");
                }
                int low = unsigned(in[ip]);
                int high = unsigned(in[ip + 1]);
                ip += 2;
                mPos = op - 1 - ((low >> 2) + (high << 6));
                matchLen = extra + 2;
                op = copyMatch(out, mPos, op, outEnd, matchLen);
            } else if (t >= 16) {
                mPos = op - ((t & 8) << 11);
                int extra = t & 7;
                if (extra == 0) {
                    long extended = extendZeroRun(in, ip, inEnd);
                    extra = (int) (extended & 0xFFFFFFFFL) + 7;
                    ip = (int) (extended >>> 32);
                }
                if (ip + 1 >= inEnd) {
                    throw new AssetFormatException("LZO1X 远距匹配缺少位移字节");
                }
                int low = unsigned(in[ip]);
                int high = unsigned(in[ip + 1]);
                ip += 2;
                mPos -= (low >> 2) + (high << 6);
                if (mPos == op) {
                    return op;
                }
                mPos -= 0x4000;
                matchLen = extra + 2;
                op = copyMatch(out, mPos, op, outEnd, matchLen);
            } else {
                ip = readOffsetByte(ip, inEnd, "LZO1X 两字节匹配缺少位移字节");
                mPos = op - 1 - (t >> 2) - (unsigned(in[ip - 1]) << 2);
                op = copyMatch(out, mPos, op, outEnd, 2);
            }
            int trail = unsigned(in[ip - 2]) & 3;
            if (trail == 0) {
                t = readControl(in, ip++, inEnd, "LZO1X 流在匹配后提前结束");
                continue;
            }
            op = copyLiterals(in, ip, inEnd, out, op, outEnd, trail);
            ip += trail;
            afterLiterals = true;
        }
    }

    /**
     * 读取一个控制字节，越界时抛出说明。
     *
     * @param in 输入
     * @param ip 将要读取的位置；调用方应传入 {@code ip++} 的旧值
     * @param inEnd 结束指针
     * @param message 越界说明
     * @return 无符号控制字节
     */
    private static int readControl(byte[] in, int ip, int inEnd, String message) {
        if (ip < 0 || ip >= inEnd) {
            throw new AssetFormatException(message);
        }
        return unsigned(in[ip]);
    }

    /**
     * 消费一个位移字节，返回新的读指针。
     *
     * @param ip 当前指针
     * @param inEnd 结束指针
     * @param message 越界说明
     * @return 消费后的指针
     */
    private static int readOffsetByte(int ip, int inEnd, String message) {
        if (ip >= inEnd) {
            throw new AssetFormatException(message);
        }
        return ip + 1;
    }

    /**
     * 读取由连续零字节延长的长度字段。
     *
     * @param in 输入
     * @param ip 当前指针
     * @param inEnd 结束指针
     * @return 高 32 位为新指针，低 32 位为累加值（尚未加上调用方的基数）
     */
    private static long extendZeroRun(byte[] in, int ip, int inEnd) {
        int add = 0;
        while (true) {
            if (ip >= inEnd) {
                throw new AssetFormatException("LZO1X 长度延长在输入末尾被截断");
            }
            int b = unsigned(in[ip++]);
            if (b != 0) {
                add += b;
                return (((long) ip) << 32) | (add & 0xFFFFFFFFL);
            }
            add += 255;
            if (add > 1_000_000) {
                throw new AssetFormatException("LZO1X 长度延长超出范围");
            }
        }
    }

    /**
     * 复制字面量。
     *
     * @param in 输入
     * @param ip 源指针
     * @param inEnd 输入结束
     * @param out 输出
     * @param op 输出指针
     * @param outEnd 输出结束
     * @param count 复制字节数
     * @return 新的输出指针
     */
    private static int copyLiterals(
            byte[] in, int ip, int inEnd, byte[] out, int op, int outEnd, int count) {
        if (count < 0) {
            throw new AssetFormatException("LZO1X 字面量长度为负: " + count);
        }
        if (ip > inEnd - count || op > outEnd - count) {
            throw new AssetFormatException(
                    "LZO1X 字面量越界: count="
                            + count
                            + ", in="
                            + (inEnd - ip)
                            + ", out="
                            + (outEnd - op));
        }
        System.arraycopy(in, ip, out, op, count);
        return op + count;
    }

    /**
     * 从已输出数据回退复制匹配字节。允许源区间与目标区间重叠，因此按字节前进。
     *
     * @param out 输出
     * @param mPos 匹配起点
     * @param op 输出指针
     * @param outEnd 输出结束
     * @param count 复制字节数
     * @return 新的输出指针
     */
    private static int copyMatch(byte[] out, int mPos, int op, int outEnd, int count) {
        if (mPos < 0 || mPos >= op) {
            throw new AssetFormatException("LZO1X 匹配位移越界: mPos=" + mPos + ", op=" + op);
        }
        if (count <= 0 || op > outEnd - count) {
            throw new AssetFormatException(
                    "LZO1X 匹配长度越界: count=" + count + ", remain=" + (outEnd - op));
        }
        for (int i = 0; i < count; i++) {
            out[op + i] = out[mPos + i];
        }
        return op + count;
    }

    /**
     * 把有符号字节转为 0..255。
     *
     * @param value 字节
     * @return 无符号值
     */
    private static int unsigned(byte value) {
        return value & 0xFF;
    }
}
