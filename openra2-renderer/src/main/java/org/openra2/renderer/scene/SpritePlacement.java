package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.palette.ShadowPalette;

/**
 * 把一帧精灵放到世界坐标上。屏幕位置把精灵画布中心对到单元格菱形顶点，并随所在格的高度抬升；矿石等覆层还可以再向下平移若干屏幕像素。
 *
 * @param worldX 世界 X，单位为单元格
 * @param worldY 世界 Y，单位为单元格
 * @param sprite 精灵标识，不得为 {@code null}
 * @param frame 帧下标，必须非负
 * @param z 绘制深度
 * @param palette 调色盘标识，不得为 {@code null}
 * @param elevation 所在格的高度等级，按半个图块高度抬升屏幕 Y；平面为 0
 * @param screenOffsetX 在菱形锚点确定之后额外加上的屏幕 X 偏移，向右为正；普通物件为 0
 * @param screenOffsetY 在菱形锚点确定之后额外加上的屏幕 Y 偏移，向下为正；普通物件为 0
 * @param zAdjust 排序深度偏移（像素），负值使精灵更靠近摄像机（例如建筑活动动画 {@code ZAdjust=-12}）
 * @param blendMode 像素混合模式，不得为 {@code null}
 * @param opacity 不透明度或调制强度，位于 {@code [0, 1]}
 * @param tint 逐实例 RGB 染色倍率，不得为 {@code null}
 * @param animation 可选的时钟驱动循环动画规格；静态精灵时为 {@code null}
 */
