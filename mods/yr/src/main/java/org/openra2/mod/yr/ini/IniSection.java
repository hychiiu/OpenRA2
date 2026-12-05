package org.openra2.mod.yr.ini;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * 一份原版风格 INI 中的一个节，按插入顺序保存键值。
 *
 * <p>查找键名时不区分大小写，但保留首次写入时的原始键名与节名。
 */
public final class IniSection {

    private final String name;
    private final LinkedHashMap<String, String> keys;
    private final LinkedHashMap<String, String> originalKeys;

    /**
     * 构造空节。
     *
     * @param name 节名，不得为 {@code null} 或空白
     * @throws NullPointerException 若 {@code name} 为 {@code null}
     * @throws IllegalArgumentException 若节名为空白
     */
    public IniSection(String name) {
        Objects.requireNonNull(name, "name");
        if (name.isBlank()) {
            throw new IllegalArgumentException("节名不能为空白");
        }
        this.name = name;
        this.keys = new LinkedHashMap<>();
        this.originalKeys = new LinkedHashMap<>();
    }

    /**
     * 返回原始节名。
     *
     * @return 节名，永不为 {@code null}
     */
    public String name() {
        return name;
    }

    /**
     * 写入或覆盖一个键。后写入的同名键（忽略大小写）覆盖先前的值。
     *
     * @param key 键名，不得为 {@code null} 或空白
     * @param value 值，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若键名为空白
     */
    public void put(String key, String value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        if (key.isBlank()) {
            throw new IllegalArgumentException("键名不能为空白");
        }
        String folded = fold(key);
        if (!keys.containsKey(folded)) {
            originalKeys.put(folded, key);
        }
        keys.put(folded, value);
    }

    /**
     * 以忽略大小写的方式读取键值。
     *
     * @param key 键名，不得为 {@code null}
     * @return 值；不存在时为空
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     */
    public Optional<String> get(String key) {
        Objects.requireNonNull(key, "key");
        return Optional.ofNullable(keys.get(fold(key)));
    }

    /**
     * 读取整数值。
     *
     * @param key 键名，不得为 {@code null}
     * @return 整数值；键不存在或无法解析时为空
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     */
    public OptionalInt getInt(String key) {
        Optional<String> raw = get(key);
        if (raw.isEmpty()) {
            return OptionalInt.empty();
        }
        return IniValueParser.parseInt(raw.get());
    }

    /**
     * 读取整数值，缺失或无法解析时返回缺省值。
     *
     * @param key 键名，不得为 {@code null}
     * @param defaultValue 缺省值
     * @return 整数
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     */
    public int getInt(String key, int defaultValue) {
        OptionalInt parsed = getInt(key);
        return parsed.isPresent() ? parsed.getAsInt() : defaultValue;
    }

    /**
     * 读取原版 yes/no 布尔值，缺失时返回缺省值。
     *
     * @param key 键名，不得为 {@code null}
     * @param defaultValue 缺省值
     * @return 布尔值
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     */
    public boolean getBoolean(String key, boolean defaultValue) {
        Optional<String> raw = get(key);
        if (raw.isEmpty()) {
            return defaultValue;
        }
        return IniValueParser.parseBoolean(raw.get(), defaultValue);
    }

    /**
     * 判断是否包含指定键。
     *
     * @param key 键名，不得为 {@code null}
     * @return 若存在返回 {@code true}
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     */
    public boolean contains(String key) {
        Objects.requireNonNull(key, "key");
        return keys.containsKey(fold(key));
    }

    /**
     * 返回按插入顺序排列的原始键名。
     *
     * @return 键名列表，永不为 {@code null}
     */
    public List<String> keyNames() {
        List<String> names = new ArrayList<>(originalKeys.size());
        for (String folded : keys.keySet()) {
            names.add(originalKeys.get(folded));
        }
        return List.copyOf(names);
    }

    /**
     * 用后至文档中的同名节覆盖本节：已有键被覆盖，新键追加在末尾。
     *
     * @param later 后至节，不得为 {@code null}
     * @return 合并后的新节，永不为 {@code null}
     * @throws NullPointerException 若 {@code later} 为 {@code null}
     */
    public IniSection merge(IniSection later) {
        Objects.requireNonNull(later, "later");
        IniSection merged = copy();
        List<String> laterKeys = later.keyNames();
        for (int i = 0; i < laterKeys.size(); i++) {
            String key = laterKeys.get(i);
            merged.put(key, later.get(key).orElseThrow());
        }
        return merged;
    }

    /**
     * 复制本节。
     *
     * @return 副本，永不为 {@code null}
     */
    public IniSection copy() {
        IniSection copy = new IniSection(name);
        List<String> names = keyNames();
        for (int i = 0; i < names.size(); i++) {
            String key = names.get(i);
            copy.put(key, get(key).orElseThrow());
        }
        return copy;
    }

    /**
     * 把键折叠为查找用的小写形式。
     *
     * @param key 键名
     * @return 折叠后的键
     */
    static String fold(String key) {
        return key.toLowerCase(Locale.ROOT);
    }
}
