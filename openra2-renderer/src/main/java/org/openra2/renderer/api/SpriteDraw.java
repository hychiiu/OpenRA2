package org.openra2.renderer.api;

import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.scene.RgbTint;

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
 * @param sortY 用于遮挡排序的屏幕 Y（单元格脚点加上偏移后的排序值）
 * @param blendMode 像素混合模式，不得为 {@code null}
 * @param opacity 不透明度或调制强度，位于 {@code [0, 1]}
 * @param tint 逐实例 RGB 染色倍率，不得为 {@code null}
 */
public record SpriteDraw(
        AssetId sprite,
        int frame,
        float screenX,
        float screenY,
        int z,
        AssetId palette,
        int factionColorIndex,
        float sortY,
        BlendMode blendMode,
        float opacity,
        RgbTint tint) {

    /** 表示本绘制项不使用阵营色替换。 */
    public static final int NO_FACTION_COLOR = -1;

    /**
     * 校验绘制项。
     *
     * @throws NullPointerException 若精灵、调色盘、混合模式或染色倍率为 {@code null}
     * @throws IllegalArgumentException 若帧下标为负，或不透明度不在 {@code [0, 1]}
     */
    public SpriteDraw {
        Objects.requireNonNull(sprite, "sprite");
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(blendMode, "blendMode");
        Objects.requireNonNull(tint, "tint");
        if (frame < 0) {
            throw new IllegalArgumentException("帧下标必须非负: " + frame);
        }
        if (!Float.isFinite(opacity) || opacity < 0.0f || opacity > 1.0f) {
            throw new IllegalArgumentException("不透明度必须位于 [0, 1]: " + opacity);
        }
    }

    /**
     * 兼容不传 {@code tint} 的 10 参构造器，默认使用中性 {@link RgbTint#NEUTRAL}。
     *
     * @param sprite 精灵资源标识
     * @param frame 帧下标
     * @param screenX 屏幕 X 坐标
     * @param screenY 屏幕 Y 坐标
     * @param z 绘制深度
     * @param palette 调色盘标识
     * @param factionColorIndex 阵营色下标
     * @param sortY 排序 Y
     * @param blendMode 混合模式
     * @param opacity 不透明度
     */
    public SpriteDraw(
            AssetId sprite,
            int frame,
            float screenX,
            float screenY,
            int z,
            AssetId palette,
            int factionColorIndex,
            float sortY,
            BlendMode blendMode,
            float opacity) {
        this(
                sprite,
                frame,
                screenX,
                screenY,
                z,
                palette,
                factionColorIndex,
                sortY,
                blendMode,
                opacity,
                RgbTint.NEUTRAL);
    }

    /**
     * 构造使用默认混合模式与全不透明、以绘制 Y 作为排序 Y 的精灵项。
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
        this(
                sprite,
                frame,
                screenX,
                screenY,
                z,
                palette,
                factionColorIndex,
                screenY,
                BlendMode.OPAQUE,
                1.0f,
                RgbTint.NEUTRAL);
    }

    /**
     * 构造使用默认混合模式与全不透明的精灵项。
     *
     * @param sprite 精灵资源标识，不得为 {@code null}
     * @param frame 帧下标，必须非负
     * @param screenX 屏幕 X 坐标
     * @param screenY 屏幕 Y 坐标
     * @param z 绘制深度
     * @param palette 调色盘资源标识，不得为 {@code null}
     * @param factionColorIndex 阵营色起始下标；不使用时为 {@link #NO_FACTION_COLOR}
     * @param sortY 用于遮挡排序的屏幕 Y
     */
    public SpriteDraw(
            AssetId sprite,
            int frame,
            float screenX,
            float screenY,
            int z,
            AssetId palette,
            int factionColorIndex,
            float sortY) {
        this(
                sprite,
                frame,
                screenX,
                screenY,
                z,
                palette,
                factionColorIndex,
                sortY,
                BlendMode.OPAQUE,
                1.0f,
                RgbTint.NEUTRAL);
    }
}
