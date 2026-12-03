package org.openra2.mod.yr.map;

import java.util.Optional;

/**
 * 原版 IsoMapPack5 等距坐标与 {@code [Map] Size} 矩形网格之间的换算。
 *
 * <p>矩形单元格 {@code (i, j)} 对应：
 *
 * <pre>
 * isoX = i + j + 1
 * isoY = j - i + width
 * </pre>
 *
 * <p>只有当还原后的奇偶性一致时，该等距点才落在矩形网格上。本公式由公开的尺寸约定与独立解码结果交叉验证得出，不复制第三方源码。
 */
public final class IsoCoordinates {

    /** 禁止实例化。 */
    private IsoCoordinates() {}

    /**
     * 把等距坐标还原为地图矩形中的单元格。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param size 地图 {@code Size} 矩形，不得为 {@code null}
     * @return 落在矩形内时的单元格；否则为空
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static Optional<CellIndex> toRect(int isoX, int isoY, MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        int width = size.width();
        int rawX = isoX - isoY + width - 1;
        int rawY = isoX + isoY - width - 1;
        if ((rawX & 1) != 0 || (rawY & 1) != 0) {
            return Optional.empty();
        }
        int cellX = rawX / 2 + size.originX();
        int cellY = rawY / 2 + size.originY();
        if (!size.contains(cellX, cellY)) {
            return Optional.empty();
        }
        return Optional.of(new CellIndex(cellX, cellY));
    }

    /**
     * 把矩形单元格换成等距坐标。
     *
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @param size 地图 {@code Size} 矩形，不得为 {@code null}
     * @return 等距坐标，永不为 {@code null}
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     * @throws IllegalArgumentException 若单元格不在矩形内
     */
    public static IsoPair toIso(int cellX, int cellY, MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        if (!size.contains(cellX, cellY)) {
            throw new IllegalArgumentException("单元格越界: " + cellX + "," + cellY);
        }
        int i = cellX - size.originX();
        int j = cellY - size.originY();
        return new IsoPair(i + j + 1, j - i + size.width());
    }

    /**
     * 矩形网格中的一个单元格。
     *
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     */
    public record CellIndex(int cellX, int cellY) {}

    /**
     * 一对等距坐标。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     */
    public record IsoPair(int isoX, int isoY) {}
}
