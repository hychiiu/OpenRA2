package org.openra2.sim.state;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.Command;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.CommandType;
import org.openra2.core.api.MissionStatus;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.core.api.WeaponRules;
import org.openra2.core.clock.GameClock;
import org.openra2.core.math.Checksum;
import org.openra2.core.math.DeterministicRng;
import org.openra2.core.math.Fixed16;
import org.openra2.sim.campaign.Mission;
import org.openra2.sim.campaign.MissionObjective;
import org.openra2.sim.combat.DamageCalculator;
import org.openra2.sim.combat.RulesDamageCalculator;
import org.openra2.sim.economy.PlacementQueue;
import org.openra2.sim.economy.PlayerLedger;
import org.openra2.sim.economy.ProductionJob;
import org.openra2.sim.economy.ProductionQueue;
import org.openra2.sim.pathfinding.CellRef;
import org.openra2.sim.pathfinding.GridPathfinder;
import org.openra2.sim.pathfinding.MovementMath;
import org.openra2.sim.pathfinding.Path;
import org.openra2.sim.pathfinding.PathQuery;
import org.openra2.sim.save.BinaryGameSave;
import org.openra2.sim.save.BinaryGameSave.SavedJob;
import org.openra2.sim.save.BinaryGameSave.SavedPlacement;
import org.openra2.sim.save.BinaryGameSave.SavedProjectile;
import org.openra2.sim.save.BinaryGameSave.SavedUnit;
import org.openra2.sim.save.RulesFingerprint;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.openra2.sim.systems.SimulationContext;
import org.openra2.sim.world.BuildingPlacement;
import org.openra2.sim.world.CellOccupancy;
import org.openra2.sim.world.ExploredFogOfWar;
import org.openra2.sim.world.GridGameMap;
import org.openra2.sim.world.GridPassability;

/**
 * 一局对战在模拟线程上的完整可变状态。
 *
 * <p>指令应用、沿路径移动、攻击开火、弹道推进、生产队列、建筑放置和死亡结算都在这里完成。本类不是线程安全的，只能由模拟线程访问。
 */
public final class WorldState implements SimulationContext {

    private final SyntheticWorldSpec spec;
    private final GameClock clock;
    private final DeterministicRng rng;
    private final Rules rules;
    private final int playerCount;
    private final GridGameMap map;
    private final CellOccupancy occupancy;
    private final GridPassability passability;
    private final GridPathfinder pathfinder;
    private final DamageCalculator damageCalculator;
    private final ExploredFogOfWar fog;
    private final PlayerLedger economy;
    private final ProductionQueue[] productionQueues;
    private final PlacementQueue[] placementQueues;
    private final int[] startingCellXs;
    private final int[] startingCellYs;
    private final List<MobileUnit> units;
    private final List<FlightProjectile> projectiles;
    private int nextUnitId;
    private int nextProjectileId;
    private long publishedChecksum;
    private PublishedMapView cachedMapView;
    private long cachedOccupancyRevision = -1L;
    private ExploredFogOfWar cachedFogSnapshot;
    private long cachedFogRevision = -1L;
    private Mission mission;
    private MissionStatus missionStatus = MissionStatus.NONE;
    private boolean[] objectiveSatisfied = new boolean[0];
    private boolean[] objectiveFailed = new boolean[0];

    /**
     * 按合成规格与规则表构造初始世界，并在起始格生成单位。
     *
     * @param spec 合成世界规格，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若规格与规则无法组成合法对局
     */
    public WorldState(SyntheticWorldSpec spec, Rules rules) {
        this(
                spec,
                rules,
                GridGameMap.checkerboardWithBlocked(
                        Objects.requireNonNull(spec, "spec").mapId(),
                        spec.width(),
                        spec.height(),
                        spec.blockedXs(),
                        spec.blockedYs()));
    }

    /**
     * 按合成规格、规则表和调用方提供的网格地图构造初始世界，并在起始格生成单位。
     *
     * <p>网格地图通常来自工具层解码的零售地形：本类仍然不解析原版地图文件，只使用已经准备好的通行性数据。
     *
     * @param spec 合成世界规格，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @param map 网格地图，尺寸必须与规格一致，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若规格、地图与规则无法组成合法对局
     */
    public WorldState(SyntheticWorldSpec spec, Rules rules, GridGameMap map) {
        this.spec = Objects.requireNonNull(spec, "spec");
        this.rules = Objects.requireNonNull(rules, "rules");
        int[] unitTypes = rules.unitTypeIds();
        if (unitTypes.length == 0) {
            throw new IllegalArgumentException("规则表至少需要一种单位类型");
        }
        int spawnTypeId = unitTypes[0];
        UnitRules unitRules = rules.unit(spawnTypeId);
        if (unitRules.isStructure()
                || unitRules.footprintWidth() != 1
                || unitRules.footprintHeight() != 1) {
            throw new IllegalArgumentException(
                    "开局单位必须是 1×1 的非建筑，实际为 "
                            + unitRules.logicalId()
                            + " "
                            + unitRules.footprintWidth()
                            + "x"
                            + unitRules.footprintHeight());
        }
        this.clock = new GameClock();
        this.rng = new DeterministicRng(spec.randomSeed());
        this.playerCount = spec.playerCount();
        Objects.requireNonNull(map, "map");
        if (map.width() != spec.width() || map.height() != spec.height()) {
            throw new IllegalArgumentException(
                    "地图尺寸 "
                            + map.width()
                            + "x"
                            + map.height()
                            + " 与规格 "
                            + spec.width()
                            + "x"
                            + spec.height()
                            + " 不一致");
        }
        this.map = map;
        this.occupancy = new CellOccupancy(spec.width(), spec.height());
        this.passability = new GridPassability(map, occupancy, rules);
        this.pathfinder = new GridPathfinder(map, passability);
        this.damageCalculator = new RulesDamageCalculator(rules);
        this.fog = ExploredFogOfWar.shrouded(playerCount, spec.width(), spec.height());
        this.economy = new PlayerLedger(playerCount);
        this.productionQueues = new ProductionQueue[playerCount];
        this.placementQueues = new PlacementQueue[playerCount];
        this.startingCellXs = new int[playerCount];
        this.startingCellYs = new int[playerCount];
        for (int playerId = 0; playerId < playerCount; playerId++) {
            this.productionQueues[playerId] = new ProductionQueue();
            this.placementQueues[playerId] = new PlacementQueue();
            this.startingCellXs[playerId] = spec.startingCellX(playerId);
            this.startingCellYs[playerId] = spec.startingCellY(playerId);
            if (spec.startingResources() > 0) {
                this.economy.credit(playerId, spec.startingResources());
            }
        }
        this.units = new ArrayList<>();
        this.projectiles = new ArrayList<>();
        this.nextUnitId = 1;
        this.nextProjectileId = 1;
        for (int playerId = 0; playerId < playerCount; playerId++) {
            int cellX = startingCellXs[playerId];
            int cellY = startingCellYs[playerId];
            if (!map.inBounds(cellX, cellY)) {
                throw new IllegalArgumentException(
                        "玩家 " + playerId + " 的起始格越界: " + cellX + "," + cellY);
            }
            if (!GridGameMap.isWalkableTerrain(map.terrainId(cellX, cellY))) {
                throw new IllegalArgumentException("起始格 " + cellX + "," + cellY + " 是障碍地形");
            }
            if (occupancy.isOccupied(cellX, cellY)) {
                throw new IllegalArgumentException("起始格 " + cellX + "," + cellY + " 已被其他单位占用");
            }
            MobileUnit unit =
                    new MobileUnit(
                            nextUnitId,
                            playerId,
                            spawnTypeId,
                            unitRules.maxHealth(),
                            cellX,
                            cellY,
                            unitRules.footprintWidth(),
                            unitRules.footprintHeight());
            BuildingPlacement.occupyFootprint(occupancy, cellX, cellY, unitRules, unit.id());
            units.add(unit);
            nextUnitId++;
        }
        refreshFogOfWar();
        this.publishedChecksum = computeChecksum();
    }

