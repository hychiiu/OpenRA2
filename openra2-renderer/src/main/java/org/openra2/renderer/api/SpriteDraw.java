package org.openra2.renderer.api;

import java.util.Objects;
import org.openra2.core.api.AssetId;

/**
 * 一条待提交的精灵绘制项，坐标为已经投影后的屏幕像素。
 *
 * @param sprite 精灵资源标识，不得为 {@code null}
 * @param frame 帧下标，必须非负
 * @param screenX 屏幕 X 坐标
 * @param screenY 屏幕 Y 坐标（已计入高度抬升）
 * @param z 绘制深度，值更大的项后画（靠近摄像机或更靠前的图层）
 * @param palette 调色盘资源标识，不得为 {@code null}
 * @param factionColorIndex 阵营色替换所用的起始调色盘下标；不使用阵营色时为 {@link #NO_FACTION_COLOR}
 * @param sortY 用于遮挡排序的屏幕 Y，不计高度抬升
 */
public record SpriteDraw(
        AssetId sprite,
        int frame,
        float screenX,
        float screenY,
        int z,
        AssetId palette,
        int factionColorIndex,
        float sortY) {

    /** 表示本绘制项不使用阵营色替换。 */
    public static final int NO_FACTION_COLOR = -1;

    /**
     * 校验绘制项。
     *
     * @throws NullPointerException 若精灵或调色盘标识为 {@code null}
     * @throws IllegalArgumentException 若帧下标为负
     */
    public SpriteDraw {
        Objects.requireNonNull(sprite, "sprite");
        Objects.requireNonNull(palette, "palette");
        if (frame < 0) {
            throw new IllegalArgumentException("帧下标必须非负: " + frame);
        }
    }

    /**
     * 构造以绘制 Y 作为排序 Y 的精灵项。
     *
     * @param sprite 精灵资源标识，不得为 {@code null}
     * @param frame 帧下标，必须非负
     * @param screenX 屏幕 X 坐标
     * @param screenY 屏幕 Y 坐标
     * @param z 绘制深度
     * @param palette 调色盘资源标识，不得为 {@code null}
     * @param factionColorIndex 阵营色起始下标；不使用时为 {@link #NO_FACTION_COLOR}
     */
    public SpriteDraw(
            AssetId sprite,
            int frame,
            float screenX,
            float screenY,
            int z,
            AssetId palette,
            int factionColorIndex) {
        this(sprite, frame, screenX, screenY, z, palette, factionColorIndex, screenY);
    }
}
