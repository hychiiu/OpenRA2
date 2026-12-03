package org.openra2.assets.aud;

import org.openra2.core.api.AssetId;

/**
 * 音频样本的只读 CPU 侧数据。
 *
 * <p>样本以 16 位 PCM 表示。本接口不负责解码压缩音频，也不接触 OpenAL。
 */
public interface AudioSample {

    /**
     * 返回本样本的逻辑标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    AssetId id();

    /**
     * 返回采样率（赫兹）。
     *
     * @return 采样率，必须为正
     */
    int sampleRate();

    /**
     * 返回声道数。
     *
     * @return 声道数，必须为正
     */
    int channelCount();

    /**
     * 返回 PCM 采样点数量（按每个声道的采样点计，即帧数）。
     *
     * @return 帧数，恒为非负
     */
    int frameCount();

    /**
     * 返回指定声道、指定帧的 16 位 PCM 值。
     *
     * @param channel 声道下标，必须位于 {@code [0, channelCount())}
     * @param frame 帧下标，必须位于 {@code [0, frameCount())}
     * @return 16 位 PCM 值
     * @throws IllegalArgumentException 若下标越界
     */
    short pcm(int channel, int frame);
}
