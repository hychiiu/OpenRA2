package org.openra2.assets.csf;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;

/**
 * 已解析的 CSF 字符串表。
 *
 * <p>文件以标识 {@code " FSC"} 开头，随后是版本、标签数、字符串数、未使用字段和语言编号。RA2 使用版本 3，本解析器同时接受版本 2。每个标签以 {@code " LBL"}
 * 开头；字符串以 {@code " RTS"} 或 {@code "WRTS"} 开头，UTF-16LE 文本按字节取反编码。查找键时忽略大小写，后出现的同名键覆盖先前的值。
 */
public final class CsfFile implements StringTable {

    /** CSF 文件标识，按文件中的字面字节顺序书写。 */
    public static final String SIGNATURE = " FSC";

    /** 标签标识。 */
    public static final String LABEL_SIGNATURE = " LBL";

    /** 不含附加值的字符串标识。 */
    public static final String VALUE_SIGNATURE = " RTS";

    /** 含附加值的字符串标识。 */
    public static final String VALUE_WITH_EXTRA_SIGNATURE = "WRTS";

    /** RA2 使用的格式版本。 */
    public static final int VERSION_RA2 = 3;

    /** 可接受的最低版本。 */
    public static final int VERSION_MIN = 2;

    /** 可接受的最高版本。 */
    public static final int VERSION_MAX = 3;

    /** 允许的最大条目数，用于拒绝显然损坏的头部。 */
    private static final int MAX_ENTRIES = 1_000_000;

    /** 允许的最大字符串长度（UTF-16 码元数）。 */
    private static final int MAX_STRING_CHARS = 1_000_000;

    private final AssetId id;
    private final int version;
    private final int languageCode;
    private final Map<String, CsfEntry> entriesByCaseKey;
    private final String[] keys;

    /**
     * 从资源字节解析 CSF 字符串表。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 文件字节，不得为 {@code null}
     * @return 解析结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若标识、版本、标签或字符串数据不合法
     */
    public static CsfFile parse(AssetId id, AssetBytes bytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() < 24) {
            throw new AssetFormatException("CSF 文件过短，无法容纳 24 字节头部：" + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(bytes);
        String signature = input.readFourCc();
        if (!SIGNATURE.equals(signature)) {
            throw new AssetFormatException(
                    "不是 CSF 文件，标识为 \"" + escape(signature) + "\"：" + id.name());
        }
        long versionValue = input.readU32();
        long labelCountValue = input.readU32();
        long stringCountValue = input.readU32();
        input.readU32();
        long languageValue = input.readU32();
        if (versionValue < VERSION_MIN || versionValue > VERSION_MAX) {
            throw new AssetFormatException(
                    "不支持的 CSF 版本 "
                            + versionValue
                            + "，本解析器接受 "
                            + VERSION_MIN
                            + " 或 "
                            + VERSION_MAX
                            + "："
                            + id.name());
        }
        if (labelCountValue > MAX_ENTRIES || stringCountValue > MAX_ENTRIES) {
            throw new AssetFormatException(
                    "CSF 条目数过大: labels="
                            + labelCountValue
                            + ", strings="
                            + stringCountValue
                            + "："
                            + id.name());
        }
        int labelCount = (int) labelCountValue;
        int declaredStringCount = (int) stringCountValue;
        Map<String, CsfEntry> entries = new LinkedHashMap<>();
        int actualStringCount = 0;
        for (int i = 0; i < labelCount; i++) {
            String labelTag = readExpectedFourCc(input, LABEL_SIGNATURE, "第 " + i + " 个标签", id);
            if (!LABEL_SIGNATURE.equals(labelTag)) {
                throw new AssetFormatException(
                        "第 "
                                + i
                                + " 个标签标识为 \""
                                + escape(labelTag)
                                + "\"，期望 \""
                                + LABEL_SIGNATURE
                                + "\"："
                                + id.name());
            }
            long pairCountValue = input.readU32();
            if (pairCountValue > MAX_ENTRIES) {
                throw new AssetFormatException(
                        "第 " + i + " 个标签的字符串对数过大: " + pairCountValue + "：" + id.name());
            }
            int pairCount = (int) pairCountValue;
            String key = readAscii(input, "第 " + i + " 个标签名", id);
            if (key.isBlank()) {
                throw new AssetFormatException("第 " + i + " 个标签名为空白：" + id.name());
            }
            CsfEntry first = null;
            for (int pair = 0; pair < pairCount; pair++) {
                CsfEntry parsed = readValue(input, key, i, pair, id);
                actualStringCount++;
                if (first == null) {
                    first = parsed;
                }
            }
            if (first == null) {
                first = CsfEntry.of(key, "");
            }
            entries.put(normalizeKey(key), first);
        }
        if (input.hasRemaining()) {
            throw new AssetFormatException(
                    "CSF 在读完 "
                            + labelCount
                            + " 个标签后仍有 "
                            + input.remaining()
                            + " 字节多余数据："
                            + id.name());
        }
        if (actualStringCount != declaredStringCount) {
            throw new AssetFormatException(
                    "CSF 声明字符串数为 "
                            + declaredStringCount
                            + "，实际读到 "
                            + actualStringCount
                            + "："
                            + id.name());
        }
        return new CsfFile(id, (int) versionValue, (int) languageValue, entries);
    }

    /**
     * 用条目列表构造字符串表。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param version 版本，必须为 2 或 3
     * @param languageCode 语言编号
     * @param entries 条目，不得为 {@code null}；后出现的同名键（忽略大小写）覆盖先前的值
     * @return 字符串表，永不为 {@code null}
     * @throws NullPointerException 若 {@code id}、{@code entries} 或其中元素为 {@code null}
     * @throws IllegalArgumentException 若版本不受支持
     */
    public static CsfFile of(AssetId id, int version, int languageCode, List<CsfEntry> entries) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(entries, "entries");
        if (version < VERSION_MIN || version > VERSION_MAX) {
            throw new IllegalArgumentException("不支持的 CSF 版本: " + version);
        }
        Map<String, CsfEntry> map = new LinkedHashMap<>();
        for (CsfEntry entry : entries) {
            Objects.requireNonNull(entry, "entry");
            map.put(normalizeKey(entry.key()), entry);
        }
        return new CsfFile(id, version, languageCode, map);
    }