    /**
     * 从存档完整恢复世界状态，不重新生成开局单位。
     *
     * @param save 存档，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}，且指纹必须与存档一致
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若规则不一致，或恢复后的校验和与存档不符
     */
    public WorldState(BinaryGameSave save, Rules rules) {
        Objects.requireNonNull(save, "save");
        this.rules = Objects.requireNonNull(rules, "rules");
        long fingerprint = RulesFingerprint.of(rules);
        if (fingerprint != save.rulesFingerprint()) {
            throw new IllegalArgumentException(
                    "规则指纹与存档不一致: 期望 "
                            + Long.toUnsignedString(save.rulesFingerprint(), 16)
                            + "，实际 "
                            + Long.toUnsignedString(fingerprint, 16));
        }
        this.spec =
                new SyntheticWorldSpec(
                        save.mapId(),
                        save.width(),
                        save.height(),
                        save.factionIds(),
                        save.startingCellXs(),
                        save.startingCellYs(),
                        save.randomSeed(),
                        save.startingResources(),
                        save.blockedXs(),
                        save.blockedYs());
        this.clock = new GameClock(save.ticksPerSecond(), save.tick());
        this.rng = new DeterministicRng(save.rngState0(), save.rngState1());
        this.playerCount = save.playerCount();
        this.map = new GridGameMap(save.mapId(), save.width(), save.height(), save.terrainIds());
        this.occupancy = new CellOccupancy(save.width(), save.height());
        this.passability = new GridPassability(map, occupancy, rules);
        this.pathfinder = new GridPathfinder(map, passability);
        this.damageCalculator = new RulesDamageCalculator(rules);
        this.fog =
                ExploredFogOfWar.fromBits(
                        playerCount,
                        save.width(),
                        save.height(),
                        save.fogExplored(),
                        save.fogVisible());
        this.economy = new PlayerLedger(playerCount);
        this.productionQueues = new ProductionQueue[playerCount];
        this.placementQueues = new PlacementQueue[playerCount];
        this.startingCellXs = save.startingCellXs();
        this.startingCellYs = save.startingCellYs();
        int[] balances = save.resources();
        for (int playerId = 0; playerId < playerCount; playerId++) {
            this.productionQueues[playerId] = new ProductionQueue();
            this.placementQueues[playerId] = new PlacementQueue();
            if (balances[playerId] > 0) {
                this.economy.credit(playerId, balances[playerId]);
            }
            SavedJob[] jobs = save.jobs(playerId);
            for (int i = 0; i < jobs.length; i++) {
                this.productionQueues[playerId].enqueue(
                        new ProductionJob(
                                jobs[i].typeId(), jobs[i].remainingTicks(), jobs[i].cost()));
            }
            SavedPlacement[] ready = save.placements(playerId);
            for (int i = 0; i < ready.length; i++) {
                this.placementQueues[playerId].enqueue(ready[i].typeId());
            }
        }
        this.units = new ArrayList<>();
        SavedUnit[] savedUnits = save.units();
        for (int i = 0; i < savedUnits.length; i++) {
            SavedUnit saved = savedUnits[i];
            UnitRules savedRules = rules.unit(saved.typeId());
            MobileUnit unit =
                    new MobileUnit(
                            saved.id(),
                            saved.ownerId(),
                            saved.typeId(),
                            saved.maxHealth(),
                            saved.occupiedX(),
                            saved.occupiedY(),
                            savedRules.footprintWidth(),
                            savedRules.footprintHeight());
            unit.restoreState(
                    saved.x(),
                    saved.y(),
                    saved.heading(),
                    saved.health(),
                    saved.alive(),
                    saved.occupiedX(),
                    saved.occupiedY(),
                    saved.reservedX(),
                    saved.reservedY(),
                    saved.destX(),
                    saved.destY(),
                    saved.attackTargetId(),
                    saved.attackMove(),
                    saved.weaponCooldown(),
                    saved.oreLoad());
            this.units.add(unit);
            if (unit.isAlive()) {
                BuildingPlacement.occupyFootprint(
                        occupancy,
                        unit.occupiedX(),
                        unit.occupiedY(),
                        rules.unit(unit.typeId()),
                        unit.id());
                if (unit.hasReservedCell()
                        && (unit.reservedX() != unit.occupiedX()
                                || unit.reservedY() != unit.occupiedY())) {
                    occupancy.occupy(unit.reservedX(), unit.reservedY(), unit.id());
                }
            }
        }
        this.projectiles = new ArrayList<>();
        SavedProjectile[] savedProjectiles = save.projectiles();
        for (int i = 0; i < savedProjectiles.length; i++) {
            SavedProjectile saved = savedProjectiles[i];
            this.projectiles.add(
                    new FlightProjectile(
                            saved.id(),
                            saved.ownerId(),
                            saved.weaponTypeId(),
                            saved.targetId(),
                            saved.x(),
                            saved.y()));
        }
        this.nextUnitId = save.nextUnitId();
        this.nextProjectileId = save.nextProjectileId();
        this.publishedChecksum = computeChecksum();
        if (this.publishedChecksum != save.checksum()) {
            throw new IllegalArgumentException(
                    "恢复后的校验和与存档不一致: 存档 "
                            + Long.toUnsignedString(save.checksum(), 16)
                            + "，实际 "
                            + Long.toUnsignedString(this.publishedChecksum, 16));
        }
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
     * 返回指定玩家的生产队列。
     *
     * @param playerId 玩家标识
     * @return 队列，永不为 {@code null}
     * @throws IllegalArgumentException 若玩家标识越界
     */
    public ProductionQueue productionQueue(int playerId) {
        if (playerId < 0 || playerId >= playerCount) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
        return productionQueues[playerId];
    }

    /**
     * 返回指定玩家的待放置建筑队列。
     *
     * @param playerId 玩家标识
     * @return 队列，永不为 {@code null}
     * @throws IllegalArgumentException 若玩家标识越界
     */
    public PlacementQueue placementQueue(int playerId) {
        if (playerId < 0 || playerId >= playerCount) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
        return placementQueues[playerId];
    }

    /**
     * 返回指定玩家当前存活单位提供的电力合计。
     *
     * @param playerId 玩家标识
     * @return 供电量，恒为非负
     * @throws IllegalArgumentException 若玩家标识越界
     */
    public int powerSupplied(int playerId) {
        return sumPower(playerId, true);
    }

    /**
     * 返回指定玩家当前存活单位消耗的电力合计。
     *
     * @param playerId 玩家标识
     * @return 耗电量，恒为非负
     * @throws IllegalArgumentException 若玩家标识越界
     */
    public int powerConsumed(int playerId) {
        return sumPower(playerId, false);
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
     * 返回尚未命中或过期的弹道列表，按标识升序。
     *
     * @return 可变列表，仅供模拟线程使用，永不为 {@code null}
     */
    public List<FlightProjectile> projectiles() {
        return projectiles;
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
     * 把当前可变状态保存为一份可完整恢复的存档映像。
     *
     * @return 存档，永不为 {@code null}
     */
    public BinaryGameSave toSave() {
        SavedJob[][] jobs = new SavedJob[playerCount][];
        SavedPlacement[][] placements = new SavedPlacement[playerCount][];
        for (int playerId = 0; playerId < playerCount; playerId++) {
            ProductionQueue queue = productionQueues[playerId];
            jobs[playerId] = new SavedJob[queue.size()];
            for (int i = 0; i < queue.size(); i++) {
                ProductionJob job = queue.job(i);
                jobs[playerId][i] = new SavedJob(job.typeId(), job.remainingTicks(), job.cost());
            }
            PlacementQueue ready = placementQueues[playerId];
            placements[playerId] = new SavedPlacement[ready.size()];
            for (int i = 0; i < ready.size(); i++) {
                placements[playerId][i] = new SavedPlacement(ready.typeId(i));
            }
        }
        SavedUnit[] savedUnits = new SavedUnit[units.size()];
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            savedUnits[i] =
                    new SavedUnit(
                            unit.id(),
                            unit.ownerId(),
                            unit.typeId(),
                            unit.x(),
                            unit.y(),
                            unit.heading(),
                            unit.health(),
                            unit.maxHealth(),
                            unit.isAlive(),
                            unit.occupiedX(),
                            unit.occupiedY(),
                            unit.reservedX(),
                            unit.reservedY(),
                            unit.destX(),
                            unit.destY(),
                            unit.attackTargetId(),
                            unit.isAttackMove(),
                            unit.weaponCooldown(),
                            unit.oreLoad());
        }
        SavedProjectile[] savedProjectiles = new SavedProjectile[projectiles.size()];
        for (int i = 0; i < projectiles.size(); i++) {
            FlightProjectile projectile = projectiles.get(i);
            savedProjectiles[i] =
                    new SavedProjectile(
                            projectile.id(),
                            projectile.ownerId(),
                            projectile.weaponTypeId(),
                            projectile.x(),
                            projectile.y(),
                            projectile.targetId());
        }
        return new BinaryGameSave(
                BinaryGameSave.VERSION,
                clock.tick(),
                publishedChecksum,
                rng.state0(),
                rng.state1(),
                clock.ticksPerSecond(),
                RulesFingerprint.of(rules),
                spec.randomSeed(),
                spec.startingResources(),
                spec.mapId(),
                map.width(),
                map.height(),
                spec.blockedXs(),
                spec.blockedYs(),
                map.copyTerrainIds(),
                factions(),
                startingCellXs.clone(),
                startingCellYs.clone(),
                economy.copyResources(),
                jobs,
                placements,
                savedUnits,
                savedProjectiles,
                nextUnitId,
                nextProjectileId,
                fog.copyExplored(),
                fog.copyVisible());
    }

    /**
     * 返回各玩家阵营标识副本。
     *
     * @return 数组，永不为 {@code null}
     */
    private int[] factions() {
        int[] ids = new int[playerCount];
        for (int i = 0; i < playerCount; i++) {
            ids[i] = spec.factionId(i);
        }
        return ids;
    }

    /**
     * 按确定性顺序应用本帧指令。非法指令以及尚未实现的种类会被忽略，以免一次错误输入中断整局。非法 {@code PLACE} 不会改变世界。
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
            } else if (command.type() == CommandType.ATTACK) {
                applyAttack(command);
            } else if (command.type() == CommandType.ATTACK_MOVE) {
                applyAttackMove(command);
            } else if (command.type() == CommandType.PRODUCE) {
                applyProduce(command);
            } else if (command.type() == CommandType.CANCEL_PRODUCTION) {
                applyCancelProduction(command);
            } else if (command.type() == CommandType.PLACE) {
                applyPlace(command);
            } else if (command.type() == CommandType.GUARD) {
                TacticalOrderCollaborator.applyGuard(this, command);
            } else if (command.type() == CommandType.SELL) {
                TacticalOrderCollaborator.applySell(this, command);
            } else if (command.type() == CommandType.DEPLOY) {
                TacticalOrderCollaborator.applyDeploy(this, command);
            } else if (command.type() == CommandType.ABILITY) {
                TacticalOrderCollaborator.applyAbility(this, command);
            }
        }
    }

    /**
     * 按已规划路径推进所有需要移动的单位。
     *
     * <p>本帧位移预算在跨过格心时结转，避免到达格心后丢掉剩余步长、下一帧才重新起步，造成每格一次的顿挫。攻击命令在目标超出射程时会把目的地设为目标当前格；攻击移动在射程内发现敌对单位时会暂停移动以便开火。单位会缓存已规划的
     * A* 路径并在沿途复用，仅在缓存为空、走到尽头或下一格被阻塞时重新寻路。
     */
    public void moveUnits() {
        int ticksPerSecond = clock.ticksPerSecond();
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (!unit.isAlive() || rules.unit(unit.typeId()).isStructure()) {
                continue;
            }
            prepareMovement(unit);
            if (shouldHoldForAttackMove(unit) || !unit.hasDestination()) {
                continue;
            }
            if (hasArrived(unit)) {
                cancelReservation(unit);
                unit.clearDestination();
                continue;
            }
            Fixed16 remaining =
                    MovementMath.speedPerTick(rules.unit(unit.typeId()).maxSpeed(), ticksPerSecond);
            // 零售速度在 30Hz 下低于 1 格/帧；四次结转足够跨过格心并走进下一格。
            for (int hop = 0; hop < 4 && remaining.isPositive() && unit.hasDestination(); hop++) {
                if (hasArrived(unit)) {
                    cancelReservation(unit);
                    unit.clearDestination();
                    break;
                }
                if (!unit.hasReservedCell() && !reserveNextCell(unit)) {
                    break;
                }
                Fixed16 targetX = Fixed16.fromInt(unit.reservedX());
                Fixed16 targetY = Fixed16.fromInt(unit.reservedY());
                Fixed16 distanceX = targetX.subtract(unit.x()).abs();
                Fixed16 distanceY = targetY.subtract(unit.y()).abs();
                Fixed16 chebyshev = distanceX.compareTo(distanceY) >= 0 ? distanceX : distanceY;
                Fixed16 step = remaining.compareTo(chebyshev) <= 0 ? remaining : chebyshev;
                Fixed16 nextX = MovementMath.approach(unit.x(), targetX, step);
                Fixed16 nextY = MovementMath.approach(unit.y(), targetY, step);
                int signX = nextX.subtract(unit.x()).signum();
                int signY = nextY.subtract(unit.y()).signum();
                unit.setPosition(nextX, nextY);
                if (signX != 0 || signY != 0) {
                    unit.setHeading(MovementMath.headingFor(signX, signY));
                }
                remaining = remaining.subtract(step);
                if (!nextX.equals(targetX) || !nextY.equals(targetY)) {
                    break;
                }
                if (unit.occupiedX() != unit.reservedX() || unit.occupiedY() != unit.reservedY()) {
                    occupancy.release(unit.occupiedX(), unit.occupiedY(), unit.id());
                }
                unit.acceptReservedAsOccupied();
                if (hasArrived(unit)) {
                    unit.clearDestination();
                    break;
                }
            }
        }
    }

    /**
     * 为单位预定下一格：优先消费缓存路径中的下一路点，仅在缓存缺失或遇阻时重新寻路。
     *
     * @param unit 单位
     * @return 若成功预定下一格返回 {@code true}
     */
    private boolean reserveNextCell(MobileUnit unit) {
        CellRef next = unit.nextCachedWaypoint();
        if (next != null
                && chebyshev(unit.occupiedX(), unit.occupiedY(), next.x(), next.y()) == 1
                && passability.canEnter(next.x(), next.y(), unit.typeId(), unit.id())) {
            occupyReservation(unit, next.x(), next.y());
            unit.advanceCachedPath();
            return true;
        }
        unit.clearCachedPath();
        Optional<Path> found = findPathToDestination(unit);
        if (found.isEmpty()) {
            return false;
        }
        Path path = found.get();
        if (path.isEmpty()) {
            unit.clearDestination();
            return false;
        }
        CellRef step = path.cells().get(0);
        if (!passability.canEnter(step.x(), step.y(), unit.typeId(), unit.id())) {
            return false;
        }
        unit.setCachedPath(path);
        occupyReservation(unit, step.x(), step.y());
        unit.advanceCachedPath();
        return true;
    }

    /**
     * 把目标格登记为该单位的预定格。
     *
     * @param unit 单位
     * @param cellX 格 X
     * @param cellY 格 Y
     */
    private void occupyReservation(MobileUnit unit, int cellX, int cellY) {
        if (occupancy.occupantId(cellX, cellY) != unit.id()) {
            occupancy.occupy(cellX, cellY, unit.id());
        }
        unit.setReserved(cellX, cellY);
    }

    /**
     * 在攻击阶段递减冷却，并对射程内的目标开火。
     *
     * <p>冷却在开火当帧被设为武器规则中的值，同一帧不再递减。即时武器同样会生成弹道，由随后的弹道阶段在本帧命中。
     */
    public void resolveAttacks() {
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (!unit.isAlive()) {
                continue;
            }
            unit.decrementWeaponCooldown();
            UnitRules unitRules = rules.unit(unit.typeId());
            if (unitRules.weaponTypeId() == UnitRules.NO_WEAPON) {
                continue;
            }
            MobileUnit target = attackTargetFor(unit);
            if (target == null) {
                continue;
            }
            WeaponRules weapon = rules.weapon(unitRules.weaponTypeId());
            if (!MovementMath.inRange(unit.x(), unit.y(), target.x(), target.y(), weapon.range())) {
                continue;
            }
            if (unit.weaponCooldown() != 0) {
                continue;
            }
            faceToward(unit, target.x(), target.y());
            projectiles.add(
                    new FlightProjectile(
                            nextProjectileId,
                            unit.ownerId(),
                            weapon.typeId(),
                            target.id(),
                            unit.x(),
                            unit.y()));
            nextProjectileId++;
            unit.setWeaponCooldown(weapon.cooldownTicks());
        }
    }

