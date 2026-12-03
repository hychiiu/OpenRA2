package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;

/** 把默认合成场景装配成一次完整的离屏渲染请求。 */
public final class IsoSceneFrames {

    private IsoSceneFrames() {}

    /**
     * 用给定视口和缩放装配默认合成场景。
     *
     * @param width 视口宽度，必须为正
     * @param height 视口高度，必须为正
     * @param zoom 缩放，必须为正的有限值
     * @return 已经居中的渲染请求，永不为 {@code null}
     * @throws IllegalArgumentException 若尺寸或缩放不合法
     */
    public static PreparedScene prepareDefault(int width, int height, float zoom) {
        Camera camera = SyntheticIsoScenes.camera(width, height, zoom);
        SceneAssets assets = SyntheticIsoScenes.assets();
        IsoScene scene = SyntheticIsoScenes.scene();
        DrawPlan plan = IsoSceneBuilder.buildCentered(camera, scene, assets);
        IsoRenderRequest request =
                new IsoRenderRequest(
                        plan, assets, width, height, SyntheticIsoScenes.DEFAULT_BACKGROUND, zoom);
        return new PreparedScene(camera, assets, scene, plan, request);
    }

    /**
     * 一次已经装配完成的默认场景。
     *
     * @param camera 已居中的摄像机，不得为 {@code null}
     * @param assets 资源表，不得为 {@code null}
     * @param scene 场景，不得为 {@code null}
     * @param plan 绘制计划，不得为 {@code null}
     * @param request 渲染请求，不得为 {@code null}
     */
    public record PreparedScene(
            Camera camera,
            SceneAssets assets,
            IsoScene scene,
            DrawPlan plan,
            IsoRenderRequest request) {

        /**
         * 校验装配结果。
         *
         * @throws NullPointerException 若任一字段为 {@code null}
         */
        public PreparedScene {
            Objects.requireNonNull(camera, "camera");
            Objects.requireNonNull(assets, "assets");
            Objects.requireNonNull(scene, "scene");
            Objects.requireNonNull(plan, "plan");
            Objects.requireNonNull(request, "request");
        }
    }
}
