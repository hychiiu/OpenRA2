package org.openra2.assets.vxl;

import org.openra2.core.api.AssetId;
import org.openra2.core.math.Fixed16;

/**
 * 体素骨架动画（HVA）的只读 CPU 侧数据。
 *
 * <p>变换以定点平移表示；旋转将在实现阶段以确定性方式编码，不在本契约中引入浮点。本接口不负责解码文件。
 */
public interface VoxelAnimation {

    /**
     * 返回本动画的逻辑标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    AssetId id();

    /**
     * 返回节（骨骼）数量。
     *
     * @return 节数量，必须为正
     */
    int sectionCount();

    /**
     * 返回帧数量。
     *
     * @return 帧数量，必须为正
     */
    int frameCount();

    /**
     * 返回指定节在指定帧的局部平移 X。
     *
     * @param section 节下标，必须位于 {@code [0, sectionCount())}
     * @param frame 帧下标，必须位于 {@code [0, frameCount())}
     * @return 平移 X，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    Fixed16 translationX(int section, int frame);

    /**
     * 返回指定节在指定帧的局部平移 Y。
     *
     * @param section 节下标，必须位于 {@code [0, sectionCount())}
     * @param frame 帧下标，必须位于 {@code [0, frameCount())}
     * @return 平移 Y，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    Fixed16 translationY(int section, int frame);

    /**
     * 返回指定节在指定帧的局部平移 Z。
     *
     * @param section 节下标，必须位于 {@code [0, sectionCount())}
     * @param frame 帧下标，必须位于 {@code [0, frameCount())}
     * @return 平移 Z，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    Fixed16 translationZ(int section, int frame);

    /**
     * 返回指定节的名称。
     *
     * @param section 节下标，必须位于 {@code [0, sectionCount())}
     * @return 名称，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    String sectionName(int section);

    /**
     * 返回指定节在指定帧的 3×3 线性分量（旋转、缩放或剪切）。
     *
     * <p>分量以定点存储，对应文件中 3×4 矩阵左侧的 3×3，不引入浮点。
     *
     * @param section 节下标，必须位于 {@code [0, sectionCount())}
     * @param frame 帧下标，必须位于 {@code [0, frameCount())}
     * @param row 行，位于 {@code [0, 3)}
     * @param column 列，位于 {@code [0, 3)}
     * @return 分量，永不为 {@code null}
     * @throws IllegalArgumentException 若任一下标越界
     */
    Fixed16 rotation(int section, int frame, int row, int column);
}
