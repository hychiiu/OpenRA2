package org.openra2.renderer.api;

/**
 * 精灵与特效实例的像素混合模式。
 *
 * <p>各模式持有的显式 {@link #shaderId()} 直接对应着色器片段中的混合分支编号。
 */
public enum BlendMode {

    /** 不透明调色盘像素覆盖，开启深度写入（索引 0 透明丢弃）。 */
    OPAQUE(0),

    /** 阴影半暗混合：目标颜色通道减半（不写入深度缓冲）。 */
    SHADOW(1),

    /** 加法混合：适用于激光、光棱、磁暴等自发光特效（不写入深度缓冲）。 */
    ADDITIVE(2),

    /** 标准半透明 Alpha 混合：按不透明度插值覆盖（不写入深度缓冲）。 */
    ALPHA(3),

    /** 明暗调制混合：按索引中心 128 对目标表面执行乘法/过曝照明（不写入深度缓冲）。 */
    ALPHA_IMAGE(4);

    private final int shaderId;

    /**
     * 构造混合模式常量。
     *
     * @param shaderId 着色器分支编号
     */
    BlendMode(int shaderId) {
        this.shaderId = shaderId;
    }

    /**
     * 返回写入实例化顶点缓冲并供片段着色器分支的稳定编号。
     *
     * @return 着色器分支编号 {@code 0..4}
     */
    public int shaderId() {
        return shaderId;
    }

    /**
     * 判断使用本混合模式的绘制项是否应当写入深度缓冲。
     *
     * @return 仅 {@link #OPAQUE} 返回 {@code true}
     */
    public boolean writesDepth() {
        return this == OPAQUE;
    }
}
