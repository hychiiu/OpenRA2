package org.openra2.assets.aud;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;

/**
 * 已解析的 RIFF WAV 与零售 {@code BAG} 原始 PCM / Microsoft DVI IMA ADPCM 音频样本。
 *
 * <p>同时支持未压缩 8/16 位 PCM（格式码 {@code 1}）与单/双声道分块 IMA ADPCM（格式码 {@code 0x0011}），并安全跳过 {@code fact} /
 * {@code LIST} / {@code JUNK} 等附加子块（遵守偶数字节对齐）。
 */
public final class WavFile implements AudioSample {

    /** WAV PCM 格式码。 */
    public static final int FORMAT_PCM = 0x0001;

    /** WAV Intel/DVI IMA ADPCM 格式码。 */
    public static final int FORMAT_IMA_ADPCM = 0x0011;

    /** 默认 BAG 分块大小。 */
    public static final int DEFAULT_BAG_BLOCK_ALIGN = 512;

    /** 允许的最高采样率。 */
    public static final int MAX_SAMPLE_RATE = 192_000;

    /** 允许的最大解码 PCM 字节数（32 MiB）。 */
    public static final int MAX_PCM_BYTES = 32 * 1024 * 1024;

    private final AssetId id;
    private final int sampleRate;
    private final short[][] planarPcm;

    /** 构造内部不可变 WAV 样本。 */
    private WavFile(AssetId id, int sampleRate, short[][] planarPcm) {
        this.id = Objects.requireNonNull(id, "id");
        this.sampleRate = sampleRate;
        this.planarPcm = planarPcm;
    }

