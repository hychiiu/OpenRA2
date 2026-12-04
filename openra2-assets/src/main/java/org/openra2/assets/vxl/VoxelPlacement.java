package org.openra2.assets.vxl;

import java.util.Objects;
import java.util.Optional;
import org.openra2.core.math.Fixed16;

/**
 * 把 VXL 部件网格坐标与可选的 HVA 帧变换合成为世界坐标。
 *
 * <p>先用部件尾部的 3×4 变换把网格坐标映射到部件局部空间，再（若提供了动画）用对应帧的 HVA 矩阵变换该点。根据 TS/RA2 加载成对资源的公开约定，HVA
 * 的平移分量会乘以模型第一个部件的尺度，线性部分保持不变。
 */
public final class VoxelPlacement {

    /** 禁止实例化。 */
    private VoxelPlacement() {}

    /**
     * 一个体素在世界空间中的定点坐标。
     *
     * @param x X
     * @param y Y
     * @param z Z
     */
    public record Point(Fixed16 x, Fixed16 y, Fixed16 z) {

        /**
         * 校验三个分量均存在。
         *
         * @throws NullPointerException 若任一量为 {@code null}
         */
        public Point {
            Objects.requireNonNull(x, "x");
            Objects.requireNonNull(y, "y");
            Objects.requireNonNull(z, "z");
        }
    }

    /**
     * 计算指定体素在给定帧下的世界坐标。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 可选的配套动画，不得为 {@code null}；若为空则只应用部件尾部变换
     * @param frame 动画帧，当存在动画时必须位于其帧范围内；无动画时忽略
     * @param sectionIndex 部件下标，必须位于模型范围内；若存在动画，也必须位于动画节范围内
     * @param localX 部件网格 X
     * @param localY 部件网格 Y
     * @param localZ 部件网格 Z
     * @return 世界坐标，永不为 {@code null}
     * @throws NullPointerException 若 {@code model} 或 {@code animation} 为 {@code null}
     * @throws IllegalArgumentException 若下标或网格坐标越界，或动画节数不足以覆盖该部件
     * @throws ArithmeticException 若定点运算溢出
     */
    public static Point worldPoint(
            VxlFile model,
            Optional<HvaFile> animation,
            int frame,
            int sectionIndex,
            int localX,
            int localY,
            int localZ) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(animation, "animation");
        VxlSection section = model.section(sectionIndex);
        Fixed16[] local = section.toLocalSpace(localX, localY, localZ);
        if (animation.isEmpty()) {
            return new Point(local[0], local[1], local[2]);
        }
        HvaFile hva = animation.get();
        if (sectionIndex >= hva.sectionCount()) {
            throw new IllegalArgumentException(
                    "HVA 只有 " + hva.sectionCount() + " 个节，无法放置模型的第 " + sectionIndex + " 个部件");
        }
        HvaTransform transform = hva.transform(sectionIndex, frame);
        Fixed16 scale = model.section(0).scale();
        // 线性部分直接作用于局部坐标；平移乘以模型尺度，使动画位移与体素网格对齐。
        Fixed16 x =
                transform
                        .linear(0, 0)
                        .multiply(local[0])
                        .add(transform.linear(0, 1).multiply(local[1]))
                        .add(transform.linear(0, 2).multiply(local[2]))
                        .add(transform.translation(0).multiply(scale));
        Fixed16 y =
                transform
                        .linear(1, 0)
                        .multiply(local[0])
                        .add(transform.linear(1, 1).multiply(local[1]))
                        .add(transform.linear(1, 2).multiply(local[2]))
                        .add(transform.translation(1).multiply(scale));
        Fixed16 z =
                transform
                        .linear(2, 0)
                        .multiply(local[0])
                        .add(transform.linear(2, 1).multiply(local[1]))
                        .add(transform.linear(2, 2).multiply(local[2]))
                        .add(transform.translation(2).multiply(scale));
        return new Point(x, y, z);
    }

    /**
     * 计算指定体素在给定帧下的世界坐标，HVA 节下标可与 VXL 部件下标不同。
     *
     * <p>官方民用载具里偶发 VXL 比配套 HVA 多一个部件（例如 {@code JEEP} 的 {@code GUN01}+{@code BODY}，HVA 只有名为 {@code
     * BODY} 的一节）。此时应按名字选用 HVA 节；没有对应节时只使用部件尾部变换，而不是放弃整辆车。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 可选的配套动画，不得为 {@code null}；若为空或 {@code hvaSectionIndex} 为负则只应用部件尾部变换
     * @param frame 动画帧
     * @param sectionIndex VXL 部件下标
     * @param hvaSectionIndex HVA 节下标；负数表示不应用动画
     * @param localX 部件网格 X
     * @param localY 部件网格 Y
     * @param localZ 部件网格 Z
     * @return 世界坐标，永不为 {@code null}
     */
    public static Point worldPoint(
            VxlFile model,
            Optional<HvaFile> animation,
            int frame,
            int sectionIndex,
            int hvaSectionIndex,
            int localX,
            int localY,
            int localZ) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(animation, "animation");
        VxlSection section = model.section(sectionIndex);
        Fixed16[] local = section.toLocalSpace(localX, localY, localZ);
        if (animation.isEmpty() || hvaSectionIndex < 0) {
            return new Point(local[0], local[1], local[2]);
        }
        HvaFile hva = animation.get();
        HvaTransform transform = hva.transform(hvaSectionIndex, frame);
        Fixed16 scale = model.section(0).scale();
        Fixed16 x =
                transform
                        .linear(0, 0)
                        .multiply(local[0])
                        .add(transform.linear(0, 1).multiply(local[1]))
                        .add(transform.linear(0, 2).multiply(local[2]))
                        .add(transform.translation(0).multiply(scale));
        Fixed16 y =
                transform
                        .linear(1, 0)
                        .multiply(local[0])
                        .add(transform.linear(1, 1).multiply(local[1]))
                        .add(transform.linear(1, 2).multiply(local[2]))
                        .add(transform.translation(1).multiply(scale));
        Fixed16 z =
                transform
                        .linear(2, 0)
                        .multiply(local[0])
                        .add(transform.linear(2, 1).multiply(local[1]))
                        .add(transform.linear(2, 2).multiply(local[2]))
                        .add(transform.translation(2).multiply(scale));
        return new Point(x, y, z);
    }
}
