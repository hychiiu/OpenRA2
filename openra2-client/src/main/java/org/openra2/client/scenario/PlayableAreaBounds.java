package org.openra2.client.scenario;

import java.util.Objects;
import org.openra2.mod.retail.RetailMapBounds;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.scene.IsoSceneBuilder;

/**
 * 把原版地图 {@code [Map] Size} / {@code LocalSize} 换算为引擎原点为零、缩放 1 下的屏幕可视区矩形。
 *
 * <p>原版地图把 {@code Size} 当作一块与屏幕对齐的等距显示网格：显示列 {@code rawX} 的图块占据像素 {@code [rawX·30, rawX·30+60]}，显示行
 * {@code rawY} 的菱形顶点位于 {@code rawY·15}；{@code LocalSize} 以「格」为单位（横向一格 60 像素、纵向一格 30
 * 像素）在其中截取一个直边矩形作为玩家可见、可滚动的区域，从而把四周半个菱形组成的锯齿边缘裁在可视区之外。引擎投影中显示格的菱形顶点位于 {@code (rawX·30,
 * rawY·15)}，即比原版像素坐标左移半个图块（30 像素），纵向一致。
 */
public final class PlayableAreaBounds {

    private static final int CELL_PIXEL_WIDTH = Camera.CLASSIC_TILE_WIDTH;
    private static final int CELL_PIXEL_HEIGHT = Camera.CLASSIC_TILE_HEIGHT;
    private static final int HALF_TILE_WIDTH = Camera.CLASSIC_TILE_WIDTH / 2;

    /** 禁止实例化。 */
    private PlayableAreaBounds() {}

    /**
     * 按地图全图 {@code Size} 与可视区 {@code LocalSize} 计算引擎屏幕可视区矩形（原点为零、缩放 1、高度 0）。
     *
     * <p>{@code LocalSize} 超出 {@code Size} 的部分会被裁掉。
     *
     * @param size 全图矩形，不得为 {@code null}
     * @param localSize 可视区矩形，不得为 {@code null}
     * @return 屏幕矩形，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code LocalSize} 与 {@code Size} 不相交
     */
    public static IsoSceneBuilder.ScreenBounds fromLocalSize(
            RetailMapBounds size, RetailMapBounds localSize) {
        Objects.requireNonNull(size, "size");
        Objects.requireNonNull(localSize, "localSize");
        int left = Math.max(localSize.originX(), size.originX()) - size.originX();
        int top = Math.max(localSize.originY(), size.originY()) - size.originY();
        int right =
                Math.min(localSize.originX() + localSize.width(), size.originX() + size.width())
                        - size.originX();
        int bottom =
                Math.min(localSize.originY() + localSize.height(), size.originY() + size.height())
                        - size.originY();
        if (right <= left || bottom <= top) {
            throw new IllegalArgumentException("LocalSize 与 Size 不相交: " + localSize + " / " + size);
        }
        return new IsoSceneBuilder.ScreenBounds(
                left * CELL_PIXEL_WIDTH - HALF_TILE_WIDTH,
                top * CELL_PIXEL_HEIGHT,
                right * CELL_PIXEL_WIDTH - HALF_TILE_WIDTH,
                bottom * CELL_PIXEL_HEIGHT);
    }
}
