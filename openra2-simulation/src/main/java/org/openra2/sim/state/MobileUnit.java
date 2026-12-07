package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.api.Command;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;
import org.openra2.sim.pathfinding.CellRef;
import org.openra2.sim.pathfinding.Path;

/**
 * 模拟线程上的可变单位状态。
 *
 * <p>位置使用定点，朝向使用确定性角度。移动订单与占格由同一对象跟踪，避免指令阶段与移动阶段各持一份不一致的状态。已规划路径作为派生缓存保存在单位上，仅在移动过程中减少重复寻路，不写入存档或校验和。
 */
public final class MobileUnit {

    private final int id;
    private final int ownerId;
    private final int typeId;
    private final int maxHealth;
    private final int footprintWidth;
    private final int footprintHeight;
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
    private int attackTargetId;
    private boolean attackMove;
    private int weaponCooldown;
    private int oreLoad;
    private Path cachedPath;
    private int cachedPathIndex;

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
        this(id, ownerId, typeId, maxHealth, cellX, cellY, 1, 1);
    }

    /**
     * 在指定单元格生成一个满血存活的单位，并记录占地。
     *
     * @param id 实体标识，必须非负
     * @param ownerId 所属玩家，必须非负
     * @param typeId 单位类型标识
     * @param maxHealth 生命值上限，必须为正
     * @param cellX 起始单元格 X，亦即占地西北角 X
     * @param cellY 起始单元格 Y，亦即占地西北角 Y
     * @param footprintWidth 占地宽度，必须为正
     * @param footprintHeight 占地高度，必须为正
     * @throws IllegalArgumentException 若标识为负、生命值上限或占地不是正数
     */
    public MobileUnit(
            int id,
            int ownerId,
            int typeId,
            int maxHealth,
            int cellX,
            int cellY,
            int footprintWidth,
            int footprintHeight) {
        if (id < 0) {
            throw new IllegalArgumentException("实体标识必须非负: " + id);
        }
        if (ownerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + ownerId);
        }
        if (maxHealth <= 0) {
            throw new IllegalArgumentException("生命值上限必须为正: " + maxHealth);
        }
        if (footprintWidth <= 0 || footprintHeight <= 0) {
            throw new IllegalArgumentException("占地必须为正: " + footprintWidth + "x" + footprintHeight);
        }
        this.id = id;
        this.ownerId = ownerId;
        this.typeId = typeId;
        this.maxHealth = maxHealth;
        this.footprintWidth = footprintWidth;
        this.footprintHeight = footprintHeight;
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
        this.attackTargetId = Command.NO_TARGET;
        this.attackMove = false;
        this.weaponCooldown = 0;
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
     * 返回占地宽度。
     *
     * @return 占地宽度，恒为正
     */
    public int footprintWidth() {
        return footprintWidth;
    }

    /**
     * 返回占地高度。
     *
     * @return 占地高度，恒为正
     */
    public int footprintHeight() {
        return footprintHeight;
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
     * 设置移动目标单元格，同时清除旧的缓存路径。
     *
     * @param cellX 目标 X
     * @param cellY 目标 Y
     */
    public void setDestination(int cellX, int cellY) {
        this.destX = cellX;
        this.destY = cellY;
        clearCachedPath();
    }

    /**
     * 清除移动目标与缓存路径。
     *
     * <p>只结束移动订单，不改变攻击目标、攻击移动标记或武器冷却。射程内停火前的移动取消必须保留攻击状态，供随后的攻击阶段使用。
     */
    public void clearDestination() {
        this.destX = Command.NO_CELL;
        this.destY = Command.NO_CELL;
        clearCachedPath();
    }

    /**
     * 返回缓存路径中的下一路点；若无缓存或已走完则返回 {@code null}。
     *
     * @return 下一路点，可能为 {@code null}
     */
    public CellRef nextCachedWaypoint() {
        if (cachedPath == null || cachedPathIndex >= cachedPath.length()) {
            return null;
        }
        return cachedPath.cells().get(cachedPathIndex);
    }

    /**
     * 保存新规划的路径并把路点游标重置到起点。
     *
     * @param path 路径，不得为 {@code null}
     * @throws NullPointerException 若 {@code path} 为 {@code null}
     */
    public void setCachedPath(Path path) {
        this.cachedPath = Objects.requireNonNull(path, "path");
        this.cachedPathIndex = 0;
    }

    /** 将缓存路径游标前进一步；到达末尾后释放缓存引用。 */
    public void advanceCachedPath() {
        if (cachedPath == null) {
            return;
        }
        cachedPathIndex++;
        if (cachedPathIndex >= cachedPath.length()) {
            clearCachedPath();
        }
    }

    /** 清除缓存路径，促使下一次需要预定格时重新规划。 */
    public void clearCachedPath() {
        this.cachedPath = null;
        this.cachedPathIndex = 0;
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

    /**
     * 判断是否有指定攻击目标。
     *
     * @return 若已指定目标返回 {@code true}
     */
    public boolean hasAttackTarget() {
        return attackTargetId != Command.NO_TARGET;
    }

    /**
     * 返回当前攻击目标标识。
     *
     * @return 目标标识，无目标时为 {@link Command#NO_TARGET}
     */
    public int attackTargetId() {
        return attackTargetId;
    }

    /**
     * 设置攻击目标。
     *
     * @param targetId 目标标识
     */
    public void setAttackTarget(int targetId) {
        this.attackTargetId = targetId;
    }

    /** 清除攻击目标。 */
    public void clearAttackTarget() {
        this.attackTargetId = Command.NO_TARGET;
    }

    /**
     * 判断是否正在执行攻击移动。
     *
     * @return 若正在攻击移动返回 {@code true}
     */
    public boolean isAttackMove() {
        return attackMove;
    }

    /**
     * 设置或清除攻击移动标记。
     *
     * @param attackMove 是否为攻击移动
     */
    public void setAttackMove(boolean attackMove) {
        this.attackMove = attackMove;
    }

    /**
     * 返回武器冷却剩余逻辑帧。
     *
     * @return 冷却帧数，恒为非负
     */
    public int weaponCooldown() {
        return weaponCooldown;
    }

    /**
     * 设置武器冷却。
     *
     * @param weaponCooldown 冷却帧数，必须非负
     * @throws IllegalArgumentException 若冷却为负
     */
    public void setWeaponCooldown(int weaponCooldown) {
        if (weaponCooldown < 0) {
            throw new IllegalArgumentException("冷却必须非负: " + weaponCooldown);
        }
        this.weaponCooldown = weaponCooldown;
    }

    /**
     * 返回载矿量，非矿车单位恒为 0。
     *
     * @return 载矿量，恒为非负
     */
    public int oreLoad() {
        return oreLoad;
    }

    /**
     * 设置载矿量。
     *
     * @param oreLoad 载矿量，必须非负
     * @throws IllegalArgumentException 若载矿量为负
     */
    public void setOreLoad(int oreLoad) {
        if (oreLoad < 0) {
            throw new IllegalArgumentException("载矿量必须非负: " + oreLoad);
        }
        this.oreLoad = oreLoad;
    }

    /** 若冷却大于 0，则减少一帧。 */
    public void decrementWeaponCooldown() {
        if (weaponCooldown > 0) {
            weaponCooldown--;
        }
    }

    /** 清除攻击目标与攻击移动标记，冷却保持不变。 */
    public void clearAttack() {
        this.attackTargetId = Command.NO_TARGET;
        this.attackMove = false;
    }

    /**
     * 恢复生命值，最高不超过生命值上限；已死亡实体忽略治疗。
     *
     * @param amount 治疗量，必须非负
     * @throws IllegalArgumentException 若治疗量为负
     */
    public void heal(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("治疗量必须非负: " + amount);
        }
        if (!alive) {
            return;
        }
        int next = health + amount;
        this.health = next > maxHealth ? maxHealth : next;
    }

    /**
     * 扣除伤害。生命值不会降到 0 以下，死亡判定留给结算阶段。
     *
     * @param amount 伤害，必须非负
     * @throws IllegalArgumentException 若伤害为负
     */
    public void applyDamage(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("伤害必须非负: " + amount);
        }
        if (!alive) {
            return;
        }
        int next = health - amount;
        this.health = next < 0 ? 0 : next;
    }

    /** 标记单位死亡并把生命值清零。占格释放由世界状态负责。 */
    public void markDead() {
        this.alive = false;
        this.health = 0;
        clearCachedPath();
    }

    /**
     * 用第 1/2 版存档中的可变字段覆盖本单位（载矿量置 0），供兼容恢复使用。
     *
     * @param x 世界 X，不得为 {@code null}
     * @param y 世界 Y，不得为 {@code null}
     * @param heading 朝向，不得为 {@code null}
     * @param health 生命值，必须非负且不超过上限
     * @param alive 是否存活
     * @param occupiedX 占用格 X
     * @param occupiedY 占用格 Y
     * @param reservedX 预定格 X
     * @param reservedY 预定格 Y
     * @param destX 目的地 X
     * @param destY 目的地 Y
     * @param attackTargetId 攻击目标
     * @param attackMove 是否攻击移动
     * @param weaponCooldown 冷却，必须非负
     * @throws NullPointerException 若坐标或朝向为 {@code null}
     * @throws IllegalArgumentException 若生命值或冷却不合法
     */
    public void restoreState(
            Fixed16 x,
            Fixed16 y,
            Angle heading,
            int health,
            boolean alive,
            int occupiedX,
            int occupiedY,
            int reservedX,
            int reservedY,
            int destX,
            int destY,
            int attackTargetId,
            boolean attackMove,
            int weaponCooldown) {
        restoreState(
                x,
                y,
                heading,
                health,
                alive,
                occupiedX,
                occupiedY,
                reservedX,
                reservedY,
                destX,
                destY,
                attackTargetId,
                attackMove,
                weaponCooldown,
                0);
    }

    /**
     * 用第 3 版存档中的可变字段覆盖本单位，供完整恢复使用。
     *
     * @param x 世界 X，不得为 {@code null}
     * @param y 世界 Y，不得为 {@code null}
     * @param heading 朝向，不得为 {@code null}
     * @param health 生命值，必须非负且不超过上限
     * @param alive 是否存活
     * @param occupiedX 占用格 X
     * @param occupiedY 占用格 Y
     * @param reservedX 预定格 X
     * @param reservedY 预定格 Y
     * @param destX 目的地 X
     * @param destY 目的地 Y
     * @param attackTargetId 攻击目标
     * @param attackMove 是否攻击移动
     * @param weaponCooldown 冷却，必须非负
     * @param oreLoad 载矿量，必须非负
     * @throws NullPointerException 若坐标或朝向为 {@code null}
     * @throws IllegalArgumentException 若生命值、冷却或载矿量不合法
     */
    public void restoreState(
            Fixed16 x,
            Fixed16 y,
            Angle heading,
            int health,
            boolean alive,
            int occupiedX,
            int occupiedY,
            int reservedX,
            int reservedY,
            int destX,
            int destY,
            int attackTargetId,
            boolean attackMove,
            int weaponCooldown,
            int oreLoad) {
        if (health < 0 || health > maxHealth) {
            throw new IllegalArgumentException("生命值必须位于 [0, " + maxHealth + "]: " + health);
        }
        if (weaponCooldown < 0) {
            throw new IllegalArgumentException("冷却必须非负: " + weaponCooldown);
        }
        if (oreLoad < 0) {
            throw new IllegalArgumentException("载矿量必须非负: " + oreLoad);
        }
        setPosition(x, y);
        setHeading(heading);
        this.health = health;
        this.alive = alive;
        this.occupiedX = occupiedX;
        this.occupiedY = occupiedY;
        this.reservedX = reservedX;
        this.reservedY = reservedY;
        this.destX = destX;
        this.destY = destY;
        this.attackTargetId = attackTargetId;
        this.attackMove = attackMove;
        this.weaponCooldown = weaponCooldown;
        this.oreLoad = oreLoad;
        clearCachedPath();
    }
}
