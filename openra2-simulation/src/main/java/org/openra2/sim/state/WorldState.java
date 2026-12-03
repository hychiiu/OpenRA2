package org.openra2.sim.state;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.CommandType;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.clock.GameClock;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Checksum;
import org.openra2.core.math.DeterministicRng;
import org.openra2.core.math.Fixed16;
import org.openra2.sim.economy.PlayerLedger;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.openra2.sim.systems.SimulationContext;
import org.openra2.sim.world.CellOccupancy;
import org.openra2.sim.world.ExploredFogOfWar;
import org.openra2.sim.world.GridGameMap;
import org.openra2.sim.world.GridPassability;

/**
 * 一局对战在模拟线程上的完整可变状态。
 *
 * <p>指令应用与相邻格移动都在这里完成。本类不是线程安全的，只能由模拟线程访问。
 */
public final class WorldState implements SimulationContext {

    private final GameClock clock;
    private final DeterministicRng rng;
    private final Rules rules;
    private final int playerCount;
    private final GridGameMap map;
    private final CellOccupancy occupancy;
    private final GridPassability passability;
    private final ExploredFogOfWar fog;
    private final PlayerLedger economy;
    private final List<MobileUnit> units;
    private long publishedChecksum;

    /**
     * 按合成规格与规则表构造初始世界，并在起始格生成单位。
     *
     * @param spec 合成世界规格，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若规格与规则无法组成合法对局
     */
    public WorldState(SyntheticWorldSpec spec, Rules rules) {
        Objects.requireNonNull(spec, "spec");
        this.rules = Objects.requireNonNull(rules, "rules");
        int[] unitTypes = rules.unitTypeIds();
        if (unitTypes.length == 0) {
            throw new IllegalArgumentException("规则表至少需要一种单位类型");
        }
        int spawnTypeId = unitTypes[0];
        UnitRules unitRules = rules.unit(spawnTypeId);
        if (unitRules.footprintWidth() != 1 || unitRules.footprintHeight() != 1) {
            throw new IllegalArgumentException(
                    "本节点只支持 1×1 占地的单位，实际为 "
                            + unitRules.footprintWidth()
                            + "x"
                            + unitRules.footprintHeight());
        }
        this.clock = new GameClock();
        this.rng = new DeterministicRng(spec.randomSeed());
        this.playerCount = spec.playerCount();
        this.map = GridGameMap.checkerboard(spec.mapId(), spec.width(), spec.height());
        this.occupancy = new CellOccupancy(spec.width(), spec.height());
        this.passability = new GridPassability(map, occupancy, rules);
        this.fog = new ExploredFogOfWar(playerCount, spec.width(), spec.height());
        this.economy = new PlayerLedger(playerCount);
        this.units = new ArrayList<>();
        int nextId = 1;
        for (int playerId = 0; playerId < playerCount; playerId++) {
            int cellX = spec.startingCellX(playerId);
            int cellY = spec.startingCellY(playerId);
            if (!map.inBounds(cellX, cellY)) {
                throw new IllegalArgumentException(
                        "玩家 " + playerId + " 的起始格越界: " + cellX + "," + cellY);
            }
            if (occupancy.isOccupied(cellX, cellY)) {
                throw new IllegalArgumentException("起始格 " + cellX + "," + cellY + " 已被其他单位占用");
            }
            MobileUnit unit =
                    new MobileUnit(
                            nextId, playerId, spawnTypeId, unitRules.maxHealth(), cellX, cellY);
            occupancy.occupy(cellX, cellY, unit.id());
            units.add(unit);
            nextId++;
        }
        this.publishedChecksum = computeChecksum();
    }

    @Override
    public GameClock clock() {
        return clock;
    }

    @Override
    public DeterministicRng rng() {
        return rng;
    }

    @Override
    public Rules rules() {
        return rules;
    }

