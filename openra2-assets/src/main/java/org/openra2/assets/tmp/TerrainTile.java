package org.openra2.assets.tmp;

import org.openra2.core.api.AssetId;

/**
 * 单个地形图块的只读 CPU 侧数据。
 *
 * <p>像素以调色盘索引表示。本接口不负责解码文件。
 */
public interface TerrainTile {

    /**
     * 返回本图块的逻辑标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    AssetId id();

    /**
     * 返回宽度（像素）。
     *
     * @return 宽度，必须为正
     */
    int width();

    /**
     * 返回高度（像素）。
     *
     * @return 高度，必须为正
     */
    int height();

    /**
     * 返回指定像素的调色盘索引。
     *
     * @param x 像素 X 坐标，必须位于 {@code [0, width())}
     * @param y 像素 Y 坐标，必须位于 {@code [0, height())}
     * @return 调色盘索引，位于 {@code [0, 255]}
     * @throws IllegalArgumentException 若坐标越界
     */
    int colorIndex(int x, int y);
}
