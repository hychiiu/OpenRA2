package org.openra2.mod.api;

import java.util.Objects;

/**
 * 内容包的清单描述，对应目录中的 {@code mod.json}。
 *
 * @param id 内容包标识，不得为 {@code null} 或空白，且应与目录名稳定对应
 * @param displayName 展示名称，不得为 {@code null} 或空白
 * @param version 版本字符串，不得为 {@code null} 或空白
 * @param description 简要说明，不得为 {@code null}；允许空字符串
 */
public record ModDescriptor(String id, String displayName, String version, String description) {

    /**
     * 校验清单字段。
     *
     * @throws NullPointerException 若任一字段为 {@code null}
     * @throws IllegalArgumentException 若标识、展示名称或版本为空白
     */
    public ModDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(description, "description");
        if (id.isBlank() || displayName.isBlank() || version.isBlank()) {
            throw new IllegalArgumentException("内容包标识、展示名称和版本不能为空白");
        }
    }
}
