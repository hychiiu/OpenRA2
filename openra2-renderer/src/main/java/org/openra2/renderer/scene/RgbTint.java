package org.openra2.renderer.scene;

/**
 * 逐精灵/逐地形图块的线性 RGB 染色倍率，用于地图全局 {@code [Lighting]}、局部点光源 {@code LightPost} 染色与战争迷雾半暗（0.5×）压暗。
 *
 * <p>默认中性倍率 {@link #NEUTRAL} 为 {@code (1.0, 1.0, 1.0)}，支持 {@code [0.0, 2.0]} 范围内的过曝增亮。
 *
 * @param red 红色通道倍率，位于 {@code [0.0, 2.0]}
 * @param green 绿色通道倍率，位于 {@code [0.0, 2.0]}
 * @param blue 蓝色通道倍率，位于 {@code [0.0, 2.0]}
 */
public record RgbTint(float red, float green, float blue) {

    /** 中性无染色倍率 {@code (1.0, 1.0, 1.0)}。 */
    public static final RgbTint NEUTRAL = new RgbTint(1.0f, 1.0f, 1.0f);

    /** 已探索但不在当前视野内的战争迷雾半暗倍率 {@code (0.5, 0.5, 0.5)}。 */
    public static final RgbTint FOG_DIM = new RgbTint(0.5f, 0.5f, 0.5f);

    /**
     * 校验三通道倍率为位于 {@code [0.0, 2.0]} 的有限浮点值。
     *
     * @throws IllegalArgumentException 若任一通道非有限或超出 {@code [0.0, 2.0]}
     */
    public RgbTint {
        validateChannel("red", red);
        validateChannel("green", green);
        validateChannel("blue", blue);
    }

    /**
     * 判断是否为中性无染色倍率。
     *
     * @return 若三通道均为 {@code 1.0f} 返回 {@code true}
     */
    public boolean isNeutral() {
        return red == 1.0f && green == 1.0f && blue == 1.0f;
    }

    /**
     * 将本染色倍率与另一倍率逐通道相乘并钳位至 {@code [0.0, 2.0]}。
     *
     * @param other 另一染色倍率，不得为 {@code null}
     * @return 相乘后的新染色倍率，永不为 {@code null}
     */
    public RgbTint multiply(RgbTint other) {
        if (other.isNeutral()) {
            return this;
        }
        if (isNeutral()) {
            return other;
        }
        return new RgbTint(
                clamp(red * other.red), clamp(green * other.green), clamp(blue * other.blue));
    }

    /**
     * 按标量系数等比缩放三通道并钳位至 {@code [0.0, 2.0]}。
     *
     * @param factor 缩放系数，必须为非负有限值
     * @return 缩放后的新染色倍率，永不为 {@code null}
     */
    public RgbTint multiplyScalar(float factor) {
        if (!Float.isFinite(factor) || factor < 0.0f) {
            throw new IllegalArgumentException("缩放系数必须为非负有限值: " + factor);
        }
        return new RgbTint(clamp(red * factor), clamp(green * factor), clamp(blue * factor));
    }

    /** 校验单通道倍率取值区间。 */
    private static void validateChannel(String name, float value) {
        if (!Float.isFinite(value) || value < 0.0f || value > 2.0f) {
            throw new IllegalArgumentException("RGB 染色通道 " + name + " 必须位于 [0.0, 2.0]: " + value);
        }
    }

    /** 将通道倍率钳位至 {@code [0.0, 2.0]}。 */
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
