package org.openra2.assets.pack;

import java.util.Objects;
import org.openra2.assets.AssetFormatException;

/**
 * {@code [OverlayPack]} 与 {@code [OverlayDataPack]} 的独立解码器。
 *
 * <p>调用方把按编号排列的 Base64 片段传入后，本类型先拼接解码，再按 Format80 分块 LCW 解压。原版在宽度加高度不超过 512 时得到 {@code 512×512}
 * 字节，更大的地图为 {@code 1024×1024}。每个单元格一字节：覆层类型（{@link #EMPTY} 表示没有覆层）或帧号。
 */
public final class OverlayPack {

    /** 表示该格没有覆层的类型字节。 */
    public static final int EMPTY = 255;

    /** 原版布局的边长。 */
    public static final int CLASSIC_STRIDE = 512;

    /** 加宽布局的边长。 */
    public static final int EXTENDED_STRIDE = 1024;

    /** 禁止实例化。 */
    private OverlayPack() {}

    /**
     * 根据地图宽高选择覆层网格边长。
     *
     * @param width 地图宽度，必须为正
     * @param height 地图高度，必须为正
     * @return {@link #CLASSIC_STRIDE} 或 {@link #EXTENDED_STRIDE}
     * @throws IllegalArgumentException 若尺寸不是正数，或宽高之和超过 1024
     */
    public static int strideForMap(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图尺寸必须为正: " + width + "x" + height);
        }
        int sum = width + height;
        if (sum <= CLASSIC_STRIDE) {
            return CLASSIC_STRIDE;
        }
        if (sum <= EXTENDED_STRIDE) {
            return EXTENDED_STRIDE;
        }
        throw new IllegalArgumentException("地图宽高之和不能超过 " + EXTENDED_STRIDE + ": " + sum);
    }

    /**
     * 把编号后的 Base64 片段解压为覆层网格。
     *
     * @param numbers 键编号，不得为 {@code null}，长度必须与 {@code payloads} 一致
     * @param payloads 对应的 Base64 文本，不得为 {@code null}
     * @param sectionName 节名，用于错误信息，不得为 {@code null}
     * @param stride 网格边长，必须为 {@link #CLASSIC_STRIDE} 或 {@link #EXTENDED_STRIDE}
     * @return 长度为 {@code stride * stride} 的字节，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若边长或数组长度不合法
     * @throws AssetFormatException 若 Base64、分块压缩或解压长度不合法
     */
    public static byte[] decode(int[] numbers, String[] payloads, String sectionName, int stride) {
        Objects.requireNonNull(sectionName, "sectionName");
        if (stride != CLASSIC_STRIDE && stride != EXTENDED_STRIDE) {
            throw new IllegalArgumentException("覆层网格边长必须是 512 或 1024: " + stride);
        }
        byte[] packed = NumberedBase64.decode(numbers, payloads, sectionName);
        byte[] unpacked = Format80Pack.unpack(packed);
        int expected = stride * stride;
        if (unpacked.length != expected) {
            throw new AssetFormatException(
                    sectionName
                            + " 解压长度是 "
                            + unpacked.length
                            + "，与 "
                            + stride
                            + "×"
                            + stride
                            + " 不符");
        }
        return unpacked;
    }

    /**
     * 读取一格的无符号字节；越界时视为空。
     *
     * @param cells 网格，不得为 {@code null}
     * @param stride 边长，必须为正，且 {@code cells} 长度必须等于 {@code stride * stride}
     * @param rx 等距 X
     * @param ry 等距 Y
     * @return 0..255；越界时返回 {@link #EMPTY}
     * @throws NullPointerException 若 {@code cells} 为 {@code null}
     * @throws IllegalArgumentException 若边长或数组长度不合法
     */
    public static int valueAt(byte[] cells, int stride, int rx, int ry) {
        Objects.requireNonNull(cells, "cells");
        if (stride <= 0 || cells.length != stride * stride) {
            throw new IllegalArgumentException(
                    "覆层网格长度必须为边长的平方: stride=" + stride + ", length=" + cells.length);
        }
        if (rx < 0 || ry < 0 || rx >= stride || ry >= stride) {
            return EMPTY;
        }
        return cells[ry * stride + rx] & 0xFF;
    }
}
