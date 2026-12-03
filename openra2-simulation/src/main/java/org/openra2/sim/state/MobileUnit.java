package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.api.Command;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;

/**
 * 模拟线程上的可变单位状态。
 *
 * <p>位置使用定点，朝向使用确定性角度。移动订单与占格由同一对象跟踪，避免指令阶段与移动阶段各持一份不一致的状态。
 */
public final class MobileUnit {

    private final int id;
    private final int ownerId;
    private final int typeId;
    private final int maxHealth;
    private Fixed16 x;
    private Fixed16 y;
    private Angle heading;
    private int health;
    private boolean alive;
    private int occupiedX;
    private int occupiedY;
    private int reservedX;
    private int reservedY;
    private int destX;
    private int destY;

    /**
     * 在指定单元格生成一个满血存活的单位。
     *
     * @param id 实体标识，必须非负
     * @param ownerId 所属玩家，必须非负
     * @param typeId 单位类型标识
     * @param maxHealth 生命值上限，必须为正
     * @param cellX 起始单元格 X
     * @param cellY 起始单元格 Y
     * @throws IllegalArgumentException 若标识为负或生命值上限不是正数
     */
    public MobileUnit(int id, int ownerId, int typeId, int maxHealth, int cellX, int cellY) {
        if (id < 0) {
            throw new IllegalArgumentException("实体标识必须非负: " + id);
        }
        if (ownerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + ownerId);
        }
        if (maxHealth <= 0) {
            throw new IllegalArgumentException("生命值上限必须为正: " + maxHealth);
        }
        this.id = id;
        this.ownerId = ownerId;
        this.typeId = typeId;
        this.maxHealth = maxHealth;
        this.x = Fixed16.fromInt(cellX);
        this.y = Fixed16.fromInt(cellY);
        this.heading = Angle.ZERO;
        this.health = maxHealth;
        this.alive = true;
        this.occupiedX = cellX;
        this.occupiedY = cellY;
        this.reservedX = Command.NO_CELL;
        this.reservedY = Command.NO_CELL;
        this.destX = Command.NO_CELL;
        this.destY = Command.NO_CELL;
    }

    /**
     * 返回实体标识。
     *
     * @return 实体标识
     */
    public int id() {
        return id;
    }

    /**
     * 返回所属玩家。
     *
     * @return 玩家标识
     */
    public int ownerId() {
        return ownerId;
    }

    /**
     * 返回单位类型。
     *
     * @return 类型标识
     */
    public int typeId() {
        return typeId;
    }

    /**
     * 返回生命值上限。
     *
     * @return 生命值上限
     */
    public int maxHealth() {
        return maxHealth;
    }

    /**
     * 返回世界 X 坐标。
     *
     * @return X 坐标，永不为 {@code null}
     */
    public Fixed16 x() {
        return x;
    }

    /**
     * 返回世界 Y 坐标。
     *
     * @return Y 坐标，永不为 {@code null}
     */
    public Fixed16 y() {
        return y;
    }

    /**
     * 返回朝向。
     *
     * @return 朝向，永不为 {@code null}
     */
    public Angle heading() {
        return heading;
    }

    /**
     * 返回当前生命值。
     *
     * @return 生命值
     */
    public int health() {
        return health;
    }

    /**
     * 判断是否存活。
     *
     * @return 若存活返回 {@code true}
     */
    public boolean isAlive() {
        return alive;
    }

    /**
     * 返回当前占用的单元格 X。
     *
     * @return 单元格 X
     */
    public int occupiedX() {
        return occupiedX;
    }

    /**
     * 返回当前占用的单元格 Y。
     *
     * @return 单元格 Y
     */
    public int occupiedY() {
        return occupiedY;
    }

    /**
     * 判断是否已经预定了下一格。
     *
     * @return 若已预定返回 {@code true}
     */
    public boolean hasReservedCell() {
        return reservedX != Command.NO_CELL;
    }

    /**
     * 返回预定单元格 X。
     *
     * @return 单元格 X，未预定时为 {@link Command#NO_CELL}
     */
    public int reservedX() {
        return reservedX;
    }

    /**
     * 返回预定单元格 Y。
     *
     * @return 单元格 Y，未预定时为 {@link Command#NO_CELL}
     */
    public int reservedY() {
        return reservedY;
    }

    /**
     * 判断是否持有移动目标。
     *
     * @return 若正在执行移动返回 {@code true}
     */
    public boolean hasDestination() {
        return destX != Command.NO_CELL;
    }

    /**
     * 返回目标单元格 X。
     *
     * @return 单元格 X，无目标时为 {@link Command#NO_CELL}
     */
    public int destX() {
        return destX;
    }

    /**
     * 返回目标单元格 Y。
     *
     * @return 单元格 Y，无目标时为 {@link Command#NO_CELL}
     */
    public int destY() {
        return destY;
    }

    /**
     * 设置移动目标单元格。
     *
     * @param cellX 目标 X
     * @param cellY 目标 Y
     */
    public void setDestination(int cellX, int cellY) {
        this.destX = cellX;
        this.destY = cellY;
    }

    /** 清除移动目标。 */
    public void clearDestination() {
        this.destX = Command.NO_CELL;
        this.destY = Command.NO_CELL;
    }

    /**
     * 记录已预定的下一格。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     */
    public void setReserved(int cellX, int cellY) {
        this.reservedX = cellX;
        this.reservedY = cellY;
    }

    /** 清除预定格。 */
    public void clearReserved() {
        this.reservedX = Command.NO_CELL;
        this.reservedY = Command.NO_CELL;
    }

    /** 到达预定格后，把占用格更新为预定格。 */
    public void acceptReservedAsOccupied() {
        this.occupiedX = reservedX;
        this.occupiedY = reservedY;
        clearReserved();
    }

    /**
     * 更新位置。
     *
     * @param x 新的 X，不得为 {@code null}
     * @param y 新的 Y，不得为 {@code null}
     * @throws NullPointerException 若任一坐标为 {@code null}
     */
    public void setPosition(Fixed16 x, Fixed16 y) {
        this.x = Objects.requireNonNull(x, "x");
        this.y = Objects.requireNonNull(y, "y");
    }

    /**
     * 更新朝向。
     *
     * @param heading 新的朝向，不得为 {@code null}
     * @throws NullPointerException 若 {@code heading} 为 {@code null}
     */
    public void setHeading(Angle heading) {
        this.heading = Objects.requireNonNull(heading, "heading");
    }
}
