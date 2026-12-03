package org.openra2.assets.shp;

import org.openra2.core.api.AssetId;

/**
 * SHP 精灵的只读 CPU 侧数据。
 *
 * <p>像素以调色盘索引表示，0 通常表示透明，具体约定由实现文档说明。本接口不负责解码文件。
 */
public interface ShpSprite {

    /**
     * 返回本精灵的逻辑标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    AssetId id();

    /**
     * 返回帧数量。
     *
     * @return 帧数量，必须为正
     */
    int frameCount();

    /**
     * 返回指定帧的宽度（像素）。
     *
     * @param frame 帧下标，必须位于 {@code [0, frameCount())}
     * @return 宽度，必须为正
     * @throws IllegalArgumentException 若帧下标越界
     */
    int width(int frame);

    /**
     * 返回指定帧的高度（像素）。
     *
     * @param frame 帧下标，必须位于 {@code [0, frameCount())}
     * @return 高度，必须为正
     * @throws IllegalArgumentException 若帧下标越界
     */
    int height(int frame);

    /**
     * 返回指定像素的调色盘索引。
     *
     * @param frame 帧下标，必须位于 {@code [0, frameCount())}
     * @param x 像素 X 坐标，必须位于 {@code [0, width(frame))}
     * @param y 像素 Y 坐标，必须位于 {@code [0, height(frame))}
     * @return 调色盘索引，位于 {@code [0, 255]}
     * @throws IllegalArgumentException 若帧或坐标越界
     */
    int colorIndex(int frame, int x, int y);

    /**
     * 判断指定帧是否完全透明（所有像素的调色盘索引都是 0）。
     *
     * @param frame 帧下标，必须位于 {@code [0, frameCount())}
     * @return 若整帧都是透明返回 {@code true}
     * @throws IllegalArgumentException 若帧下标越界
     */
    boolean isBlank(int frame);
}
