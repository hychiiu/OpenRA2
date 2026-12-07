package org.openra2.sim.save;

import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;
import org.openra2.core.save.GameSave;

/**
 * 本引擎第 3 版存档的内存映像。
 *
 * <p>它保存恢复一局合成对战所需的全部字段。字节布局由 {@link BinarySaveFormat} 定义。
 */
public final class BinaryGameSave implements GameSave {

    /** 仍可读取、但不写出的第 1 版格式。 */
    public static final int LEGACY_VERSION = 1;

    /** 仍可读取、但不写出的第 2 版格式。 */
    public static final int VERSION_2 = 2;

    /** 本实现写出的格式版本。 */
    public static final int VERSION = 3;

    private final int formatVersion;
    private final long tick;
    private final long checksum;
    private final long rngState0;
    private final long rngState1;
    private final int ticksPerSecond;
    private final long rulesFingerprint;
    private final long randomSeed;
    private final int startingResources;
    private final AssetId mapId;
    private final int width;
    private final int height;
    private final int[] blockedXs;
    private final int[] blockedYs;
    private final int[] terrainIds;
    private final int[] factionIds;
    private final int[] startingCellXs;
    private final int[] startingCellYs;
    private final int[] resources;
    private final SavedJob[][] jobs;
    private final SavedPlacement[][] placements;
    private final SavedUnit[] units;
    private final SavedProjectile[] projectiles;
    private final int nextUnitId;
    private final int nextProjectileId;
    private final byte[] fogExplored;
    private final byte[] fogVisible;

