package org.openra2.client.audio;

import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.aud.AudioSample;
import org.openra2.mod.retail.RetailAudioCatalog;

/**
 * 客户端运行时只读声音资产库：将逻辑 {@link RetailAudioCatalog} 与底层的零售音频采样按需解码对接。
 *
 * <p>本接口独立于 OpenAL 与渲染器，便于离线回放及多线程测试。
 */
public interface SoundBank {

    /** 不含任何映射与音频样本的空声音库（全部回退合成音）。 */
    SoundBank EMPTY =
            new SoundBank() {
                @Override
                public RetailAudioCatalog catalog() {
                    return RetailAudioCatalog.EMPTY;
                }

                @Override
                public Optional<AudioSample> loadSample(String sampleStem) {
                    Objects.requireNonNull(sampleStem, "sampleStem");
                    return Optional.empty();
                }
            };

    /**
     * 返回解析完毕的零售音效、EVA 对白与单位/武器绑定目录。
     *
     * @return 只读音频目录，永不为 {@code null}
     */
    RetailAudioCatalog catalog();

    /**
     * 按样本主文件名（忽略大小写及可选 {@code .wav}/{@code .aud} 后缀）按需解码并返回 16 位 PCM 样本。
     *
     * @param sampleStem 样本主文件名或文件名，不得为 {@code null}
     * @return 解码后的样本；找不到或无法解码时为空
     * @throws NullPointerException 若 {@code sampleStem} 为 {@code null}
     */
    Optional<AudioSample> loadSample(String sampleStem);
}
