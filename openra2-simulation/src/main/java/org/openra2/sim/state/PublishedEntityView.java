package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.api.EntityView;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;

/** 一份发布后不再改变的实体快照。 */
public final class PublishedEntityView implements EntityView {

    private final int id;
    private final int ownerId;
    private final int typeId;
    private final Fixed16 x;
    private final Fixed16 y;
    private final Angle heading;
    private final int health;
    private final int maxHealth;
    private final boolean alive;
    private final int occupiedCellX;
    private final int occupiedCellY;
    private final int footprintWidth;
    private final int footprintHeight;
    private final boolean moving;

    /**
     * 从可变单位复制一份快照。
     *
     * @param unit 单位，不得为 {@code null}
     * @throws NullPointerException 若 {@code unit} 为 {@code null}
     */
    public PublishedEntityView(MobileUnit unit) {
        Objects.requireNonNull(unit, "unit");
        this.id = unit.id();
        this.ownerId = unit.ownerId();
        this.typeId = unit.typeId();
        this.x = unit.x();
        this.y = unit.y();
        this.heading = unit.heading();
        this.health = unit.health();
        this.maxHealth = unit.maxHealth();
        this.alive = unit.isAlive();
        this.occupiedCellX = unit.occupiedX();
        this.occupiedCellY = unit.occupiedY();
        this.footprintWidth = unit.footprintWidth();
        this.footprintHeight = unit.footprintHeight();
        this.moving =
                unit.isAlive()
                        && unit.hasDestination()
                        && (unit.hasReservedCell()
                                || unit.occupiedX() != unit.destX()
                                || unit.occupiedY() != unit.destY());
    }

    @Override
    public int id() {
        return id;
    }

    @Override
    public int ownerId() {
        return ownerId;
    }

    @Override
    public int typeId() {
        return typeId;
    }

    @Override
    public Fixed16 x() {
        return x;
    }

    @Override
    public Fixed16 y() {
        return y;
    }

    @Override
    public Angle heading() {
        return heading;
    }

    @Override
    public int health() {
        return health;
    }

    @Override
    public int maxHealth() {
        return maxHealth;
    }

    @Override
    public boolean isAlive() {
        return alive;
    }

    @Override
    public int occupiedCellX() {
        return occupiedCellX;
    }

    @Override
    public int occupiedCellY() {
        return occupiedCellY;
    }

    @Override
    public int footprintWidth() {
        return footprintWidth;
    }

    @Override
    public int footprintHeight() {
        return footprintHeight;
    }

    @Override
    public boolean isMoving() {
        return moving;
    }
}
