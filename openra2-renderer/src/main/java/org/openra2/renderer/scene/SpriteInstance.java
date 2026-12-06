package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.renderer.api.BlendMode;

/**
 * 精灵批中的一个实例：屏幕目标矩形、图集子矩形、调色盘行、像素混合模式与标准化深度参数。
 *
 * @param destX 目标左上角 X（屏幕像素）
 * @param destY 目标左上角 Y（屏幕像素）
 * @param destWidth 目标宽度，必须为正有限值
 * @param destHeight 目标高度，必须为正有限值
 * @param atlasX 图集子矩形左上角 X，必须非负
 * @param atlasY 图集子矩形左上角 Y，必须非负
 * @param atlasWidth 图集子矩形宽度，必须为正
 * @param atlasHeight 图集子矩形高度，必须为正
 * @param paletteRow 调色盘表中的行下标，必须非负
 * @param blendMode 像素混合模式，不得为 {@code null}
 * @param opacity 不透明度或调制强度，位于 {@code [0, 1]}
 * @param baseDepth 无深度偏移像素（或精灵全体像素）的 NDC 深度 {@code [0, 1]}
 * @param worldDepthBase 携带正深度偏移的地形像素的基准 NDC 深度 {@code [0, 1]}
 * @param depthOffsetScale 每单位图集 G 通道深度偏移对应的 NDC 深度缩减步长，非负有限值
 */
public record SpriteInstance(
        float destX,
        float destY,
        float destWidth,
        float destHeight,
        int atlasX,
        int atlasY,
        int atlasWidth,
        int atlasHeight,
        int paletteRow,
        BlendMode blendMode,
        float opacity,
        float baseDepth,
        float worldDepthBase,
        float depthOffsetScale) {

    /** 单个实例顶点缓冲步长（56 字节）。 */
    public static final int STRIDE_BYTES = 56;

    /**
     * 兼容旧签名的简洁构造器：按 {@code darkenDestination} 选用 {@link BlendMode#SHADOW} 或 {@link
     * BlendMode#OPAQUE}，其余深度与不透明度使用中性默认值。
     *
     * @param destX 目标左上角 X（屏幕像素）
     * @param destY 目标左上角 Y（屏幕像素）
     * @param destWidth 目标宽度，必须为正有限值
     * @param destHeight 目标高度，必须为正有限值
     * @param atlasX 图集子矩形左上角 X，必须非负
     * @param atlasY 图集子矩形左上角 Y，必须非负
     * @param atlasWidth 图集子矩形宽度，必须为正
     * @param atlasHeight 图集子矩形高度，必须为正
     * @param paletteRow 调色盘表中的行下标，必须非负
     * @param darkenDestination 为真时选用 {@link BlendMode#SHADOW}，否则为 {@link BlendMode#OPAQUE}
     */
    public SpriteInstance(
            float destX,
            float destY,
            float destWidth,
            float destHeight,
            int atlasX,
            int atlasY,
            int atlasWidth,
            int atlasHeight,
            int paletteRow,
            boolean darkenDestination) {
        this(
                destX,
                destY,
                destWidth,
                destHeight,
                atlasX,
                atlasY,
                atlasWidth,
                atlasHeight,
                paletteRow,
                darkenDestination ? BlendMode.SHADOW : BlendMode.OPAQUE,
                1.0f,
                0.5f,
                0.5f,
                0.0f);
    }

    /**
     * 校验实例。
     *
     * @throws NullPointerException 若 {@code blendMode} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸、坐标、深度参数或不透明度不合法
     */
    public SpriteInstance {
        Objects.requireNonNull(blendMode, "blendMode");
        if (!Float.isFinite(destX) || !Float.isFinite(destY)) {
            throw new IllegalArgumentException("目标坐标必须是有限值: " + destX + "," + destY);
        }
        if (!(destWidth > 0.0f)
                || !(destHeight > 0.0f)
                || Float.isInfinite(destWidth)
                || Float.isInfinite(destHeight)) {
            throw new IllegalArgumentException("目标尺寸必须是正的有限值: " + destWidth + "x" + destHeight);
        }
        if (atlasX < 0 || atlasY < 0) {
            throw new IllegalArgumentException("图集坐标必须非负: " + atlasX + "," + atlasY);
        }
        if (atlasWidth <= 0 || atlasHeight <= 0) {
            throw new IllegalArgumentException("图集子矩形尺寸必须为正: " + atlasWidth + "x" + atlasHeight);
        }
        if (paletteRow < 0) {
            throw new IllegalArgumentException("调色盘行必须非负: " + paletteRow);
        }
        if (!Float.isFinite(opacity) || opacity < 0.0f || opacity > 1.0f) {
            throw new IllegalArgumentException("不透明度必须位于 [0, 1]: " + opacity);
        }
        if (!Float.isFinite(baseDepth) || baseDepth < 0.0f || baseDepth > 1.0f) {
            throw new IllegalArgumentException("基准深度必须位于 [0, 1]: " + baseDepth);
        }
        if (!Float.isFinite(worldDepthBase) || worldDepthBase < 0.0f || worldDepthBase > 1.0f) {
            throw new IllegalArgumentException("世界深度起点必须位于 [0, 1]: " + worldDepthBase);
        }
        if (!Float.isFinite(depthOffsetScale) || depthOffsetScale < 0.0f) {
            throw new IllegalArgumentException("深度偏移步长必须是非负有限值: " + depthOffsetScale);
        }
    }

    /**
     * 判断本实例是否使用阴影半暗混合。
     *
     * @return 若混合模式为 {@link BlendMode#SHADOW} 返回 {@code true}
     */
    public boolean darkenDestination() {
        return blendMode == BlendMode.SHADOW;
    }

    /**
     * 返回单位实例数据的字节数：12 个 float（dest、uv、depthParams）与 paletteRow、blendMode 两个 uint，共 56 字节。
     *
     * @return 56
     */
    public static int strideInBytes() {
        return STRIDE_BYTES;
    }
}
