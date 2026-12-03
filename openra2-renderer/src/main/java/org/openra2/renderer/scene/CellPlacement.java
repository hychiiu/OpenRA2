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
 */
public record CellPlacement(
        int cellX,
        int cellY,
        AssetId tileset,
        int tileColumn,
        int tileRow,
        int z,
        AssetId palette) {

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