    /**
     * 返回玩家数量。
     *
     * @return 玩家数量，恒为正
     */
    public int playerCount() {
        return playerCount;
    }

    /**
     * 返回地图。
     *
     * @return 地图，永不为 {@code null}
     */
    public GridGameMap map() {
        return map;
    }

    /**
     * 返回占用表。
     *
     * @return 占用表，永不为 {@code null}
     */
    public CellOccupancy occupancy() {
        return occupancy;
    }

    /**
     * 返回迷雾。
     *
     * @return 迷雾，永不为 {@code null}
     */
    public ExploredFogOfWar fog() {
        return fog;
    }

    /**
     * 返回经济账本。
     *
     * @return 账本，永不为 {@code null}
     */
    public PlayerLedger economy() {
        return economy;
    }

    /**
     * 返回单位列表，按标识升序（生成顺序即升序）。
     *
     * @return 可变列表，仅供模拟线程使用，永不为 {@code null}
     */
    public List<MobileUnit> units() {
        return units;
    }

    /**
     * 返回最近一次结算得到的校验和。
     *
     * @return 校验和
     */
    public long publishedChecksum() {
        return publishedChecksum;
    }

    /**
     * 按确定性顺序应用本帧指令。非法或不属于本节点的指令会被忽略，以免一次错误输入中断整局。
     *
     * @param commands 指令批次，不得为 {@code null}
     * @throws NullPointerException 若 {@code commands} 为 {@code null}
     */
    public void applyCommands(CommandBatch commands) {
        Objects.requireNonNull(commands, "commands");
        for (Command command : commands.commands()) {
            if (command.type() == CommandType.MOVE) {
                applyMove(command);
            } else if (command.type() == CommandType.STOP) {
                applyStop(command);
            }
        }
    }

