package org.openra2.core.clock;

/**
 * 固定频率的逻辑帧时钟。
 *
 * <p>默认频率为 {@link #DEFAULT_TICKS_PER_SECOND}（30Hz）。模拟按整逻辑帧推进，不得使用可变 {@code deltaTime}
 * 计算战斗、移动或寻路。墙钟对齐只使用 {@link #nanosPerTick()} 给出的整纳秒近似，该值不进入模拟状态。
 *
 * <p>本类型不是线程安全的，由模拟线程独占推进。
 */
public final class GameClock {

    /** 默认逻辑帧率，每秒 30 帧。 */
    public static final int DEFAULT_TICKS_PER_SECOND = 30;

    private final int ticksPerSecond;
    private long tick;

    /** 以默认 30Hz、第 0 帧构造时钟。 */
    public GameClock() {
        this(DEFAULT_TICKS_PER_SECOND, 0L);
    }

    /**
     * 以指定频率、第 0 帧构造时钟。
     *
     * @param ticksPerSecond 每秒逻辑帧数，必须为正
     * @throws IllegalArgumentException 若 {@code ticksPerSecond} 不是正数
     */
    public GameClock(int ticksPerSecond) {
        this(ticksPerSecond, 0L);
    }

    /**
     * 以指定频率和起始帧号构造时钟，供存档恢复使用。
     *
     * @param ticksPerSecond 每秒逻辑帧数，必须为正
     * @param initialTick 起始逻辑帧号，必须非负
     * @throws IllegalArgumentException 若频率不是正数，或起始帧号为负
     */
    public GameClock(int ticksPerSecond, long initialTick) {
        if (ticksPerSecond <= 0) {
            throw new IllegalArgumentException("逻辑帧率必须为正: " + ticksPerSecond);
        }
        if (initialTick < 0L) {
            throw new IllegalArgumentException("逻辑帧号必须非负: " + initialTick);
        }
        this.ticksPerSecond = ticksPerSecond;
        this.tick = initialTick;
    }

    /**
     * 返回每秒逻辑帧数。
     *
     * @return 每秒逻辑帧数，恒为正
     */
    public int ticksPerSecond() {
        return ticksPerSecond;
    }

    /**
     * 返回当前逻辑帧号。
     *
     * @return 当前逻辑帧号，恒为非负
     */
    public long tick() {
        return tick;
    }

    /**
     * 将逻辑帧号加一。
     *
     * <p>锁步模式下，即使本帧计算超时，也不得跳帧或追帧，而应让整局变慢。
     *
     * @throws ArithmeticException 若帧号已经到达 {@link Long#MAX_VALUE}
     */
    public void advance() {
        if (tick == Long.MAX_VALUE) {
            throw new ArithmeticException("逻辑帧号溢出");
        }
        tick++;
    }

    /**
     * 返回单个逻辑帧对应的整纳秒数，由 {@code 1_000_000_000 / ticksPerSecond} 向下取整得到。
     *
     * <p>例如 30Hz 时为 33_333_333 纳秒，与真实 1/30 秒相差约三分之一纳秒。该值仅供客户端墙钟对齐，不得写入模拟状态。
     *
     * @return 每逻辑帧的整纳秒数，恒为正
     */
    public long nanosPerTick() {
        return 1_000_000_000L / ticksPerSecond;
    }
}
