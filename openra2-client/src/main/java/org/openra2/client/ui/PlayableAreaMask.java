package org.openra2.client.ui;

import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.scene.IsoSceneBuilder;
import org.openra2.renderer.scene.RgbTint;

/**
 * 在界面叠加通道中用纯黑条带遮住世界视口里落在地图可视区（{@code LocalSize}）之外的部分，使可视区边缘成为直线，而不是露出地图外缘半个菱形组成的锯齿。
 *
 * <p>条带由 HUD 实心条精灵（64/8/1 像素长）的 {@link HudOverlayAssets#FRAME_BLACK} 帧按条带厚度等比放大拼成：每段的厚度精确等于条带厚度，
 * 沿条带方向平铺且最后一段与条带末端对齐，因此条带绝不会溢出到侧边栏或可视区之内。摄像机被钳制在可视区内且地图大于视口时不产生任何条带。
 */
public final class PlayableAreaMask {

    /** 遮罩绘制层级：位于世界之上、战术 HUD 与侧边栏之下。 */
    public static final int MASK_Z = TacticalHudOverlay.HUD_Z - 100;

    /** 禁止实例化。 */
    private PlayableAreaMask() {}

    /**
     * 向界面绘制计划追加可视区外的黑色遮罩条带。
     *
     * @param builder 界面叠加绘制计划构建器，不得为 {@code null}
     * @param camera 本帧渲染摄像机，不得为 {@code null}
     * @param playable 原点为零、缩放 1 下的可视区屏幕矩形，不得为 {@code null}
     * @param worldViewportWidth 世界视口宽度（侧边栏左缘，像素）
     * @param viewportHeight 视口高度（像素）
     * @return 追加的条带绘制项数量
     * @throws NullPointerException 若任一引用参数为 {@code null}
     */
    public static int contribute(
            DrawPlan.Builder builder,
            Camera camera,
            IsoSceneBuilder.ScreenBounds playable,
            int worldViewportWidth,
            int viewportHeight) {
        Objects.requireNonNull(builder, "builder");
        Objects.requireNonNull(camera, "camera");
        Objects.requireNonNull(playable, "playable");
        if (worldViewportWidth <= 0 || viewportHeight <= 0) {
            return 0;
        }
        float zoom = camera.zoom();
        int clipLeft =
                clamp(Math.round(playable.minX() * zoom - camera.originX()), worldViewportWidth);
        int clipRight =
                clamp(Math.round(playable.maxX() * zoom - camera.originX()), worldViewportWidth);
        int clipTop = clamp(Math.round(playable.minY() * zoom - camera.originY()), viewportHeight);
        int clipBottom =
                clamp(Math.round(playable.maxY() * zoom - camera.originY()), viewportHeight);
        clipRight = Math.max(clipLeft, clipRight);
        clipBottom = Math.max(clipTop, clipBottom);
        int count = 0;
        count += band(builder, 0, 0, clipLeft, viewportHeight);
        count += band(builder, clipRight, 0, worldViewportWidth - clipRight, viewportHeight);
        count += band(builder, clipLeft, 0, clipRight - clipLeft, clipTop);
        count +=
                band(
                        builder,
                        clipLeft,
                        clipBottom,
                        clipRight - clipLeft,
                        viewportHeight - clipBottom);
        return count;
    }

    /** 用等比放大的实心条精灵铺满轴对齐矩形 {@code [x, x + width) × [y, y + height)}。 */
    private static int band(DrawPlan.Builder builder, int x, int y, int width, int height) {
        if (width <= 0 || height <= 0) {
            return 0;
        }
        boolean horizontal = width >= height;
        int thickness = horizontal ? height : width;
        int length = horizontal ? width : height;
        AssetId sprite;
        int unit;
        if (thickness * 64 <= length) {
            sprite = horizontal ? HudOverlayAssets.HBAR64_ID : HudOverlayAssets.VBAR64_ID;
            unit = 64;
        } else if (thickness * 8 <= length) {
            sprite = horizontal ? HudOverlayAssets.HBAR8_ID : HudOverlayAssets.VBAR8_ID;
            unit = 8;
        } else {
            sprite = HudOverlayAssets.PIXEL_ID;
            unit = 1;
        }
        int segment = thickness * unit;
        int count = 0;
        for (int offset = 0; offset < length; offset += segment) {
            int start = Math.min(offset, length - segment);
            int drawX = horizontal ? x + start : x;
            int drawY = horizontal ? y : y + start;
            builder.addSprite(bar(sprite, drawX, drawY, thickness));
            count++;
        }
        return count;
    }

    /** 构造一条按厚度等比放大的纯黑条带绘制项。 */
    private static SpriteDraw bar(AssetId sprite, int x, int y, int thickness) {
        return new SpriteDraw(
                sprite,
                HudOverlayAssets.FRAME_BLACK,
                x,
                y,
                MASK_Z,
                HudOverlayAssets.PALETTE_ID,
                SpriteDraw.NO_FACTION_COLOR,
                0.0f,
                BlendMode.OPAQUE,
                1.0f,
                RgbTint.NEUTRAL,
                thickness);
    }

    /** 把像素坐标钳制到 {@code [0, limit]}。 */
    private static int clamp(int value, int limit) {
        if (value < 0) {
            return 0;
        }
        return Math.min(value, limit);
    }
}