    /**
     * 推进全部弹道；到达目标位置或即时武器在本阶段命中后扣除伤害。
     *
     * <p>目标已经死亡或生命值已经降到 0 的弹道会直接消失，不再叠伤。命中后的死亡要等到结算阶段才会释放占格。
     */
    public void advanceProjectiles() {
        int ticksPerSecond = clock.ticksPerSecond();
        int write = 0;
        for (int i = 0; i < projectiles.size(); i++) {
            FlightProjectile projectile = projectiles.get(i);
            if (advanceProjectile(projectile, ticksPerSecond)) {
                if (write != i) {
                    projectiles.set(write, projectile);
                }
                write++;
            }
        }
        while (projectiles.size() > write) {
            projectiles.remove(projectiles.size() - 1);
        }
    }

    /**
     * 推进每名玩家队首的生产任务。
     *
     * <p>采用经典预扣规则：入队时已经扣费。建筑完成后进入待放置队列，不在地图上生成实体。步兵和载具完成后在合法空格生成并占格；若没有可进入的空格，任务停留在剩余 0 帧并等到有空位再生成。
     */
    public void advanceProduction() {
        for (int playerId = 0; playerId < playerCount; playerId++) {
            ProductionQueue queue = productionQueues[playerId];
            if (queue.isEmpty()) {
                continue;
            }
            ProductionJob job = queue.front();
            if (job.remainingTicks() > 0) {
                job.decrement();
            }
            if (job.remainingTicks() != 0) {
                continue;
            }
            UnitRules unitRules = rules.unit(job.typeId());
            if (unitRules.isStructure()) {
                placementQueues[playerId].enqueue(job.typeId());
                queue.removeFront();
                continue;
            }
            int[] cell = findSpawnCell(playerId, job.typeId());
            if (cell == null) {
                continue;
            }
            MobileUnit spawned =
                    new MobileUnit(
                            nextUnitId,
                            playerId,
                            job.typeId(),
                            unitRules.maxHealth(),
                            cell[0],
                            cell[1],
                            unitRules.footprintWidth(),
                            unitRules.footprintHeight());
            BuildingPlacement.occupyFootprint(occupancy, cell[0], cell[1], unitRules, spawned.id());
            units.add(spawned);
            nextUnitId++;
            queue.removeFront();
        }
        HarvesterLoopCollaborator.step(this);
    }