    /**
     * 保存全部字段。调用方应通过构建器或 {@code WorldState} 创建实例。
     *
     * @param formatVersion 格式版本，必须为正
     * @param tick 逻辑帧号，必须非负
     * @param checksum 校验和
     * @param rngState0 随机数第一段状态
     * @param rngState1 随机数第二段状态
     * @param ticksPerSecond 逻辑帧率，必须为正
     * @param rulesFingerprint 规则指纹
     * @param randomSeed 开局种子
     * @param startingResources 开局资源，必须非负
     * @param mapId 地图标识，不得为 {@code null}
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param blockedXs 障碍 X，不得为 {@code null}
     * @param blockedYs 障碍 Y，不得为 {@code null}
     * @param terrainIds 地形标识，不得为 {@code null}
     * @param factionIds 阵营标识，不得为 {@code null}
     * @param startingCellXs 起始格 X，不得为 {@code null}
     * @param startingCellYs 起始格 Y，不得为 {@code null}
     * @param resources 各玩家余额，不得为 {@code null}
     * @param jobs 各玩家生产队列，不得为 {@code null}
     * @param placements 各玩家待放置队列，不得为 {@code null}
     * @param units 单位，不得为 {@code null}
     * @param projectiles 弹道，不得为 {@code null}
     * @param nextUnitId 下一个单位标识，必须为正
     * @param nextProjectileId 下一个弹道标识，必须为正
     * @param fogExplored 已探索位图，不得为 {@code null}
     * @param fogVisible 当前可见位图，不得为 {@code null}
     * @throws NullPointerException 若标识、数组或位图为 {@code null}
     * @throws IllegalArgumentException 若版本、帧号、尺寸、数量或其他字段不合法
     */
    public BinaryGameSave(
            int formatVersion,
            long tick,
            long checksum,
            long rngState0,
            long rngState1,
            int ticksPerSecond,
            long rulesFingerprint,
            long randomSeed,
            int startingResources,
            AssetId mapId,
            int width,
            int height,
            int[] blockedXs,
            int[] blockedYs,
            int[] terrainIds,
            int[] factionIds,
            int[] startingCellXs,
            int[] startingCellYs,
            int[] resources,
            SavedJob[][] jobs,
            SavedPlacement[][] placements,
            SavedUnit[] units,
            SavedProjectile[] projectiles,
            int nextUnitId,
            int nextProjectileId,
            byte[] fogExplored,
            byte[] fogVisible) {
        if (formatVersion <= 0) {
            throw new IllegalArgumentException("格式版本必须为正: " + formatVersion);
        }
        if (tick < 0L) {
            throw new IllegalArgumentException("逻辑帧号必须非负: " + tick);
        }
        if (ticksPerSecond <= 0) {
            throw new IllegalArgumentException("逻辑帧率必须为正: " + ticksPerSecond);
        }
        if (startingResources < 0) {
            throw new IllegalArgumentException("初始资源必须非负: " + startingResources);
        }
        this.formatVersion = formatVersion;
        this.tick = tick;
        this.checksum = checksum;
        this.rngState0 = rngState0;
        this.rngState1 = rngState1;
        this.ticksPerSecond = ticksPerSecond;
        this.rulesFingerprint = rulesFingerprint;
        this.randomSeed = randomSeed;
        this.startingResources = startingResources;
        this.mapId = Objects.requireNonNull(mapId, "mapId");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图尺寸必须为正: " + width + "x" + height);
        }
        this.width = width;
        this.height = height;
        this.blockedXs = copy(blockedXs, "blockedXs");
        this.blockedYs = copy(blockedYs, "blockedYs");
        if (this.blockedXs.length != this.blockedYs.length) {
            throw new IllegalArgumentException("障碍坐标数组长度必须一致");
        }
        this.terrainIds = copy(terrainIds, "terrainIds");
        if (this.terrainIds.length != width * height) {
            throw new IllegalArgumentException("地形数组长度必须等于宽乘高");
        }
        this.factionIds = copy(factionIds, "factionIds");
        this.startingCellXs = copy(startingCellXs, "startingCellXs");
        this.startingCellYs = copy(startingCellYs, "startingCellYs");
        this.resources = copy(resources, "resources");
        int players = this.factionIds.length;
        if (players < 1
                || this.startingCellXs.length != players
                || this.startingCellYs.length != players
                || this.resources.length != players) {
            throw new IllegalArgumentException("玩家相关数组长度必须一致且至少为 1");
        }
        Objects.requireNonNull(jobs, "jobs");
        if (jobs.length != players) {
            throw new IllegalArgumentException("生产队列数组长度必须等于玩家数量");
        }
        this.jobs = new SavedJob[players][];
        for (int i = 0; i < players; i++) {
            this.jobs[i] = copyJobs(jobs[i]);
        }
        Objects.requireNonNull(placements, "placements");
        if (placements.length != players) {
            throw new IllegalArgumentException("待放置队列数组长度必须等于玩家数量");
        }
        this.placements = new SavedPlacement[players][];
        for (int i = 0; i < players; i++) {
            this.placements[i] = copyPlacements(placements[i]);
        }
        this.units = copyUnits(units);
        this.projectiles = copyProjectiles(projectiles);
        if (nextUnitId <= 0 || nextProjectileId <= 0) {
            throw new IllegalArgumentException("下一个标识必须为正");
        }
        this.nextUnitId = nextUnitId;
        this.nextProjectileId = nextProjectileId;
        this.fogExplored = copy(fogExplored, "fogExplored");
        this.fogVisible = copy(fogVisible, "fogVisible");
        int fogSize = players * width * height;
        if (this.fogExplored.length != fogSize || this.fogVisible.length != fogSize) {
            throw new IllegalArgumentException("迷雾位图长度必须等于玩家数量乘以单元格数");
        }
    }

    @Override
    public int formatVersion() {
        return formatVersion;
    }

    @Override
    public long tick() {
        return tick;
    }

    @Override
    public long checksum() {
        return checksum;
    }

    @Override
    public long rngState0() {
        return rngState0;
    }

    @Override
    public long rngState1() {
        return rngState1;
    }

    /**
     * 返回逻辑帧率。
     *
     * @return 每秒逻辑帧数
     */
    public int ticksPerSecond() {
        return ticksPerSecond;
    }

    /**
     * 返回规则指纹。
     *
     * @return 指纹
     */
    public long rulesFingerprint() {
        return rulesFingerprint;
    }

    /**
     * 返回开局随机种子。
     *
     * @return 种子
     */
    public long randomSeed() {
        return randomSeed;
    }

    /**
     * 返回开局每名玩家的初始资源。
     *
     * @return 初始资源
     */
    public int startingResources() {
        return startingResources;
    }

    /**
     * 返回地图标识。
     *
     * @return 标识，永不为 {@code null}
     */
    public AssetId mapId() {
        return mapId;
    }

    /**
     * 返回地图宽度。
     *
     * @return 宽度
     */
    public int width() {
        return width;
    }

    /**
     * 返回地图高度。
     *
     * @return 高度
     */
    public int height() {
        return height;
    }

    /**
     * 返回障碍格 X 坐标副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public int[] blockedXs() {
        return blockedXs.clone();
    }

    /**
     * 返回障碍格 Y 坐标副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public int[] blockedYs() {
        return blockedYs.clone();
    }

    /**
     * 返回地形标识副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public int[] terrainIds() {
        return terrainIds.clone();
    }

    /**
     * 返回阵营标识副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public int[] factionIds() {
        return factionIds.clone();
    }

    /**
     * 返回起始格 X 副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public int[] startingCellXs() {
        return startingCellXs.clone();
    }

    /**
     * 返回起始格 Y 副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public int[] startingCellYs() {
        return startingCellYs.clone();
    }

    /**
     * 返回各玩家资源余额副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public int[] resources() {
        return resources.clone();
    }

    /**
     * 返回指定玩家的生产任务副本。
     *
     * @param playerId 玩家标识
     * @return 任务数组，永不为 {@code null}
     * @throws IllegalArgumentException 若玩家标识越界
     */
    public SavedJob[] jobs(int playerId) {
        if (playerId < 0 || playerId >= jobs.length) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
        return jobs[playerId].clone();
    }

    /**
     * 返回指定玩家的待放置建筑副本。
     *
     * @param playerId 玩家标识
     * @return 待放置数组，永不为 {@code null}
     * @throws IllegalArgumentException 若玩家标识越界
     */
    public SavedPlacement[] placements(int playerId) {
        if (playerId < 0 || playerId >= placements.length) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
        return placements[playerId].clone();
    }

    /**
     * 返回玩家数量。
     *
     * @return 玩家数量
     */
    public int playerCount() {
        return factionIds.length;
    }

    /**
     * 返回单位副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public SavedUnit[] units() {
        return units.clone();
    }

    /**
     * 返回弹道副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public SavedProjectile[] projectiles() {
        return projectiles.clone();
    }

    /**
     * 返回下一个单位标识。
     *
     * @return 标识
     */
    public int nextUnitId() {
        return nextUnitId;
    }

    /**
     * 返回下一个弹道标识。
     *
     * @return 标识
     */
    public int nextProjectileId() {
        return nextProjectileId;
    }

    /**
     * 返回已探索位图副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public byte[] fogExplored() {
        return fogExplored.clone();
    }

    /**
     * 返回当前可见位图副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public byte[] fogVisible() {
        return fogVisible.clone();
    }

    /**
     * 一份已完成、等待放置的建筑。
     *
     * @param typeId 建筑类型标识
     */
    public record SavedPlacement(int typeId) {}

    /**
     * 一份已保存的生产任务。
     *
     * @param typeId 单位类型标识
     * @param remainingTicks 剩余逻辑帧，必须非负
     * @param cost 已预扣费用，必须非负
     */
    public record SavedJob(int typeId, int remainingTicks, int cost) {

        /**
         * 校验字段。
         *
         * @throws IllegalArgumentException 若剩余帧数或费用为负
         */
        public SavedJob {
            if (remainingTicks < 0) {
                throw new IllegalArgumentException("剩余帧数必须非负: " + remainingTicks);
            }
            if (cost < 0) {
                throw new IllegalArgumentException("费用必须非负: " + cost);
            }
        }
    }

    /**
     * 一份已保存的单位状态。
     *
     * @param id 实体标识，必须非负
     * @param ownerId 所属玩家，必须非负
     * @param typeId 单位类型
     * @param x 世界 X，不得为 {@code null}
     * @param y 世界 Y，不得为 {@code null}
     * @param heading 朝向，不得为 {@code null}
     * @param health 生命值，必须非负
     * @param maxHealth 生命值上限，必须为正
     * @param alive 是否存活
     * @param occupiedX 占用格 X
     * @param occupiedY 占用格 Y
     * @param reservedX 预定格 X
     * @param reservedY 预定格 Y
     * @param destX 目的地 X
     * @param destY 目的地 Y
     * @param attackTargetId 攻击目标
     * @param attackMove 是否攻击移动
     * @param weaponCooldown 武器冷却，必须非负
     * @param oreLoad 载矿量，必须非负
     */
    public record SavedUnit(
            int id,
            int ownerId,
            int typeId,
            Fixed16 x,
            Fixed16 y,
            Angle heading,
            int health,
            int maxHealth,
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

        /**
         * 兼容第 1/2 版存档的单位构造器（载矿量默认置 0）。
         *
         * @param id 实体标识，必须非负
         * @param ownerId 所属玩家，必须非负
         * @param typeId 单位类型
         * @param x 世界 X，不得为 {@code null}
         * @param y 世界 Y，不得为 {@code null}
         * @param heading 朝向，不得为 {@code null}
         * @param health 生命值，必须非负
         * @param maxHealth 生命值上限，必须为正
         * @param alive 是否存活
         * @param occupiedX 占用格 X
         * @param occupiedY 占用格 Y
         * @param reservedX 预定格 X
         * @param reservedY 预定格 Y
         * @param destX 目的地 X
         * @param destY 目的地 Y
         * @param attackTargetId 攻击目标
         * @param attackMove 是否攻击移动
         * @param weaponCooldown 武器冷却，必须非负
         */
        public SavedUnit(
                int id,
                int ownerId,
                int typeId,
                Fixed16 x,
                Fixed16 y,
                Angle heading,
                int health,
                int maxHealth,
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
            this(
                    id,
                    ownerId,
                    typeId,
                    x,
                    y,
                    heading,
                    health,
                    maxHealth,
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
         * 校验字段。
         *
         * @throws NullPointerException 若坐标或朝向为 {@code null}
         * @throws IllegalArgumentException 若标识、生命值、冷却或载矿量约束被打破
         */
        public SavedUnit {
            Objects.requireNonNull(x, "x");
            Objects.requireNonNull(y, "y");
            Objects.requireNonNull(heading, "heading");
            if (id < 0) {
                throw new IllegalArgumentException("实体标识必须非负: " + id);
            }
            if (ownerId < 0) {
                throw new IllegalArgumentException("玩家标识必须非负: " + ownerId);
            }
            if (maxHealth <= 0) {
                throw new IllegalArgumentException("生命值上限必须为正: " + maxHealth);
            }
            if (health < 0) {
                throw new IllegalArgumentException("生命值必须非负: " + health);
            }
            if (weaponCooldown < 0) {
                throw new IllegalArgumentException("冷却必须非负: " + weaponCooldown);
            }
            if (oreLoad < 0) {
                throw new IllegalArgumentException("载矿量必须非负: " + oreLoad);
            }
        }
    }

    /**
     * 一份已保存的弹道状态。
     *
     * @param id 弹道标识，必须非负
     * @param ownerId 发射者玩家，必须非负
     * @param weaponTypeId 武器类型
     * @param x 世界 X，不得为 {@code null}
     * @param y 世界 Y，不得为 {@code null}
     * @param targetId 目标标识
     */
    public record SavedProjectile(
            int id, int ownerId, int weaponTypeId, Fixed16 x, Fixed16 y, int targetId) {

        /**
         * 校验字段。
         *
         * @throws NullPointerException 若坐标为 {@code null}
         * @throws IllegalArgumentException 若标识为负
         */
        public SavedProjectile {
            Objects.requireNonNull(x, "x");
            Objects.requireNonNull(y, "y");
            if (id < 0) {
                throw new IllegalArgumentException("弹道标识必须非负: " + id);
            }
            if (ownerId < 0) {
                throw new IllegalArgumentException("玩家标识必须非负: " + ownerId);
            }
        }
    }

    /**
     * 复制整数数组。
     *
     * @param source 源数组
     * @param name 字段名
     * @return 副本
     */
    private static int[] copy(int[] source, String name) {
        return Objects.requireNonNull(source, name).clone();
    }

    /**
     * 复制字节数组。
     *
     * @param source 源数组
     * @param name 字段名
     * @return 副本
     */
    private static byte[] copy(byte[] source, String name) {
        return Objects.requireNonNull(source, name).clone();
    }

    /**
     * 复制生产任务数组。
     *
     * @param source 源数组
     * @return 副本
     */
    private static SavedJob[] copyJobs(SavedJob[] source) {
        Objects.requireNonNull(source, "jobs");
        SavedJob[] copy = new SavedJob[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = Objects.requireNonNull(source[i], "job");
        }
        return copy;
    }

    /**
     * 复制待放置数组。
     *
     * @param source 源数组
     * @return 副本
     */
    private static SavedPlacement[] copyPlacements(SavedPlacement[] source) {
        Objects.requireNonNull(source, "placements");
        SavedPlacement[] copy = new SavedPlacement[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = Objects.requireNonNull(source[i], "placement");
        }
        return copy;
    }

    /**
     * 复制单位数组。
     *
     * @param source 源数组
     * @return 副本
     */
    private static SavedUnit[] copyUnits(SavedUnit[] source) {
        Objects.requireNonNull(source, "units");
        SavedUnit[] copy = new SavedUnit[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = Objects.requireNonNull(source[i], "unit");
        }
        return copy;
    }

    /**
     * 复制弹道数组。
     *
     * @param source 源数组
     * @return 副本
     */
    private static SavedProjectile[] copyProjectiles(SavedProjectile[] source) {
        Objects.requireNonNull(source, "projectiles");
        SavedProjectile[] copy = new SavedProjectile[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = Objects.requireNonNull(source[i], "projectile");
        }
        return copy;
    }
}
