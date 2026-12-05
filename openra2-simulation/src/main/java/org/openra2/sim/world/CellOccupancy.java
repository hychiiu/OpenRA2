package org.openra2.sim.world;

import java.util.Arrays;

/**
 * 以规则网格保存的单元格占用表。
 *
 * <p>每个单元格至多记录一个占用者。同一实体可以同时占用多个单元格，以便在跨格移动时先预定下一格，到达后再释放上一格。
 */
public final class CellOccupancy implements Occupancy {

    private final int width;
    private final int height;
    private final int[] occupantIds;
    private long revision;

    /**
     * 构造一张全空的占用表。
     *
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @throws IllegalArgumentException 若尺寸不是正数
     */
    public CellOccupancy(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图尺寸必须为正: " + width + "x" + height);
        }
        this.width = width;
        this.height = height;
        this.occupantIds = new int[width * height];
        Arrays.fill(this.occupantIds, NO_ENTITY);
        this.revision = 0L;
    }

    /**
     * 返回宽度。
     *
     * @return 宽度，恒为正
     */
    public int width() {
        return width;
    }

    /**
     * 返回高度。
     *
     * @return 高度，恒为正
     */
    public int height() {
        return height;
    }

    /**
     * 返回单元格总数。
     *
     * @return 总格数，等于 {@code width * height}
     */
    public int cellCount() {
        return occupantIds.length;
    }

    /**
     * 返回占用表修订版本号。每次成功占用或释放都会单调递增，供快照复用判断。
     *
     * @return 修订版本号，恒为非负
     */
    public long revision() {
        return revision;
    }

    /**
     * 按行优先下标直接读取占用者标识，供内部校验和遍历避免分配副本数组。
     *
     * @param linearIndex 行优先下标，必须位于 {@code [0, cellCount())}
     * @return 占用者标识，空闲时为 {@link #NO_ENTITY}
     * @throws IllegalArgumentException 若下标越界
     */
    public int occupantIdAtIndex(int linearIndex) {
        if (linearIndex < 0 || linearIndex >= occupantIds.length) {
            throw new IllegalArgumentException("占用下标越界: " + linearIndex);
        }
        return occupantIds[linearIndex];
    }

    @Override
    public boolean isOccupied(int cellX, int cellY) {
        return occupantIds[index(cellX, cellY)] != NO_ENTITY;
    }

    @Override
    public int occupantId(int cellX, int cellY) {
        return occupantIds[index(cellX, cellY)];
    }

    @Override
    public void occupy(int cellX, int cellY, int entityId) {
        if (entityId < 0) {
            throw new IllegalArgumentException("实体标识必须非负: " + entityId);
        }
        int index = index(cellX, cellY);
        int current = occupantIds[index];
        if (current != NO_ENTITY) {
            throw new IllegalArgumentException(
                    "单元格 " + cellX + "," + cellY + " 已被实体 " + current + " 占用");
        }
        occupantIds[index] = entityId;
        revision++;
    }

    @Override
    public void release(int cellX, int cellY, int entityId) {
        if (entityId < 0) {
            throw new IllegalArgumentException("实体标识必须非负: " + entityId);
        }
        int index = index(cellX, cellY);
        int current = occupantIds[index];
        if (current != entityId) {
            throw new IllegalArgumentException(
                    "单元格 " + cellX + "," + cellY + " 并非由实体 " + entityId + " 占用，当前为 " + current);
        }
        occupantIds[index] = NO_ENTITY;
        revision++;
    }

    /**
     * 复制占用数组，供快照使用。
     *
     * @return 行优先副本，未占用的格为 {@link #NO_ENTITY}，永不为 {@code null}
     */
    public int[] copyOccupantIds() {
        return Arrays.copyOf(occupantIds, occupantIds.length);
    }

    /**
     * 把坐标转换为行优先下标。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 下标
     */
    private int index(int cellX, int cellY) {
        if (cellX < 0 || cellX >= width || cellY < 0 || cellY >= height) {
            throw new IllegalArgumentException("单元格越界: " + cellX + "," + cellY);
        }
        return cellY * width + cellX;
    }
}
