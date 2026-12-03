package org.openra2.assets.vxl;

import org.openra2.core.api.AssetId;

/**
 * 体素模型的只读 CPU 侧数据。
 *
 * <p>本接口描述体素数与单个体素的局部坐标和颜色索引。配套骨架动画由 {@link VoxelAnimation} 描述。本接口不负责解码文件。
 */
public interface VoxelModel {

    /**
     * 返回本模型的逻辑标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    AssetId id();

    /**
     * 返回体素数量。
     *
     * @return 体素数量，恒为非负
     */
    int voxelCount();

    /**
     * 返回指定体素的局部 X 坐标。
     *
     * @param index 体素下标，必须位于 {@code [0, voxelCount())}
     * @return 局部 X 坐标
     * @throws IllegalArgumentException 若下标越界
     */
    int localX(int index);

    /**
     * 返回指定体素的局部 Y 坐标。
     *
     * @param index 体素下标，必须位于 {@code [0, voxelCount())}
     * @return 局部 Y 坐标
     * @throws IllegalArgumentException 若下标越界
     */
    int localY(int index);

    /**
     * 返回指定体素的局部 Z 坐标。
     *
     * @param index 体素下标，必须位于 {@code [0, voxelCount())}
     * @return 局部 Z 坐标
     * @throws IllegalArgumentException 若下标越界
     */
    int localZ(int index);

    /**
     * 返回指定体素的颜色索引。
     *
     * @param index 体素下标，必须位于 {@code [0, voxelCount())}
     * @return 颜色索引，位于 {@code [0, 255]}
     * @throws IllegalArgumentException 若下标越界
     */
    int colorIndex(int index);
}
