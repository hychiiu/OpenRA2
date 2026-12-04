package org.openra2.assets.mix;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;

/**
 * 已解析的 MIX 容器。
 *
 * <p>若文件开头 16 位为 0，则视为 RA/TS/RA2 扩展头：随后的 16 位标志中，{@code 0x00010000} 表示数据区末尾带 20 字节 SHA-1，{@code
 * 0x00020000} 表示目录被 Blowfish 加密。否则视为早期无标志头。未知标志位会被拒绝。
 *
 * <p>目录不保存文件名。构造或解析时可提供一组候选名称；查找时按 {@link MixNameHash#CRC32}、{@link MixNameHash#CLASSIC} 以及 {@code
 * id:XXXXXXXX} 依次尝试。
 */
public final class MixFile implements MixArchive {

    /** 扩展头中表示带有 SHA-1 校验和的标志。 */
    public static final int FLAG_CHECKSUM = 0x00010000;

    /** 扩展头中表示目录被加密的标志。 */
    public static final int FLAG_ENCRYPTED = 0x00020000;

    /** 允许识别的标志位掩码。 */
    public static final int KNOWN_FLAGS = FLAG_CHECKSUM | FLAG_ENCRYPTED;

    /** SHA-1 校验和长度。 */
    public static final int CHECKSUM_LENGTH = 20;

    /** 单个目录项长度。 */
    private static final int ENTRY_SIZE = 12;

    /** 标准头（条目数 + 数据区大小）长度。 */
    private static final int STANDARD_HEADER_SIZE = 6;

    /** 允许的最大容器字节数，避免被损坏头部索要过大缓冲。 */
    private static final int MAX_ARCHIVE_SIZE = 0x4000_0000;

    /** 允许的最大条目数。 */
    private static final int MAX_ENTRY_COUNT = 65_535;

    /** 匹配 {@code id:} 后跟 8 位十六进制的目录名。 */
    private static final Pattern ID_NAME = Pattern.compile("(?i)id:[0-9A-F]{8}");

    private final AssetId id;
    private final boolean extended;
    private final boolean encrypted;
    private final boolean checksum;
    private final String[] entryNames;
    private final Map<String, AssetBytes> byName;
    private final Map<Long, MixEntry> byId;
    private final List<MixEntry> entries;

    /**
     * 从资源字节解析 MIX 容器。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 文件字节，不得为 {@code null}
     * @return 解析结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若头部、目录或数据区不合法
     */
    public static MixFile parse(AssetId id, AssetBytes bytes) {
        return parse(id, bytes, List.of());
    }

