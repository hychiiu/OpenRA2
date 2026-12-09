package org.openra2.assets.aud;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/**
 * 已解析的 Westwood 零售 {@code audio(md).idx + audio(md).bag} 音频索引与容器档案。
 *
 * <p>{@code IDX} 头由 {@code "GABA"}（小端 {@code 0x41424147}）、{@code version}（u32）与 {@code
 * count}（u32）构成。每条以 16 字节 NUL 结尾的 ASCII 名称开头，随后是 {@code offset}、{@code size}、{@code
 * sampleRate}、{@code flags}（{@code 0x01} 立体声、{@code 0x02} 16 位、{@code 0x08} IMA ADPCM）和 {@code
 * chunkSize}。零售原版索引到此结束，每条 36 字节；带 4 字节保留字的索引每条 40 字节。两种长度都按文件总长识别。
 */
public final class AudioBagArchive {

    /** IDX 魔数 {@code "GABA"}（ASCII）。 */
    public static final String IDX_MAGIC = "GABA";

    /** IDX 头长度（12 字节）。 */
    public static final int IDX_HEADER_SIZE = 12;

    /** 带 4 字节保留字的 IDX 目录项长度。 */
    public static final int IDX_ENTRY_SIZE = 40;

    /** 零售原版 IDX 目录项长度。版本 2 省略末尾保留字。 */
    public static final int IDX_ENTRY_SIZE_COMPACT = 36;

    /** 立体声标志位。 */
    public static final int FLAG_STEREO = 0x01;

    /** 16 位样本标志位。 */
    public static final int FLAG_SIXTEEN_BIT = 0x02;

    /** IMA ADPCM 压缩标志位。 */
    public static final int FLAG_IMA_ADPCM = 0x08;

    private static final int MAX_ENTRIES = 65_536;

    /**
     * 索引表中的一条音频切片元数据。
     *
     * @param name 规范化小写条目名称，不得为 {@code null} 或空白
     * @param offset 在 {@code BAG} 中的字节偏移
     * @param size 载荷字节长度
     * @param sampleRate 采样率（赫兹）
     * @param flags 标志位组合
     * @param chunkSize ADPCM 分块字节数
     */
    public record BagEntry(
            String name, int offset, int size, int sampleRate, int flags, int chunkSize) {

        /**
         * 判断是否为立体声条目。
         *
         * @return 立体声返回 {@code true}
         */
        public boolean isStereo() {
            return (flags & FLAG_STEREO) != 0;
        }

        /**
         * 判断是否为 16 位样本条目。
         *
         * @return 16 位返回 {@code true}
         */
        public boolean isSixteenBit() {
            return (flags & FLAG_SIXTEEN_BIT) != 0;
        }

        /**
         * 判断是否使用 IMA ADPCM 压缩。
         *
         * @return IMA ADPCM 返回 {@code true}
         */
        public boolean isImaAdpcm() {
            return (flags & FLAG_IMA_ADPCM) != 0;
        }
    }

    /**
     * 构造合成 {@code IDX + BAG} 时使用的单条编码输入描述。
     *
     * @param name 条目名称（最多 16 字节，建议不含扩展名），不得为 {@code null} 或空白
     * @param payload 条目原始或 WAV 包装载荷字节，不得为 {@code null}
     * @param sampleRate 采样率
     * @param flags 标志位
     * @param chunkSize 分块大小
     */
    public record EncodedEntry(
            String name, AssetBytes payload, int sampleRate, int flags, int chunkSize) {

        /**
         * 校验编码输入字段合法性。
         *
         * @throws NullPointerException 若 {@code name} 或 {@code payload} 为 {@code null}
         * @throws IllegalArgumentException 若名称空白或长度超过 16 字节
         */
        public EncodedEntry {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(payload, "payload");
            if (name.isBlank() || name.length() > 16) {
                throw new IllegalArgumentException("BAG 条目名长度必须位于 [1, 16]: " + name);
            }
        }
    }

