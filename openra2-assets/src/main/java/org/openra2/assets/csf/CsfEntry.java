package org.openra2.assets.csf;

import java.util.Objects;
import java.util.Optional;

/**
 * CSF 字符串表中的一条记录。
 *
 * @param key 逻辑键，不得为 {@code null} 或空白
 * @param value 文本，不得为 {@code null}，可以为空串
 * @param extra 可选的附加 ASCII 信息，例如配音名；缺失时为空
 */
public record CsfEntry(String key, String value, Optional<String> extra) {

    /**
     * 校验字段。
     *
     * @throws NullPointerException 若任一字段为 {@code null}
     * @throws IllegalArgumentException 若键为空白
     */
    public CsfEntry {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(extra, "extra");
        if (key.isBlank()) {
            throw new IllegalArgumentException("CSF 键不能为空白");
        }
    }

    /**
     * 构造不含附加信息的条目。
     *
     * @param key 逻辑键，不得为 {@code null} 或空白
     * @param value 文本，不得为 {@code null}
     * @return 条目，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若键为空白
     */
    public static CsfEntry of(String key, String value) {
        return new CsfEntry(key, value, Optional.empty());
    }

    /**
     * 构造含附加信息的条目。
     *
     * @param key 逻辑键，不得为 {@code null} 或空白
     * @param value 文本，不得为 {@code null}
     * @param extra 附加信息，不得为 {@code null}
     * @return 条目，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若键为空白
     */
    public static CsfEntry of(String key, String value, String extra) {
        return new CsfEntry(key, value, Optional.of(Objects.requireNonNull(extra, "extra")));
    }
}
