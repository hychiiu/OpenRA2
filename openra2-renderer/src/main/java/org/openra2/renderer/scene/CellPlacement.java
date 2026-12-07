package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.core.api.AssetId;

/**
 * 把一个地形图块放到地图单元格上。
 *
 * @param cellX 地图单元格 X，可落在半格上以便对齐等距奇偶格
 * @param cellY 地图单元格 Y，可落在半格上以便对齐等距奇偶格
 * @param tileset 地形模板标识，不得为 {@code null}
 * @param tileColumn 模板网格列，必须非负
 * @param tileRow 模板网格行，必须非负
 * @param z 绘制深度
 * @param palette 调色盘标识，不得为 {@code null}
 * @param elevation 单元格高度等级，按半个图块高度抬升屏幕 Y；平面为 0
 * @param extraOnly 为 {@code true} 时只画立面附加图形，不画地表菱形，供地图外虚空立面使用
 * @param tint 逐格照明与战争迷雾 RGB 染色倍率，不得为 {@code null}
 */
public record CellPlacement(
        float cellX,
        float cellY,
        AssetId tileset,
        int tileColumn,
        int tileRow,
        int z,
        AssetId palette,
        int elevation,
        boolean extraOnly,
        RgbTint tint) {

    /**
     * 构造高度为 0 的平面放置。
     *
     * @param cellX 地图单元格 X
     * @param cellY 地图单元格 Y
     * @param tileset 地形模板标识，不得为 {@code null}
     * @param tileColumn 模板网格列，必须非负
     * @param tileRow 模板网格行，必须非负
     * @param z 绘制深度
     * @param palette 调色盘标识，不得为 {@code null}
     */
    public CellPlacement(
            float cellX,
            float cellY,
            AssetId tileset,
            int tileColumn,
            int tileRow,
            int z,
            AssetId palette) {
        this(cellX, cellY, tileset, tileColumn, tileRow, z, palette, 0, false, RgbTint.NEUTRAL);
    }

    /**
     * 构造画出完整图块（地表菱形加附加图形）的放置。
     *
     * @param cellX 地图单元格 X
     * @param cellY 地图单元格 Y
     * @param tileset 地形模板标识，不得为 {@code null}
     * @param tileColumn 模板网格列，必须非负
     * @param tileRow 模板网格行，必须非负
     * @param z 绘制深度
     * @param palette 调色盘标识，不得为 {@code null}
     * @param elevation 单元格高度等级
     */
    public CellPlacement(
            float cellX,
            float cellY,
            AssetId tileset,
            int tileColumn,
            int tileRow,
            int z,
            AssetId palette,
            int elevation) {
        this(
                cellX,
                cellY,
                tileset,
                tileColumn,
                tileRow,
                z,
                palette,
                elevation,
                false,
                RgbTint.NEUTRAL);
    }

    /**
     * 兼容不传 {@code tint} 的 9 参构造器，默认使用中性 {@link RgbTint#NEUTRAL}。
     *
     * @param cellX 地图单元格 X
     * @param cellY 地图单元格 Y
     * @param tileset 地形模板标识，不得为 {@code null}
     * @param tileColumn 模板网格列，必须非负
     * @param tileRow 模板网格行，必须非负
     * @param z 绘制深度
     * @param palette 调色盘标识，不得为 {@code null}
     * @param elevation 单元格高度等级
     * @param extraOnly 是否只画立面附加图形
     */
    public CellPlacement(
            float cellX,
            float cellY,
            AssetId tileset,
            int tileColumn,
            int tileRow,
            int z,
            AssetId palette,
            int elevation,
            boolean extraOnly) {
        this(
                cellX,
                cellY,
                tileset,
                tileColumn,
                tileRow,
                z,
                palette,
                elevation,
                extraOnly,
                RgbTint.NEUTRAL);
    }

    /**
     * 返回附加指定染色倍率的副本。
     *
     * @param newTint 目标染色倍率，不得为 {@code null}
     * @return 更新染色后的放置记录，永不为 {@code null}
     * @throws NullPointerException 若 {@code newTint} 为 {@code null}
     */
    public CellPlacement withTint(RgbTint newTint) {
        Objects.requireNonNull(newTint, "newTint");
        return newTint.equals(tint)
                ? this
                : new CellPlacement(
                        cellX,
                        cellY,
                        tileset,
                        tileColumn,
                        tileRow,
                        z,
                        palette,
                        elevation,
                        extraOnly,
                        newTint);
    }

    /**
     * 校验放置。
     *
     * @throws NullPointerException 若模板、调色盘或染色倍率为 {@code null}
     * @throws IllegalArgumentException 若模板网格坐标为负
     */
    public CellPlacement {
        Objects.requireNonNull(tileset, "tileset");
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(tint, "tint");
        if (tileColumn < 0 || tileRow < 0) {
            throw new IllegalArgumentException("模板网格坐标必须非负: " + tileColumn + "," + tileRow);
        }
    }
}