    /**
     * 编码产出的成对 {@code IDX} 与 {@code BAG} 字节容器。
     *
     * @param idxBytes 索引文件字节，永不为 {@code null}
     * @param bagBytes 数据包字节，永不为 {@code null}
     */
    public record EncodedPair(AssetBytes idxBytes, AssetBytes bagBytes) {}

    private final AssetId id;
    private final AssetBytes bagBytes;
    private final Map<String, BagEntry> entriesByLowerStem;

    private AudioBagArchive(
            AssetId id, AssetBytes bagBytes, Map<String, BagEntry> entriesByLowerStem) {
        this.id = id;
        this.bagBytes = bagBytes;
        this.entriesByLowerStem = Map.copyOf(entriesByLowerStem);
    }

    /**
     * 从成对的 {@code .idx} 与 {@code .bag} 字节解析零售音频档案。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param idxBytes 索引文件字节，不得为 {@code null}
     * @param bagBytes 音频数据体字节，不得为 {@code null}
     * @return 解析后的档案，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若魔数不符、索引被截断或条目偏移超出 {@code BAG} 长度
     */
    public static AudioBagArchive parse(AssetId id, AssetBytes idxBytes, AssetBytes bagBytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(idxBytes, "idxBytes");
        Objects.requireNonNull(bagBytes, "bagBytes");
        if (idxBytes.size() < IDX_HEADER_SIZE) {
            throw new AssetFormatException("IDX 索引过短，无法容纳 12 字节头部: " + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(idxBytes);
        String magic = input.readFourCc();
        if (!IDX_MAGIC.equals(magic)) {
            throw new AssetFormatException("IDX 魔数应为 GABA，实际为 " + magic + ": " + id.name());
        }
        input.readU32();
        long countVal = input.readU32();
        if (countVal > MAX_ENTRIES) {
            throw new AssetFormatException("IDX 条目数量过大: " + countVal + " (" + id.name() + ")");
        }
        int count = (int) countVal;
        int entrySize = entryStride(id, count, idxBytes.size());

        Map<String, BagEntry> entries = new LinkedHashMap<>(count);
        for (int i = 0; i < count; i++) {
            String rawName = input.readAsciiZ(16);
            long offsetVal = input.readU32();
            long sizeVal = input.readU32();
            long sampleRateVal = input.readU32();
            int flags = input.readI32();
            int chunkSize = input.readI32();
            if (entrySize == IDX_ENTRY_SIZE) {
                input.skip(4);
            }
            if (offsetVal > Integer.MAX_VALUE
                    || sizeVal > Integer.MAX_VALUE
                    || offsetVal + sizeVal > bagBytes.size()) {
                throw new AssetFormatException(
                        "BAG 条目 "
                                + rawName
                                + " 区间 ["
                                + offsetVal
                                + ", +"
                                + sizeVal
                                + ") 超出 BAG 大小 "
                                + bagBytes.size());
            }
            String stem = normalizeStem(rawName);
            if (!stem.isEmpty()) {
                BagEntry entry =
                        new BagEntry(
                                stem,
                                (int) offsetVal,
                                (int) sizeVal,
                                (int) sampleRateVal,
                                flags,
                                chunkSize);
                entries.putIfAbsent(stem, entry);
            }
        }
        return new AudioBagArchive(id, bagBytes, entries);
    }

    /**
     * 将一组音频条目编码为合法的 Westwood {@code .idx} 与 {@code .bag} 文件字节对（用于测试与夹具生成）。
     *
     * @param entries 待打包条目列表，不得为 {@code null}
     * @return 成对字节容器，永不为 {@code null}
     * @throws NullPointerException 若 {@code entries} 为 {@code null}
     */
    public static EncodedPair encode(List<EncodedEntry> entries) {
        Objects.requireNonNull(entries, "entries");
        LittleEndianOutput idx =
                new LittleEndianOutput(IDX_HEADER_SIZE + entries.size() * IDX_ENTRY_SIZE);
        LittleEndianOutput bag = new LittleEndianOutput();
        idx.writeFourCc(IDX_MAGIC);
        idx.writeU32(2);
        idx.writeU32(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            EncodedEntry entry = entries.get(i);
            int offset = bag.size();
            byte[] raw = entry.payload().toByteArray();
            bag.writeBytes(raw);
            idx.writeAsciiZ(entry.name(), 16);
            idx.writeU32(offset);
            idx.writeU32(raw.length);
            idx.writeU32(entry.sampleRate());
            idx.writeI32(entry.flags());
            idx.writeI32(entry.chunkSize());
            idx.writeU32(0);
        }
        return new EncodedPair(
                new AssetBytes(idx.toByteArray()), new AssetBytes(bag.toByteArray()));
    }

    /**
     * 返回本音频档案的逻辑资源标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    public AssetId id() {
        return id;
    }

    /**
     * 返回本档案收录的索引条目数量。
     *
     * @return 条目数，恒为非负
     */
    public int entryCount() {
        return entriesByLowerStem.size();
    }

    /**
     * 返回全部去重小写条目名（不含扩展名）。
     *
     * @return 不可变名称列表，永不为 {@code null}
     */
    public List<String> entryNames() {
        return List.copyOf(entriesByLowerStem.keySet());
    }

    /**
     * 按样本主文件名查找条目（忽略大小写及可选 {@code .wav}/{@code .aud} 后缀）。
     *
     * @param stemOrFileName 样本名称，不得为 {@code null}
     * @return 元数据条目；找不到时为空
     * @throws NullPointerException 若 {@code stemOrFileName} 为 {@code null}
     */
    public Optional<BagEntry> find(String stemOrFileName) {
        Objects.requireNonNull(stemOrFileName, "stemOrFileName");
        return Optional.ofNullable(entriesByLowerStem.get(normalizeStem(stemOrFileName)));
    }

    /**
     * 按名称从 {@code BAG} 提取并解码对应音频为 16 位 PCM {@link AudioSample}。
     *
     * @param stemOrFileName 样本名称（可带或不带扩展名），不得为 {@code null}
     * @return 解码样本；找不到对应条目时为空
     * @throws NullPointerException 若 {@code stemOrFileName} 为 {@code null}
     * @throws AssetFormatException 若条目的音频数据损坏或格式不受支持
     */
    public Optional<AudioSample> decode(String stemOrFileName) {
        Objects.requireNonNull(stemOrFileName, "stemOrFileName");
        Optional<BagEntry> opt = find(stemOrFileName);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        BagEntry entry = opt.get();
        AssetBytes slice = bagBytes.slice(entry.offset(), entry.size());
        AssetId sampleId = AssetId.of(AssetKind.AUD, entry.name());
        return Optional.of(
                WavFile.decodeRawBagSample(
                        sampleId,
                        slice,
                        entry.sampleRate(),
                        entry.isStereo() ? 2 : 1,
                        entry.isSixteenBit(),
                        entry.isImaAdpcm(),
                        entry.chunkSize()));
    }

    /**
     * 按文件长度选择目录项步长。总长够 40 字节步长时读保留字，否则按零售 36 字节步长读取。
     *
     * @param id 逻辑标识
     * @param count 头部声明的条目数
     * @param idxSize 索引字节数
     * @return {@link #IDX_ENTRY_SIZE} 或 {@link #IDX_ENTRY_SIZE_COMPACT}
     * @throws AssetFormatException 若索引短于 36 字节步长
     */
    private static int entryStride(AssetId id, int count, int idxSize) {
        long compact = (long) IDX_HEADER_SIZE + (long) count * IDX_ENTRY_SIZE_COMPACT;
        long padded = (long) IDX_HEADER_SIZE + (long) count * IDX_ENTRY_SIZE;
        if (idxSize >= padded) {
            return IDX_ENTRY_SIZE;
        }
        if (idxSize >= compact) {
            return IDX_ENTRY_SIZE_COMPACT;
        }
        throw new AssetFormatException("IDX 文件被截断，期望至少 " + compact + " 字节: " + id.name());
    }

    /** 规范化样本主名：去空白、转小写并剥离常见扩展名。 */
    static String normalizeStem(String name) {
        String s = name.strip().toLowerCase(Locale.ROOT);
        if (s.endsWith(".wav") || s.endsWith(".aud")) {
            s = s.substring(0, s.length() - 4);
        }
        return s;
    }
}