    /**
     * 解析标准 RIFF WAVE 字节（支持 8/16 位 PCM 与 DVI IMA ADPCM）。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 文件字节，不得为 {@code null}
     * @return 解码后的 16 位 PCM 样本，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若 RIFF 头、{@code fmt } 块、{@code data} 块或编码载荷不合法
     */
    public static WavFile parse(AssetId id, AssetBytes bytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() < 12) {
            throw new AssetFormatException("WAV 文件过短，无法容纳 RIFF 头部: " + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(bytes);
        String riff = input.readFourCc();
        long riffSize = input.readU32();
        String wave = input.readFourCc();
        if (!"RIFF".equals(riff) || !"WAVE".equals(wave)) {
            throw new AssetFormatException(
                    "不是合法的 RIFF/WAVE 文件: " + riff + "/" + wave + " (" + id.name() + ")");
        }
        if (riffSize < 4) {
            throw new AssetFormatException("WAV RIFF 长度非法: " + riffSize + " (" + id.name() + ")");
        }

        boolean sawFmt = false;
        int audioFormat = 0;
        int channelCount = 0;
        int sampleRate = 0;
        int blockAlign = 0;
        int bitsPerSample = 0;
        int samplesPerBlock = 0;
        AssetBytes dataPayload = null;

        while (input.remaining() >= 8) {
            String chunkId = input.readFourCc();
            long chunkSize = input.readU32();
            if (chunkSize > Integer.MAX_VALUE || chunkSize > input.remaining()) {
                throw new AssetFormatException(
                        "WAV 子块 "
                                + chunkId
                                + " 长度 "
                                + chunkSize
                                + " 超出剩余 "
                                + input.remaining()
                                + " 字节: "
                                + id.name());
            }
            int chunkLen = (int) chunkSize;
            if ("fmt ".equals(chunkId)) {
                if (chunkLen < 16) {
                    throw new AssetFormatException(
                            "WAV fmt 块过短: " + chunkLen + " (" + id.name() + ")");
                }
                audioFormat = input.readU16();
                channelCount = input.readU16();
                long rate = input.readU32();
                input.skip(4);
                blockAlign = input.readU16();
                bitsPerSample = input.readU16();
                if (rate <= 0 || rate > MAX_SAMPLE_RATE) {
                    throw new AssetFormatException("WAV 采样率不合法: " + rate + " (" + id.name() + ")");
                }
                if (channelCount != 1 && channelCount != 2) {
                    throw new AssetFormatException(
                            "仅支持 1 或 2 声道 WAV: " + channelCount + " (" + id.name() + ")");
                }
                sampleRate = (int) rate;
                int extra = chunkLen - 16;
                if (audioFormat == FORMAT_IMA_ADPCM && extra >= 4) {
                    input.readU16();
                    samplesPerBlock = input.readU16();
                    extra -= 4;
                }
                if (extra > 0) {
                    input.skip(extra);
                }
                sawFmt = true;
            } else if ("data".equals(chunkId)) {
                dataPayload = input.readAssetBytes(chunkLen);
            } else {
                input.skip(chunkLen);
            }
            if ((chunkLen & 1) != 0 && input.hasRemaining()) {
                input.skip(1);
            }
        }

        if (!sawFmt || dataPayload == null) {
            throw new AssetFormatException("WAV 缺少 fmt 或 data 子块: " + id.name());
        }
        return switch (audioFormat) {
            case FORMAT_PCM ->
                    new WavFile(
                            id,
                            sampleRate,
                            decodePcm(dataPayload, channelCount, bitsPerSample, id));
            case FORMAT_IMA_ADPCM -> {
                if (bitsPerSample != 4) {
                    throw new AssetFormatException(
                            "IMA ADPCM WAV 必须为 4 位样本，实际为 " + bitsPerSample + ": " + id.name());
                }
                yield new WavFile(
                        id,
                        sampleRate,
                        decodeImaAdpcm(dataPayload, channelCount, blockAlign, samplesPerBlock, id));
            }
            default ->
                    throw new AssetFormatException(
                            "不支持的 WAV 音频格式码: 0x"
                                    + Integer.toHexString(audioFormat)
                                    + " ("
                                    + id.name()
                                    + ")");
        };
    }

    /**
     * 解码零售 {@code audio(md).bag} 中的单条音轨（支持内嵌 RIFF WAV、裸 DVI IMA ADPCM 或裸 PCM）。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 条目字节，不得为 {@code null}
     * @param sampleRate 头声明采样率
     * @param channelCount 头声明声道数（1 或 2）
     * @param sixteenBit 是否 16 位 PCM（非 ADPCM 时有效）
     * @param imaAdpcm 是否 IMA ADPCM 压缩
     * @param blockAlign ADPCM 分块字节数；非正时使用默认 {@value #DEFAULT_BAG_BLOCK_ALIGN}
     * @return 解码后的样本，永不为 {@code null}
     * @throws NullPointerException 若 {@code id} 或 {@code bytes} 为 {@code null}
     * @throws AssetFormatException 若参数或编码载荷不合法
     */
    public static WavFile decodeRawBagSample(
            AssetId id,
            AssetBytes bytes,
            int sampleRate,
            int channelCount,
            boolean sixteenBit,
            boolean imaAdpcm,
            int blockAlign) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() >= 12
                && bytes.get(0) == 'R'
                && bytes.get(1) == 'I'
                && bytes.get(2) == 'F'
                && bytes.get(3) == 'F') {
            return parse(id, bytes);
        }
        if (sampleRate <= 0 || sampleRate > MAX_SAMPLE_RATE) {
            throw new AssetFormatException("BAG 音频采样率不合法: " + sampleRate + " (" + id.name() + ")");
        }
        if (channelCount != 1 && channelCount != 2) {
            throw new AssetFormatException(
                    "BAG 音频声道数必须为 1 或 2: " + channelCount + " (" + id.name() + ")");
        }
        if (imaAdpcm) {
            int align = blockAlign > 0 ? blockAlign : DEFAULT_BAG_BLOCK_ALIGN;
            return new WavFile(id, sampleRate, decodeImaAdpcm(bytes, channelCount, align, 0, id));
        }
        return new WavFile(id, sampleRate, decodePcm(bytes, channelCount, sixteenBit ? 16 : 8, id));
    }

    /**
     * 使用交错 16 位 PCM 构造 {@link WavFile}，便于写出标准 WAV 或 IMA ADPCM 夹具。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param sampleRate 采样率，必须位于 {@code (0, 192000]}
     * @param channelCount 声道数（1 或 2）
     * @param interleavedPcm 交错 16 位 PCM 数据，不得为 {@code null}
     * @return 样本实例，永不为 {@code null}
     * @throws NullPointerException 若 {@code id} 或 {@code interleavedPcm} 为 {@code null}
     * @throws IllegalArgumentException 若采样率、声道数或数组长度不合法
     */
    public static WavFile ofPcm(
            AssetId id, int sampleRate, int channelCount, short[] interleavedPcm) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(interleavedPcm, "interleavedPcm");
        if (sampleRate <= 0 || sampleRate > MAX_SAMPLE_RATE) {
            throw new IllegalArgumentException("采样率不合法: " + sampleRate);
        }
        if (channelCount != 1 && channelCount != 2) {
            throw new IllegalArgumentException("声道数必须为 1 或 2: " + channelCount);
        }
        if (interleavedPcm.length % channelCount != 0) {
            throw new IllegalArgumentException("PCM 数组长度必须是声道数的整数倍: " + interleavedPcm.length);
        }
        int frameCount = interleavedPcm.length / channelCount;
        short[][] planar = new short[channelCount][frameCount];
        int cursor = 0;
        for (int f = 0; f < frameCount; f++) {
            for (int c = 0; c < channelCount; c++) {
                planar[c][f] = interleavedPcm[cursor++];
            }
        }
        return new WavFile(id, sampleRate, planar);
    }

    /**
     * 将本样本编码为标准 16 位 PCM RIFF WAVE 字节。
     *
     * @return WAV 文件字节，永不为 {@code null}
     */
    public AssetBytes toWavBytes() {
        int channels = channelCount();
        int frames = frameCount();
        int dataBytes = frames * channels * Short.BYTES;
        LittleEndianOutput out = new LittleEndianOutput(44 + dataBytes);
        out.writeFourCc("RIFF");
        out.writeU32(36L + dataBytes);
        out.writeFourCc("WAVE");
        out.writeFourCc("fmt ");
        out.writeU32(16);
        out.writeU16(FORMAT_PCM);
        out.writeU16(channels);
        out.writeU32(sampleRate);
        out.writeU32((long) sampleRate * channels * Short.BYTES);
        out.writeU16(channels * Short.BYTES);
        out.writeU16(16);
        out.writeFourCc("data");
        out.writeU32(dataBytes);
        for (int f = 0; f < frames; f++) {
            for (int c = 0; c < channels; c++) {
                out.writeU16(planarPcm[c][f] & 0xFFFF);
            }
        }
        return new AssetBytes(out.toByteArray());
    }

    /**
     * 将本样本编码为包含 {@code fmt }（扩展头）与 {@code data} 的 DVI IMA ADPCM RIFF WAVE 字节，用于测试与夹具生成。
     *
     * @param blockAlign ADPCM 每块字节数（须为 {@code 4 * channels} 的整数倍且至少 {@code 8 * channels}）
     * @return IMA ADPCM WAV 字节，永不为 {@code null}
     * @throws IllegalArgumentException 若 {@code blockAlign} 不合法
     */
    public AssetBytes toImaAdpcmWavBytes(int blockAlign) {
        int channels = channelCount();
        byte[] raw = encodeImaAdpcmRaw(blockAlign).readonlyBytes();
        int dataSizePerBlock = blockAlign - 4 * channels;
        int samplesPerBlock = 1 + (dataSizePerBlock * 2) / channels;
        LittleEndianOutput out = new LittleEndianOutput(48 + raw.length);
        out.writeFourCc("RIFF");
        out.writeU32(40L + raw.length);
        out.writeFourCc("WAVE");
        out.writeFourCc("fmt ");
        out.writeU32(20);
        out.writeU16(FORMAT_IMA_ADPCM);
        out.writeU16(channels);
        out.writeU32(sampleRate);
        out.writeU32(((long) sampleRate * blockAlign) / Math.max(1, samplesPerBlock));
        out.writeU16(blockAlign);
        out.writeU16(4);
        out.writeU16(2);
        out.writeU16(samplesPerBlock);
        out.writeFourCc("data");
        out.writeU32(raw.length);
        out.writeBytes(raw);
        if ((raw.length & 1) != 0) {
            out.writeU8(0);
        }
        return new AssetBytes(out.toByteArray());
    }

    /**
     * 将本样本编码为原始分块 Microsoft/DVI IMA ADPCM 数据（无 RIFF 头，适合写入合成 {@code BAG}）。
     *
     * @param blockAlign 每块字节数（须为 {@code 4 * channels} 的整数倍且至少 {@code 8 * channels}）
     * @return 原始 IMA ADPCM 字节，永不为 {@code null}
     * @throws IllegalArgumentException 若 {@code blockAlign} 不合法
     */
    public AssetBytes encodeImaAdpcmRaw(int blockAlign) {
        int channels = channelCount();
        int wordStride = 4 * channels;
        if (blockAlign < 8 * channels || blockAlign % wordStride != 0) {
            throw new IllegalArgumentException(
                    "IMA ADPCM blockAlign 必须为 "
                            + wordStride
                            + " 的倍数且不小于 "
                            + (8 * channels)
                            + ": "
                            + blockAlign);
        }
        int frames = frameCount();
        LittleEndianOutput out = new LittleEndianOutput();
        if (frames == 0) {
            return new AssetBytes(new byte[0]);
        }
        int dataBytesPerBlock = blockAlign - wordStride;
        int dataSamplesPerBlock = (dataBytesPerBlock * 2) / channels;
        int cursor = 0;
        while (cursor < frames) {
            int remainingAfterSeed = Math.max(0, frames - cursor - 1);
            int encodedFollowSamples = Math.min(dataSamplesPerBlock, remainingAfterSeed);
            if (channels == 2) {
                encodedFollowSamples = (encodedFollowSamples + 7) & ~7;
                if (encodedFollowSamples > dataSamplesPerBlock) {
                    encodedFollowSamples = dataSamplesPerBlock;
                }
            } else {
                encodedFollowSamples = (encodedFollowSamples + 1) & ~1;
            }
            ImaAdpcm[] states = new ImaAdpcm[channels];
            for (int c = 0; c < channels; c++) {
                short seed = planarPcm[c][cursor];
                int initDelta = 0;
                for (int p = cursor; p < Math.min(frames - 1, cursor + 4); p++) {
                    initDelta =
                            Math.max(initDelta, Math.abs(planarPcm[c][p + 1] - planarPcm[c][p]));
                }
                int initStepIndex = ImaAdpcm.bestStepIndexForDelta(initDelta);
                states[c] = new ImaAdpcm(seed, initStepIndex);
                out.writeU16(seed & 0xFFFF);
                out.writeU8(initStepIndex);
                out.writeU8(0);
            }
            cursor++;
            if (channels == 1) {
                int byteCount = encodedFollowSamples / 2;
                for (int b = 0; b < byteCount; b++) {
                    short s0 = cursor < frames ? planarPcm[0][cursor++] : 0;
                    int lo = states[0].encodeSample(s0);
                    short s1 = cursor < frames ? planarPcm[0][cursor++] : 0;
                    int hi = states[0].encodeSample(s1);
                    out.writeU8(lo | (hi << 4));
                }
            } else {
                int words = encodedFollowSamples / 8;
                for (int w = 0; w < words; w++) {
                    int base = cursor;
                    for (int c = 0; c < 2; c++) {
                        int chCursor = base;
                        for (int b = 0; b < 4; b++) {
                            short s0 = chCursor < frames ? planarPcm[c][chCursor++] : 0;
                            int lo = states[c].encodeSample(s0);
                            short s1 = chCursor < frames ? planarPcm[c][chCursor++] : 0;
                            int hi = states[c].encodeSample(s1);
                            out.writeU8(lo | (hi << 4));
                        }
                    }
                    cursor = Math.min(frames, base + 8);
                }
            }
        }
        return new AssetBytes(out.toByteArray());
    }

    @Override
    public AssetId id() {
        return id;
    }

    @Override
    public int sampleRate() {
        return sampleRate;
    }

    @Override
    public int channelCount() {
        return planarPcm.length;
    }

    @Override
    public int frameCount() {
        return planarPcm.length == 0 ? 0 : planarPcm[0].length;
    }

    @Override
    public short pcm(int channel, int frame) {
        if (channel < 0 || channel >= planarPcm.length) {
            throw new IllegalArgumentException("声道下标越界: " + channel);
        }
        if (frame < 0 || frame >= planarPcm[channel].length) {
            throw new IllegalArgumentException("帧下标越界: " + frame);
        }
        return planarPcm[channel][frame];
    }

    /** 解码 8 位无符号或 16 位有符号小端 PCM 字节区。 */
    private static short[][] decodePcm(
            AssetBytes payload, int channelCount, int bitsPerSample, AssetId id) {
        if (bitsPerSample != 8 && bitsPerSample != 16) {
            throw new AssetFormatException(
                    "不支持的 PCM 位深: " + bitsPerSample + " (" + id.name() + ")");
        }
        int bytesPerSample = bitsPerSample / 8;
        int frameBytes = channelCount * bytesPerSample;
        int frameCount = payload.size() / frameBytes;
        long outBytes = (long) frameCount * channelCount * Short.BYTES;
        if (outBytes > MAX_PCM_BYTES) {
            throw new AssetFormatException(
                    "PCM 解码长度超出上限 " + MAX_PCM_BYTES + ": " + outBytes + " (" + id.name() + ")");
        }
        short[][] planar = new short[channelCount][frameCount];
        LittleEndianInput input = new LittleEndianInput(payload);
        for (int f = 0; f < frameCount; f++) {
            for (int c = 0; c < channelCount; c++) {
                if (bitsPerSample == 16) {
                    planar[c][f] = input.readI16();
                } else {
                    int unsigned = input.readU8();
                    planar[c][f] = (short) ((unsigned - 128) << 8);
                }
            }
        }
        return planar;
    }

    /** 解码单声道或立体声 Microsoft/Intel DVI IMA ADPCM 分块流（支持末尾短块）。 */
    private static short[][] decodeImaAdpcm(
            AssetBytes payload, int channelCount, int blockAlign, int samplesPerBlock, AssetId id) {
        int headerBytes = 4 * channelCount;
        if (blockAlign < headerBytes) {
            throw new AssetFormatException(
                    "IMA ADPCM blockAlign 过小: " + blockAlign + " (" + id.name() + ")");
        }
        List<short[]> decodedBlocks = new ArrayList<>();
        int totalFrames = 0;
        int offset = 0;
        int totalSize = payload.size();
        byte[] raw = payload.readonlyBytes();
        while (offset + headerBytes <= totalSize) {
            int blockLen = Math.min(blockAlign, totalSize - offset);
            LittleEndianInput blockInput =
                    new LittleEndianInput(
                            new AssetBytes(
                                    java.util.Arrays.copyOfRange(raw, offset, offset + blockLen)));
            offset += blockLen;

            ImaAdpcm[] states = new ImaAdpcm[channelCount];
            short[] initialSamples = new short[channelCount];
            for (int c = 0; c < channelCount; c++) {
                short predictor = blockInput.readI16();
                int stepIndex = blockInput.readU8();
                blockInput.readU8();
                initialSamples[c] = predictor;
                states[c] = new ImaAdpcm(predictor, stepIndex);
            }

            int dataBytes = blockLen - headerBytes;
            int maxFollow = (dataBytes * 2) / channelCount;
            if (samplesPerBlock > 0) {
                maxFollow = Math.min(maxFollow, Math.max(0, samplesPerBlock - 1));
            }
            int blockFrames = 1 + maxFollow;
            long candidateOutBytes =
                    (long) (totalFrames + blockFrames) * channelCount * Short.BYTES;
            if (candidateOutBytes > MAX_PCM_BYTES) {
                throw new AssetFormatException(
                        "IMA ADPCM 解码长度超出上限 " + MAX_PCM_BYTES + ": " + candidateOutBytes);
            }

            short[] interleaved = new short[blockFrames * channelCount];
            for (int c = 0; c < channelCount; c++) {
                interleaved[c] = initialSamples[c];
            }

            int emittedFrames = 1;
            if (channelCount == 1) {
                while (blockInput.hasRemaining() && emittedFrames < blockFrames) {
                    int b = blockInput.readU8();
                    interleaved[emittedFrames++] = states[0].decodeNibble(b & 0x0F);
                    if (emittedFrames < blockFrames) {
                        interleaved[emittedFrames++] = states[0].decodeNibble((b >>> 4) & 0x0F);
                    }
                }
            } else {
                // Stereo DVI IMA ADPCM: alternating 4-byte (8-sample) words per channel
                while (blockInput.remaining() >= 4 * channelCount && emittedFrames < blockFrames) {
                    int chunkStart = emittedFrames;
                    int producedLeft = 0;
                    for (int b = 0; b < 4; b++) {
                        int val = blockInput.readU8();
                        int f0 = chunkStart + producedLeft;
                        if (f0 < blockFrames) {
                            interleaved[f0 * 2] = states[0].decodeNibble(val & 0x0F);
                            producedLeft++;
                        }
                        int f1 = chunkStart + producedLeft;
                        if (f1 < blockFrames) {
                            interleaved[f1 * 2] = states[0].decodeNibble((val >>> 4) & 0x0F);
                            producedLeft++;
                        }
                    }
                    int producedRight = 0;
                    for (int b = 0; b < 4; b++) {
                        int val = blockInput.readU8();
                        int f0 = chunkStart + producedRight;
                        if (f0 < blockFrames) {
                            interleaved[f0 * 2 + 1] = states[1].decodeNibble(val & 0x0F);
                            producedRight++;
                        }
                        int f1 = chunkStart + producedRight;
                        if (f1 < blockFrames) {
                            interleaved[f1 * 2 + 1] = states[1].decodeNibble((val >>> 4) & 0x0F);
                            producedRight++;
                        }
                    }
                    emittedFrames += Math.min(producedLeft, producedRight);
                }
            }
            if (emittedFrames < blockFrames) {
                interleaved = java.util.Arrays.copyOf(interleaved, emittedFrames * channelCount);
            }
            decodedBlocks.add(interleaved);
            totalFrames += emittedFrames;
        }

        short[][] planar = new short[channelCount][totalFrames];
        int frameCursor = 0;
        for (int b = 0; b < decodedBlocks.size(); b++) {
            short[] block = decodedBlocks.get(b);
            int count = block.length / channelCount;
            for (int i = 0; i < count; i++) {
                for (int c = 0; c < channelCount; c++) {
                    planar[c][frameCursor + i] = block[i * channelCount + c];
                }
            }
            frameCursor += count;
        }
        return planar;
    }
}
