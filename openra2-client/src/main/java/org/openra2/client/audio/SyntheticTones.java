package org.openra2.client.audio;

/** 生成短促的合成方波，供可选的 OpenAL 回放使用。仓库不包含原版或 EA 音频。 */
public final class SyntheticTones {

    /** 采样率。 */
    public static final int SAMPLE_RATE = 22050;

    /** 默认时值，毫秒。 */
    public static final int DURATION_MILLIS = 120;

    private SyntheticTones() {}

    /**
     * 返回指定提示种类的 16 位单声道 PCM。
     *
     * @param kind 种类，不得为 {@code null}
     * @return PCM 样本，永不为 {@code null}
     */
    public static short[] pcm(AudioCueKind kind) {
        return switch (kind) {
            case FIRE -> square(880, DURATION_MILLIS, 8000);
            case DEATH -> square(220, DURATION_MILLIS, 7000);
            case PRODUCED -> square(523, DURATION_MILLIS, 8000);
        };
    }

    /**
     * 生成方波。
     *
     * @param hertz 频率，必须为正
     * @param millis 时值，必须为正
     * @param amplitude 振幅，必须为正且不超过 32767
     * @return 样本
     * @throws IllegalArgumentException 若任一参数不合法
     */
    public static short[] square(int hertz, int millis, int amplitude) {
        if (hertz <= 0 || millis <= 0 || amplitude <= 0 || amplitude > 32767) {
            throw new IllegalArgumentException(
                    "方波参数不合法: hz=" + hertz + ", ms=" + millis + ", amp=" + amplitude);
        }
        int count = (SAMPLE_RATE * millis) / 1000;
        if (count <= 0) {
            count = 1;
        }
        short[] samples = new short[count];
        int halfPeriod = Math.max(1, SAMPLE_RATE / (hertz * 2));
        for (int i = 0; i < count; i++) {
            samples[i] = (short) (((i / halfPeriod) & 1) == 0 ? amplitude : -amplitude);
        }
        return samples;
    }
}