    /**
     * 把本字符串表编码为 CSF 文件字节。
     *
     * @return 文件字节，永不为 {@code null}
     */
    public AssetBytes toAssetBytes() {
        List<CsfEntry> ordered = new ArrayList<>(entriesByCaseKey.values());
        LittleEndianOutput output = new LittleEndianOutput(64);
        output.writeFourCc(SIGNATURE);
        output.writeU32(version);
        output.writeU32(ordered.size());
        output.writeU32(ordered.size());
        output.writeU32(0);
        output.writeU32(languageCode);
        for (CsfEntry entry : ordered) {
            output.writeFourCc(LABEL_SIGNATURE);
            output.writeU32(1);
            writeAscii(output, entry.key());
            boolean hasExtra = entry.extra().isPresent();
            output.writeFourCc(hasExtra ? VALUE_WITH_EXTRA_SIGNATURE : VALUE_SIGNATURE);
            writeEncodedValue(output, entry.value());
            if (hasExtra) {
                writeAscii(output, entry.extra().orElseThrow());
            }
        }
        return new AssetBytes(output.toByteArray());
    }

    /**
     * 返回格式版本。
     *
     * @return 版本号
     */
    public int version() {
        return version;
    }

    /**
     * 返回文件头中的语言编号。
     *
     * @return 语言编号
     */
    public int languageCode() {
        return languageCode;
    }

    /**
     * 返回已知语言常量。
     *
     * @return 若编号在枚举中则返回对应常量，否则为空
     */
    public Optional<CsfLanguage> language() {
        return CsfLanguage.find(languageCode);
    }

    /**
     * 返回指定键的完整条目。
     *
     * @param key 逻辑键，不得为 {@code null}
     * @return 条目；不存在时为空
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     */
    public Optional<CsfEntry> findEntry(String key) {
        Objects.requireNonNull(key, "key");
        return Optional.ofNullable(entriesByCaseKey.get(normalizeKey(key)));
    }

    private CsfFile(AssetId id, int version, int languageCode, Map<String, CsfEntry> entries) {
        this.id = id;
        this.version = version;
        this.languageCode = languageCode;
        this.entriesByCaseKey = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        this.entriesByCaseKey.putAll(entries);
        List<String> keyList = new ArrayList<>(this.entriesByCaseKey.size());
        for (CsfEntry entry : this.entriesByCaseKey.values()) {
            keyList.add(entry.key());
        }
        keyList.sort(Comparator.naturalOrder());
        this.keys = keyList.toArray(String[]::new);
    }

    @Override
    public AssetId id() {
        return id;
    }

    @Override
    public int size() {
        return entriesByCaseKey.size();
    }

    @Override
    public String[] keys() {
        return keys.clone();
    }

    @Override
    public Optional<String> find(String key) {
        return findEntry(key).map(CsfEntry::value);
    }

    /**
     * 读取并校验 4 字节标识；在文件截断时附上上下文。
     *
     * @param input 读取器
     * @param expected 期望标识，仅用于错误信息
     * @param where 位置描述
     * @param id 资源标识
     * @return 读到的标识
     */
    private static String readExpectedFourCc(
            LittleEndianInput input, String expected, String where, AssetId id) {
        try {
            return input.readFourCc();
        } catch (AssetFormatException exception) {
            throw new AssetFormatException(
                    where + " 缺少标识 " + expected + "：" + id.name(), exception);
        }
    }

