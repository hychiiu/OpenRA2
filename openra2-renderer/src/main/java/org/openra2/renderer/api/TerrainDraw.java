package org.openra2.renderer.api;

import java.util.Objects;
import org.openra2.core.api.AssetId;

/**
 * 一条待提交的地形图块绘制项，坐标为已经投影后的屏幕像素。
 *
 * @param tile 地形图块资源标识，不得为 {@code null}
 * @param screenX 屏幕 X 坐标
 * @param screenY 屏幕 Y 坐标
 * @param z 绘制深度，值更大的项后画
 * @param palette 调色盘资源标识，不得为 {@code null}
 */
public record TerrainDraw(AssetId tile, float screenX, float screenY, int z, AssetId palette) {

    /**
     * 校验绘制项。
     *
     * @throws NullPointerException 若图块或调色盘标识为 {@code null}
     */
    public TerrainDraw {
        Objects.requireNonNull(tile, "tile");
        Objects.requireNonNull(palette, "palette");
    }
}
