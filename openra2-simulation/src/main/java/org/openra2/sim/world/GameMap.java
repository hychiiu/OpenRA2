package org.openra2.sim.world;

import org.openra2.core.api.AssetId;

/**
 * 模拟侧地图契约。
 *
 * <p>实现持有可变的地形与边界信息，只能由模拟线程写入。对外快照必须通过 {@link org.openra2.core.api.MapView} 发布。
 */
public interface GameMap {

    /**
     * 返回地图资源的逻辑标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    AssetId id();

    /**
     * 返回宽度（单元格数）。
     *
     * @return 宽度，必须为正
     */
    int width();

    /**
     * 返回高度（单元格数）。
     *
     * @return 高度，必须为正
     */
    int height();

    /**
     * 判断坐标是否位于地图之内。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 若在界内返回 {@code true}
     */
    boolean inBounds(int cellX, int cellY);

    /**
     * 返回指定单元格的地形类型标识。
     *
     * @param cellX 单元格 X 坐标
     * @param cellY 单元格 Y 坐标
     * @return 地形类型标识
     * @throws IllegalArgumentException 若坐标越界
     */
    int terrainId(int cellX, int cellY);
}
