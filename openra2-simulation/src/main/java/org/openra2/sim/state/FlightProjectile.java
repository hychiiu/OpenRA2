package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.math.Fixed16;

/**
 * 模拟线程上的可变弹道状态。
 *
 * <p>弹道在攻击阶段生成，在弹道阶段向目标当前位置靠近，命中后由世界状态结算伤害并移除。
 */
public final class FlightProjectile {

    private final int id;
    private final int ownerId;
    private final int weaponTypeId;
    private final int targetId;
    private Fixed16 x;
    private Fixed16 y;

    /**
     * 在发射者位置生成一枚追踪指定实体的弹道。
     *
     * @param id 弹道标识，必须非负
     * @param ownerId 发射者所属玩家，必须非负
     * @param weaponTypeId 武器类型标识
     * @param targetId 目标实体标识，必须非负
     * @param x 起始 X，不得为 {@code null}
     * @param y 起始 Y，不得为 {@code null}
     * @throws NullPointerException 若坐标为 {@code null}
     * @throws IllegalArgumentException 若标识为负
     */
    public FlightProjectile(
            int id, int ownerId, int weaponTypeId, int targetId, Fixed16 x, Fixed16 y) {
        if (id < 0) {
            throw new IllegalArgumentException("弹道标识必须非负: " + id);
        }
        if (ownerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + ownerId);
        }
        if (targetId < 0) {
            throw new IllegalArgumentException("目标标识必须非负: " + targetId);
        }
        this.id = id;
        this.ownerId = ownerId;
        this.weaponTypeId = weaponTypeId;
        this.targetId = targetId;
        this.x = Objects.requireNonNull(x, "x");
        this.y = Objects.requireNonNull(y, "y");
    }

    /**
     * 返回弹道标识。
     *
     * @return 标识
     */
    public int id() {
        return id;
    }

    /**
     * 返回发射者所属玩家。
     *
     * @return 玩家标识
     */
    public int ownerId() {
        return ownerId;
    }

    /**
     * 返回武器类型。
     *
     * @return 类型标识
     */
    public int weaponTypeId() {
        return weaponTypeId;
    }

    /**
     * 返回目标实体标识。
     *
     * @return 目标标识
     */
    public int targetId() {
        return targetId;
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
}