    /**
     * 从资源字节解析 MIX 容器，并用候选名称解析目录项。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 文件字节，不得为 {@code null}
     * @param candidateNames 候选逻辑名，不得为 {@code null}，不得含 {@code null} 元素
     * @return 解析结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数或名称元素为 {@code null}
     * @throws AssetFormatException 若头部、目录或数据区不合法
     */
    public static MixFile parse(AssetId id, AssetBytes bytes, List<String> candidateNames) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        Objects.requireNonNull(candidateNames, "candidateNames");
        if (bytes.size() < STANDARD_HEADER_SIZE) {
            throw new AssetFormatException("MIX 文件过短，无法容纳头部：" + id.name());
        }
        if (bytes.size() > MAX_ARCHIVE_SIZE) {
            throw new AssetFormatException("MIX 文件过大: " + bytes.size() + "：" + id.name());
        }
        LittleEndianInput peek = new LittleEndianInput(bytes);
        int firstWord = peek.readU16();
        boolean extended = firstWord == 0;
        ParsedDirectory directory;
        if (extended) {
            directory = parseExtended(id, bytes);
        } else {
            directory = parseClassic(id, bytes);
        }
        Map<Long, String> names = resolveNames(directory.entries, candidateNames);
        List<MixEntry> entries = new ArrayList<>(directory.entries.size());
        for (RawEntry raw : directory.entries) {
            Optional<String> name = Optional.ofNullable(names.get(raw.id));
            entries.add(new MixEntry(raw.id, name, raw.offset, raw.size, raw.bytes));
        }
        return new MixFile(
                id, directory.extended, directory.encrypted, directory.checksum, entries);
    }

    /**
     * 用条目和写出选项构造容器。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param entries 条目，不得为 {@code null}；标识不得重复
     * @param options 写出选项，不得为 {@code null}
     * @return 容器，永不为 {@code null}
     * @throws NullPointerException 若任一参数或条目为 {@code null}
     * @throws IllegalArgumentException 若标识重复
     */
    public static MixFile of(AssetId id, List<MixEntry> entries, MixWriteOptions options) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(entries, "entries");
        Objects.requireNonNull(options, "options");
        List<MixEntry> copy = new ArrayList<>(entries.size());
        for (MixEntry entry : entries) {
            Objects.requireNonNull(entry, "entry");
            copy.add(entry);
        }
        return new MixFile(id, options.extended(), options.encrypted(), options.checksum(), copy);
    }

    /**
     * 用给定选项把本容器编码为 MIX 文件字节。
     *
     * @param options 写出选项，不得为 {@code null}
     * @return 文件字节，永不为 {@code null}
     * @throws NullPointerException 若 {@code options} 为 {@code null}
     */
    public AssetBytes toAssetBytes(MixWriteOptions options) {
        Objects.requireNonNull(options, "options");
        List<MixEntry> ordered = new ArrayList<>(entries);
        ordered.sort(Comparator.comparingInt((MixEntry entry) -> (int) entry.id()));
        LittleEndianOutput body = new LittleEndianOutput();
        int[] offsets = new int[ordered.size()];
        int cursor = 0;
        for (int i = 0; i < ordered.size(); i++) {
            offsets[i] = cursor;
            AssetBytes payload = ordered.get(i).bytes();
            body.writeBytes(payload.toByteArray());
            cursor += payload.size();
        }
        byte[] dataSection = body.toByteArray();
        if (options.extended()) {
            return writeExtended(options, ordered, offsets, dataSection);
        }
        return writeClassic(ordered, offsets, dataSection);
    }

    /**
     * 判断本容器是否使用扩展头。
     *
     * @return 若为扩展头返回 {@code true}
     */
    public boolean extended() {
        return extended;
    }

    /**
     * 判断目录是否曾加密。
     *
     * @return 若为加密扩展头返回 {@code true}
     */
    public boolean encrypted() {
        return encrypted;
    }

    /**
     * 判断文件是否带 SHA-1 校验和。
     *
     * @return 若带校验和返回 {@code true}
     */
    public boolean hasChecksum() {
        return checksum;
    }

    /**
     * 返回按有符号标识排序的条目列表。
     *
     * @return 条目列表，永不为 {@code null}
     */
    public List<MixEntry> entries() {
        return entries;
    }

    /**
     * 用额外候选名称解析尚未命名的条目，返回新的容器。
     *
     * @param candidateNames 候选逻辑名，不得为 {@code null}
     * @return 新的容器，永不为 {@code null}
     * @throws NullPointerException 若参数或其中元素为 {@code null}
     */
    public MixFile withNames(List<String> candidateNames) {
        Objects.requireNonNull(candidateNames, "candidateNames");
        List<RawEntry> raw = new ArrayList<>(entries.size());
        for (MixEntry entry : entries) {
            raw.add(new RawEntry(entry.id(), entry.offset(), entry.size(), entry.bytes()));
        }
        Map<Long, String> names = resolveNames(raw, candidateNames);
        List<MixEntry> resolved = new ArrayList<>(entries.size());
        for (MixEntry entry : entries) {
            Optional<String> name =
                    entry.name().isPresent()
                            ? entry.name()
                            : Optional.ofNullable(names.get(entry.id()));
            resolved.add(
                    new MixEntry(entry.id(), name, entry.offset(), entry.size(), entry.bytes()));
        }
        return new MixFile(id, extended, encrypted, checksum, resolved);
    }

    private MixFile(
            AssetId id,
            boolean extended,
            boolean encrypted,
            boolean checksum,
            List<MixEntry> source) {
        this.id = id;
        this.extended = extended;
        this.encrypted = encrypted;
        this.checksum = checksum;
        Map<Long, MixEntry> idMap = new LinkedHashMap<>();
        Map<String, AssetBytes> nameMap = new LinkedHashMap<>();
        List<String> names = new ArrayList<>(source.size());
        for (MixEntry entry : source) {
            if (idMap.containsKey(entry.id())) {
                throw new IllegalArgumentException("MIX 条目标识重复: " + MixEntry.hexId(entry.id()));
            }
            idMap.put(entry.id(), entry);
            String directoryName = entry.directoryName();
            if (nameMap.containsKey(directoryName)) {
                throw new IllegalArgumentException("MIX 条目名称重复: " + directoryName);
            }
            nameMap.put(directoryName, entry.bytes());
            if (entry.name().isPresent()) {
                nameMap.putIfAbsent(entry.name().orElseThrow(), entry.bytes());
            }
            names.add(directoryName);
        }
        names.sort(Comparator.naturalOrder());
        this.entryNames = names.toArray(String[]::new);
        this.byName = nameMap;
        this.byId = Map.copyOf(idMap);
        this.entries = List.copyOf(source);
    }

    @Override
    public AssetId id() {
        return id;
    }

    @Override
    public int entryCount() {
        return entries.size();
    }

    @Override
    public String[] entryNames() {
        return entryNames.clone();
    }

    @Override
    public Optional<AssetBytes> find(String name) {
        Objects.requireNonNull(name, "name");
        AssetBytes direct = byName.get(name);
        if (direct != null) {
            return Optional.of(direct);
        }
        MixEntry byCrc = lookupByHash(MixNameHash.CRC32, name);
        if (byCrc != null) {
            return Optional.of(byCrc.bytes());
        }
        MixEntry byClassic = lookupByHash(MixNameHash.CLASSIC, name);
        if (byClassic != null) {
            return Optional.of(byClassic.bytes());
        }
        if (ID_NAME.matcher(name).matches()) {
            long hashedId = Long.parseLong(name.substring(MixEntry.ID_NAME_PREFIX.length()), 16);
            MixEntry entry = byId.get(hashedId);
            if (entry != null) {
                return Optional.of(entry.bytes());
            }
        }
        return Optional.empty();
    }

    /**
     * 只用指定哈希查找条目，不回退到另一种算法，也不走已绑定的逻辑名。
     *
     * <p>RA2/YR 目录里的标识是 CRC-32。若再拿 TD/RA1 的循环哈希去对同一目录，两个不同文件名可能撞到同一标识，从而把错误的条目当成命中。零售库查找只走本方法并传入
     * {@link MixNameHash#CRC32}。
     *
     * @param name 逻辑文件名，不得为 {@code null}
     * @param hash 哈希算法，不得为 {@code null}
     * @return 命中的字节；找不到时为空
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public Optional<AssetBytes> find(String name, MixNameHash hash) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(hash, "hash");
        MixEntry entry = lookupByHash(hash, name);
        if (entry == null) {
            return Optional.empty();
        }
        return Optional.of(entry.bytes());
    }

    /**
     * 按指定哈希查找条目；若名称不是合法 MIX 文件名则视为未命中。
     *
     * @param hash 哈希算法
     * @param name 名称
     * @return 命中的条目，未命中时为 {@code null}
     */
    private MixEntry lookupByHash(MixNameHash hash, String name) {
        try {
            return byId.get(hash.hash(name));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /**
     * 解析早期无标志 MIX。
     *
     * @param id 资源标识
     * @param bytes 文件字节
     * @return 目录
     */
    private static ParsedDirectory parseClassic(AssetId id, AssetBytes bytes) {
        LittleEndianInput input = new LittleEndianInput(bytes);
        int count = input.readU16();
        long dataSize = input.readU32();
        int dataStart = STANDARD_HEADER_SIZE + count * ENTRY_SIZE;
        return parseDirectory(id, bytes, input, false, false, false, dataStart, count, dataSize);
    }

    /**
     * 解析带标志的扩展 MIX。
     *
     * @param id 资源标识
     * @param bytes 文件字节
     * @return 目录
     */
    private static ParsedDirectory parseExtended(AssetId id, AssetBytes bytes) {
        LittleEndianInput input = new LittleEndianInput(bytes);
        long flagsValue = input.readU32();
        int flags = (int) flagsValue;
        if ((flags & ~KNOWN_FLAGS) != 0) {
            throw new AssetFormatException(
                    "MIX 含有未知标志位 0x" + Integer.toHexString(flags) + "：" + id.name());
        }
        boolean checksum = (flags & FLAG_CHECKSUM) != 0;
        boolean encrypted = (flags & FLAG_ENCRYPTED) != 0;
        if (!encrypted) {
            int count = input.readU16();
            long dataSize = input.readU32();
            int headerEnd = 4 + STANDARD_HEADER_SIZE + count * ENTRY_SIZE;
            return parseDirectory(
                    id, bytes, input, true, false, checksum, headerEnd, count, dataSize);
        }
        if (bytes.size() < 4 + MixHeaderCipher.KEY_SOURCE_LENGTH + MixHeaderCipher.BLOCK_SIZE) {
            throw new AssetFormatException("加密 MIX 过短，无法容纳密钥源和首个密文分组：" + id.name());
        }
        byte[] keySource = input.readBytes(MixHeaderCipher.KEY_SOURCE_LENGTH);
        byte[] blowfishKey = MixHeaderCipher.deriveKey(keySource);
        byte[] firstCipher = input.readBytes(MixHeaderCipher.BLOCK_SIZE);
        byte[] firstPlain = MixHeaderCipher.decrypt(blowfishKey, firstCipher);
        LittleEndianInput first = new LittleEndianInput(firstPlain);
        int count = first.readU16();
        long dataSize = first.readU32();
        if (count > MAX_ENTRY_COUNT) {
            throw new AssetFormatException("MIX 条目数过大: " + count + "：" + id.name());
        }
        int directoryBytes = STANDARD_HEADER_SIZE + count * ENTRY_SIZE;
        int aligned = MixHeaderCipher.align(directoryBytes);
        int already = MixHeaderCipher.BLOCK_SIZE;
        if (aligned > already) {
            int remaining = aligned - already;
            if (input.remaining() < remaining) {
                throw new AssetFormatException(
                        "加密 MIX 目录被截断，还需要 " + remaining + " 字节：" + id.name());
            }
            byte[] restCipher = input.readBytes(remaining);
            byte[] restPlain = MixHeaderCipher.decrypt(blowfishKey, restCipher);
            byte[] headerPlain = new byte[aligned];
            System.arraycopy(firstPlain, 0, headerPlain, 0, firstPlain.length);
            System.arraycopy(restPlain, 0, headerPlain, firstPlain.length, restPlain.length);
            first = new LittleEndianInput(headerPlain);
            first.seek(0);
            first.readU16();
            first.readU32();
        }
        int headerEnd = 4 + MixHeaderCipher.KEY_SOURCE_LENGTH + aligned;
        return parseDirectoryFromDecoded(
                id, bytes, first, true, true, checksum, headerEnd, count, dataSize);
    }

    /**
     * 从已经定位到目录起始的读取器解析明文目录。
     *
     * @param id 资源标识
     * @param bytes 整个文件
     * @param input 已读过头部计数字段之前或之后的读取器，取决于调用方
     * @param extended 是否扩展头
     * @param encrypted 是否加密
     * @param checksum 是否有校验和
     * @param headerEnd 数据区在文件中的起始偏移
     * @param count 条目数
     * @param dataSize 声明的数据区大小
     * @return 目录
     */
    private static ParsedDirectory parseDirectory(
            AssetId id,
            AssetBytes bytes,
            LittleEndianInput input,
            boolean extended,
            boolean encrypted,
            boolean checksum,
            int headerEnd,
            int count,
            long dataSize) {
        if (count > MAX_ENTRY_COUNT) {
            throw new AssetFormatException("MIX 条目数过大: " + count + "：" + id.name());
        }
        int directoryBytes = count * ENTRY_SIZE;
        if (input.remaining() < directoryBytes) {
            throw new AssetFormatException(
                    "MIX 目录被截断，需要 "
                            + directoryBytes
                            + " 字节，剩余 "
                            + input.remaining()
                            + "："
                            + id.name());
        }
        List<RawEntry> entries = readEntries(input, id, bytes, headerEnd, count, dataSize);
        verifyDataSection(id, bytes, headerEnd, dataSize, checksum);
        return new ParsedDirectory(extended, encrypted, checksum, entries);
    }

    /**
     * 从已解密的目录缓冲解析条目。
     *
     * @param id 资源标识
     * @param bytes 整个文件
     * @param decoded 已定位到第一条目录项的读取器
     * @param extended 是否扩展头
     * @param encrypted 是否加密
     * @param checksum 是否有校验和
     * @param headerEnd 数据区起始
     * @param count 条目数
     * @param dataSize 数据区大小
     * @return 目录
     */
    private static ParsedDirectory parseDirectoryFromDecoded(
            AssetId id,
            AssetBytes bytes,
            LittleEndianInput decoded,
            boolean extended,
            boolean encrypted,
            boolean checksum,
            int headerEnd,
            int count,
            long dataSize) {
        List<RawEntry> entries = readEntries(decoded, id, bytes, headerEnd, count, dataSize);
        verifyDataSection(id, bytes, headerEnd, dataSize, checksum);
        return new ParsedDirectory(extended, encrypted, checksum, entries);
    }

    /**
     * 读取全部目录项并抽出对应数据。
     *
     * @param input 目录读取器
     * @param id 资源标识
     * @param bytes 整个文件
     * @param headerEnd 数据区起始
     * @param count 条目数
     * @param dataSize 数据区大小
     * @return 条目列表
     */
    private static List<RawEntry> readEntries(
            LittleEndianInput input,
            AssetId id,
            AssetBytes bytes,
            int headerEnd,
            int count,
            long dataSize) {
        if (dataSize > MAX_ARCHIVE_SIZE) {
            throw new AssetFormatException("MIX 数据区声明过大: " + dataSize + "：" + id.name());
        }
        List<RawEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            long entryId = input.readU32();
            long offsetValue = input.readU32();
            long sizeValue = input.readU32();
            if (offsetValue > Integer.MAX_VALUE || sizeValue > Integer.MAX_VALUE) {
                throw new AssetFormatException(
                        "第 "
                                + i
                                + " 个 MIX 条目的偏移或长度超出范围: offset="
                                + offsetValue
                                + ", size="
                                + sizeValue
                                + "："
                                + id.name());
            }
            if (offsetValue + sizeValue < offsetValue || offsetValue + sizeValue > dataSize) {
                throw new AssetFormatException(
                        "第 "
                                + i
                                + " 个 MIX 条目 ["
                                + offsetValue
                                + ", "
                                + (offsetValue + sizeValue)
                                + ") 超出数据区 "
                                + dataSize
                                + "："
                                + id.name());
            }
            int offset = (int) offsetValue;
            int size = (int) sizeValue;
            long absolute = (long) headerEnd + offset;
            if (absolute + size > bytes.size()) {
                throw new AssetFormatException(
                        "第 "
                                + i
                                + " 个 MIX 条目的数据被截断，绝对偏移 "
                                + absolute
                                + " 长度 "
                                + size
                                + "，文件长 "
                                + bytes.size()
                                + "："
                                + id.name());
            }
            AssetBytes payload = bytes.slice((int) absolute, size);
            entries.add(new RawEntry(entryId, offset, size, payload));
        }
        return entries;
    }

    /**
     * 校验数据区长度，并在声明了校验和时核对 SHA-1。
     *
     * @param id 资源标识
     * @param bytes 整个文件
     * @param headerEnd 数据区起始
     * @param dataSize 声明的数据区大小
     * @param checksum 是否有校验和
     */
    private static void verifyDataSection(
            AssetId id, AssetBytes bytes, int headerEnd, long dataSize, boolean checksum) {
        long needed = (long) headerEnd + dataSize + (checksum ? CHECKSUM_LENGTH : 0);
        if (needed > bytes.size()) {
            throw new AssetFormatException(
                    "MIX 数据区被截断：头部结束于 "
                            + headerEnd
                            + "，声明数据 "
                            + dataSize
                            + (checksum ? " 并带 20 字节校验和" : "")
                            + "，文件长 "
                            + bytes.size()
                            + "："
                            + id.name());
        }
        if (!checksum) {
            return;
        }
        int checksumOffset = headerEnd + (int) dataSize;
        byte[] expected = new byte[CHECKSUM_LENGTH];
        byte[] all = bytes.toByteArray();
        System.arraycopy(all, checksumOffset, expected, 0, CHECKSUM_LENGTH);
        byte[] actual = sha1(all, headerEnd, (int) dataSize);
        if (!Arrays.equals(expected, actual)) {
            throw new AssetFormatException(
                    "MIX SHA-1 校验和不匹配，声明为 "
                            + hex(expected)
                            + "，实际为 "
                            + hex(actual)
                            + "："
                            + id.name());
        }
    }

    /**
     * 写出无标志 MIX。
     *
     * @param ordered 已按标识排序的条目
     * @param offsets 数据区内偏移
     * @param dataSection 数据区
     * @return 文件字节
     */
    private static AssetBytes writeClassic(
            List<MixEntry> ordered, int[] offsets, byte[] dataSection) {
        LittleEndianOutput output =
                new LittleEndianOutput(
                        STANDARD_HEADER_SIZE + ordered.size() * ENTRY_SIZE + dataSection.length);
        output.writeU16(ordered.size());
        output.writeU32(dataSection.length);
        writeIndex(output, ordered, offsets);
        output.writeBytes(dataSection);
        return new AssetBytes(output.toByteArray());
    }

    /**
     * 写出扩展 MIX。
     *
     * @param options 选项
     * @param ordered 已排序条目
     * @param offsets 数据区内偏移
     * @param dataSection 数据区
     * @return 文件字节
     */
    private static AssetBytes writeExtended(
            MixWriteOptions options, List<MixEntry> ordered, int[] offsets, byte[] dataSection) {
        int flags = 0;
        if (options.encrypted()) {
            flags |= FLAG_ENCRYPTED;
        }
        if (options.checksum()) {
            flags |= FLAG_CHECKSUM;
        }
        LittleEndianOutput headerAndIndex =
                new LittleEndianOutput(STANDARD_HEADER_SIZE + ordered.size() * ENTRY_SIZE);
        headerAndIndex.writeU16(ordered.size());
        headerAndIndex.writeU32(dataSection.length);
        writeIndex(headerAndIndex, ordered, offsets);
        LittleEndianOutput output = new LittleEndianOutput();
        output.writeU32(flags);
        if (options.encrypted()) {
            byte[] key = options.blowfishKey().orElseGet(MixFile::newBlowfishKey);
            byte[] keySource = MixHeaderCipher.wrapKey(key);
            output.writeBytes(keySource);
            byte[] plain = headerAndIndex.toByteArray();
            int aligned = MixHeaderCipher.align(plain.length);
            byte[] padded = Arrays.copyOf(plain, aligned);
            output.writeBytes(MixHeaderCipher.encrypt(key, padded));
        } else {
            output.writeBytes(headerAndIndex.toByteArray());
        }
        output.writeBytes(dataSection);
        if (options.checksum()) {
            output.writeBytes(sha1(dataSection, 0, dataSection.length));
        }
        return new AssetBytes(output.toByteArray());
    }

    /**
     * 写出目录项。
     *
     * @param output 写出器
     * @param ordered 条目
     * @param offsets 偏移
     */
    private static void writeIndex(
            LittleEndianOutput output, List<MixEntry> ordered, int[] offsets) {
        for (int i = 0; i < ordered.size(); i++) {
            MixEntry entry = ordered.get(i);
            output.writeU32(entry.id());
            output.writeU32(offsets[i]);
            output.writeU32(entry.size());
        }
    }

    /**
     * 用候选名称匹配条目标识。
     *
     * @param entries 原始条目
     * @param candidateNames 候选名
     * @return 标识到名称的映射
     */
    private static Map<Long, String> resolveNames(
            List<RawEntry> entries, List<String> candidateNames) {
        Map<Long, String> names = new LinkedHashMap<>();
        // 先按 RA2/YR 的 CRC-32 绑定；只有仍未命名的条目才允许 TD/RA1 循环哈希命中。
        // 否则「名字的 CLASSIC 值恰好等于另一文件的 CRC-32 标识」会把错误文件标成该名字。
        for (String candidate : candidateNames) {
            Objects.requireNonNull(candidate, "candidateName");
            long crc = MixNameHash.CRC32.hash(candidate);
            for (RawEntry entry : entries) {
                if (entry.id == crc) {
                    names.putIfAbsent(entry.id, candidate);
                }
            }
        }
        for (String candidate : candidateNames) {
            long classic = MixNameHash.CLASSIC.hash(candidate);
            if (names.containsValue(candidate)) {
                continue;
            }
            for (RawEntry entry : entries) {
                if (entry.id == classic) {
                    names.putIfAbsent(entry.id, candidate);
                }
            }
        }
        return names;
    }

    /**
     * 生成 56 字节伪随机密钥。此处仅用于写出器在调用方未指定密钥时构造合法加密头，不进入模拟或联机路径。
     *
     * @return 密钥
     */
    private static byte[] newBlowfishKey() {
        byte[] key = new byte[MixHeaderCipher.BLOWFISH_KEY_LENGTH];
        new java.security.SecureRandom().nextBytes(key);
        return key;
    }

    /**
     * 计算一段字节的 SHA-1。
     *
     * @param data 数据
     * @param offset 起始
     * @param length 长度
     * @return 20 字节摘要
     */
    private static byte[] sha1(byte[] data, int offset, int length) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            digest.update(data, offset, length);
            return digest.digest();
        } catch (NoSuchAlgorithmException exception) {
            throw new AssetFormatException("当前 JDK 不提供 SHA-1", exception);
        }
    }

    /**
     * 把字节数组格式化为大写十六进制。
     *
     * @param value 字节
     * @return 文本
     */
    private static String hex(byte[] value) {
        StringBuilder builder = new StringBuilder(value.length * 2);
        for (byte item : value) {
            builder.append(String.format(java.util.Locale.ROOT, "%02X", item & 0xFF));
        }
        return builder.toString();
    }

    /**
     * 解析得到的目录。
     *
     * @param extended 是否扩展头
     * @param encrypted 是否加密
     * @param checksum 是否有校验和
     * @param entries 条目
     */
    private record ParsedDirectory(
            boolean extended, boolean encrypted, boolean checksum, List<RawEntry> entries) {}

    /**
     * 尚未绑定逻辑名的目录项。
     *
     * @param id 标识
     * @param offset 数据区内偏移
     * @param size 长度
     * @param bytes 内容
     */
    private record RawEntry(long id, int offset, int size, AssetBytes bytes) {}
}
