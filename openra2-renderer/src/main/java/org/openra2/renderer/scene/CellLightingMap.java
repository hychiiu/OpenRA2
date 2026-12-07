package org.openra2.renderer.scene;

import java.util.List;
import java.util.Objects;

/**
 * 不可变的地图级 {@code [Lighting]}（{@code Ambient/Ground/Level/Red/Green/Blue}）与局部点光源（{@code
 * LightPost}/{@code REDLAMP}/{@code NEGLAMP} 等）逐格动态染色模型。
 */
public final class CellLightingMap {

    /** 中性无染色、无点光源的默认地图光照模型。 */
    public static final CellLightingMap NEUTRAL =
            new CellLightingMap(1.0f, 0.0f, 0.0f, 1.0f, 1.0f, 1.0f, List.of());

    /**
     * 地图上的局部点光源。
     *
     * @param worldX 光源所在等距世界 X
     * @param worldY 光源所在等距世界 Y
     * @param visibilityCells 光照影响半径（单元格数），必须为正有限值
     * @param intensity 光照强度（支持负值以表现暗黑灯柱 {@code NEGLAMP}），必须为有限值
     * @param redTint 红色染色分量，必须为非负有限值
     * @param greenTint 绿色染色分量，必须为非负有限值
     * @param blueTint 蓝色染色分量，必须为非负有限值
     */
    public record LightSource(
            float worldX,
            float worldY,
            float visibilityCells,
            float intensity,
            float redTint,
            float greenTint,
            float blueTint) {

        /**
         * 校验点光源参数有效性。
         *
         * @throws IllegalArgumentException 若坐标或强度非有限、影响半径非正或色度分量为负
         */
        public LightSource {
            if (!Float.isFinite(worldX) || !Float.isFinite(worldY)) {
                throw new IllegalArgumentException("光源坐标必须是有限值: " + worldX + "," + worldY);
            }
            if (!Float.isFinite(visibilityCells) || visibilityCells <= 0.0f) {
                throw new IllegalArgumentException("光源影响半径必须为正有限值: " + visibilityCells);
            }
            if (!Float.isFinite(intensity)) {
                throw new IllegalArgumentException("光源强度必须是有限值: " + intensity);
            }
            if (!Float.isFinite(redTint)
                    || redTint < 0.0f
                    || !Float.isFinite(greenTint)
                    || greenTint < 0.0f
                    || !Float.isFinite(blueTint)
                    || blueTint < 0.0f) {
                throw new IllegalArgumentException(
                        "光源色度分量必须为非负有限值: " + redTint + "," + greenTint + "," + blueTint);
            }
        }
    }

    private final float ambient;
    private final float ground;
    private final float level;
    private final float red;
    private final float green;
    private final float blue;
    private final List<LightSource> lightSources;
    private final boolean neutral;

    /**
     * 构造地图全局环境光与局部点光源照明模型。
     *
     * @param ambient 全局环境光 {@code Ambient}
     * @param ground 地面基准偏置 {@code Ground}
     * @param level 高程增量因子 {@code Level}
     * @param red 红通道全局倍率 {@code Red}
     * @param green 绿通道全局倍率 {@code Green}
     * @param blue 蓝通道全局倍率 {@code Blue}
     * @param lightSources 局部点光源列表，不得为 {@code null}
     * @throws NullPointerException 若 {@code lightSources} 为 {@code null}
     * @throws IllegalArgumentException 若任一浮点标量非有限
     */
    public CellLightingMap(
            float ambient,
            float ground,
            float level,
            float red,
            float green,
            float blue,
            List<LightSource> lightSources) {
        Objects.requireNonNull(lightSources, "lightSources");
        if (!Float.isFinite(ambient)
                || !Float.isFinite(ground)
                || !Float.isFinite(level)
                || !Float.isFinite(red)
                || !Float.isFinite(green)
                || !Float.isFinite(blue)) {
            throw new IllegalArgumentException("地图光照参数必须是有限浮点值");
        }
        this.ambient = ambient;
        this.ground = ground;
        this.level = level;
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.lightSources = List.copyOf(lightSources);
        this.neutral =
                this.lightSources.isEmpty()
                        && ambient == 1.0f
                        && ground == 0.0f
                        && level == 0.0f
                        && red == 1.0f
                        && green == 1.0f
                        && blue == 1.0f;
    }

