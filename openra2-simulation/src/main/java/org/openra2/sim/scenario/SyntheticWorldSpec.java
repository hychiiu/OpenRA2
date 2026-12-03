package org.openra2.sim.scenario;

import java.util.Arrays;
import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.api.WorldSpec;

/**
 * 本节点使用的合成世界规格。
 *
 * <p>地图尺寸、起始格和随机数种子都写在本对象里，{@link #mapId()} 只是内置合成地图的逻辑标识，不对应任何原版地图文件。{@link
 * org.openra2.sim.DeterministicSimulation} 在本节点只接受本类型。
 */
public final class SyntheticWorldSpec implements WorldSpec {

    /** 内置合成地图的逻辑标识。 */
    public static final AssetId MAP_ID = AssetId.of(AssetKind.TMP, "synthetic-minimal");

    /** 默认地图宽度（单元格）。 */
    public static final int DEFAULT_WIDTH = 5;

    /** 默认地图高度（单元格）。 */
    public static final int DEFAULT_HEIGHT = 5;

    /** 默认确定性种子。 */
    public static final long DEFAULT_SEED = 0x4F50454E524132L;

    private final AssetId mapId;
    private final int width;
    private final int height;
    private final int[] factionIds;
    private final int[] startingCellXs;
    private final int[] startingCellYs;
    private final long randomSeed;
    private final int startingResources;
    private final int[] blockedXs;
    private final int[] blockedYs;

    /**
     * 构造一份完整的合成规格。
     *
     * @param mapId 地图逻辑标识，不得为 {@code null}
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param factionIds 各玩家阵营标识，长度即为玩家数量，不得为 {@code null} 或空
     * @param startingCellXs 各玩家起始单元格 X，长度必须与玩家数量一致，不得为 {@code null}
     * @param startingCellYs 各玩家起始单元格 Y，长度必须与玩家数量一致，不得为 {@code null}
     * @param randomSeed 确定性随机数种子
     * @throws NullPointerException 若标识或数组为 {@code null}
     * @throws IllegalArgumentException 若尺寸、玩家数量或起始格不合法
     */
    public SyntheticWorldSpec(
            AssetId mapId,
            int width,
            int height,
            int[] factionIds,
            int[] startingCellXs,
            int[] startingCellYs,
            long randomSeed) {
        this(
                mapId,
                width,
                height,
                factionIds,
                startingCellXs,
                startingCellYs,
                randomSeed,
                0,
                new int[0],
                new int[0]);
    }