    /**
     * 按相邻格步进推进所有持有移动目标的单位。
     *
     * <p>每帧每个单位最多预定并走近一格，到达后本帧不再连锁走下一格，以便速度以「每秒单元格」换算时，整格位移不会在同一帧被加倍。
     */
    public void moveUnits() {
        Fixed16 ticksPerSecond = Fixed16.fromInt(clock.ticksPerSecond());
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (!unit.isAlive() || !unit.hasDestination()) {
                continue;
            }
            if (hasArrived(unit)) {
                cancelReservation(unit);
                unit.clearDestination();
                continue;
            }
            if (!unit.hasReservedCell()) {
                int nextX = unit.occupiedX() + Integer.signum(unit.destX() - unit.occupiedX());
                int nextY = unit.occupiedY() + Integer.signum(unit.destY() - unit.occupiedY());
                if (!map.inBounds(nextX, nextY)
                        || !passability.canEnter(nextX, nextY, unit.typeId(), unit.id())) {
                    continue;
                }
                if (occupancy.occupantId(nextX, nextY) != unit.id()) {
                    occupancy.occupy(nextX, nextY, unit.id());
                }
                unit.setReserved(nextX, nextY);
            }
            Fixed16 speedPerTick = rules.unit(unit.typeId()).maxSpeed().divide(ticksPerSecond);
            stepToward(unit, unit.reservedX(), unit.reservedY(), speedPerTick);
            if (unit.x().equals(Fixed16.fromInt(unit.reservedX()))
                    && unit.y().equals(Fixed16.fromInt(unit.reservedY()))) {
                if (unit.occupiedX() != unit.reservedX() || unit.occupiedY() != unit.reservedY()) {
                    occupancy.release(unit.occupiedX(), unit.occupiedY(), unit.id());
                }
                unit.acceptReservedAsOccupied();
                if (hasArrived(unit)) {
                    unit.clearDestination();
                }
            }
        }
    }

    /** 重新计算并保存本帧校验和。 */
    public void settleChecksum() {
        this.publishedChecksum = computeChecksum();
    }

    /**
     * 对当前可变状态做一次确定性校验和。
     *
     * @return 校验和
     */
    public long computeChecksum() {
        Checksum checksum = new Checksum();
        checksum.updateLong(clock.tick());
        checksum.updateInt(playerCount);
        checksum.updateInt(map.width());
        checksum.updateInt(map.height());
        int[] terrainIds = map.copyTerrainIds();
        for (int i = 0; i < terrainIds.length; i++) {
            checksum.updateInt(terrainIds[i]);
        }
        int[] occupantIds = occupancy.copyOccupantIds();
        for (int i = 0; i < occupantIds.length; i++) {
            checksum.updateInt(occupantIds[i]);
        }
        for (int playerId = 0; playerId < playerCount; playerId++) {
            checksum.updateInt(economy.resources(playerId));
            for (int cellY = 0; cellY < map.height(); cellY++) {
                for (int cellX = 0; cellX < map.width(); cellX++) {
                    checksum.updateByte(fog.isExplored(playerId, cellX, cellY) ? 1 : 0);
                    checksum.updateByte(fog.isVisible(playerId, cellX, cellY) ? 1 : 0);
                }
            }
        }
        checksum.updateInt(units.size());
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            checksum.updateInt(unit.id());
            checksum.updateInt(unit.ownerId());
            checksum.updateInt(unit.typeId());
            checksum.updateFixed16(unit.x());
            checksum.updateFixed16(unit.y());
            checksum.updateInt(unit.heading().toBrads());
            checksum.updateInt(unit.health());
            checksum.updateByte(unit.isAlive() ? 1 : 0);
            checksum.updateInt(unit.occupiedX());
            checksum.updateInt(unit.occupiedY());
            checksum.updateInt(unit.reservedX());
            checksum.updateInt(unit.reservedY());
            checksum.updateInt(unit.destX());
            checksum.updateInt(unit.destY());
        }
        checksum.updateLong(rng.state0());
        checksum.updateLong(rng.state1());
        return checksum.value();
    }

    /**
     * 应用一条 MOVE 指令。目标单元格必须在界内，且单位必须存在、存活并属于发出指令的玩家。
     *
     * @param command 指令
     */
    private void applyMove(Command command) {
        MobileUnit unit = findOwnedUnit(command);
        if (unit == null
                || command.cellX() == Command.NO_CELL
                || command.cellY() == Command.NO_CELL) {
            return;
        }
        if (!map.inBounds(command.cellX(), command.cellY())) {
            return;
        }
        if (unit.hasDestination()
                && unit.destX() == command.cellX()
                && unit.destY() == command.cellY()) {
            return;
        }
        cancelReservation(unit);
        if (unit.occupiedX() == command.cellX()
                && unit.occupiedY() == command.cellY()
                && unit.x().equals(Fixed16.fromInt(command.cellX()))
                && unit.y().equals(Fixed16.fromInt(command.cellY()))) {
            unit.clearDestination();
            return;
        }
        unit.setDestination(command.cellX(), command.cellY());
    }

    /**
     * 应用一条 STOP 指令：取消移动目标并释放尚未到达的预定格。
     *
     * @param command 指令
     */
    private void applyStop(Command command) {
        MobileUnit unit = findOwnedUnit(command);
        if (unit == null) {
            return;
        }
        cancelReservation(unit);
        unit.clearDestination();
    }

    /**
     * 查找指令指定的、仍存活且属于该玩家的单位。
     *
     * @param command 指令
     * @return 单位；找不到时为 {@code null}
     */
    private MobileUnit findOwnedUnit(Command command) {
        if (command.playerId() >= playerCount) {
            return null;
        }
        MobileUnit unit = findUnit(command.primaryTargetId());
        if (unit == null || !unit.isAlive() || unit.ownerId() != command.playerId()) {
            return null;
        }
        return unit;
    }

    /**
     * 按标识查找单位。
     *
     * @param entityId 实体标识
     * @return 单位；找不到时为 {@code null}
     */
    private MobileUnit findUnit(int entityId) {
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (unit.id() == entityId) {
                return unit;
            }
        }
        return null;
    }

    /**
     * 若单位已经站在目标格的精确坐标上，则视为到达。
     *
     * @param unit 单位
     * @return 若已到达返回 {@code true}
     */
    private static boolean hasArrived(MobileUnit unit) {
        return unit.hasDestination()
                && unit.occupiedX() == unit.destX()
                && unit.occupiedY() == unit.destY()
                && unit.x().equals(Fixed16.fromInt(unit.destX()))
                && unit.y().equals(Fixed16.fromInt(unit.destY()))
                && !unit.hasReservedCell();
    }

    /**
     * 释放尚未到达的预定格，占用格保持不变。
     *
     * @param unit 单位
     */
    private void cancelReservation(MobileUnit unit) {
        if (!unit.hasReservedCell()) {
            return;
        }
        if (unit.reservedX() != unit.occupiedX() || unit.reservedY() != unit.occupiedY()) {
            occupancy.release(unit.reservedX(), unit.reservedY(), unit.id());
        }
        unit.clearReserved();
    }

    /**
     * 以每帧速度上限沿两个轴同时向目标格靠近，并在本帧位移非零时更新朝向。
     *
     * <p>这是切比雪夫步进：对角移动与轴向移动花费相同时间，从而避免在没有平方根的情况下对位移做欧氏归一化。剩余距离不超过本帧速度时直接贴合目标格，以免舍入误差阻止到达。
     *
     * @param unit 单位
     * @param targetX 目标单元格 X
     * @param targetY 目标单元格 Y
     * @param speedPerTick 本帧可移动的最大单元格距离
     */
    private static void stepToward(
            MobileUnit unit, int targetX, int targetY, Fixed16 speedPerTick) {
        Fixed16 destX = Fixed16.fromInt(targetX);
        Fixed16 destY = Fixed16.fromInt(targetY);
        Fixed16 nextX = approach(unit.x(), destX, speedPerTick);
        Fixed16 nextY = approach(unit.y(), destY, speedPerTick);
        int signX = nextX.subtract(unit.x()).signum();
        int signY = nextY.subtract(unit.y()).signum();
        unit.setPosition(nextX, nextY);
        if (signX != 0 || signY != 0) {
            unit.setHeading(headingFor(signX, signY));
        }
    }

    /**
     * 把一个坐标向目标靠近，最多移动 {@code limit}。
     *
     * @param current 当前值
     * @param target 目标值
     * @param limit 最大步长，必须非负
     * @return 新的坐标
     */
    private static Fixed16 approach(Fixed16 current, Fixed16 target, Fixed16 limit) {
        Fixed16 remaining = target.subtract(current);
        if (remaining.abs().compareTo(limit) <= 0) {
            return target;
        }
        if (remaining.isNegative()) {
            return current.subtract(limit);
        }
        return current.add(limit);
    }

    /**
     * 把本帧位移的符号映射为八方向朝向：0 度指向 +X，90 度指向 +Y。
     *
     * @param signX X 方向符号
     * @param signY Y 方向符号
     * @return 朝向
     */
    private static Angle headingFor(int signX, int signY) {
        if (signX > 0 && signY == 0) {
            return Angle.ZERO;
        }
        if (signX > 0 && signY > 0) {
            return Angle.fromDegrees(45);
        }
        if (signX == 0 && signY > 0) {
            return Angle.QUARTER;
        }
        if (signX < 0 && signY > 0) {
            return Angle.fromDegrees(135);
        }
        if (signX < 0 && signY == 0) {
            return Angle.HALF;
        }
        if (signX < 0 && signY < 0) {
            return Angle.fromDegrees(225);
        }
        if (signX == 0 && signY < 0) {
            return Angle.THREE_QUARTERS;
        }
        return Angle.fromDegrees(315);
    }
}
