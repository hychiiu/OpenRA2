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
     * 原版 {@code [Terrain]}、{@code [Waypoints]} 和 {@code [CellTags]} 在 {@code NewINIFormat=4} 时用
     * {@code ry * 1000 + rx} 表示一个等距格。
     *
     * @param key 编号，必须为非负
     * @return 等距 X（{@code rx}）
     * @throws IllegalArgumentException 若编号为负
     */
    public static int packedIsoX(int key) {
        if (key < 0) {
            throw new IllegalArgumentException("单元格编号不能为负: " + key);
        }
        return key % 1000;
    }

    /**
     * 从 {@code ry * 1000 + rx} 取出等距 Y。
     *
     * @param key 编号，必须为非负
     * @return 等距 Y（{@code ry}）
     * @throws IllegalArgumentException 若编号为负
     */
    public static int packedIsoY(int key) {
        if (key < 0) {
            throw new IllegalArgumentException("单元格编号不能为负: " + key);
        }
        return key / 1000;
    }

    /**
     * 把等距坐标换成用于绘制的世界 X（可落在半格上）。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param size 地图 {@code Size} 矩形，不得为 {@code null}
     * @return 世界 X
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static float worldX(int isoX, int isoY, MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        return (isoX - isoY + size.width() - 1) / 2.0f + size.originX();
    }

    /**
     * 把等距坐标换成用于绘制的世界 Y（可落在半格上）。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param size 地图 {@code Size} 矩形，不得为 {@code null}
     * @return 世界 Y
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static float worldY(int isoX, int isoY, MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        return (isoX + isoY - size.width() - 1) / 2.0f + size.originY();
    }

    /**
     * 判断等距点投影后是否落在地图矩形上，包括落在相邻单元格之间的半格。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param size 地图 {@code Size} 矩形，不得为 {@code null}
     * @return 若投影落在矩形内（含半格边界）返回 {@code true}
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static boolean projectsOnto(int isoX, int isoY, MapSize size) {
        float x = worldX(isoX, isoY, size);
        float y = worldY(isoX, isoY, size);
        return x >= size.originX() - 0.5f
                && y >= size.originY() - 0.5f
                && x <= size.originX() + size.width() - 0.5f
                && y <= size.originY() + size.height() - 0.5f;
    }

    /**
     * 等距坐标在显示网格中的原始 X（{@code isoX - isoY + width - 1}），含奇数半格。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param size 地图尺寸，不得为 {@code null}
     * @return 原始 X
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static int rawX(int isoX, int isoY, MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        return isoX - isoY + size.width() - 1;
    }

    /**
     * 等距坐标在显示网格中的原始 Y（{@code isoX + isoY - width - 1}），含奇数半格。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param size 地图尺寸，不得为 {@code null}
     * @return 原始 Y
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static int rawY(int isoX, int isoY, MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        return isoX + isoY - size.width() - 1;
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
