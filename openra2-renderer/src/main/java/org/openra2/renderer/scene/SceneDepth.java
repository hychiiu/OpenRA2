package org.openra2.renderer.scene;

import java.util.List;
import java.util.Objects;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;

/**
 * 统一软件深度缓冲与 Vulkan 硬件深度附件所使用的标准化 NDC 深度计算。
 *
 * <p>深度取值位于 {@code [0, 1]}，数值越小越靠近摄像机：
 *
 * <ul>
 *   <li>平坦地表像素（{@code depthOffset == 0}）位于 {@code [0.75, 0.99]}，按地表提交次序严格微调递减；
 *   <li>站立于地表之上的物体与真正突出的地形立面（编码 {@code depthOffset > 0}）映射到 {@code [0.05,
 *       0.70]}，因此平坦地表永不会遮挡平面之上的单位或建筑，而悬崖/桥墩等突出地形像素会按 {@code worldDepthBase + depthOffset *
 *       depthOffsetScale} 向后推进至对应地面深度（越大越靠后），精确遮挡背后单位。
 * </ul>
 */
public final class SceneDepth {

    /** 平坦地表最浅 NDC 深度。 */
    public static final float GROUND_DEPTH_NEAR = 0.75f;

    /** 平坦地表最深 NDC 深度。 */
    public static final float GROUND_DEPTH_FAR = 0.99f;

    /** 物体与地形 Z 偏移最浅 NDC 深度。 */
    public static final float WORLD_DEPTH_NEAR = 0.05f;

    /** 物体与地形 Z 偏移最深 NDC 深度。 */
    public static final float WORLD_DEPTH_FAR = 0.70f;

    /** 不同显式图层 {@code z} 档位之间映射的等效屏幕像素步进。 */
    public static final float LAYER_STEP_PIXELS = 4.0f;

    private static final float MAX_Z_OFFSET = 255.0f;

    /** 禁止实例化。 */
    private SceneDepth() {}