public record SpritePlacement(
        float worldX,
        float worldY,
        AssetId sprite,
        int frame,
        int z,
        AssetId palette,
        int elevation,
        int screenOffsetX,
        int screenOffsetY,
        int zAdjust,
        BlendMode blendMode,
        float opacity,
        RgbTint tint,
        SpriteAnimation animation) {

    /**
     * 构造高度为 0、没有额外屏幕偏移的平面放置。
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
        this(worldX, worldY, sprite, frame, z, palette, 0, 0);
    }

    /**
     * 构造没有额外屏幕偏移的放置。
     *
     * @param worldX 世界 X，单位为单元格
     * @param worldY 世界 Y，单位为单元格
     * @param sprite 精灵标识，不得为 {@code null}
     * @param frame 帧下标，必须非负
     * @param z 绘制深度
     * @param palette 调色盘标识，不得为 {@code null}
     * @param elevation 所在格的高度等级
     */
    public SpritePlacement(
            float worldX,
            float worldY,
            AssetId sprite,
            int frame,
            int z,
            AssetId palette,
            int elevation) {
        this(worldX, worldY, sprite, frame, z, palette, elevation, 0, 0);
    }

    /**
     * 构造没有水平屏幕偏移的放置。
     *
     * @param worldX 世界 X，单位为单元格
     * @param worldY 世界 Y，单位为单元格
     * @param sprite 精灵标识，不得为 {@code null}
     * @param frame 帧下标，必须非负
     * @param z 绘制深度
     * @param palette 调色盘标识，不得为 {@code null}
     * @param elevation 所在格的高度等级
     * @param screenOffsetY 额外的屏幕 Y 偏移，向下为正
     */
    public SpritePlacement(
            float worldX,
            float worldY,
            AssetId sprite,
            int frame,
            int z,
            AssetId palette,
            int elevation,
            int screenOffsetY) {
        this(worldX, worldY, sprite, frame, z, palette, elevation, 0, screenOffsetY);
    }

    /**
     * 构造带水平和垂直屏幕偏移的常规放置；若调色盘为 {@link ShadowPalette#ID} 则自动启用阴影混合。
     *
     * @param worldX 世界 X，单位为单元格
     * @param worldY 世界 Y，单位为单元格
     * @param sprite 精灵标识，不得为 {@code null}
     * @param frame 帧下标，必须非负
     * @param z 绘制深度
     * @param palette 调色盘标识，不得为 {@code null}
     * @param elevation 所在格的高度等级
     * @param screenOffsetX 额外的屏幕 X 偏移，向右为正
     * @param screenOffsetY 额外的屏幕 Y 偏移，向下为正
     */
    public SpritePlacement(
            float worldX,
            float worldY,
            AssetId sprite,
            int frame,
            int z,
            AssetId palette,
            int elevation,
            int screenOffsetX,
            int screenOffsetY) {
        this(worldX, worldY, sprite, frame, z, palette, elevation, screenOffsetX, screenOffsetY, 0);
    }

    /**
     * 构造带屏幕偏移和排序 {@code zAdjust} 的放置；若调色盘为 {@link ShadowPalette#ID} 则自动启用阴影混合。
     *
     * @param worldX 世界 X，单位为单元格
     * @param worldY 世界 Y，单位为单元格
     * @param sprite 精灵标识，不得为 {@code null}
     * @param frame 帧下标，必须非负
     * @param z 绘制深度
     * @param palette 调色盘标识，不得为 {@code null}
     * @param elevation 所在格的高度等级
     * @param screenOffsetX 额外的屏幕 X 偏移，向右为正
     * @param screenOffsetY 额外的屏幕 Y 偏移，向下为正
     * @param zAdjust 排序深度偏移（像素），负值更靠前
     */
    public SpritePlacement(
            float worldX,
            float worldY,
            AssetId sprite,
            int frame,
            int z,
            AssetId palette,
            int elevation,
            int screenOffsetX,
            int screenOffsetY,
            int zAdjust) {
        this(
                worldX,
                worldY,
                sprite,
                frame,
                z,
                palette,
                elevation,
                screenOffsetX,
                screenOffsetY,
                zAdjust,
                defaultBlendMode(palette),
                1.0f,
                RgbTint.NEUTRAL,
                null);
    }

    /**
     * 兼容不传 {@code tint} 与 {@code animation} 的 12 参构造器。
     *
     * @param worldX 世界 X
     * @param worldY 世界 Y
     * @param sprite 精灵标识
     * @param frame 帧下标
     * @param z 绘制深度
     * @param palette 调色盘标识
     * @param elevation 高度等级
     * @param screenOffsetX 屏幕 X 偏移
     * @param screenOffsetY 屏幕 Y 偏移
     * @param zAdjust 排序深度偏移
     * @param blendMode 混合模式
     * @param opacity 不透明度
     */
    public SpritePlacement(
            float worldX,
            float worldY,
            AssetId sprite,
            int frame,
            int z,
            AssetId palette,
            int elevation,
            int screenOffsetX,
            int screenOffsetY,
            int zAdjust,
            BlendMode blendMode,
            float opacity) {
        this(
                worldX,
                worldY,
                sprite,
                frame,
                z,
                palette,
                elevation,
                screenOffsetX,
                screenOffsetY,
                zAdjust,
                blendMode,
                opacity,
                RgbTint.NEUTRAL,
                null);
    }

    /**
     * 返回应用指定染色倍率的副本。
     *
     * @param newTint 目标染色倍率，不得为 {@code null}
     * @return 更新染色后的放置记录，永不为 {@code null}
     */
    public SpritePlacement withTint(RgbTint newTint) {
        Objects.requireNonNull(newTint, "newTint");
        return newTint.equals(tint)
                ? this
                : new SpritePlacement(
                        worldX,
                        worldY,
                        sprite,
                        frame,
                        z,
                        palette,
                        elevation,
                        screenOffsetX,
                        screenOffsetY,
                        zAdjust,
                        blendMode,
                        opacity,
                        newTint,
                        animation);
    }

    /**
     * 返回附加或替换动画时序规格的副本。
     *
     * @param newAnimation 新的动画规格；可为 {@code null}
     * @return 更新动画后的放置记录，永不为 {@code null}
     */
    public SpritePlacement withAnimation(SpriteAnimation newAnimation) {
        return Objects.equals(newAnimation, animation)
                ? this
                : new SpritePlacement(
                        worldX,
                        worldY,
                        sprite,
                        frame,
                        z,
                        palette,
                        elevation,
                        screenOffsetX,
                        screenOffsetY,
                        zAdjust,
                        blendMode,
                        opacity,
                        tint,
                        newAnimation);
    }

    /**
     * 返回更新静态帧下标的副本。
     *
     * @param newFrame 新的帧下标，必须非负
     * @return 更新帧下标后的放置记录，永不为 {@code null}
     */
    public SpritePlacement withFrame(int newFrame) {
        return newFrame == frame
                ? this
                : new SpritePlacement(
                        worldX,
                        worldY,
                        sprite,
                        newFrame,
                        z,
                        palette,
                        elevation,
                        screenOffsetX,
                        screenOffsetY,
                        zAdjust,
                        blendMode,
                        opacity,
                        tint,
                        animation);
    }

    /**
     * 校验放置。
     *
     * @throws NullPointerException 若精灵、调色盘、混合模式或染色倍率为 {@code null}
     * @throws IllegalArgumentException 若帧下标为负、世界坐标非有限或 {@code opacity} 超出 {@code [0, 1]}
     */
    public SpritePlacement {
        Objects.requireNonNull(sprite, "sprite");
        Objects.requireNonNull(palette, "palette");
        Objects.requireNonNull(blendMode, "blendMode");
        Objects.requireNonNull(tint, "tint");
        if (frame < 0) {
            throw new IllegalArgumentException("帧下标必须非负: " + frame);
        }
        if (!Float.isFinite(worldX) || !Float.isFinite(worldY)) {
            throw new IllegalArgumentException("世界坐标必须是有限值: " + worldX + "," + worldY);
        }
        if (!Float.isFinite(opacity) || opacity < 0.0f || opacity > 1.0f) {
            throw new IllegalArgumentException("不透明度必须位于 [0, 1]: " + opacity);
        }
    }

    /**
     * 按调色盘标识推导默认混合模式。
     *
     * @param palette 调色盘标识
     * @return 若为阴影调色盘则返回 {@link BlendMode#SHADOW}，否则为 {@link BlendMode#OPAQUE}
     */
    private static BlendMode defaultBlendMode(AssetId palette) {
        return ShadowPalette.ID.equals(palette) ? BlendMode.SHADOW : BlendMode.OPAQUE;
    }
}
