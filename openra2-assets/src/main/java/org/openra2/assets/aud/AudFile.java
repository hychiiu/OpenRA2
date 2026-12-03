package org.openra2.assets.aud;

import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;

/**
 * 已解析的 Westwood AUD 音频。
 *
 * <p>文件以 12 字节小端头部开头，依次给出采样率、压缩数据长度、解压后字节数、标志和压缩类型。标志的第 0 位表示立体声，第 1 位表示 16 位样本。类型 99 为分块 IMA
 * ADPCM，每块带有 {@code 0x0000DEAF} 签名；类型 0 为紧跟在头部之后的未压缩 PCM。解码结果一律以 16 位有符号 PCM 提供。
 */
public final class AudFile implements AudioSample {

    /** AUD 文件头部长度。 */
    public static final int HEADER_SIZE = 12;

    /** 每个压缩块的头部长度。 */
    public static final int CHUNK_HEADER_SIZE = 8;

    /** 压缩块签名，ASCII 意义为 “DEAF”。 */
    public static final int CHUNK_SIGNATURE = 0x0000DEAF;

    /** 立体声标志位。 */
    public static final int FLAG_STEREO = 0x01;

    /** 16 位样本标志位。 */
    public static final int FLAG_SIXTEEN_BIT = 0x02;

    /** 写出 IMA ADPCM 时，单个压缩块数据的目标大小（末块可以更短）。 */
    public static final int IMA_CHUNK_DATA_SIZE = 512;

    /** 允许的最高采样率，用于拒绝显然损坏的头部。 */
    public static final int MAX_SAMPLE_RATE = 192_000;

    /** 允许的最大解压 PCM 字节数。 */
    public static final int MAX_PCM_BYTES = 32 * 1024 * 1024;

    private final AssetId id;
    private final int sampleRate;
    private final AudCodec codec;
    private final short[][] planarPcm;

    /**
     * 从资源字节解析 AUD。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 文件字节，不得为 {@code null}
     * @return 解析结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若头部、分块或压缩数据不合法
     */
    public static AudFile parse(AssetId id, AssetBytes bytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() < HEADER_SIZE) {
            throw new AssetFormatException("AUD 文件过短，无法容纳 " + HEADER_SIZE + " 字节头部：" + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(bytes);
        int sampleRate = input.readU16();
        long packedSize = input.readU32();
        long outputSize = input.readU32();
        int flags = input.readU8();
        AudCodec codec = AudCodec.fromCode(input.readU8());
        if (sampleRate == 0 || sampleRate > MAX_SAMPLE_RATE) {
            throw new AssetFormatException("AUD 采样率不合法: " + sampleRate + "：" + id.name());
        }
        if ((flags & ~(FLAG_STEREO | FLAG_SIXTEEN_BIT)) != 0) {
            throw new AssetFormatException("AUD 含有无法识别的标志位: " + flags + "：" + id.name());
        }
        boolean stereo = (flags & FLAG_STEREO) != 0;
        boolean sixteenBit = (flags & FLAG_SIXTEEN_BIT) != 0;
        int channelCount = stereo ? 2 : 1;
        if (packedSize > Integer.MAX_VALUE || packedSize > bytes.size() - HEADER_SIZE) {
            throw new AssetFormatException(
                    "AUD 压缩数据长度 "
                            + packedSize
                            + " 超出文件剩余 "
                            + (bytes.size() - HEADER_SIZE)
                            + " 字节："
                            + id.name());
        }
        if (outputSize > MAX_PCM_BYTES) {
            throw new AssetFormatException(
                    "AUD 解压长度超出上限 " + MAX_PCM_BYTES + ": " + outputSize + "：" + id.name());
        }
        AssetBytes payload = input.readAssetBytes((int) packedSize);
        short[][] planar =
                switch (codec) {
                    case PCM -> decodePcm(payload, sixteenBit, channelCount, outputSize, id);
                    case IMA_ADPCM -> decodeIma(payload, sixteenBit, channelCount, outputSize, id);
                    case WESTWOOD_DELTA ->
                            throw new AssetFormatException(
                                    "AUD 类型 1 是 Westwood 8 位专有压缩，公开资料不足以给出可核验的解码实现，已拒绝："
                                            + id.name());
                };
        return new AudFile(id, sampleRate, codec, planar);
    }

    /**
     * 用交错的 16 位 PCM 构造样本，并按指定编码写成 AUD。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param sampleRate 采样率，必须为正且不超过 {@link #MAX_SAMPLE_RATE}
     * @param channelCount 声道数，必须为 1 或 2
     * @param interleavedPcm 按帧交错的 PCM（左、右、左、右……），长度必须是声道数的整数倍，不得为 {@code null}
     * @param codec 编码类型，只接受 {@link AudCodec#PCM} 或 {@link AudCodec#IMA_ADPCM}，不得为 {@code null}
     * @return 样本，永不为 {@code null}
     * @throws NullPointerException 若 {@code id}、{@code interleavedPcm} 或 {@code codec} 为 {@code
     *     null}
     * @throws IllegalArgumentException 若采样率、声道数、样本长度或编码类型不合法
     */
    public static AudFile ofPcm(
            AssetId id, int sampleRate, int channelCount, short[] interleavedPcm, AudCodec codec) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(interleavedPcm, "interleavedPcm");
        Objects.requireNonNull(codec, "codec");
        if (sampleRate <= 0 || sampleRate > MAX_SAMPLE_RATE) {
            throw new IllegalArgumentException("AUD 采样率不合法: " + sampleRate);
        }
        if (channelCount != 1 && channelCount != 2) {
            throw new IllegalArgumentException("AUD 声道数必须为 1 或 2: " + channelCount);
        }
        if (interleavedPcm.length % channelCount != 0) {
            throw new IllegalArgumentException(
                    "交错 PCM 长度 " + interleavedPcm.length + " 不是声道数 " + channelCount + " 的整数倍");
        }
        if (codec != AudCodec.PCM && codec != AudCodec.IMA_ADPCM) {
            throw new IllegalArgumentException("只能写出 PCM 或 IMA ADPCM，而不是 " + codec);
        }
        int frameCount = interleavedPcm.length / channelCount;
        short[][] planar = new short[channelCount][frameCount];
        for (int frame = 0; frame < frameCount; frame++) {
            for (int channel = 0; channel < channelCount; channel++) {
                planar[channel][frame] = interleavedPcm[frame * channelCount + channel];
            }
        }
        return new AudFile(id, sampleRate, codec, planar);
    }