    /**
     * 按整份绘制计划计算本帧统一的屏幕排序 Y 与 NDC 深度缩放比例。
     *
     * @param plan 绘制计划，不得为 {@code null}
     * @param zoom 摄像机缩放倍数，必须为正的有限值
     * @return 深度映射标尺，永不为 {@code null}
     * @throws NullPointerException 若 {@code plan} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code zoom} 不是正的有限值
     */
    public static Scale fromPlan(DrawPlan plan, float zoom) {
        Objects.requireNonNull(plan, "plan");
        if (!(zoom > 0.0f) || Float.isInfinite(zoom)) {
            throw new IllegalArgumentException("缩放必须是正的有限值: " + zoom);
        }
        List<TerrainDraw> terrain = plan.terrain();
        List<SpriteDraw> sprites = plan.sprites();
        if (terrain.isEmpty() && sprites.isEmpty()) {
            return new Scale(0.0f, 1.0f, zoom, 0);
        }
        float minScore = Float.POSITIVE_INFINITY;
        float maxScore = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < terrain.size(); i++) {
            float sortY = terrain.get(i).sortY();
            minScore = Math.min(minScore, sortY - MAX_Z_OFFSET * zoom);
            maxScore = Math.max(maxScore, sortY + Camera.CLASSIC_TILE_HEIGHT * zoom);
        }
        for (int i = 0; i < sprites.size(); i++) {
            SpriteDraw sprite = sprites.get(i);
            float score = spriteScore(sprite, zoom);
            minScore = Math.min(minScore, score);
            maxScore = Math.max(maxScore, score);
        }
        float span = Math.max(1.0f, maxScore - minScore);
        return new Scale(minScore, span, zoom, terrain.size());
    }

    /**
     * 计算指定像素的最终 NDC 深度：当图集 G 通道给出正的突出 {@code depthOffset}（即编码后的 {@code zValue + 1}）时，按 {@code
     * worldDepthBase + depthOffset * depthOffsetScale} 向后推算至真实地面纵坐标；否则使用图元基准深度。
     *
     * @param instance 精灵实例，不得为 {@code null}
     * @param depthOffset 像素深度偏移 {@code [0, 255]}
     * @return 位于 {@code [0, 1]} 的 NDC 深度
     * @throws NullPointerException 若 {@code instance} 为 {@code null}
     */
    public static float pixelDepth(SpriteInstance instance, int depthOffset) {
        Objects.requireNonNull(instance, "instance");
        if (depthOffset > 0) {
            return clamp01(instance.worldDepthBase() + depthOffset * instance.depthOffsetScale());
        }
        return instance.baseDepth();
    }

    /**
     * 计算精灵在等距排序键上对齐到单元格菱形中心并叠加图层步进后的等效纵坐标。
     *
     * @param draw 精灵绘制描述，不可为 {@code null}
     * @param zoom 当前镜头缩放倍率
     * @return 等效屏幕排序纵坐标
     */
    private static float spriteScore(SpriteDraw draw, float zoom) {
        return draw.sortY()
                + (Camera.CLASSIC_TILE_HEIGHT / 2.0f) * zoom
                + draw.z() * LAYER_STEP_PIXELS * zoom;
    }

    /**
     * 将浮点深度值钳位到归一化范围 {@code [0.0f, 1.0f]}。
     *
     * @param value 待裁剪的浮点深度值
     * @return 位于 {@code [0.0f, 1.0f]} 内的深度值
     */
    private static float clamp01(float value) {
        if (value <= 0.0f) {
            return 0.0f;
        }
        if (value >= 1.0f) {
            return 1.0f;
        }
        return value;
    }

    /**
     * 单帧内将排序 Y 与像素深度偏移映射到 {@code [0, 1]} 深度缓冲的不可变标尺。
     *
     * @param minScore 最小排序得分
     * @param span 得分跨度，恒为正
     * @param zoom 摄像机缩放
     * @param terrainCount 地形绘制项数量，非负
     */
    public record Scale(float minScore, float span, float zoom, int terrainCount) {

        /**
         * 计算第 {@code terrainIndex} 个平坦地形绘制项的基础 NDC 深度。
         *
         * @param terrainIndex 地形绘制项下标，必须位于 {@code [0, terrainCount())}
         * @return 位于 {@code [GROUND_DEPTH_NEAR, GROUND_DEPTH_FAR]} 的基准深度
         * @throws IllegalArgumentException 若下标越界
         */
        public float groundBaseDepth(int terrainIndex) {
            if (terrainIndex < 0 || terrainIndex >= terrainCount) {
                throw new IllegalArgumentException(
                        "地形下标越界: " + terrainIndex + ", count=" + terrainCount);
            }
            float t = (terrainIndex + 1.0f) / (terrainCount + 1.0f);
            return GROUND_DEPTH_FAR - t * (GROUND_DEPTH_FAR - GROUND_DEPTH_NEAR);
        }

        /**
         * 把世界物体排序得分映射到 {@code [WORLD_DEPTH_NEAR, WORLD_DEPTH_FAR]}。
         *
         * @param score 排序得分
         * @return NDC 深度
         */
        public float worldScoreToNdc(float score) {
            float normalized = (score - minScore) / span;
            return clamp01(WORLD_DEPTH_FAR - normalized * (WORLD_DEPTH_FAR - WORLD_DEPTH_NEAR));
        }

        /**
         * 计算地形图块带有突出 {@code zData}/{@code extraZData} 时所使用的深度基准起点（对应图块最前缘，{@code depthOffset == 1}
         * 时映射为 {@code sortY + 29 * zoom}）。
         *
         * @param draw 地形绘制项，不得为 {@code null}
         * @return 世界空间基准 NDC 深度
         * @throws NullPointerException 若 {@code draw} 为 {@code null}
         */
        public float terrainWorldBase(TerrainDraw draw) {
            Objects.requireNonNull(draw, "draw");
            return worldScoreToNdc(draw.sortY() + Camera.CLASSIC_TILE_HEIGHT * zoom);
        }

        /**
         * 返回每单位 {@code zData} 深度偏移对应的 NDC 深度缩减量。
         *
         * @return 每单位深度步进量，恒为非负
         */
        public float terrainDepthOffsetScale() {
            return (zoom / span) * (WORLD_DEPTH_FAR - WORLD_DEPTH_NEAR);
        }

        /**
         * 计算精灵绘制项的基础 NDC 深度。
         *
         * @param draw 精灵绘制项，不得为 {@code null}
         * @return 基准 NDC 深度
         * @throws NullPointerException 若 {@code draw} 为 {@code null}
         */
        public float spriteBaseDepth(SpriteDraw draw) {
            Objects.requireNonNull(draw, "draw");
            return worldScoreToNdc(spriteScore(draw, zoom));
        }
    }
}
