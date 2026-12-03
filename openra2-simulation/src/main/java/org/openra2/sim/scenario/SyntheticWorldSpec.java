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
        this.mapId = Objects.requireNonNull(mapId, "mapId");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图尺寸必须为正: " + width + "x" + height);
        }
        Objects.requireNonNull(factionIds, "factionIds");
        Objects.requireNonNull(startingCellXs, "startingCellXs");
        Objects.requireNonNull(startingCellYs, "startingCellYs");
        if (factionIds.length < 1) {
            throw new IllegalArgumentException("玩家数量至少为 1");
        }
        if (startingCellXs.length != factionIds.length
                || startingCellYs.length != factionIds.length) {
            throw new IllegalArgumentException("起始格数组长度必须等于玩家数量");
        }
        this.width = width;
        this.height = height;
        this.factionIds = Arrays.copyOf(factionIds, factionIds.length);
        this.startingCellXs = Arrays.copyOf(startingCellXs, startingCellXs.length);
        this.startingCellYs = Arrays.copyOf(startingCellYs, startingCellYs.length);
        for (int playerId = 0; playerId < this.factionIds.length; playerId++) {
            int cellX = this.startingCellXs[playerId];
            int cellY = this.startingCellYs[playerId];
            if (cellX < 0 || cellX >= width || cellY < 0 || cellY >= height) {
                throw new IllegalArgumentException(
                        "玩家 " + playerId + " 的起始格越界: " + cellX + "," + cellY);
            }
        }
        this.randomSeed = randomSeed;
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