    /**
     * 把本样本写成 AUD 文件字节，编码方式与构造时指定的类型一致。
     *
     * @return 文件字节，永不为 {@code null}
     */
    public AssetBytes toAssetBytes() {
        LittleEndianOutput payload = new LittleEndianOutput();
        int outputSize = frameCount() * channelCount() * Short.BYTES;
        if (codec == AudCodec.PCM) {
            writeUncompressedPcm(payload);
        } else {
            writeImaChunks(payload);
        }
        byte[] packed = payload.toByteArray();
        LittleEndianOutput output = new LittleEndianOutput();
        output.writeU16(sampleRate);
        output.writeU32(packed.length);
        output.writeU32(outputSize);
        int flags = FLAG_SIXTEEN_BIT;
        if (channelCount() == 2) {
            flags |= FLAG_STEREO;
        }
        output.writeU8(flags);
        output.writeU8(codec.code());
        output.writeBytes(packed);
        return new AssetBytes(output.toByteArray());
    }

    /**
     * 返回本文件使用的压缩类型。
     *
     * @return 压缩类型，永不为 {@code null}
     */
    public AudCodec codec() {
        return codec;
    }

    /**
     * 返回按帧交错的 16 位 PCM 副本。
     *
     * @return 交错样本，永不为 {@code null}
     */
    public short[] interleavedPcm() {
        short[] interleaved = new short[frameCount() * channelCount()];
        for (int frame = 0; frame < frameCount(); frame++) {
            for (int channel = 0; channel < channelCount(); channel++) {
                interleaved[frame * channelCount() + channel] = planarPcm[channel][frame];
            }
        }
        return interleaved;
    }

    private AudFile(AssetId id, int sampleRate, AudCodec codec, short[][] planarPcm) {
        this.id = id;
        this.sampleRate = sampleRate;
        this.codec = codec;
        this.planarPcm = planarPcm;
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
        return planarPcm[0].length;
    }

    @Override
    public short pcm(int channel, int frame) {
        if (channel < 0 || channel >= channelCount()) {
            throw new IllegalArgumentException("声道下标越界: " + channel);
        }
        if (frame < 0 || frame >= frameCount()) {
            throw new IllegalArgumentException("音频帧下标越界: " + frame);
        }
        return planarPcm[channel][frame];
    }

