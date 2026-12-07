package org.openra2.renderer.api;

import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.scene.RgbTint;

/**
 * 一条待提交的地形图块绘制项，坐标为已经投影并完成原点对齐后的位图左上角（屏幕像素）。
 *
 * @param tile 地形模板资源标识，不得为 {@code null}
 * @param column 模板网格中的列下标，必须非负
 * @param row 模板网格中的行下标，必须非负
 * @param screenX 位图左上角的屏幕 X 坐标
 * @param screenY 位图左上角的屏幕 Y 坐标（已计入高度抬升）
 * @param z 绘制深度，值更大的项后画
 * @param palette 调色盘资源标识，不得为 {@code null}
 * @param sortY 用于遮挡排序的屏幕 Y，不计高度抬升，以免高地格子因上移而画到更靠前的格子前面
 * @param extraOnly 为 {@code true} 时只画立面附加图形，不画地表菱形
 * @param tint 逐实例 RGB 染色倍率，不得为 {@code null}
 */
public record TerrainDraw(
        AssetId tile,
        int column,
        int row,
        float screenX,
        float screenY,
        int z,
        AssetId palette,
        float sortY,
        boolean extraOnly,
        RgbTint tint) {

    /**
     * 校验绘制项。
     *
     * @throws NullPointerException 若图块、调色盘或染色倍率为 {@code null}
     * @throws IllegalArgumentException 若列或行下标为负
     */
    public TerrainDraw {
        Objects.requireNonNull(tile, "tile");
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(tint, "tint");
        if (column < 0 || row < 0) {
            throw new IllegalArgumentException("模板网格坐标必须非负: " + column + "," + row);
        }
    }

    /**
     * 兼容不传 {@code tint} 的 9 参构造器，默认使用中性 {@link RgbTint#NEUTRAL}。
     *
     * @param tile 地形模板资源标识，不得为 {@code null}
     * @param column 模板网格中的列下标，必须非负
     * @param row 模板网格中的行下标，必须非负
     * @param screenX 位图左上角的屏幕 X 坐标
     * @param screenY 位图左上角的屏幕 Y 坐标
     * @param z 绘制深度
     * @param palette 调色盘资源标识，不得为 {@code null}
     * @param sortY 用于遮挡排序的屏幕 Y
     * @param extraOnly 是否只画立面附加图形
     */
    public TerrainDraw(
            AssetId tile,
            int column,
            int row,
            float screenX,
            float screenY,
            int z,
            AssetId palette,
            float sortY,
            boolean extraOnly) {
        this(tile, column, row, screenX, screenY, z, palette, sortY, extraOnly, RgbTint.NEUTRAL);
    }

    /**
     * 构造使用指定模板格、并以绘制 Y 作为排序 Y 的项。
     *
     * @param tile 地形模板资源标识，不得为 {@code null}
     * @param column 模板网格中的列下标，必须非负
     * @param row 模板网格中的行下标，必须非负
     * @param screenX 位图左上角的屏幕 X 坐标
     * @param screenY 位图左上角的屏幕 Y 坐标
     * @param z 绘制深度
     * @param palette 调色盘资源标识，不得为 {@code null}
     */
    public TerrainDraw(
            AssetId tile,
            int column,
            int row,
            float screenX,
            float screenY,
            int z,
            AssetId palette) {
        this(tile, column, row, screenX, screenY, z, palette, screenY, false, RgbTint.NEUTRAL);
    }

    /**
     * 构造完整图块绘制项。
     *
     * @param tile 地形模板资源标识，不得为 {@code null}
     * @param column 模板网格中的列下标，必须非负
     * @param row 模板网格中的行下标，必须非负
     * @param screenX 位图左上角的屏幕 X 坐标
     * @param screenY 位图左上角的屏幕 Y 坐标
     * @param z 绘制深度
     * @param palette 调色盘资源标识，不得为 {@code null}
     * @param sortY 用于遮挡排序的屏幕 Y
     */
    public TerrainDraw(
            AssetId tile,
            int column,
            int row,
            float screenX,
            float screenY,
            int z,
            AssetId palette,
            float sortY) {
        this(tile, column, row, screenX, screenY, z, palette, sortY, false, RgbTint.NEUTRAL);
    }

    /**
     * 构造使用模板左上角图块（列 0、行 0）的绘制项。
     *
     * @param tile 地形模板资源标识，不得为 {@code null}
     * @param screenX 位图左上角的屏幕 X 坐标
     * @param screenY 位图左上角的屏幕 Y 坐标
     * @param z 绘制深度
     * @param palette 调色盘资源标识，不得为 {@code null}
     * @throws NullPointerException 若图块或调色盘标识为 {@code null}
     */
    public TerrainDraw(AssetId tile, float screenX, float screenY, int z, AssetId palette) {
        this(tile, 0, 0, screenX, screenY, z, palette, screenY, false, RgbTint.NEUTRAL);
    }
}
