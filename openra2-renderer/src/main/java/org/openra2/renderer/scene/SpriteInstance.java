package org.openra2.renderer.scene;

/**
 * 精灵批中的一个实例：屏幕目标矩形、图集子矩形和调色盘行。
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
 * @param darkenDestination 为真时按官方阴影把目标像素 RGB 各整除 2，而不是用调色盘颜色覆盖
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
        boolean darkenDestination) {

    /**
     * 校验实例。
     *
     * @throws IllegalArgumentException 若尺寸或坐标不合法
     */
    public SpriteInstance {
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
    }

    /**
     * 返回单位实例数据的字节数：8 个 float 与 paletteRow、darkenDestination 两个 int，按 4 字节对齐，共 40 字节。
     *
     * @return 40
     */
    public static int strideInBytes() {
        return 40;
    }
}
