package org.openra2.assets.vxl;

import java.util.Objects;
import org.openra2.core.math.Fixed16;

/**
 * HVA 或 VXL 尾部使用的 3×4 变换矩阵，以定点存储。
 *
 * <p>矩阵按行优先排列 12 个分量：每行前三个元素构成旋转、缩放或剪切，第四个元素是平移。这与文件中 12 个小端浮点的布局一致。
 */
public final class HvaTransform {

    /** 一个 3×4 矩阵包含的分量数。 */
    public static final int COMPONENT_COUNT = 12;

    private final Fixed16[] components;

    /**
     * 返回单位变换：左上 3×3 为单位阵，平移为零。
     *
     * @return 单位变换，永不为 {@code null}
     */
    public static HvaTransform identity() {
        Fixed16[] components = new Fixed16[COMPONENT_COUNT];
        for (int i = 0; i < COMPONENT_COUNT; i++) {
            components[i] = Fixed16.ZERO;
        }
        components[0] = Fixed16.ONE;
        components[5] = Fixed16.ONE;
        components[10] = Fixed16.ONE;
        return new HvaTransform(components);
    }

    /**
     * 返回只有平移的变换，左侧 3×3 为单位阵。
     *
     * @param x 平移 X，不得为 {@code null}
     * @param y 平移 Y，不得为 {@code null}
     * @param z 平移 Z，不得为 {@code null}
     * @return 变换，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static HvaTransform translation(Fixed16 x, Fixed16 y, Fixed16 z) {
        HvaTransform transform = identity();
        transform.components[3] = Objects.requireNonNull(x, "x");
        transform.components[7] = Objects.requireNonNull(y, "y");
        transform.components[11] = Objects.requireNonNull(z, "z");
        return transform;
    }

    /**
     * 用 12 个定点分量构造变换，按行优先复制入参。
     *
     * @param components 12 个分量，不得为 {@code null}
     * @return 变换，永不为 {@code null}
     * @throws NullPointerException 若数组或其中某一项为 {@code null}
     * @throws IllegalArgumentException 若长度不是 12
     */
    public static HvaTransform of(Fixed16... components) {
        Objects.requireNonNull(components, "components");
        if (components.length != COMPONENT_COUNT) {
            throw new IllegalArgumentException("3×4 变换必须恰好有 12 个分量，实际为 " + components.length);
        }
        Fixed16[] copy = new Fixed16[COMPONENT_COUNT];
        for (int i = 0; i < COMPONENT_COUNT; i++) {
            copy[i] = Objects.requireNonNull(components[i], "components[" + i + "]");
        }
        return new HvaTransform(copy);
    }

    private HvaTransform(Fixed16[] components) {
        this.components = components;
    }

    /**
     * 返回指定行、列的分量。
     *
     * @param row 行，位于 {@code [0, 3)}
     * @param column 列，位于 {@code [0, 4)}
     * @return 分量，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    public Fixed16 component(int row, int column) {
        if (row < 0 || row >= 3 || column < 0 || column >= 4) {
            throw new IllegalArgumentException("变换分量下标越界: (" + row + ", " + column + ")");
        }
        return components[row * 4 + column];
    }

    /**
     * 返回指定行的平移分量，即该行的第 4 列。
     *
     * @param axis 0 表示 X，1 表示 Y，2 表示 Z
     * @return 平移，永不为 {@code null}
     * @throws IllegalArgumentException 若 {@code axis} 越界
     */
    public Fixed16 translation(int axis) {
        if (axis < 0 || axis >= 3) {
            throw new IllegalArgumentException("平移轴越界: " + axis);
        }
        return components[axis * 4 + 3];
    }

    /**
     * 返回指定行、列的 3×3 线性部分。
     *
     * @param row 行，位于 {@code [0, 3)}
     * @param column 列，位于 {@code [0, 3)}
     * @return 分量，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    public Fixed16 linear(int row, int column) {
        if (row < 0 || row >= 3 || column < 0 || column >= 3) {
            throw new IllegalArgumentException("线性分量下标越界: (" + row + ", " + column + ")");
        }
        return components[row * 4 + column];
    }

    /**
     * 用本变换作用于一个点，即 {@code linear * p + translation}。
     *
     * @param x X，不得为 {@code null}
     * @param y Y，不得为 {@code null}
     * @param z Z，不得为 {@code null}
     * @return 长度为 3 的结果坐标，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws ArithmeticException 若定点运算溢出
     */
    public Fixed16[] apply(Fixed16 x, Fixed16 y, Fixed16 z) {
        Objects.requireNonNull(x, "x");
        Objects.requireNonNull(y, "y");
        Objects.requireNonNull(z, "z");
        Fixed16[] out = new Fixed16[3];
        for (int row = 0; row < 3; row++) {
            out[row] =
                    linear(row, 0)
                            .multiply(x)
                            .add(linear(row, 1).multiply(y))
                            .add(linear(row, 2).multiply(z))
                            .add(translation(row));
        }
        return out;
    }

    /**
     * 返回 12 个分量的副本，按行优先排列。
     *
     * @return 分量数组，永不为 {@code null}
     */
    public Fixed16[] toArray() {
        return components.clone();
    }
}