    /**
     * 把生命值已经降到 0 的单位标记为死亡，并释放它们占用或预定的格子。
     *
     * <p>死亡单位仍留在实体列表中，快照可以读到 {@code health == 0} 与 {@code isAlive == false}，但它们不再移动、攻击或阻挡。
     */
    public void settleDeaths() {
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (!unit.isAlive() || unit.health() > 0) {
                continue;
            }
            cancelReservation(unit);
            BuildingPlacement.releaseFootprint(
                    occupancy,
                    unit.occupiedX(),
                    unit.occupiedY(),
                    rules.unit(unit.typeId()),
                    unit.id());
            unit.clearDestination();
            unit.clearAttack();
            unit.markDead();
        }
    }

    /** 按所有存活单位与建筑的视野半径刷新每位玩家的战争迷雾可见性。 */
    public void refreshFogOfWar() {
        FogOfWarCollaborator.refreshVisibility(this);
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

    /**
     * 绑定一条合成任务，并立即按当前世界状态求值。
     *
     * <p>若任务已经分出胜负，之后的求值不会把结果改回去。绑定后会重算校验和，因为任务状态是确定性状态的一部分。
     *
     * @param mission 任务，不得为 {@code null}
     * @throws NullPointerException 若 {@code mission} 为 {@code null}
     * @throws IllegalStateException 若已经绑定了任务
     */
    public void attachMission(Mission mission) {
        Objects.requireNonNull(mission, "mission");
        if (this.mission != null) {
            throw new IllegalStateException("本局已经绑定任务: " + this.mission.id());
        }
        this.mission = mission;
        this.missionStatus = MissionStatus.IN_PROGRESS;
        this.objectiveSatisfied = new boolean[mission.objectiveCount()];
        this.objectiveFailed = new boolean[mission.objectiveCount()];
        evaluateMission();
        this.publishedChecksum = computeChecksum();
    }

    /** 在触发器阶段根据目标更新胜负。没有任务或已经终局时保持不变。 */
    public void evaluateMission() {
        if (mission == null
                || missionStatus == MissionStatus.VICTORY
                || missionStatus == MissionStatus.DEFEAT) {
            return;
        }
        boolean allSatisfied = true;
        boolean anyFailed = false;
        for (int i = 0; i < mission.objectiveCount(); i++) {
            MissionObjective objective = mission.objective(i);
            objectiveSatisfied[i] = objective.isSatisfied(this);
            objectiveFailed[i] = objective.isFailed(this);
            if (!objectiveSatisfied[i]) {
                allSatisfied = false;
            }
            if (objectiveFailed[i]) {
                anyFailed = true;
            }
        }
        if (anyFailed) {
            missionStatus = MissionStatus.DEFEAT;
        } else if (allSatisfied) {
            missionStatus = MissionStatus.VICTORY;
        } else {
            missionStatus = MissionStatus.IN_PROGRESS;
        }
    }

    /**
     * 返回绑定的任务；未绑定时为 {@code null}。
     *
     * @return 任务，可能为 {@code null}
     */
    public Mission mission() {
        return mission;
    }

    /**
     * 返回当前胜负状态。
     *
     * @return 状态，永不为 {@code null}
     */
    public MissionStatus missionStatus() {
        return missionStatus;
    }

    /**
     * 把任务状态复制为一份不可变快照。
     *
     * @return 快照，永不为 {@code null}
     */
    public PublishedMissionView captureMission() {
        if (mission == null) {
            return PublishedMissionView.absent();
        }
        PublishedObjectiveView[] objectives = new PublishedObjectiveView[mission.objectiveCount()];
        for (int i = 0; i < objectives.length; i++) {
            MissionObjective objective = mission.objective(i);
            objectives[i] =
                    new PublishedObjectiveView(
                            objective.id(),
                            objective.title(),
                            objectiveSatisfied[i],
                            objectiveFailed[i]);
        }
        return new PublishedMissionView(
                true, mission.id(), mission.title(), missionStatus, objectives);
    }

    /**
     * 捕获一份不可变地图快照；若占用表自上次捕获以来没有变动，则直接复用已有不可变实例。
     *
     * @return 地图快照，永不为 {@code null}
     */
    public PublishedMapView captureMapView() {
        long revision = occupancy.revision();
        if (cachedMapView == null || cachedOccupancyRevision != revision) {
            cachedMapView = new PublishedMapView(map, occupancy);
            cachedOccupancyRevision = revision;
        }
        return cachedMapView;
    }

    /**
     * 捕获一份不可变迷雾快照；若迷雾自上次捕获以来没有变动，则直接复用已有不可变实例。
     *
     * @return 迷雾快照，永不为 {@code null}
     */
    public ExploredFogOfWar captureFogView() {
        long revision = fog.revision();
        if (cachedFogSnapshot == null || cachedFogRevision != revision) {
            cachedFogSnapshot = fog.snapshot();
            cachedFogRevision = revision;
        }
        return cachedFogSnapshot;
    }

    /**
     * 单遍遍历存活单位，同时统计全部玩家的供电量与耗电量。
     *
     * @param suppliedOut 长度为 {@link #playerCount()} 的供电输出数组
     * @param consumedOut 长度为 {@link #playerCount()} 的耗电输出数组
     */
    void accumulatePower(int[] suppliedOut, int[] consumedOut) {
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (!unit.isAlive()) {
                continue;
            }
            int owner = unit.ownerId();
            UnitRules unitRules = rules.unit(unit.typeId());
            suppliedOut[owner] += unitRules.powerSupplied();
            consumedOut[owner] += unitRules.powerConsumed();
        }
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
        int terrainCells = map.cellCount();
        for (int i = 0; i < terrainCells; i++) {
            checksum.updateInt(map.terrainIdAtIndex(i));
        }
        int occupancyCells = occupancy.cellCount();
        for (int i = 0; i < occupancyCells; i++) {
            checksum.updateInt(occupancy.occupantIdAtIndex(i));
        }
        for (int playerId = 0; playerId < playerCount; playerId++) {
            checksum.updateInt(economy.resources(playerId));
            ProductionQueue queue = productionQueues[playerId];
            checksum.updateInt(queue.size());
            for (int jobIndex = 0; jobIndex < queue.size(); jobIndex++) {
                ProductionJob job = queue.job(jobIndex);
                checksum.updateInt(job.typeId());
                checksum.updateInt(job.remainingTicks());
                checksum.updateInt(job.cost());
            }
            PlacementQueue ready = placementQueues[playerId];
            checksum.updateInt(ready.size());
            for (int readyIndex = 0; readyIndex < ready.size(); readyIndex++) {
                checksum.updateInt(ready.typeId(readyIndex));
            }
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
            checksum.updateInt(unit.attackTargetId());
            checksum.updateByte(unit.isAttackMove() ? 1 : 0);
            checksum.updateInt(unit.weaponCooldown());
            checksum.updateInt(unit.oreLoad());
        }
        checksum.updateInt(projectiles.size());
        for (int i = 0; i < projectiles.size(); i++) {
            FlightProjectile projectile = projectiles.get(i);
            checksum.updateInt(projectile.id());
            checksum.updateInt(projectile.ownerId());
            checksum.updateInt(projectile.weaponTypeId());
            checksum.updateFixed16(projectile.x());
            checksum.updateFixed16(projectile.y());
            checksum.updateInt(projectile.targetId());
        }
        checksum.updateInt(nextUnitId);
        checksum.updateInt(nextProjectileId);
        checksum.updateLong(rng.state0());
        checksum.updateLong(rng.state1());
        if (mission != null) {
            checksum.updateInt(missionStatus.code());
            checksum.updateInt(mission.objectiveCount());
            for (int i = 0; i < mission.objectiveCount(); i++) {
                checksum.updateByte(objectiveSatisfied[i] ? 1 : 0);
                checksum.updateByte(objectiveFailed[i] ? 1 : 0);
            }
        }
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
                || command.cellY() == Command.NO_CELL
                || rules.unit(unit.typeId()).isStructure()) {
            return;
        }
        if (!map.inBounds(command.cellX(), command.cellY())) {
            return;
        }
        unit.clearAttack();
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
     * 应用一条 STOP 指令：取消移动、攻击与尚未到达的预定格。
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
        unit.clearAttack();
    }

    /**
     * 应用一条 ATTACK 指令：指定攻击目标并取消普通移动。目标必须存活且属于其他玩家。
     *
     * @param command 指令
     */
    private void applyAttack(Command command) {
        MobileUnit unit = findOwnedUnit(command);
        if (unit == null || command.secondaryTargetId() == Command.NO_TARGET) {
            return;
        }
        MobileUnit target = findUnit(command.secondaryTargetId());
        if (target == null || !target.isAlive() || target.ownerId() == unit.ownerId()) {
            return;
        }
        cancelReservation(unit);
        unit.clearDestination();
        unit.setAttackMove(false);
        unit.setAttackTarget(target.id());
    }

    /**
     * 应用一条 ATTACK_MOVE 指令：前往指定格，并在途中对射程内的敌对单位开火。
     *
     * @param command 指令
     */
    private void applyAttackMove(Command command) {
        MobileUnit unit = findOwnedUnit(command);
        if (unit == null
                || command.cellX() == Command.NO_CELL
                || command.cellY() == Command.NO_CELL) {
            return;
        }
        if (!map.inBounds(command.cellX(), command.cellY())) {
            return;
        }
        cancelReservation(unit);
        unit.clearAttackTarget();
        unit.setAttackMove(true);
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
     * 应用一条 PRODUCE 指令：资源足够时按经典预扣规则一次性扣费并入队。数量不大于 0 时按 1 处理。整条指令要么全部入队，要么全部忽略。
     *
     * @param command 指令
     */
    private void applyProduce(Command command) {
        if (command.playerId() >= playerCount || !rules.hasUnit(command.typeId())) {
            return;
        }
        int quantity = command.quantity() <= 0 ? 1 : command.quantity();
        UnitRules unitRules = rules.unit(command.typeId());
        long total = (long) unitRules.cost() * (long) quantity;
        if (total > Integer.MAX_VALUE) {
            return;
        }
        if (!economy.trySpend(command.playerId(), (int) total)) {
            return;
        }
        for (int i = 0; i < quantity; i++) {
            productionQueues[command.playerId()].enqueue(
                    new ProductionJob(
                            command.typeId(), unitRules.productionTicks(), unitRules.cost()));
        }
    }

    /**
     * 应用一条 CANCEL_PRODUCTION 指令：取消最后一项（或指定类型最近一项）并退还预扣费用。
     *
     * @param command 指令
     */
    private void applyCancelProduction(Command command) {
        if (command.playerId() >= playerCount) {
            return;
        }
        ProductionQueue queue = productionQueues[command.playerId()];
        ProductionJob cancelled;
        if (command.typeId() == Command.NO_TYPE) {
            cancelled = queue.cancelLast();
        } else {
            cancelled = queue.cancelLastOfType(command.typeId());
        }
        if (cancelled != null) {
            economy.credit(command.playerId(), cancelled.cost());
        }
    }

    /**
     * 应用一条 PLACE 指令：在合法单元格放置一份已完成的待放置建筑。
     *
     * <p>必须同时满足：类型是建筑、待放置队列中有该类型、占地完全在界内、地形可放置、全部单元格空闲，并且符合 {@link BuildingPlacement}
     * 记载的邻接规则。任一条件失败时忽略本指令，世界状态保持不变。
     *
     * @param command 指令
     */
    private void applyPlace(Command command) {
        if (command.playerId() >= playerCount || !rules.hasUnit(command.typeId())) {
            return;
        }
        if (command.cellX() == Command.NO_CELL || command.cellY() == Command.NO_CELL) {
            return;
        }
        UnitRules unitRules = rules.unit(command.typeId());
        if (!unitRules.isStructure()) {
            return;
        }
        PlacementQueue ready = placementQueues[command.playerId()];
        if (!ready.containsType(command.typeId())) {
            return;
        }
        int originX = command.cellX();
        int originY = command.cellY();
        int width = unitRules.footprintWidth();
        int height = unitRules.footprintHeight();
        if (!BuildingPlacement.footprintClearAndBuildable(
                map, occupancy, originX, originY, width, height)) {
            return;
        }
        if (!hasPlacementAdjacency(command.playerId(), originX, originY, width, height)) {
            return;
        }
        if (ready.consumeFirstOfType(command.typeId()) == Command.NO_TYPE) {
            return;
        }
        spawnStructure(command.playerId(), command.typeId(), originX, originY);
    }

    /**
     * 在指定西北角生成一座己方建筑，并在其为防御建筑或精炼厂时初始化自动警戒或伴随矿车。
     *
     * @param ownerId 所属玩家标识
     * @param typeId 建筑类型标识
     * @param originX 西北角 X
     * @param originY 西北角 Y
     */
    void spawnStructure(int ownerId, int typeId, int originX, int originY) {
        UnitRules unitRules = rules.unit(typeId);
        MobileUnit building =
                new MobileUnit(
                        nextUnitId,
                        ownerId,
                        typeId,
                        unitRules.maxHealth(),
                        originX,
                        originY,
                        unitRules.footprintWidth(),
                        unitRules.footprintHeight());
        if (SkirmishUnitRoles.isDefenseStructure(unitRules)) {
            building.setAttackMove(true);
        }
        BuildingPlacement.occupyFootprint(occupancy, originX, originY, unitRules, building.id());
        units.add(building);
        nextUnitId++;
        if (SkirmishUnitRoles.isRefinery(unitRules)) {
            int harvesterTypeId = SkirmishUnitRoles.harvesterTypeId(rules);
            if (harvesterTypeId != Command.NO_TYPE) {
                int[] spawnCell =
                        findNearbySpawnCell(
                                ownerId,
                                originX,
                                originY,
                                unitRules.footprintWidth(),
                                unitRules.footprintHeight(),
                                harvesterTypeId);
                if (spawnCell != null) {
                    UnitRules harvesterRules = rules.unit(harvesterTypeId);
                    MobileUnit harvester =
                            new MobileUnit(
                                    nextUnitId,
                                    ownerId,
                                    harvesterTypeId,
                                    harvesterRules.maxHealth(),
                                    spawnCell[0],
                                    spawnCell[1],
                                    harvesterRules.footprintWidth(),
                                    harvesterRules.footprintHeight());
                    BuildingPlacement.occupyFootprint(
                            occupancy, spawnCell[0], spawnCell[1], harvesterRules, harvester.id());
                    units.add(harvester);
                    nextUnitId++;
                }
            }
        }
    }

    /**
     * 在建筑外围一圈寻找可生成伴随单位的空格；若周围已满则回退到常规出生格扫描。
     *
     * @param ownerId 所属玩家
     * @param originX 建筑西北角 X
     * @param originY 建筑西北角 Y
     * @param width 建筑宽
     * @param height 建筑高
     * @param unitTypeId 待生成单位类型
     * @return {@code {cellX, cellY}}；无合法空位时为 {@code null}
     */
    private int[] findNearbySpawnCell(
            int ownerId, int originX, int originY, int width, int height, int unitTypeId) {
        int maxX = originX + width;
        int maxY = originY + height;
        for (int cellY = originY - 1; cellY <= maxY; cellY++) {
            for (int cellX = originX - 1; cellX <= maxX; cellX++) {
                if (canSpawn(cellX, cellY, unitTypeId)) {
                    return new int[] {cellX, cellY};
                }
            }
        }
        return findSpawnCell(ownerId, unitTypeId);
    }

    /**
     * 判断占地是否满足邻接规则：若该玩家已有存活建筑，则必须与其中一座正交相邻；否则必须与己方一座存活单位正交相邻。
     *
     * @param playerId 玩家标识
     * @param originX 西北角 X
     * @param originY 西北角 Y
     * @param width 宽度
     * @param height 高度
     * @return 若满足邻接规则返回 {@code true}
     */
    private boolean hasPlacementAdjacency(
            int playerId, int originX, int originY, int width, int height) {
        boolean hasStructure = false;
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (!unit.isAlive() || unit.ownerId() != playerId) {
                continue;
            }
            if (rules.unit(unit.typeId()).isStructure()) {
                hasStructure = true;
                if (BuildingPlacement.withinBuildGap(
                        originX,
                        originY,
                        width,
                        height,
                        unit.occupiedX(),
                        unit.occupiedY(),
                        unit.footprintWidth(),
                        unit.footprintHeight(),
                        BuildingPlacement.DEFAULT_BUILD_GAP)) {
                    return true;
                }
            }
        }
        if (hasStructure) {
            return false;
        }
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (!unit.isAlive() || unit.ownerId() != playerId) {
                continue;
            }
            if (BuildingPlacement.withinBuildGap(
                    originX,
                    originY,
                    width,
                    height,
                    unit.occupiedX(),
                    unit.occupiedY(),
                    unit.footprintWidth(),
                    unit.footprintHeight(),
                    BuildingPlacement.DEFAULT_BUILD_GAP)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 在移动前根据攻击或攻击移动更新目的地；若应停下来开火，则取消预定并清掉本帧的移动。
     *
     * @param unit 单位
     */
    private void prepareMovement(MobileUnit unit) {
        if (unit.isAttackMove()) {
            if (nearestHostileInRange(unit) != null) {
                // 保留目的地，只取消尚未走完的预定格，以便打完或目标离开后再继续前进。
                cancelReservation(unit);
            }
            return;
        }
        if (!unit.hasAttackTarget()) {
            return;
        }
        UnitRules unitRules = rules.unit(unit.typeId());
        if (unitRules.weaponTypeId() == UnitRules.NO_WEAPON) {
            unit.clearAttackTarget();
            return;
        }
        MobileUnit target = findUnit(unit.attackTargetId());
        if (target == null || !target.isAlive()) {
            unit.clearAttackTarget();
            cancelReservation(unit);
            unit.clearDestination();
            return;
        }
        WeaponRules weapon = rules.weapon(unitRules.weaponTypeId());
        if (MovementMath.inRange(unit.x(), unit.y(), target.x(), target.y(), weapon.range())) {
            cancelReservation(unit);
            unit.clearDestination();
            return;
        }
        int targetX = target.occupiedX();
        int targetY = target.occupiedY();
        if (unit.hasDestination() && unit.destX() == targetX && unit.destY() == targetY) {
            return;
        }
        cancelReservation(unit);
        unit.setDestination(targetX, targetY);
    }

    /**
     * 判断攻击移动单位本帧是否应该停下来开火。
     *
     * @param unit 单位
     * @return 若应暂停移动返回 {@code true}
     */
    private boolean shouldHoldForAttackMove(MobileUnit unit) {
        return unit.isAttackMove() && nearestHostileInRange(unit) != null;
    }

    /**
     * 查找指令指定的、仍存活且属于该玩家的单位。
     *
     * @param command 指令
     * @return 单位；找不到时为 {@code null}
     */
    MobileUnit findOwnedUnit(Command command) {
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
     * 按标识二分查找单位。单位列表始终按标识严格升序维护。
     *
     * @param entityId 实体标识
     * @return 单位；找不到时为 {@code null}
     */
    private MobileUnit findUnit(int entityId) {
        int low = 0;
        int high = units.size() - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            MobileUnit candidate = units.get(mid);
            int candidateId = candidate.id();
            if (candidateId == entityId) {
                return candidate;
            }
            if (candidateId < entityId) {
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return null;
    }

    /**
     * 为单位规划到当前目的地的路径。
     *
     * @param unit 单位
     * @return 路径；不可达时为空
     */
    private Optional<Path> findPathToDestination(MobileUnit unit) {
        return pathfinder.findPath(
                new PathQuery(
                        new CellRef(unit.occupiedX(), unit.occupiedY()),
                        new CellRef(unit.destX(), unit.destY()),
                        unit.typeId()));
    }

    /**
     * 若单位已经站在可接受的目标位置上，则视为到达。
     *
     * <p>目的地可进入时必须踏上目的地本身；目的地被占用或为障碍时，站在其可达邻格即为到达。该判定直接委托给 {@link
     * GridPathfinder#isStandingAtAcceptableGoal}，时间复杂度为 O(1)，不触发寻路。
     *
     * @param unit 单位
     * @return 若已到达返回 {@code true}
     */
    private boolean hasArrived(MobileUnit unit) {
        if (!unit.hasDestination() || unit.hasReservedCell()) {
            return false;
        }
        if (!unit.x().equals(Fixed16.fromInt(unit.occupiedX()))
                || !unit.y().equals(Fixed16.fromInt(unit.occupiedY()))) {
            return false;
        }
        return pathfinder.isStandingAtAcceptableGoal(
                new CellRef(unit.occupiedX(), unit.occupiedY()),
                new CellRef(unit.destX(), unit.destY()),
                unit.typeId());
    }

    /**
     * 释放尚未到达的预定格，占用格保持不变。
     *
     * @param unit 单位
     */
    void cancelReservation(MobileUnit unit) {
        if (!unit.hasReservedCell()) {
            return;
        }
        if (unit.reservedX() != unit.occupiedX() || unit.reservedY() != unit.occupiedY()) {
            occupancy.release(unit.reservedX(), unit.reservedY(), unit.id());
        }
        unit.clearReserved();
    }

    /**
     * 决定本帧应当射击的目标。
     *
     * @param unit 攻击者
     * @return 目标；没有合法目标时为 {@code null}
     */
    private MobileUnit attackTargetFor(MobileUnit unit) {
        if (unit.hasAttackTarget()) {
            MobileUnit target = findUnit(unit.attackTargetId());
            if (target == null || !target.isAlive()) {
                unit.clearAttackTarget();
                return null;
            }
            return target;
        }
        if (unit.isAttackMove()) {
            return nearestHostileInRange(unit);
        }
        return null;
    }

    /**
     * 在武器射程内选择切比雪夫距离最近、标识最小的敌对单位。
     *
     * @param unit 攻击者
     * @return 目标；没有时为 {@code null}
     */
    private MobileUnit nearestHostileInRange(MobileUnit unit) {
        UnitRules unitRules = rules.unit(unit.typeId());
        if (unitRules.weaponTypeId() == UnitRules.NO_WEAPON) {
            return null;
        }
        WeaponRules weapon = rules.weapon(unitRules.weaponTypeId());
        MobileUnit best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < units.size(); i++) {
            MobileUnit other = units.get(i);
            if (!other.isAlive() || other.ownerId() == unit.ownerId()) {
                continue;
            }
            if (!MovementMath.inRange(unit.x(), unit.y(), other.x(), other.y(), weapon.range())) {
                continue;
            }
            int distance =
                    chebyshev(
                            unit.occupiedX(),
                            unit.occupiedY(),
                            other.occupiedX(),
                            other.occupiedY());
            if (best == null
                    || distance < bestDistance
                    || (distance == bestDistance && other.id() < best.id())) {
                best = other;
                bestDistance = distance;
            }
        }
        return best;
    }

    /**
     * 推进一枚弹道。返回 {@code true} 表示它仍然存在。
     *
     * @param projectile 弹道
     * @param ticksPerSecond 逻辑帧率
     * @return 若弹道尚未命中或过期返回 {@code true}
     */
    private boolean advanceProjectile(FlightProjectile projectile, int ticksPerSecond) {
        MobileUnit target = findUnit(projectile.targetId());
        if (target == null || !target.isAlive() || target.health() <= 0) {
            return false;
        }
        WeaponRules weapon = rules.weapon(projectile.weaponTypeId());
        boolean instant = weapon.projectileSpeed().equals(Fixed16.ZERO);
        if (!instant) {
            Fixed16 speed = MovementMath.speedPerTick(weapon.projectileSpeed(), ticksPerSecond);
            Fixed16 nextX = MovementMath.approach(projectile.x(), target.x(), speed);
            Fixed16 nextY = MovementMath.approach(projectile.y(), target.y(), speed);
            projectile.setPosition(nextX, nextY);
        }
        if (instant || (projectile.x().equals(target.x()) && projectile.y().equals(target.y()))) {
            int armorTypeId = rules.unit(target.typeId()).armorTypeId();
            int damage = damageCalculator.calculate(projectile.weaponTypeId(), armorTypeId);
            target.applyDamage(damage);
            return false;
        }
        return true;
    }

    /**
     * 为指定玩家寻找可以生成单位的单元格：先试起始格，再按行主序扫描。
     *
     * @param playerId 玩家标识
     * @param unitTypeId 单位类型
     * @return {@code {x, y}}；没有空位时为 {@code null}
     */
    private int[] findSpawnCell(int playerId, int unitTypeId) {
        int startX = startingCellXs[playerId];
        int startY = startingCellYs[playerId];
        if (canSpawn(startX, startY, unitTypeId)) {
            return new int[] {startX, startY};
        }
        for (int cellY = 0; cellY < map.height(); cellY++) {
            for (int cellX = 0; cellX < map.width(); cellX++) {
                if (canSpawn(cellX, cellY, unitTypeId)) {
                    return new int[] {cellX, cellY};
                }
            }
        }
        return null;
    }

    /**
     * 判断该格是否可被指定类型占用。
     *
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @param unitTypeId 单位类型
     * @return 若可生成返回 {@code true}
     */
    private boolean canSpawn(int cellX, int cellY, int unitTypeId) {
        return map.inBounds(cellX, cellY) && passability.isPassable(cellX, cellY, unitTypeId);
    }

    /**
     * 若位移非零，则把单位朝向转向目标。
     *
     * @param unit 单位
     * @param targetX 目标 X
     * @param targetY 目标 Y
     */
    private static void faceToward(MobileUnit unit, Fixed16 targetX, Fixed16 targetY) {
        int signX = targetX.subtract(unit.x()).signum();
        int signY = targetY.subtract(unit.y()).signum();
        if (signX != 0 || signY != 0) {
            unit.setHeading(MovementMath.headingFor(signX, signY));
        }
    }

    /**
     * 计算两个单元格的切比雪夫距离。
     *
     * @param x0 起点 X
     * @param y0 起点 Y
     * @param x1 终点 X
     * @param y1 终点 Y
     * @return 距离，恒为非负
     */
    private static int chebyshev(int x0, int y0, int x1, int y1) {
        return max(abs(x0 - x1), abs(y0 - y1));
    }

    /**
     * 返回整数绝对值，并拒绝 {@link Integer#MIN_VALUE}。
     *
     * @param value 值
     * @return 绝对值
     */
    private static int abs(int value) {
        if (value == Integer.MIN_VALUE) {
            throw new ArithmeticException("无法取 Integer.MIN_VALUE 的绝对值");
        }
        return value < 0 ? -value : value;
    }

    /**
     * 合计指定玩家存活单位的供电或耗电。
     *
     * @param playerId 玩家标识
     * @param supplied 为 {@code true} 时合计供电，否则合计耗电
     * @return 合计值，恒为非负
     * @throws IllegalArgumentException 若玩家标识越界
     */
    private int sumPower(int playerId, boolean supplied) {
        if (playerId < 0 || playerId >= playerCount) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
        int total = 0;
        for (int i = 0; i < units.size(); i++) {
            MobileUnit unit = units.get(i);
            if (!unit.isAlive() || unit.ownerId() != playerId) {
                continue;
            }
            UnitRules unitRules = rules.unit(unit.typeId());
            int value = supplied ? unitRules.powerSupplied() : unitRules.powerConsumed();
            total += value;
        }
        return total;
    }

    /**
     * 返回两个整数中的较大值。
     *
     * @param left 左值
     * @param right 右值
     * @return 较大值
     */
    private static int max(int left, int right) {
        return left >= right ? left : right;
    }
}
