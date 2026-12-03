package org.openra2.tools.inspect;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import org.openra2.assets.aud.AudioSample;
import org.openra2.assets.io.LittleEndianOutput;

/**
 * 把 16 位 PCM 样本写成标准 RIFF WAVE 文件，供外部播放器检查合成或自有音频。
 *
 * <p>只使用 JDK 与本仓库的小端写出器，不引入第三方音频库。
 */
public final class PcmWavWriter {

    /** PCM 格式码，表示未压缩整数样本。 */
    public static final int FORMAT_PCM = 1;

    /** fmt 块的固定内容长度。 */
    public static final int FMT_CHUNK_SIZE = 16;

    /** 禁止实例化。 */
    private PcmWavWriter() {}

    /**
     * 把样本写成 16 位 PCM WAV。
     *
     * @param sample 样本，不得为 {@code null}，且必须至少有一个声道
     * @param output 输出路径，不得为 {@code null}；父目录不存在时会创建
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若样本没有声道
     * @throws IOException 若创建目录或写文件失败
     */
    public static void write(AudioSample sample, Path output) throws IOException {
        Objects.requireNonNull(sample, "sample");
        Objects.requireNonNull(output, "output");
        if (sample.channelCount() <= 0) {
            throw new IllegalArgumentException("WAV 至少需要一个声道");
        }
        int channels = sample.channelCount();
        int sampleRate = sample.sampleRate();
        int frameCount = sample.frameCount();
        int blockAlign = channels * Short.BYTES;
        int dataSize = frameCount * blockAlign;
        int byteRate = sampleRate * blockAlign;
        LittleEndianOutput wav = new LittleEndianOutput();
        wav.writeFourCc("RIFF");
        wav.writeI32(36 + dataSize);
        wav.writeFourCc("WAVE");
        wav.writeFourCc("fmt ");
        wav.writeI32(FMT_CHUNK_SIZE);
        wav.writeU16(FORMAT_PCM);
        wav.writeU16(channels);
        wav.writeI32(sampleRate);
        wav.writeI32(byteRate);
        wav.writeU16(blockAlign);
        wav.writeU16(16);
        wav.writeFourCc("data");
        wav.writeI32(dataSize);
        for (int frame = 0; frame < frameCount; frame++) {
            for (int channel = 0; channel < channels; channel++) {
                wav.writeU16(sample.pcm(channel, frame) & 0xFFFF);
            }
        }
        Path parent = output.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(output, wav.toByteArray());
    }
}