    /**
     * 读取长度前缀的 ASCII 字符串。
     *
     * @param input 读取器
     * @param where 位置描述
     * @param id 资源标识
     * @return 字符串
     */
    private static String readAscii(LittleEndianInput input, String where, AssetId id) {
        long lengthValue;
        try {
            lengthValue = input.readU32();
        } catch (AssetFormatException exception) {
            throw new AssetFormatException(where + " 缺少长度字段：" + id.name(), exception);
        }
        if (lengthValue > MAX_STRING_CHARS) {
            throw new AssetFormatException(where + " 长度过大: " + lengthValue + "：" + id.name());
        }
        int length = (int) lengthValue;
        byte[] raw;
        try {
            raw = input.readBytes(length);
        } catch (AssetFormatException exception) {
            throw new AssetFormatException(where + " 被截断：" + id.name(), exception);
        }
        return new String(raw, StandardCharsets.US_ASCII);
    }

    /**
     * 读取一个字符串对。
     *
     * @param input 读取器
     * @param key 标签名
     * @param labelIndex 标签下标
     * @param pairIndex 字符串对下标
     * @param id 资源标识
     * @return 条目
     */
    private static CsfEntry readValue(
            LittleEndianInput input, String key, int labelIndex, int pairIndex, AssetId id) {
        String tag;
        try {
            tag = input.readFourCc();
        } catch (AssetFormatException exception) {
            throw new AssetFormatException(
                    "第 " + labelIndex + " 个标签的第 " + pairIndex + " 个字符串缺少标识：" + id.name(),
                    exception);
        }
        boolean withExtra = VALUE_WITH_EXTRA_SIGNATURE.equals(tag);
        if (!VALUE_SIGNATURE.equals(tag) && !withExtra) {
            throw new AssetFormatException(
                    "第 "
                            + labelIndex
                            + " 个标签的第 "
                            + pairIndex
                            + " 个字符串标识为 \""
                            + escape(tag)
                            + "\"："
                            + id.name());
        }
        long charCountValue;
        try {
            charCountValue = input.readU32();
        } catch (AssetFormatException exception) {
            throw new AssetFormatException(
                    "第 " + labelIndex + " 个标签的第 " + pairIndex + " 个字符串缺少长度：" + id.name(),
                    exception);
        }
        if (charCountValue > MAX_STRING_CHARS) {
            throw new AssetFormatException(
                    "第 "
                            + labelIndex
                            + " 个标签的第 "
                            + pairIndex
                            + " 个字符串过长: "
                            + charCountValue
                            + "："
                            + id.name());
        }
        int charCount = (int) charCountValue;
        int byteLength = charCount * 2;
        byte[] encoded;
        try {
            encoded = input.readBytes(byteLength);
        } catch (AssetFormatException exception) {
            throw new AssetFormatException(
                    "第 " + labelIndex + " 个标签的第 " + pairIndex + " 个字符串被截断：" + id.name(), exception);
        }
        byte[] decoded = new byte[byteLength];
        for (int i = 0; i < byteLength; i++) {
            decoded[i] = (byte) ~encoded[i];
        }
        String value = new String(decoded, StandardCharsets.UTF_16LE);
        if (!withExtra) {
            return CsfEntry.of(key, value);
        }
        String extra = readAscii(input, "第 " + labelIndex + " 个标签的附加值", id);
        return CsfEntry.of(key, value, extra);
    }

    /**
     * 写出长度前缀的 ASCII 字符串。
     *
     * @param output 写出器
     * @param text 文本
     */
    private static void writeAscii(LittleEndianOutput output, String text) {
        byte[] raw = text.getBytes(StandardCharsets.US_ASCII);
        output.writeU32(raw.length);
        output.writeBytes(raw);
    }

    /**
     * 写出按字节取反的 UTF-16LE 文本。
     *
     * @param output 写出器
     * @param text 文本
     */
    private static void writeEncodedValue(LittleEndianOutput output, String text) {
        byte[] utf16 = text.getBytes(StandardCharsets.UTF_16LE);
        output.writeU32(utf16.length / 2);
        byte[] encoded = new byte[utf16.length];
        for (int i = 0; i < utf16.length; i++) {
            encoded[i] = (byte) ~utf16[i];
        }
        output.writeBytes(encoded);
    }

    /**
     * 将查找键规范为统一的大小写形式。
     *
     * @param key 原始键
     * @return 用于映射的键
     */
    private static String normalizeKey(String key) {
        return key.toLowerCase(Locale.ROOT);
    }

    /**
     * 把可能含不可见字符的四字节标识转成可阅读形式。
     *
     * @param tag 标识
     * @return 转义后的文本
     */
    private static String escape(String tag) {
        StringBuilder builder = new StringBuilder(tag.length());
        for (int i = 0; i < tag.length(); i++) {
            char ch = tag.charAt(i);
            if (ch >= 32 && ch < 127) {
                builder.append(ch);
            } else {
                builder.append(String.format(Locale.ROOT, "\\x%02X", (int) ch));
            }
        }
        return builder.toString();
    }
}
