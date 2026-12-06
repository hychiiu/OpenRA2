package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.renderer.api.DrawPlan;

/**
 * 叠画在等距世界之上的 2D 屏幕界面或 HUD 渲染通道参数。
 *
 * <p>该通道在同一次 GPU 帧提交中关闭深度测试与深度写入，以全屏视口绘制框选矩形、血条、侧边栏和文字等屏幕界面元素。
 *
 * @param plan 界面或 HUD 绘制计划，不得为 {@code null}
 * @param assets 界面精灵与调色盘资源表，不得为 {@code null}
 * @param zoom 界面缩放系数，必须为正的有限值；常规界面传 {@code 1.0f}
 */
public record OverlayRenderPass(DrawPlan plan, SceneAssets assets, float zoom) {

    /**
     * 校验叠加通道参数。
     *
     * @throws NullPointerException 若 {@code plan} 或 {@code assets} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code zoom} 不是正的有限值
     */
    public OverlayRenderPass {
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(assets, "assets");
        if (!(zoom > 0.0f) || Float.isInfinite(zoom)) {
            throw new IllegalArgumentException("叠加层缩放必须是正的有限值: " + zoom);
        }
    }

    /**
     * 构造缩放为 {@code 1.0f} 的屏幕像素叠加通道。
     *
     * @param plan 界面或 HUD 绘制计划，不得为 {@code null}
     * @param assets 界面精灵与调色盘资源表，不得为 {@code null}
     * @return 叠加通道参数，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static OverlayRenderPass unscaled(DrawPlan plan, SceneAssets assets) {
        return new OverlayRenderPass(plan, assets, 1.0f);
    }

    /**
     * 判断本叠加通道是否不包含任何待绘制图元。
     *
     * @return 若地形和精灵均为空返回 {@code true}
     */
    public boolean isEmpty() {
        return plan.terrainCount() == 0 && plan.spriteCount() == 0;
    }
}
