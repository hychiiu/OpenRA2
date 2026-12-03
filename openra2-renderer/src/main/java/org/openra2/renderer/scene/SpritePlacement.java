package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.core.api.AssetId;

/**
 * 把一帧精灵放到世界坐标上。屏幕位置由单元格菱形中心与精灵底部中心对齐后得到，并随所在格的高度抬升。
 *
 * @param worldX 世界 X，单位为单元格
 * @param worldY 世界 Y，单位为单元格
 * @param sprite 精灵标识，不得为 {@code null}
 * @param frame 帧下标，必须非负
 * @param z 绘制深度
 * @param palette 调色盘标识，不得为 {@code null}
 * @param elevation 所在格的高度等级，按半个图块高度抬升屏幕 Y；平面为 0
 */
public record SpritePlacement(
        float worldX,
        float worldY,
        AssetId sprite,
        int frame,
        int z,
        AssetId palette,
        int elevation) {

    /**
     * 构造高度为 0 的平面放置。
     *
     * @param worldX 世界 X，单位为单元格
     * @param worldY 世界 Y，单位为单元格
     * @param sprite 精灵标识，不得为 {@code null}
     * @param frame 帧下标，必须非负
     * @param z 绘制深度
     * @param palette 调色盘标识，不得为 {@code null}
     */
    public SpritePlacement(
            float worldX, float worldY, AssetId sprite, int frame, int z, AssetId palette) {
        this(worldX, worldY, sprite, frame, z, palette, 0);
    }

    /**
     * 校验放置。
     *
     * @throws NullPointerException 若精灵或调色盘标识为 {@code null}
     * @throws IllegalArgumentException 若帧下标为负，或世界坐标不是有限值
     */
    public SpritePlacement {
        Objects.requireNonNull(sprite, "sprite");
        Objects.requireNonNull(palette, "palette");
        if (frame < 0) {
            throw new IllegalArgumentException("帧下标必须非负: " + frame);
        }
        if (!Float.isFinite(worldX) || !Float.isFinite(worldY)) {
            throw new IllegalArgumentException("世界坐标必须是有限值: " + worldX + "," + worldY);
        }
    }
}
