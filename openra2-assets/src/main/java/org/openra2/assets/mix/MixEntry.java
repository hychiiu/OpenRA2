package org.openra2.assets.mix;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.AssetBytes;

/**
 * MIX 容器中的一个条目。
 *
 * @param id 文件名哈希，按无符号 32 位解释
 * @param name 已解析的逻辑名；未知时为空
 * @param offset 相对数据区起始的偏移，恒为非负
 * @param size 字节数，恒为非负
 * @param bytes 条目内容，不得为 {@code null}
 */
public record MixEntry(long id, Optional<String> name, int offset, int size, AssetBytes bytes) {

    /** 未命名条目在 {@link MixArchive#entryNames()} 中使用的前缀。 */
    public static final String ID_NAME_PREFIX = "id:";

    /**
     * 校验条目。
     *
     * @throws NullPointerException 若 {@code name} 或 {@code bytes} 为 {@code null}
     * @throws IllegalArgumentException 若标识超出 32 位、偏移或长度为负，或长度与字节不一致
     */
    public MixEntry {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(bytes, "bytes");
        if (id < 0 || id > 0xFFFFFFFFL) {
            throw new IllegalArgumentException("MIX 条目标识超出 32 位: " + id);
        }
        if (offset < 0) {
            throw new IllegalArgumentException("MIX 条目偏移不能为负: " + offset);
        }
        if (size < 0) {
            throw new IllegalArgumentException("MIX 条目长度不能为负: " + size);
        }
        if (bytes.size() != size) {
            throw new IllegalArgumentException("MIX 条目声明长度为 " + size + "，实际为 " + bytes.size());
        }
    }

    /**
     * 构造带逻辑名的条目，偏移在写出时再分配时可先填 0。
     *
     * @param name 逻辑名，不得为 {@code null}
     * @param hash 使用的哈希算法，不得为 {@code null}
     * @param bytes 内容，不得为 {@code null}
     * @return 条目，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若名称不合法
     */
    public static MixEntry ofName(String name, MixNameHash hash, AssetBytes bytes) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(hash, "hash");
        Objects.requireNonNull(bytes, "bytes");
        return new MixEntry(hash.hash(name), Optional.of(name), 0, bytes.size(), bytes);
    }

    /**
     * 返回用于目录列出的稳定名称：已知逻辑名，或 {@code id:} 加 8 位大写十六进制。
     *
     * @return 名称，永不为 {@code null}
     */
    public String directoryName() {
        return name.orElseGet(() -> ID_NAME_PREFIX + hexId(id));
    }

    /**
     * 把 32 位标识格式化为 8 位大写十六进制。
     *
     * @param id 标识
     * @return 十六进制文本，永不为 {@code null}
     */
    public static String hexId(long id) {
        return String.format(Locale.ROOT, "%08X", id & 0xFFFFFFFFL);
    }
}
