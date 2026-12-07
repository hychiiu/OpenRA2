package org.openra2.assets.aud;

import java.util.Objects;

/** {@link AudioSample} 通用 16 位 PCM 交错转换工具。 */
public final class AudioSamples {

    /** 禁止实例化。 */
    private AudioSamples() {}

    /**
     * 将只读 {@link AudioSample} 的平面样本按帧交错展开为单/双声道 16 位有符号 PCM 数组（左、右、左、右……），供 OpenAL 上传与写出使用。
     *
     * @param sample 音频样本，不得为 {@code null}
     * @return 交错 16 位 PCM 数组，长度为 {@code frameCount * channelCount}
     * @throws NullPointerException 若 {@code sample} 为 {@code null}
     */
    public static short[] toInterleavedPcm(AudioSample sample) {
        Objects.requireNonNull(sample, "sample");
        int channels = sample.channelCount();
        int frames = sample.frameCount();
        short[] interleaved = new short[frames * channels];
        int cursor = 0;
        for (int frame = 0; frame < frames; frame++) {
            for (int channel = 0; channel < channels; channel++) {
                interleaved[cursor++] = sample.pcm(channel, frame);
            }
        }
        return interleaved;
    }
}
