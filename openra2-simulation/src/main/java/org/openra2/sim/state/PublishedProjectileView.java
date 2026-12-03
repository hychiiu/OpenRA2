package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.math.Fixed16;

/** 一份发布后不再改变的弹道快照。 */
public final class PublishedProjectileView implements ProjectileView {

    private final int id;
    private final int ownerId;
    private final int weaponTypeId;
    private final Fixed16 x;
    private final Fixed16 y;
    private final int targetId;

    /**
     * 从可变弹道复制一份快照。
     *
     * @param projectile 弹道，不得为 {@code null}
     * @throws NullPointerException 若 {@code projectile} 为 {@code null}
     */
    public PublishedProjectileView(FlightProjectile projectile) {
        Objects.requireNonNull(projectile, "projectile");
        this.id = projectile.id();
        this.ownerId = projectile.ownerId();
        this.weaponTypeId = projectile.weaponTypeId();
        this.x = projectile.x();
        this.y = projectile.y();
        this.targetId = projectile.targetId();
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
    public int weaponTypeId() {
        return weaponTypeId;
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
    public int targetId() {
        return targetId;
    }
}
