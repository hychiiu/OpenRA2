package org.openra2.sim.world;

import java.util.Arrays;
import java.util.Objects;
import org.openra2.core.api.FogView;

/**
 * 按玩家分别记录探索与当前可见性的战争迷雾。
 *
 * <p>本节点没有视野扫描系统，加载时把全部单元格标记为已探索且当前可见，因此快照中的迷雾是「全图可见」的诚实默认状态，而不是未实现的占位。{@link
 * #clearCurrentVisibility(int)} 与 {@link #reveal(int, int, int)} 按契约更新状态，只是本节点的阶段表不会调用它们。
 */
public final class ExploredFogOfWar implements FogOfWar, FogView {

    private final int playerCount;
    private final int width;
    private final int height;
    private final byte[] explored;
    private final byte[] visible;
    private byte[] scratchVisible;
    private long revision;

    /**
     * 构造一份全图已探索且当前可见的迷雾表。
     *
     * @param playerCount 玩家数量，必须为正
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @throws IllegalArgumentException 若任一尺寸不是正数
     */
    public ExploredFogOfWar(int playerCount, int width, int height) {
        this(playerCount, width, height, true);
    }

    /**
     * 构造全部单元格初始为未探索且不可见的黑幕状态，供每帧确定性视野扫描逐步揭示。
     *
     * @param playerCount 玩家数量，必须为正
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @return 初始化为全黑幕的迷雾对象，永不为 {@code null}
     * @throws IllegalArgumentException 若任一尺寸不是正数
     */
    public static ExploredFogOfWar shrouded(int playerCount, int width, int height) {
        return new ExploredFogOfWar(playerCount, width, height, false);
    }

