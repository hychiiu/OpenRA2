package org.openra2.mod.yr.ini;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * 按逻辑名称保存的只读艺术表。
 *
 * <p>查找不区分大小写，遍历顺序与导入顺序一致。
 */
public final class YrArtCatalog {

    private final LinkedHashMap<String, YrArtEntry> entries;

    /**
     * 用已有条目构造目录。
     *
     * @param entries 条目表，不得为 {@code null}；键为折叠后的逻辑名
     * @throws NullPointerException 若表或其中条目为 {@code null}
     */
    public YrArtCatalog(java.util.Map<String, YrArtEntry> entries) {
        Objects.requireNonNull(entries, "entries");
        LinkedHashMap<String, YrArtEntry> copy = new LinkedHashMap<>();
        for (java.util.Map.Entry<String, YrArtEntry> entry : entries.entrySet()) {
            String key = Objects.requireNonNull(entry.getKey(), "key");
            YrArtEntry value = Objects.requireNonNull(entry.getValue(), "entry");
            copy.put(key, value);
        }
        this.entries = copy;
    }

    /**
     * 按逻辑名称查找艺术记录。
     *
     * @param logicalId 逻辑名称，不得为 {@code null}
     * @return 记录；不存在时为空
     * @throws NullPointerException 若 {@code logicalId} 为 {@code null}
     */
    public Optional<YrArtEntry> get(String logicalId) {
        Objects.requireNonNull(logicalId, "logicalId");
        return Optional.ofNullable(entries.get(logicalId.toLowerCase(Locale.ROOT)));
    }

    /**
     * 返回按导入顺序排列的全部记录。
     *
     * @return 记录列表，永不为 {@code null}
     */
    public List<YrArtEntry> entries() {
        return List.copyOf(entries.values());
    }

    /**
     * 判断是否包含指定逻辑名称。
     *
     * @param logicalId 逻辑名称，不得为 {@code null}
     * @return 若存在返回 {@code true}
     */
    public boolean contains(String logicalId) {
        return get(logicalId).isPresent();
    }
}
