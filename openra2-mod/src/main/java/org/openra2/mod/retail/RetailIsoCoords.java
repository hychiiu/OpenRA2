package org.openra2.mod.retail;

import java.util.Objects;
import java.util.Optional;

/**
 * 原版 {@code IsoMapPack5} 等距坐标与地图矩形网格、引擎连续世界坐标之间的换算工具。
 *
 * <p>矩形单元格 {@code (i, j)} 与官方等距坐标满足 {@code isoX = i + j + 1}、{@code isoY = j - i + width}，
 * 并保持与场景相机公式对齐的官方步长约定。
 */
public final class RetailIsoCoords {

    /** 禁止实例化。 */
    private RetailIsoCoords() {}

    /**
     * 把等距坐标还原为地图矩形边界内的单元格。
     *
     * @param isoX 等距 X 坐标
     * @param isoY 等距 Y 坐标
     * @param bounds 地图全图矩形边界，不得为 {@code null}
     * @return 落在边界且奇偶性匹配的单元格坐标；否则为空
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static Optional<CellIndex> toRect(int isoX, int isoY, RetailMapBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        int width = bounds.width();
        int rawX = isoX - isoY + width - 1;
        int rawY = isoX + isoY - width - 1;
        if ((rawX & 1) != 0 || (rawY & 1) != 0) {
            return Optional.empty();
        }
        int cellX = rawX / 2 + bounds.originX();
        int cellY = rawY / 2 + bounds.originY();
        if (!bounds.contains(cellX, cellY)) {
            return Optional.empty();
        }
        return Optional.of(new CellIndex(cellX, cellY));
    }

    /**
     * 把矩形单元格换算为等距坐标。
     *
     * @param cellX 矩形 X 坐标
     * @param cellY 矩形 Y 坐标
     * @param bounds 地图全图矩形边界，不得为 {@code null}
     * @return 等距坐标对，永不为 {@code null}
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     * @throws IllegalArgumentException 若单元格不在边界内
     */
    public static IsoPair toIso(int cellX, int cellY, RetailMapBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        if (!bounds.contains(cellX, cellY)) {
            throw new IllegalArgumentException("单元格越界: " + cellX + "," + cellY);
        }
        int i = cellX - bounds.originX();
        int j = cellY - bounds.originY();
        return new IsoPair(i + j + 1, j - i + bounds.width());
    }

    /**
     * 从 {@code ry * 1000 + rx} 打包单元格键值读取等距 X。
     *
     * @param key 非负打包编号
     * @return 等距 X
     * @throws IllegalArgumentException 若编号为负
     */
    public static int packedIsoX(int key) {
        if (key < 0) {
            throw new IllegalArgumentException("单元格编号不能为负: " + key);
        }
        return key % 1000;
    }

    /**
     * 从 {@code ry * 1000 + rx} 打包单元格键值读取等距 Y。
     *
     * @param key 非负打包编号
     * @return 等距 Y
     * @throws IllegalArgumentException 若编号为负
     */
    public static int packedIsoY(int key) {
        if (key < 0) {
            throw new IllegalArgumentException("单元格编号不能为负: " + key);
        }
        return key / 1000;
    }

    /**
     * 把等距坐标换算为绘制用连续世界 X。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param bounds 地图全图矩形边界，不得为 {@code null}
     * @return 世界 X 坐标
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static float worldX(int isoX, int isoY, RetailMapBounds bounds) {
        return worldXFromRaw(rawX(isoX, isoY, bounds), rawY(isoX, isoY, bounds));
    }

    /**
     * 把等距坐标换算为绘制用连续世界 Y。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param bounds 地图全图矩形边界，不得为 {@code null}
     * @return 世界 Y 坐标
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static float worldY(int isoX, int isoY, RetailMapBounds bounds) {
        return worldYFromRaw(rawX(isoX, isoY, bounds), rawY(isoX, isoY, bounds));
    }

    /**
     * 由显示网格原始 X、Y 计算连续世界 X。
     *
     * @param rawX 原始 X
     * @param rawY 原始 Y
     * @return 世界 X
     */
    public static float worldXFromRaw(int rawX, int rawY) {
        return (rawX + rawY) / 2.0f;
    }

