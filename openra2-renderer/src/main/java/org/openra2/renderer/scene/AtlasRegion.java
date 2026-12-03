package org.openra2.renderer.scene;

import java.util.Objects;

/**
 * 一块索引位图在图集中的位置，以及相对于绘制锚点的偏移。
 *
 * @param key 图集键，不得为 {@code null}
 * @param atlasX 在图集中的左上角 X，必须非负
 * @param atlasY 在图集中的左上角 Y，必须非负
 * @param width 宽度，必须为正
 * @param height 高度，必须为正
 * @param originX 位图左上角相对锚点的 X 偏移
 * @param originY 位图左上角相对锚点的 Y 偏移
 */
public record AtlasRegion(
        AtlasKey key, int atlasX, int atlasY, int width, int height, int originX, int originY) {

    /**
     * 校验区域。
     *
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     * @throws IllegalArgumentException 若位置为负或尺寸不是正数
     */
    public AtlasRegion {
        Objects.requireNonNull(key, "key");
        if (atlasX < 0 || atlasY < 0) {
            throw new IllegalArgumentException("图集坐标必须非负: " + atlasX + "," + atlasY);
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("图集区域尺寸必须为正: " + width + "x" + height);
        }
    }
}
