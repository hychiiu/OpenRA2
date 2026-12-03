package org.openra2.assets.pal;

import org.openra2.core.api.AssetId;

/**
 * 256 色调色盘的只读 CPU 侧数据。
 *
 * <p>颜色以 8 位 RGB 表示。本接口不负责解码文件，也不处理阵营色替换；阵营色属于渲染阶段。
 */
public interface Palette {

    /** 调色盘条目数量，固定为 256。 */
    int SIZE = 256;

    /**
     * 返回本调色盘的逻辑标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    AssetId id();

    /**
     * 返回指定条目的红色分量。
     *
     * @param index 条目下标，必须位于 {@code [0, 256)}
     * @return 红色分量，位于 {@code [0, 255]}
     * @throws IllegalArgumentException 若下标越界
     */
    int red(int index);

    /**
     * 返回指定条目的绿色分量。
     *
     * @param index 条目下标，必须位于 {@code [0, 256)}
     * @return 绿色分量，位于 {@code [0, 255]}
     * @throws IllegalArgumentException 若下标越界
     */
    int green(int index);

    /**
     * 返回指定条目的蓝色分量。
     *
     * @param index 条目下标，必须位于 {@code [0, 256)}
     * @return 蓝色分量，位于 {@code [0, 255]}
     * @throws IllegalArgumentException 若下标越界
     */
    int blue(int index);
}
