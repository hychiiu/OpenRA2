package org.openra2.renderer.scene;

import java.util.Objects;

/**
 * 一块索引位图在多页图集中的定位信息，包含所在图集页下标、页内像素坐标以及相对绘制锚点的偏移。
 *
 * @param pageIndex 图集页下标，必须非负
 * @param key 图集键，不得为 {@code null}
 * @param atlasX 在图集页内的左上角 X 坐标（像素），必须非负
 * @param atlasY 在图集页内的左上角 Y 坐标（像素），必须非负
 * @param width 区域宽度（像素），必须为正
 * @param height 区域高度（像素），必须为正
 * @param originX 位图左上角相对锚点的 X 偏移
 * @param originY 位图左上角相对锚点的 Y 偏移
 */
public record PagedAtlasRegion(
        int pageIndex,
        AtlasKey key,
        int atlasX,
        int atlasY,
        int width,
        int height,
        int originX,
        int originY) {

    /**
     * 校验多页图集区域参数。
     *
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     * @throws IllegalArgumentException 若页下标或坐标为负，或尺寸不是正数
     */
    public PagedAtlasRegion {
        if (pageIndex < 0) {
            throw new IllegalArgumentException("图集页下标必须非负: " + pageIndex);
        }
        Objects.requireNonNull(key, "key");
        if (atlasX < 0 || atlasY < 0) {
            throw new IllegalArgumentException("图集页内坐标必须非负: " + atlasX + "," + atlasY);
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("图集区域尺寸必须为正: " + width + "x" + height);
        }
    }
}
