package org.openra2.mod.yr.ini;

import java.util.List;
import java.util.Objects;

/**
 * 一次成功导入的规则表、艺术表以及实际读取的文档名。
 *
 * @param rules 规则表，永不为 {@code null}
 * @param art 艺术表，永不为 {@code null}
 * @param loadedDocuments 按合并顺序排列的文档名，永不为 {@code null}
 * @param skippedDocuments 已打开但未并入规则或艺术表的文档名，永不为 {@code null}
 */
public record ImportedYrContent(
        ImportedYrRules rules,
        YrArtCatalog art,
        List<String> loadedDocuments,
        List<String> skippedDocuments) {

    /**
     * 校验字段不得为 {@code null}。
     *
     * @throws NullPointerException 若任一字段为 {@code null}
     */
    public ImportedYrContent {
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(art, "art");
        Objects.requireNonNull(loadedDocuments, "loadedDocuments");
        Objects.requireNonNull(skippedDocuments, "skippedDocuments");
        loadedDocuments = List.copyOf(loadedDocuments);
        skippedDocuments = List.copyOf(skippedDocuments);
    }

    /**
     * 按逻辑名称读取艺术记录，缺失时抛出异常。
     *
     * @param logicalId 逻辑名称，不得为 {@code null}
     * @return 艺术记录，永不为 {@code null}
     * @throws NullPointerException 若 {@code logicalId} 为 {@code null}
     * @throws IllegalArgumentException 若名称不存在
     */
    public YrArtEntry art(String logicalId) {
        return art.get(logicalId)
                .orElseThrow(() -> new IllegalArgumentException("未知艺术逻辑名: " + logicalId));
    }
}