    /**
     * 由显示网格原始 X、Y 计算连续世界 Y。
     *
     * @param rawX 原始 X
     * @param rawY 原始 Y
     * @return 世界 Y
     */
    public static float worldYFromRaw(int rawX, int rawY) {
        return (rawY - rawX) / 2.0f;
    }

    /**
     * 由矩形网格坐标（含小数子格）计算连续世界 X。
     *
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @param bounds 地图边界，不得为 {@code null}
     * @return 世界 X
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static float worldXFromRect(float cellX, float cellY, RetailMapBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        float rx = 2.0f * (cellX - bounds.originX());
        float ry = 2.0f * (cellY - bounds.originY());
        return (rx + ry) / 2.0f;
    }

    /**
     * 由矩形网格坐标（含小数子格）计算连续世界 Y。
     *
     * @param cellX 矩形 X
     * @param cellY 矩形 Y
     * @param bounds 地图边界，不得为 {@code null}
     * @return 世界 Y
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static float worldYFromRect(float cellX, float cellY, RetailMapBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        float rx = 2.0f * (cellX - bounds.originX());
        float ry = 2.0f * (cellY - bounds.originY());
        return (ry - rx) / 2.0f;
    }

    /**
     * 返回两倍精度显示网格的列数（{@code 2 * width - 1}）。
     *
     * @param bounds 地图边界，不得为 {@code null}
     * @return 显示列数
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static int rawWidth(RetailMapBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        return bounds.width() * 2 - 1;
    }

    /**
     * 返回两倍精度显示网格的行数（{@code 2 * height}）。
     *
     * @param bounds 地图边界，不得为 {@code null}
     * @return 显示行数
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static int rawHeight(RetailMapBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        return bounds.height() * 2;
    }

    /**
     * 判断显示网格原始坐标是否位于有效槽位且奇偶一致。
     *
     * @param rawX 原始 X
     * @param rawY 原始 Y
     * @param bounds 地图边界，不得为 {@code null}
     * @return 若合法返回 {@code true}
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static boolean rawInRange(int rawX, int rawY, RetailMapBounds bounds) {
        return rawX >= 0
                && rawY >= 0
                && rawX < rawWidth(bounds)
                && rawY < rawHeight(bounds)
                && ((rawX + rawY) & 1) == 0;
    }

    /**
     * 把连续世界坐标还原到最近的矩形单元格。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param bounds 地图边界，不得为 {@code null}
     * @return 落在边界内的单元格；否则为空
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static Optional<CellIndex> nearestRectFromWorld(
            float worldX, float worldY, RetailMapBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        int rx = Math.round(worldX - worldY);
        int ry = Math.round(worldX + worldY);
        int cellX = Math.round(rx / 2.0f) + bounds.originX();
        int cellY = Math.round(ry / 2.0f) + bounds.originY();
        if (!bounds.contains(cellX, cellY)) {
            return Optional.empty();
        }
        return Optional.of(new CellIndex(cellX, cellY));
    }

    /**
     * 判断等距坐标是否投影到有效显示槽位（含奇偶半格）。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param bounds 地图边界，不得为 {@code null}
     * @return 若在显示网格内返回 {@code true}
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static boolean projectsOnto(int isoX, int isoY, RetailMapBounds bounds) {
        return rawInRange(rawX(isoX, isoY, bounds), rawY(isoX, isoY, bounds), bounds);
    }

    /**
     * 把等距坐标转为显示网格原始 X（含奇数半格）。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param bounds 地图边界，不得为 {@code null}
     * @return 原始 X
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static int rawX(int isoX, int isoY, RetailMapBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        return isoX - isoY + bounds.width() - 1;
    }

    /**
     * 把等距坐标转为显示网格原始 Y（含奇数半格）。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     * @param bounds 地图边界，不得为 {@code null}
     * @return 原始 Y
     * @throws NullPointerException 若 {@code bounds} 为 {@code null}
     */
    public static int rawY(int isoX, int isoY, RetailMapBounds bounds) {
        Objects.requireNonNull(bounds, "bounds");
        return isoX + isoY - bounds.width() - 1;
    }

    /**
     * 矩形网格中的单元格坐标。
     *
     * @param cellX 列坐标
     * @param cellY 行坐标
     */
    public record CellIndex(int cellX, int cellY) {}

    /**
     * 一对等距网格坐标。
     *
     * @param isoX 等距 X
     * @param isoY 等距 Y
     */
    public record IsoPair(int isoX, int isoY) {}
}