    /**
     * 解码未压缩 PCM。类型 0 的数据紧跟在文件头之后，不再套用 DEAF 分块。
     *
     * @param payload 压缩区
     * @param sixteenBit 是否为 16 位
     * @param channelCount 声道数
     * @param outputSize 头部声明的解压长度
     * @param id 标识
     * @return 平面 PCM
     */
    private static short[][] decodePcm(
            AssetBytes payload, boolean sixteenBit, int channelCount, long outputSize, AssetId id) {
        int bytesPerSample = sixteenBit ? Short.BYTES : 1;
        int frameBytes = bytesPerSample * channelCount;
        if (payload.size() % frameBytes != 0) {
            throw new AssetFormatException(
                    "未压缩 AUD 数据长度 "
                            + payload.size()
                            + " 不是每帧 "
                            + frameBytes
                            + " 字节的整数倍："
                            + id.name());
        }
        int frameCount = payload.size() / frameBytes;
        // 头部 OutSize 按解压后的 16 位 PCM 计；8 位源数据解压后长度是源长度的两倍。也接受 OutSize 等于源长度的声明。
        long decodedBytes = (long) frameCount * channelCount * Short.BYTES;
        if (outputSize != 0 && outputSize != decodedBytes && outputSize != payload.size()) {
            throw new AssetFormatException(
                    "未压缩 AUD 的解压长度声明为 "
                            + outputSize
                            + "，与数据 "
                            + payload.size()
                            + " 字节、解码 "
                            + decodedBytes
                            + " 字节不符："
                            + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(payload);
        short[][] planar = new short[channelCount][frameCount];
        for (int frame = 0; frame < frameCount; frame++) {
            for (int channel = 0; channel < channelCount; channel++) {
                if (sixteenBit) {
                    planar[channel][frame] = input.readI16();
                } else {
                    int unsigned = input.readU8();
                    planar[channel][frame] = (short) ((unsigned - 128) << 8);
                }
            }
        }
        return planar;
    }

    /**
     * 解码分块 IMA ADPCM。预测状态在块之间保持；若某块的压缩长度与解压长度相等，则该块按 16 位 PCM 原文存放。
     *
     * @param payload 压缩区
     * @param sixteenBit 是否声明为 16 位
     * @param channelCount 声道数
     * @param outputSize 头部声明的解压长度
     * @param id 标识
     * @return 平面 PCM
     */
    private static short[][] decodeIma(
            AssetBytes payload, boolean sixteenBit, int channelCount, long outputSize, AssetId id) {
        if (!sixteenBit) {
            throw new AssetFormatException("IMA ADPCM 的 AUD 必须设置 16 位标志：" + id.name());
        }
        if (outputSize <= 0 || outputSize % (channelCount * ((long) Short.BYTES)) != 0) {
            throw new AssetFormatException(
                    "IMA ADPCM 解压长度 "
                            + outputSize
                            + " 不是 "
                            + (channelCount * Short.BYTES)
                            + " 的正整数倍："
                            + id.name());
        }
        int totalFrames = (int) (outputSize / (channelCount * ((long) Short.BYTES)));
        short[][] planar = new short[channelCount][totalFrames];
        ImaAdpcm[] states = new ImaAdpcm[channelCount];
        for (int channel = 0; channel < channelCount; channel++) {
            states[channel] = new ImaAdpcm();
        }
        LittleEndianInput input = new LittleEndianInput(payload);
        int written = 0;
        while (input.hasRemaining()) {
            if (input.remaining() < CHUNK_HEADER_SIZE) {
                throw new AssetFormatException(
                        "AUD 压缩块头部被截断，剩余 " + input.remaining() + " 字节：" + id.name());
            }
            int packed = input.readU16();
            int unpacked = input.readU16();
            int signature = input.readI32();
            if (signature != CHUNK_SIGNATURE) {
                throw new AssetFormatException(
                        "AUD 压缩块签名应为 0x0000DEAF，实际为 0x"
                                + Integer.toHexString(signature)
                                + "："
                                + id.name());
            }
            if (unpacked % (channelCount * Short.BYTES) != 0) {
                throw new AssetFormatException("AUD 压缩块解压长度 " + unpacked + " 与声道数不匹配：" + id.name());
            }
            int chunkFrames = unpacked / (channelCount * Short.BYTES);
            if (written + chunkFrames > totalFrames) {
                throw new AssetFormatException(
                        "AUD 压缩块将写出 "
                                + (written + chunkFrames)
                                + " 帧，超出声明的 "
                                + totalFrames
                                + " 帧："
                                + id.name());
            }
            byte[] data = input.readBytes(packed);
            if (packed == unpacked) {
                writeUncompressedChunk(data, planar, written, chunkFrames, channelCount, id);
            } else {
                writeImaChunk(data, planar, states, written, chunkFrames, channelCount, id);
            }
            written += chunkFrames;
        }
        if (written != totalFrames) {
            throw new AssetFormatException(
                    "AUD 实际解码 " + written + " 帧，但头部声明为 " + totalFrames + " 帧：" + id.name());
        }
        return planar;
    }

    /**
     * 把按 16 位 PCM 原文存放的块写入平面缓冲，并让 ADPCM 状态跟踪最后的样本，以便后续压缩块继续。
     *
     * @param data 块数据
     * @param planar 输出
     * @param startFrame 起始帧
     * @param chunkFrames 本块帧数
     * @param channelCount 声道数
     * @param id 标识
     */
    private static void writeUncompressedChunk(
            byte[] data,
            short[][] planar,
            int startFrame,
            int chunkFrames,
            int channelCount,
            AssetId id) {
        int expected = chunkFrames * channelCount * Short.BYTES;
        if (data.length != expected) {
            throw new AssetFormatException(
                    "原文 AUD 块长度为 " + data.length + "，期望 " + expected + "：" + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(data);
        for (int frame = 0; frame < chunkFrames; frame++) {
            for (int channel = 0; channel < channelCount; channel++) {
                planar[channel][startFrame + frame] = input.readI16();
            }
        }
        // 原文块不走 ADPCM。预测状态在文件起始处建立，并只由压缩块更新，因此这里保持不变。
    }

    /**
     * 解码一个 IMA ADPCM 块。半字节先低后高，立体声按样本交错并使用独立状态。
     *
     * @param data 压缩数据
     * @param planar 输出
     * @param states 每声道状态
     * @param startFrame 起始帧
     * @param chunkFrames 本块帧数
     * @param channelCount 声道数
     * @param id 标识
     */
    private static void writeImaChunk(
            byte[] data,
            short[][] planar,
            ImaAdpcm[] states,
            int startFrame,
            int chunkFrames,
            int channelCount,
            AssetId id) {
        int totalNibbles = chunkFrames * channelCount;
        int requiredBytes = (totalNibbles + 1) / 2;
        if (data.length < requiredBytes) {
            throw new AssetFormatException(
                    "IMA ADPCM 块只有 "
                            + data.length
                            + " 字节，不足解码 "
                            + totalNibbles
                            + " 个样本所需的 "
                            + requiredBytes
                            + " 字节："
                            + id.name());
        }
        int nibbleIndex = 0;
        for (int frame = 0; frame < chunkFrames; frame++) {
            for (int channel = 0; channel < channelCount; channel++) {
                int packedByte = data[nibbleIndex / 2] & 0xFF;
                int nibble = (nibbleIndex & 1) == 0 ? (packedByte & 0x0F) : (packedByte >>> 4);
                planar[channel][startFrame + frame] = states[channel].decodeNibble(nibble);
                nibbleIndex++;
            }
        }
    }

    /**
     * 以 16 位有符号 PCM 写出全部样本，按帧交错。
     *
     * @param output 目标
     */
    private void writeUncompressedPcm(LittleEndianOutput output) {
        for (int frame = 0; frame < frameCount(); frame++) {
            for (int channel = 0; channel < channelCount(); channel++) {
                output.writeU16(planarPcm[channel][frame] & 0xFFFF);
            }
        }
    }

    /**
     * 按固定目标块大小把交错样本编码为 IMA ADPCM 分块。
     *
     * @param output 目标
     */
    private void writeImaChunks(LittleEndianOutput output) {
        int channelCount = channelCount();
        int framesPerChunk = (IMA_CHUNK_DATA_SIZE * 2) / channelCount;
        if (framesPerChunk <= 0) {
            throw new IllegalStateException("IMA 块大小无法容纳一个完整音频帧");
        }
        ImaAdpcm[] states = new ImaAdpcm[channelCount];
        for (int channel = 0; channel < channelCount; channel++) {
            states[channel] = new ImaAdpcm();
        }
        int frame = 0;
        while (frame < frameCount()) {
            int remaining = frameCount() - frame;
            int chunkFrames = Math.min(framesPerChunk, remaining);
            int totalNibbles = chunkFrames * channelCount;
            int packedSize = (totalNibbles + 1) / 2;
            byte[] packed = new byte[packedSize];
            int nibbleIndex = 0;
            for (int offset = 0; offset < chunkFrames; offset++) {
                for (int channel = 0; channel < channelCount; channel++) {
                    int nibble = states[channel].encodeSample(planarPcm[channel][frame + offset]);
                    if ((nibbleIndex & 1) == 0) {
                        packed[nibbleIndex / 2] = (byte) nibble;
                    } else {
                        packed[nibbleIndex / 2] |= (byte) (nibble << 4);
                    }
                    nibbleIndex++;
                }
            }
            int unpacked = chunkFrames * channelCount * Short.BYTES;
            output.writeU16(packedSize);
            output.writeU16(unpacked);
            output.writeI32(CHUNK_SIGNATURE);
            output.writeBytes(packed);
            frame += chunkFrames;
        }
    }
}
