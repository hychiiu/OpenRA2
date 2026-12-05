package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.api.MapView;
import org.openra2.sim.world.CellOccupancy;
import org.openra2.sim.world.GridGameMap;

/**
 * 一份发布后不再改变的地图快照，包含当时的地形与占格。
 *
 * <p>{@link GridGameMap} 构造后地形不可变，因此直接共享其只读引用而不再逐帧复制整张地形数组；占格表仍按当前帧状态复制。
 */
public final class PublishedMapView implements MapView {

    private final GridGameMap map;
    private final int width;
    private final int height;
    private final int[] occupantIds;

    /**
     * 从不可变地形地图与可变占用表构造一份快照。
     *
     * @param map 地图，不得为 {@code null}
     * @param occupancy 占用表，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public PublishedMapView(GridGameMap map, CellOccupancy occupancy) {
        this.map = Objects.requireNonNull(map, "map");
        Objects.requireNonNull(occupancy, "occupancy");
        this.width = map.width();
        this.height = map.height();
        this.occupantIds = occupancy.copyOccupantIds();
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public boolean inBounds(int cellX, int cellY) {
        return cellX >= 0 && cellX < width && cellY >= 0 && cellY < height;
    }

    @Override
    public int terrainId(int cellX, int cellY) {
        return map.terrainId(cellX, cellY);
    }

    @Override
    public boolean isOccupied(int cellX, int cellY) {
        return occupantIds[index(cellX, cellY)] != NO_ENTITY;
    }

    @Override
    public int occupantId(int cellX, int cellY) {
        return occupantIds[index(cellX, cellY)];
    }

    /**
     * 把坐标转换为行优先下标。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 下标
     */
    private int index(int cellX, int cellY) {
        if (!inBounds(cellX, cellY)) {
            throw new IllegalArgumentException("单元格越界: " + cellX + "," + cellY);
        }
        return cellY * width + cellX;
    }
}