    /**
     * 判断本光照模型是否为完全中性的无染色状态。
     *
     * @return 若无需任何照明调制返回 {@code true}
     */
    public boolean isNeutral() {
        return neutral;
    }

    /**
     * 返回全局环境光系数。
     *
     * @return 环境光系数
     */
    public float ambient() {
        return ambient;
    }

    /**
     * 返回地面光照偏移。
     *
     * @return 地面光照偏移
     */
    public float ground() {
        return ground;
    }

    /**
     * 返回高度光照增量。
     *
     * @return 每级高程光照增量
     */
    public float level() {
        return level;
    }

    /**
     * 返回红通道倍率。
     *
     * @return 红通道倍率
     */
    public float red() {
        return red;
    }

    /**
     * 返回绿通道倍率。
     *
     * @return 绿通道倍率
     */
    public float green() {
        return green;
    }

    /**
     * 返回蓝通道倍率。
     *
     * @return 蓝通道倍率
     */
    public float blue() {
        return blue;
    }

    /**
     * 返回不可变的点光源列表。
     *
     * @return 点光源列表，永不为 {@code null}
     */
    public List<LightSource> lightSources() {
        return lightSources;
    }

    /**
     * 计算指定世界坐标与高程处的完整逐格 RGB 染色倍率（全局 {@code [Lighting]} 叠加全部半径内 {@link LightSource}）。
     *
     * @param worldX 等距世界 X
     * @param worldY 等距世界 Y
     * @param elevation 单元格高度等级
     * @return 染色倍率，永不为 {@code null}
     */
    public RgbTint tintAt(float worldX, float worldY, int elevation) {
        if (neutral) {
            return RgbTint.NEUTRAL;
        }
        float base = clamp(ambient - ground + level * elevation);
        float r = clamp(red * base);
        float g = clamp(green * base);
        float b = clamp(blue * base);
        for (int i = 0; i < lightSources.size(); i++) {
            LightSource source = lightSources.get(i);
            float dx = worldX - source.worldX();
            float dy = worldY - source.worldY();
            float dist = (float) Math.hypot(dx, dy);
            if (dist < source.visibilityCells()) {
                float falloff = source.intensity() * (1.0f - dist / source.visibilityCells());
                r = clamp(r + falloff * source.redTint());
                g = clamp(g + falloff * source.greenTint());
                b = clamp(b + falloff * source.blueTint());
            }
        }
        return new RgbTint(r, g, b);
    }

    /**
     * 仅计算局部 {@link LightSource} 贡献的增量染色（起算基准为 {@code 1.0}），用于已通过 {@link
     * org.openra2.renderer.palette.AmbientPaletteLighting} 预加环境光的体素单位，避免重复叠加全局环境光。
     *
     * @param worldX 等距世界 X
     * @param worldY 等距世界 Y
     * @return 局部点光源染色倍率，永不为 {@code null}
     */
    public RgbTint lightPostDeltaAt(float worldX, float worldY) {
        if (lightSources.isEmpty()) {
            return RgbTint.NEUTRAL;
        }
        float r = 1.0f;
        float g = 1.0f;
        float b = 1.0f;
        for (int i = 0; i < lightSources.size(); i++) {
            LightSource source = lightSources.get(i);
            float dx = worldX - source.worldX();
            float dy = worldY - source.worldY();
            float dist = (float) Math.hypot(dx, dy);
            if (dist < source.visibilityCells()) {
                float falloff = source.intensity() * (1.0f - dist / source.visibilityCells());
                r = clamp(r + falloff * source.redTint());
                g = clamp(g + falloff * source.greenTint());
                b = clamp(b + falloff * source.blueTint());
            }
        }
        return new RgbTint(r, g, b);
    }

    /** 将光照结果钳位至 {@code [0.0, 2.0]}。 */
    private static float clamp(float value) {
        if (value < 0.0f) {
            return 0.0f;
        }
        if (value > 2.0f) {
            return 2.0f;
        }
        return value;
    }
}
