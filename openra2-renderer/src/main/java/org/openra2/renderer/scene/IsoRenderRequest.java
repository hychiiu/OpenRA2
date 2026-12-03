package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.renderer.api.DrawPlan;

/**
 * 一次等距场景离屏渲染请求。
 *
 * @param plan 已排序的绘制计划，不得为 {@code null}
 * @param assets 资源表，不得为 {@code null}
 * @param width 画布宽度，必须为正
 * @param height 画布高度，必须为正
 * @param backgroundArgb 背景色，按 ARGB 解释；绘制时被当成不透明底
 * @param zoom 位图缩放，必须为正的有限值，通常与摄像机缩放一致
 */
public record IsoRenderRequest(
        DrawPlan plan, SceneAssets assets, int width, int height, int backgroundArgb, float zoom) {

    /**
     * 校验请求。
     *
     * @throws NullPointerException 若计划或资源为 {@code null}
     * @throws IllegalArgumentException 若画布尺寸不是正数或缩放不合法
     */
    public IsoRenderRequest {
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(assets, "assets");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("画布尺寸必须为正: " + width + "x" + height);
        }
        if (!(zoom > 0.0f) || Float.isInfinite(zoom)) {
            throw new IllegalArgumentException("缩放必须是正的有限值: " + zoom);
        }
    }
}