    /** 按需以全明或全黑幕初始化探索与可见位图。 */
    private ExploredFogOfWar(int playerCount, int width, int height, boolean initiallyRevealed) {
        if (playerCount <= 0 || width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "玩家数量与地图尺寸必须为正: players=" + playerCount + ", size=" + width + "x" + height);
        }
        this.playerCount = playerCount;
        this.width = width;
        this.height = height;
        int size = playerCount * width * height;
        this.explored = new byte[size];
        this.visible = new byte[size];
        if (initiallyRevealed) {
            Arrays.fill(this.explored, (byte) 1);
            Arrays.fill(this.visible, (byte) 1);
        }
        this.revision = 0L;
    }

    /**
     * 用已有位图构造迷雾，供快照复制使用。
     *
     * @param playerCount 玩家数量，必须为正
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param explored 已探索标记，不得为 {@code null}
     * @param visible 当前可见标记，不得为 {@code null}
     */
    private ExploredFogOfWar(
            int playerCount, int width, int height, byte[] explored, byte[] visible) {
        this.playerCount = playerCount;
        this.width = width;
        this.height = height;
        this.explored = explored;
        this.visible = visible;
        this.revision = 0L;
    }

    /**
     * 用已复制的探索与可见位图构造迷雾，供存档恢复使用。
     *
     * @param playerCount 玩家数量，必须为正
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param explored 已探索标记，不得为 {@code null}
     * @param visible 当前可见标记，不得为 {@code null}
     * @return 迷雾，永不为 {@code null}
     * @throws NullPointerException 若任一位图为 {@code null}
     * @throws IllegalArgumentException 若尺寸或位图长度不合法
     */
    public static ExploredFogOfWar fromBits(
            int playerCount, int width, int height, byte[] explored, byte[] visible) {
        if (playerCount <= 0 || width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "玩家数量与地图尺寸必须为正: players=" + playerCount + ", size=" + width + "x" + height);
        }
        Objects.requireNonNull(explored, "explored");
        Objects.requireNonNull(visible, "visible");
        int size = playerCount * width * height;
        if (explored.length != size || visible.length != size) {
            throw new IllegalArgumentException("迷雾位图长度必须等于玩家数量乘以单元格数");
        }
        return new ExploredFogOfWar(
                playerCount,
                width,
                height,
                Arrays.copyOf(explored, explored.length),
                Arrays.copyOf(visible, visible.length));
    }

    /**
     * 返回迷雾修订版本号。每次探索或可见性变化都会递增，供快照复用判断。
     *
     * @return 修订版本号，恒为非负
     */
    public long revision() {
        return revision;
    }

    /**
     * 复制一份只读快照，之后对本实例的写入不会影响副本。
     *
     * @return 快照，永不为 {@code null}
     */
    public ExploredFogOfWar snapshot() {
        return new ExploredFogOfWar(
                playerCount,
                width,
                height,
                Arrays.copyOf(explored, explored.length),
                Arrays.copyOf(visible, visible.length));
    }

    /** 开始本帧全玩家当前可见性重算，清空复用缓冲。 */
    public void beginVisibilityPass() {
        if (scratchVisible == null) {
            scratchVisible = new byte[visible.length];
        } else {
            Arrays.fill(scratchVisible, (byte) 0);
        }
    }

    /**
     * 在当前可见性重算过程中将指定玩家视野内的单元格标记为可见。
     *
     * @param playerId 玩家标识
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     */
    public void markVisible(int playerId, int cellX, int cellY) {
        if (scratchVisible == null) {
            beginVisibilityPass();
        }
        scratchVisible[index(playerId, cellX, cellY)] = 1;
    }

    /** 提交本帧可见性重算结果，同步更新探索位图，并仅在实际发生变化时递增修订版本号。 */
    public void commitVisibilityPass() {
        if (scratchVisible == null) {
            return;
        }
        boolean changed = false;
        for (int i = 0; i < visible.length; i++) {
            byte nextVisible = scratchVisible[i];
            if (visible[i] != nextVisible) {
                visible[i] = nextVisible;
                changed = true;
            }
            if (nextVisible != 0 && explored[i] == 0) {
                explored[i] = 1;
                changed = true;
            }
        }
        if (changed) {
            revision++;
        }
    }

    @Override
    public boolean isExplored(int playerId, int cellX, int cellY) {
        return explored[index(playerId, cellX, cellY)] != 0;
    }

    @Override
    public boolean isVisible(int playerId, int cellX, int cellY) {
        return visible[index(playerId, cellX, cellY)] != 0;
    }

    @Override
    public void reveal(int playerId, int cellX, int cellY) {
        int index = index(playerId, cellX, cellY);
        if (explored[index] != 1 || visible[index] != 1) {
            explored[index] = 1;
            visible[index] = 1;
            revision++;
        }
    }

    @Override
    public void clearCurrentVisibility(int playerId) {
        checkPlayer(playerId);
        int start = playerId * width * height;
        int end = start + width * height;
        Arrays.fill(visible, start, end, (byte) 0);
        revision++;
    }

    /**
     * 把坐标与玩家转换为数组下标。
     *
     * @param playerId 玩家标识
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 下标
     */
    private int index(int playerId, int cellX, int cellY) {
        checkPlayer(playerId);
        if (cellX < 0 || cellX >= width || cellY < 0 || cellY >= height) {
            throw new IllegalArgumentException("单元格越界: " + cellX + "," + cellY);
        }
        return (playerId * height + cellY) * width + cellX;
    }

    /**
     * 校验玩家标识。
     *
     * @param playerId 玩家标识
     */
    private void checkPlayer(int playerId) {
        if (playerId < 0 || playerId >= playerCount) {
            throw new IllegalArgumentException("玩家标识越界: " + playerId);
        }
    }

    /**
     * 复制已探索位图，供存档使用。
     *
     * @return 副本，永不为 {@code null}
     */
    public byte[] copyExplored() {
        return Arrays.copyOf(explored, explored.length);
    }

    /**
     * 复制当前可见位图，供存档使用。
     *
     * @return 副本，永不为 {@code null}
     */
    public byte[] copyVisible() {
        return Arrays.copyOf(visible, visible.length);
    }
}
