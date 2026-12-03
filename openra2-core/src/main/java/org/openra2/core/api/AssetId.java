package org.openra2.core.api;

import java.util.Objects;

/**
 * 资源的逻辑标识，由种类与名称组成，不包含文件系统路径。
 *
 * @param kind 资源种类，不得为 {@code null}
 * @param name 逻辑名称，不得为 {@code null} 或空白
 */
public record AssetId(AssetKind kind, String name) {

    /**
     * 校验种类与名称。
     *
     * @throws NullPointerException 若任一字段为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     */
    public AssetId {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(name, "name");
        if (name.isBlank()) {
            throw new IllegalArgumentException("资源名称不能为空白");
        }
    }

    /**
     * 用种类与名称构造标识。
     *
     * @param kind 资源种类，不得为 {@code null}
     * @param name 逻辑名称，不得为 {@code null} 或空白
     * @return 新的标识，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若名称为空白
     */
    public static AssetId of(AssetKind kind, String name) {
        return new AssetId(kind, name);
    }
}
