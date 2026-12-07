package org.openra2.assets.aud;

/**
 * Westwood AUD 所使用的 IMA ADPCM 编解码状态机。
 *
 * <p>每个声道维护独立的预测样本与步长下标。4 位码的低 3 位是幅度，最高位是符号；一个字节先存低半字节，再存高半字节。本实现依据公开的 Westwood AUD
 * 约定：解码时先用当前步长计算增量并更新样本，再调整步长下标；编码时让预测样本跟踪解码器会得到的值，避免码流末尾出现爆音。
 *
 * <p>步长表与下标调整表是公开的 IMA ADPCM 标准表。
 */
public final class ImaAdpcm {

    /** 公开的 89 项 IMA ADPCM 步长表。 */
    private static final int[] STEP_TABLE = {
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66,
        73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408,
        449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066,
        2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630,
        9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794,
        32767
    };

    /** 与 3 位幅度对应的步长下标调整，负值表示减小步长。 */
    private static final int[] INDEX_ADJUST = {-1, -1, -1, -1, 2, 4, 6, 8};

    /** 步长表的最大下标。 */
    public static final int MAX_STEP_INDEX = STEP_TABLE.length - 1;

    private int sample;
    private int stepIndex;

    /** 以样本 0、步长下标 0 构造新的编解码状态，与 AUD 文件开头的约定一致。 */
    public ImaAdpcm() {
        this.sample = 0;
        this.stepIndex = 0;
    }

    /**
     * 使用指定初始预测样本与步长下标构造编解码状态，用于 Microsoft/DVI IMA ADPCM 数据块头初始化。
     *
     * @param initialSample 初始 16 位有符号预测样本，将钳制到 {@code [-32768, 32767]}
     * @param initialStepIndex 初始步长下标，将钳制到 {@code [0, 88]}
     */
    public ImaAdpcm(int initialSample, int initialStepIndex) {
        this.sample = clamp16(initialSample);
        this.stepIndex = clampStepIndex(initialStepIndex);
    }

    /**
     * 把一个 4 位码解码为 16 位 PCM，并更新内部状态。
     *
     * @param nibble 位于 {@code [0, 15]} 的码
     * @return 解码后的有符号 16 位样本
     * @throws IllegalArgumentException 若码超出范围
     */
    public short decodeNibble(int nibble) {
        if (nibble < 0 || nibble > 15) {
            throw new IllegalArgumentException("IMA ADPCM 码必须位于 [0, 15]: " + nibble);
        }
        int magnitude = nibble & 0x7;
        int delta = predictedDelta(STEP_TABLE[stepIndex], magnitude);
        if ((nibble & 0x8) != 0) {
            delta = -delta;
        }
        sample = clamp16(sample + delta);
        stepIndex = clampStepIndex(stepIndex + INDEX_ADJUST[magnitude]);
        return (short) sample;
    }

    /**
     * 把一个 16 位 PCM 样本编码为 4 位码，并让内部预测样本与解码器保持一致。
     *
     * @param pcm 有符号 16 位样本
     * @return 位于 {@code [0, 15]} 的码
     */
    public int encodeSample(short pcm) {
        int delta = pcm - sample;
        int sign = 0;
        int absolute = delta;
        if (delta < 0) {
            sign = 0x8;
            absolute = -delta;
        }
        int step = STEP_TABLE[stepIndex];
        // 选择解码后与目标增量最接近的幅度，使再次编码已解码样本时得到相同码流。
        int magnitude = 0;
        int bestError = Integer.MAX_VALUE;
        for (int candidate = 0; candidate <= 7; candidate++) {
            int error = Math.abs(predictedDelta(step, candidate) - absolute);
            if (error < bestError) {
                bestError = error;
                magnitude = candidate;
            }
        }
        int nibble = magnitude | sign;
        // 必须用编码前的步长计算预测增量，才能与解码顺序一致。
        int predicted = predictedDelta(step, magnitude);
        if (sign != 0) {
            predicted = -predicted;
        }
        sample = clamp16(sample + predicted);
        stepIndex = clampStepIndex(stepIndex + INDEX_ADJUST[magnitude]);
        return nibble;
    }

    /**
     * 返回当前预测样本，主要用于测试。
     *
     * @return 有符号 16 位预测值
     */
    public short sample() {
        return (short) sample;
    }

    /**
     * 返回当前步长下标，主要用于测试。
     *
     * @return 位于 {@code [0, 88]} 的下标
     */
    public int stepIndex() {
        return stepIndex;
    }

    /**
     * 按公开公式计算无符号增量：{@code (step * magnitude) / 4 + step / 8}。
     *
     * @param step 当前步长
     * @param magnitude 位于 {@code [0, 7]} 的幅度
     * @return 非负增量
     */
    static int predictedDelta(int step, int magnitude) {
        return (step * magnitude) / 4 + step / 8;
    }

    /**
     * 为给定初始幅度增量选取不小于它的最小步长表下标，用于减少分块首样本追踪误差。
     *
     * @param absDelta 首段相邻样本的绝对差值
     * @return 位于 {@code [0, MAX_STEP_INDEX]} 的初始步长下标
     */
    public static int bestStepIndexForDelta(int absDelta) {
        if (absDelta <= 0) {
            return 0;
        }
        for (int i = 0; i < STEP_TABLE.length; i++) {
            if (STEP_TABLE[i] >= absDelta) {
                return i;
            }
        }
        return MAX_STEP_INDEX;
    }

    /**
     * 把样本限制在 16 位有符号范围内。
     *
     * @param value 未截断的样本
     * @return 截断后的值
     */
    static int clamp16(int value) {
        if (value > Short.MAX_VALUE) {
            return Short.MAX_VALUE;
        }
        if (value < Short.MIN_VALUE) {
            return Short.MIN_VALUE;
        }
        return value;
    }

    /**
     * 把步长下标限制在合法区间。
     *
     * @param index 未截断的下标
     * @return 截断后的下标
     */
    static int clampStepIndex(int index) {
        if (index < 0) {
            return 0;
        }
        if (index > MAX_STEP_INDEX) {
            return MAX_STEP_INDEX;
        }
        return index;
    }
}
