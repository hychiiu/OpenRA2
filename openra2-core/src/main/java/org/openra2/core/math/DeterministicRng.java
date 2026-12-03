package org.openra2.core.math;

/**
 * 跨平台确定性伪随机数生成器。
 *
 * <p>算法为 xoroshiro128++（2018 年公开参数），状态为两个 64 位整数。同一构造状态在任意符合 Java 语言规范的运行时上产生相同序列。本类型不使用 {@link
 * java.util.Random}，也不提供浮点抽样。
 *
 * <p>本类型不是线程安全的，由模拟线程独占使用。可通过 {@link #state0()} 与 {@link #state1()} 保存和恢复状态，以支持回放。
 */
public final class DeterministicRng {

    /** SplitMix64 使用的黄金比例增量。 */
    private static final long SPLITMIX_INCREMENT = 0x9E3779B97F4A7C15L;

    private long state0;
    private long state1;

    /**
     * 用单个种子构造生成器。
     *
     * <p>种子会经 SplitMix64 展开为两个 64 位状态。种子 {@code 0} 是合法输入，不会得到全零状态。
     *
     * @param seed 任意 64 位种子
     */
    public DeterministicRng(long seed) {
        // 按 SplitMix64 的标准步进把单一种子展开为两段 xoroshiro 状态。
        long mixer = seed + SPLITMIX_INCREMENT;
        state0 = mixSplitMix(mixer);
        mixer += SPLITMIX_INCREMENT;
        state1 = mixSplitMix(mixer);
        if (state0 == 0L && state1 == 0L) {
            // xoroshiro 的全零状态是不动点，必须避开；SplitMix64 对任意种子几乎不会得到双零，此处仍作防护。
            state1 = 1L;
        }
    }

    /**
     * 用完整内部状态构造生成器，用于回放或存档恢复。
     *
     * @param state0 第一段状态
     * @param state1 第二段状态
     * @throws IllegalArgumentException 若两段状态同时为 0
     */
    public DeterministicRng(long state0, long state1) {
        if (state0 == 0L && state1 == 0L) {
            throw new IllegalArgumentException("DeterministicRng 状态不能同为 0");
        }
        this.state0 = state0;
        this.state1 = state1;
    }

    /**
     * 返回下一份 64 位无符号语义的随机位模式（按 Java {@code long} 存储）。
     *
     * @return 64 位随机位模式
     */
    public long nextLong() {
        long s0 = state0;
        long s1 = state1;
        long result = Long.rotateLeft(s0 + s1, 17) + s0;
        s1 ^= s0;
        state0 = Long.rotateLeft(s0, 49) ^ s1 ^ (s1 << 21);
        state1 = Long.rotateLeft(s1, 28);
        return result;
    }

    /**
     * 返回下一份 32 位随机位模式。
     *
     * @return 32 位随机位模式
     */
    public int nextInt() {
        return (int) nextLong();
    }

    /**
     * 返回 {@code [0, bound)} 内的均匀整数，使用拒绝采样避免取模偏差。
     *
     * @param bound 上界（不含），必须为正
     * @return 位于 {@code [0, bound)} 的整数
     * @throws IllegalArgumentException 若 {@code bound} 不是正数
     */
    public int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("bound 必须为正: " + bound);
        }
        // 使用 32 位乘高位法（Lemire），并对 [0, bound) 的余数区间做拒绝采样，保证无偏差。
        long modulus = Integer.toUnsignedLong(bound);
        while (true) {
            long random = Integer.toUnsignedLong(nextInt());
            long product = random * modulus;
            long low = product & 0xFFFF_FFFFL;
            if (low >= modulus) {
                return (int) (product >>> 32);
            }
            long threshold = (0x1_0000_0000L - modulus) % modulus;
            if (low >= threshold) {
                return (int) (product >>> 32);
            }
        }
    }

    /**
     * 返回一个公平的布尔值。
     *
     * @return {@code true} 或 {@code false}，概率各半
     */
    public boolean nextBoolean() {
        return nextLong() < 0L;
    }

    /**
     * 返回 {@code [0, 1)} 内的定点数，精度为 {@code 1/65536}。
     *
     * @return 半开区间上的定点数，永不为 {@code null}
     */
    public Fixed16 nextFixed16() {
        return Fixed16.fromRaw(nextInt() & (Fixed16.UNIT - 1));
    }

    /**
     * 返回当前第一段状态，用于存档或回放。
     *
     * @return 第一段状态
     */
    public long state0() {
        return state0;
    }

    /**
     * 返回当前第二段状态，用于存档或回放。
     *
     * @return 第二段状态
     */
    public long state1() {
        return state1;
    }

    /**
     * 用 SplitMix64 把 64 位输入打散。此处把入参当作单次状态，而不是可变生成器。
     *
     * @param value 输入值
     * @return 打散后的 64 位值
     */
    private static long mixSplitMix(long value) {
        long mixed = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        mixed = (mixed ^ (mixed >>> 27)) * 0x94D049BB133111EBL;
        return mixed ^ (mixed >>> 31);
    }
}
