package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.core.api.AssetId;

/**
 * 把一个地形图块放到地图单元格上。
 *
 * @param cellX 地图单元格 X
 * @param cellY 地图单元格 Y
 * @param tileset 地形模板标识，不得为 {@code null}
 * @param tileColumn 模板网格列，必须非负
 * @param tileRow 模板网格行，必须非负
 * @param z 绘制深度
 * @param palette 调色盘标识，不得为 {@code null}
 * @param elevation 单元格高度等级，按半个图块高度抬升屏幕 Y；平面为 0
 */
public record CellPlacement(
        int cellX,
        int cellY,
        AssetId tileset,
        int tileColumn,
        int tileRow,
        int z,
        AssetId palette,
        int elevation) {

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
            int cellX,
            int cellY,
            AssetId tileset,
            int tileColumn,
            int tileRow,
            int z,
            AssetId palette) {
        this(cellX, cellY, tileset, tileColumn, tileRow, z, palette, 0);
    }

    /**
     * 校验放置。
     *
     * @throws NullPointerException 若模板或调色盘标识为 {@code null}
     * @throws IllegalArgumentException 若模板网格坐标为负
     */
    public CellPlacement {
        Objects.requireNonNull(tileset, "tileset");
        Objects.requireNonNull(palette, "palette");
        if (tileColumn < 0 || tileRow < 0) {
            throw new IllegalArgumentException("模板网格坐标必须非负: " + tileColumn + "," + tileRow);
        }
    }
}
