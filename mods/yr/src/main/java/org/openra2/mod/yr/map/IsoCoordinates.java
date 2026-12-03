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
     * 把等距坐标换成用于绘制的世界 X，使现有 Camera 公式得到官方屏幕横坐标 {@code Dx * 30}。
     *
     * <p>世界坐标满足 {@code worldX = (Dx + Dy) / 2}，其中 {@code Dx}、{@code Dy} 是显示网格原始坐标。相邻有效格 {@code
     * (ΔDx, ΔDy) = (±1, ±1)} 在屏幕上的步长为 {@code (±30, ±15)}，钻石不透明重叠为 0。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param size 地图 {@code Size} 矩形，不得为 {@code null}
     * @return 世界 X
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static float worldX(int isoX, int isoY, MapSize size) {
        return worldXFromRaw(rawX(isoX, isoY, size), rawY(isoX, isoY, size));
    }

    /**
     * 把等距坐标换成用于绘制的世界 Y，使现有 Camera 公式得到官方屏幕纵坐标 {@code (Dy - 高度) * 15}。
     *
     * <p>世界坐标满足 {@code worldY = (Dy - Dx) / 2}。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param size 地图 {@code Size} 矩形，不得为 {@code null}
     * @return 世界 Y
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static float worldY(int isoX, int isoY, MapSize size) {
        return worldYFromRaw(rawX(isoX, isoY, size), rawY(isoX, isoY, size));
    }

    /**
     * 由显示网格原始坐标得到世界 X：{@code (rawX + rawY) / 2}。
     *
     * @param rawX 原始 X（{@code Dx}）
     * @param rawY 原始 Y（{@code Dy}）
     * @return 世界 X
     */
    public static float worldXFromRaw(int rawX, int rawY) {
        return (rawX + rawY) / 2.0f;
    }

    /**
     * 由显示网格原始坐标得到世界 Y：{@code (rawY - rawX) / 2}。
     *
     * @param rawX 原始 X（{@code Dx}）
     * @param rawY 原始 Y（{@code Dy}）
     * @return 世界 Y
     */
    public static float worldYFromRaw(int rawX, int rawY) {
        return (rawY - rawX) / 2.0f;
    }

    /**
     * 由矩形网格坐标（含子格插值）得到官方间距下的世界 X。
     *
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @param size 地图尺寸，不得为 {@code null}
     * @return 世界 X
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static float worldXFromRect(float cellX, float cellY, MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        float rawX = 2.0f * (cellX - size.originX());
        float rawY = 2.0f * (cellY - size.originY());
        return (rawX + rawY) / 2.0f;
    }

    /**
     * 由矩形网格坐标（含子格插值）得到官方间距下的世界 Y。
     *
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @param size 地图尺寸，不得为 {@code null}
     * @return 世界 Y
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static float worldYFromRect(float cellX, float cellY, MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        float rawX = 2.0f * (cellX - size.originX());
        float rawY = 2.0f * (cellY - size.originY());
        return (rawY - rawX) / 2.0f;
    }

    /**
     * 官方显示网格的宽度：{@code Dx} 取值 {@code 0 .. 2 * width - 2}，共 {@code 2 * width - 1} 列。
     *
     * @param size 地图尺寸，不得为 {@code null}
     * @return 列数
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static int rawWidth(MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        return size.width() * 2 - 1;
    }

    /**
     * 官方显示网格的高度：{@code Dy} 取值 {@code 0 .. 2 * height - 1}，共 {@code 2 * height} 行。
     *
     * @param size 地图尺寸，不得为 {@code null}
     * @return 行数
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static int rawHeight(MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        return size.height() * 2;
    }

    /**
     * 判断显示网格原始坐标是否落在官方槽位范围内，且奇偶性相同。
     *
     * @param rawX 原始 X
     * @param rawY 原始 Y
     * @param size 地图尺寸，不得为 {@code null}
     * @return 若在范围内且奇偶相同返回 {@code true}
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static boolean rawInRange(int rawX, int rawY, MapSize size) {
        return rawX >= 0
                && rawY >= 0
                && rawX < rawWidth(size)
                && rawY < rawHeight(size)
                && ((rawX + rawY) & 1) == 0;
    }

    /**
     * 把官方世界坐标还原到最近的矩形单元格，半格取最近的偶数显示坐标。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param size 地图尺寸，不得为 {@code null}
     * @return 落在矩形内时的单元格；否则为空
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static Optional<CellIndex> nearestRectFromWorld(
            float worldX, float worldY, MapSize size) {
        if (size == null) {
            throw new NullPointerException("size");
        }
        int rawX = Math.round(worldX - worldY);
        int rawY = Math.round(worldX + worldY);
        int cellX = Math.round(rawX / 2.0f) + size.originX();
        int cellY = Math.round(rawY / 2.0f) + size.originY();
        if (!size.contains(cellX, cellY)) {
            return Optional.empty();
        }
        return Optional.of(new CellIndex(cellX, cellY));
    }

    /**
     * 判断等距点是否落在官方显示网格的有效槽位上，包括整数格之间的半格。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param size 地图 {@code Size} 矩形，不得为 {@code null}
     * @return 若落在官方槽位内返回 {@code true}
     * @throws NullPointerException 若 {@code size} 为 {@code null}
     */
    public static boolean projectsOnto(int isoX, int isoY, MapSize size) {
        return rawInRange(rawX(isoX, isoY, size), rawY(isoX, isoY, size), size);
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
