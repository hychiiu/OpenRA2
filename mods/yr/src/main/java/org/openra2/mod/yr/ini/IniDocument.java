package org.openra2.mod.yr.ini;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * 一份按插入顺序保存各节的原版风格 INI 文档。
 *
 * <p>节名查找不区分大小写。后至文档合并时，同名节内的键被覆盖，新节追加在末尾。
 */
public final class IniDocument {

    private final LinkedHashMap<String, IniSection> sections;

    /** 构造空文档。 */
    public IniDocument() {
        this.sections = new LinkedHashMap<>();
    }

    /**
     * 加入一节；若已有同名节（忽略大小写），则与已有节合并且保留先出现的节名。
     *
     * @param section 节，不得为 {@code null}
     * @throws NullPointerException 若 {@code section} 为 {@code null}
     */
    public void put(IniSection section) {
        Objects.requireNonNull(section, "section");
        String folded = fold(section.name());
        IniSection existing = sections.get(folded);
        if (existing == null) {
            sections.put(folded, section);
            return;
        }
        sections.put(folded, existing.merge(section));
    }

    /**
     * 按名称查找节，不区分大小写。
     *
     * @param name 节名，不得为 {@code null}
     * @return 节；不存在时为空
     * @throws NullPointerException 若 {@code name} 为 {@code null}
     */
    public Optional<IniSection> section(String name) {
        Objects.requireNonNull(name, "name");
        return Optional.ofNullable(sections.get(fold(name)));
    }

    /**
     * 判断是否包含指定节。
     *
     * @param name 节名，不得为 {@code null}
     * @return 若存在返回 {@code true}
     * @throws NullPointerException 若 {@code name} 为 {@code null}
     */
    public boolean hasSection(String name) {
        return section(name).isPresent();
    }

    /**
     * 返回按插入顺序排列的节。
     *
     * @return 节列表，永不为 {@code null}
     */
    public List<IniSection> sections() {
        return List.copyOf(sections.values());
    }

    /**
     * 返回按插入顺序排列的原始节名。
     *
     * @return 节名列表，永不为 {@code null}
     */
    public List<String> sectionNames() {
        List<String> names = new ArrayList<>(sections.size());
        for (IniSection section : sections.values()) {
            names.add(section.name());
        }
        return List.copyOf(names);
    }

    /**
     * 把后至文档合并进来：同名节键值被覆盖，新节追加。
     *
     * @param later 后至文档，不得为 {@code null}
     * @return 合并后的新文档，永不为 {@code null}
     * @throws NullPointerException 若 {@code later} 为 {@code null}
     */
    public IniDocument merge(IniDocument later) {
        Objects.requireNonNull(later, "later");
        IniDocument merged = new IniDocument();
        List<IniSection> first = sections();
        for (int i = 0; i < first.size(); i++) {
            merged.put(first.get(i).copy());
        }
        List<IniSection> second = later.sections();
        for (int i = 0; i < second.size(); i++) {
            merged.put(second.get(i).copy());
        }
        return merged;
    }

    /**
     * 把节名折叠为查找用的小写形式。
     *
     * @param name 节名
     * @return 折叠后的名称
     */
    static String fold(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