    /**
     * 构造包含起始资源与障碍格的合成规格。
     *
     * @param mapId 地图逻辑标识，不得为 {@code null}
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param factionIds 各玩家阵营标识，长度即为玩家数量，不得为 {@code null} 或空
     * @param startingCellXs 各玩家起始单元格 X，不得为 {@code null}
     * @param startingCellYs 各玩家起始单元格 Y，不得为 {@code null}
     * @param randomSeed 确定性随机数种子
     * @param startingResources 每名玩家的初始资源，必须为非负
     * @param blockedXs 障碍格 X 坐标，不得为 {@code null}
     * @param blockedYs 障碍格 Y 坐标，不得为 {@code null}
     * @throws NullPointerException 若标识或数组为 {@code null}
     * @throws IllegalArgumentException 若尺寸、玩家、资源或障碍不合法
     */
    public SyntheticWorldSpec(
            AssetId mapId,
            int width,
            int height,
            int[] factionIds,
            int[] startingCellXs,
            int[] startingCellYs,
            long randomSeed,
            int startingResources,
            int[] blockedXs,
            int[] blockedYs) {
        this.mapId = Objects.requireNonNull(mapId, "mapId");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图尺寸必须为正: " + width + "x" + height);
        }
        Objects.requireNonNull(factionIds, "factionIds");
        Objects.requireNonNull(startingCellXs, "startingCellXs");
        Objects.requireNonNull(startingCellYs, "startingCellYs");
        Objects.requireNonNull(blockedXs, "blockedXs");
        Objects.requireNonNull(blockedYs, "blockedYs");
        if (factionIds.length < 1) {
            throw new IllegalArgumentException("玩家数量至少为 1");
        }
        if (startingCellXs.length != factionIds.length
                || startingCellYs.length != factionIds.length) {
            throw new IllegalArgumentException("起始格数组长度必须等于玩家数量");
        }
        if (startingResources < 0) {
            throw new IllegalArgumentException("初始资源必须非负: " + startingResources);
        }
        if (blockedXs.length != blockedYs.length) {
            throw new IllegalArgumentException("障碍坐标数组长度必须一致");
        }
        this.width = width;
        this.height = height;
        this.factionIds = Arrays.copyOf(factionIds, factionIds.length);
        this.startingCellXs = Arrays.copyOf(startingCellXs, startingCellXs.length);
        this.startingCellYs = Arrays.copyOf(startingCellYs, startingCellYs.length);
        this.randomSeed = randomSeed;
        this.startingResources = startingResources;
        this.blockedXs = Arrays.copyOf(blockedXs, blockedXs.length);
        this.blockedYs = Arrays.copyOf(blockedYs, blockedYs.length);
        for (int playerId = 0; playerId < this.factionIds.length; playerId++) {
            int cellX = this.startingCellXs[playerId];
            int cellY = this.startingCellYs[playerId];
            if (cellX < 0 || cellX >= width || cellY < 0 || cellY >= height) {
                throw new IllegalArgumentException(
                        "玩家 " + playerId + " 的起始格越界: " + cellX + "," + cellY);
            }
        }
        for (int i = 0; i < this.blockedXs.length; i++) {
            int cellX = this.blockedXs[i];
            int cellY = this.blockedYs[i];
            if (cellX < 0 || cellX >= width || cellY < 0 || cellY >= height) {
                throw new IllegalArgumentException("障碍格越界: " + cellX + "," + cellY);
            }
        }
    }

    /**
     * 返回默认 5×5、单玩家、起始格 (1, 1) 的规格。
     *
     * @return 规格，永不为 {@code null}
     */
    public static SyntheticWorldSpec standard() {
        return new SyntheticWorldSpec(
                MAP_ID,
                DEFAULT_WIDTH,
                DEFAULT_HEIGHT,
                new int[] {0},
                new int[] {1},
                new int[] {1},
                DEFAULT_SEED);
    }

    /**
     * 返回地图宽度。
     *
     * @return 宽度，恒为正
     */

    /**
     * 返回 5×5、两名玩家分别在 (1, 1) 与 (3, 1) 的规格，用于对射测试。
     *
     * @return 规格，永不为 {@code null}
     */
    public static SyntheticWorldSpec twoPlayers() {
        return new SyntheticWorldSpec(
                MAP_ID,
                DEFAULT_WIDTH,
                DEFAULT_HEIGHT,
                new int[] {0, 1},
                new int[] {1, 3},
                new int[] {1, 1},
                DEFAULT_SEED,
                0,
                new int[0],
                new int[0]);
    }

    /**
     * 返回带有初始资源的默认单玩家规格。
     *
     * @param startingResources 初始资源，必须为非负
     * @return 规格，永不为 {@code null}
     * @throws IllegalArgumentException 若资源为负
     */
    public static SyntheticWorldSpec withResources(int startingResources) {
        return new SyntheticWorldSpec(
                MAP_ID,
                DEFAULT_WIDTH,
                DEFAULT_HEIGHT,
                new int[] {0},
                new int[] {1},
                new int[] {1},
                DEFAULT_SEED,
                startingResources,
                new int[0],
                new int[0]);
    }

    /** 默认放置场景中发电厂占地西北角 X。 */
    public static final int POWER_PLANT_ORIGIN_X = 2;

    /** 默认放置场景中发电厂占地西北角 Y。 */
    public static final int POWER_PLANT_ORIGIN_Y = 1;

    /** 默认放置场景中兵营占地西北角 X。 */
    public static final int BARRACKS_ORIGIN_X = 4;

    /** 默认放置场景中兵营占地西北角 Y。 */
    public static final int BARRACKS_ORIGIN_Y = 1;

    /**
     * 返回 12×12、起始格 (1, 1)、带有足够资源建造合成发电厂与兵营的单玩家规格。
     *
     * @return 规格，永不为 {@code null}
     */
    public static SyntheticWorldSpec placement() {
        return placement(
                SyntheticRules.POWER_PLANT_COST
                        + SyntheticRules.BARRACKS_COST
                        + SyntheticRules.SOLDIER_COST);
    }

    /**
     * 返回 12×12、起始格 (1, 1)、带有指定初始资源的单玩家放置规格。
     *
     * @param startingResources 初始资源，必须为非负
     * @return 规格，永不为 {@code null}
     * @throws IllegalArgumentException 若资源为负
     */
    public static SyntheticWorldSpec placement(int startingResources) {
        if (startingResources < 0) {
            throw new IllegalArgumentException("初始资源不能为负: " + startingResources);
        }
        return new SyntheticWorldSpec(
                MAP_ID,
                12,
                12,
                new int[] {0},
                new int[] {1},
                new int[] {1},
                DEFAULT_SEED,
                startingResources,
                new int[0],
                new int[0]);
    }

    /**
     * 返回 8×8、在 x=3 处有一堵不完全封死的墙的规格，用于绕障寻路。
     *
     * <p>墙占据 (3, 0) 到 (3, 5)，起点 (1, 3)、终点一侧的 (5, 3) 必须绕到 y=6 才能通过。
     *
     * @return 规格，永不为 {@code null}
     */
    public static SyntheticWorldSpec walled() {
        int[] blockedXs = new int[6];
        int[] blockedYs = new int[6];
        for (int i = 0; i < 6; i++) {
            blockedXs[i] = 3;
            blockedYs[i] = i;
        }
        return new SyntheticWorldSpec(
                MAP_ID,
                8,
                8,
                new int[] {0},
                new int[] {1},
                new int[] {3},
                DEFAULT_SEED,
                0,
                blockedXs,
                blockedYs);
    }

    /**
     * 返回地图宽度。
     *
     * @return 宽度，恒为正
     */
    public int width() {
        return width;
    }

    /**
     * 返回地图高度。
     *
     * @return 高度，恒为正
     */
    public int height() {
        return height;
    }

    @Override
    public AssetId mapId() {
        return mapId;
    }

    @Override
    public int playerCount() {
        return factionIds.length;
    }

    @Override
    public int factionId(int playerId) {
        checkPlayer(playerId);
        return factionIds[playerId];
    }

    @Override
    public int startingCellX(int playerId) {
        checkPlayer(playerId);
        return startingCellXs[playerId];
    }

    @Override
    public int startingCellY(int playerId) {
        checkPlayer(playerId);
        return startingCellYs[playerId];
    }

    @Override
    public long randomSeed() {
        return randomSeed;
    }

    /**
     * 返回每名玩家的初始资源。
     *
     * @return 初始资源，恒为非负
     */
    public int startingResources() {
        return startingResources;
    }

    /**
     * 返回障碍格的 X 坐标副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public int[] blockedXs() {
        return Arrays.copyOf(blockedXs, blockedXs.length);
    }

    /**
     * 返回障碍格的 Y 坐标副本。
     *
     * @return 数组，永不为 {@code null}
     */
    public int[] blockedYs() {
        return Arrays.copyOf(blockedYs, blockedYs.length);
    }

    /**
     * 校验玩家标识。
     *
     * @param playerId 玩家标识
     */
    private void checkPlayer(int playerId) {
        if (playerId < 0 || playerId >= factionIds.length) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
    }
}
