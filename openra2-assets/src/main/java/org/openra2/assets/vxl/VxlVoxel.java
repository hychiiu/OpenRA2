package org.openra2.assets.vxl;

/**
 * 单个体素的网格坐标、颜色索引与法线索引。
 *
 * @param x 局部 X 坐标，必须为非负
 * @param y 局部 Y 坐标，必须为非负
 * @param z 局部 Z 坐标，必须为非负
 * @param colorIndex 调色盘索引，位于 {@code [0, 255]}
 * @param normalIndex 法线索引，位于 {@code [0, 255]}
 */
public record VxlVoxel(int x, int y, int z, int colorIndex, int normalIndex) {

    /**
     * 校验体素字段。
     *
     * @throws IllegalArgumentException 若坐标为负或索引越界
     */
    public VxlVoxel {
        if (x < 0 || y < 0 || z < 0) {
            throw new IllegalArgumentException("体素坐标不能为负: (" + x + ", " + y + ", " + z + ")");
        }
        if (colorIndex < 0 || colorIndex > 255) {
            throw new IllegalArgumentException("颜色索引必须位于 [0, 255]: " + colorIndex);
        }
        if (normalIndex < 0 || normalIndex > 255) {
            throw new IllegalArgumentException("法线索引必须位于 [0, 255]: " + normalIndex);
        }
    }
}
