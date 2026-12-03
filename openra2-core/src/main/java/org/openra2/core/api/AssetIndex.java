package org.openra2.core.api;

import java.util.List;
import java.util.Optional;

/**
 * CPU 侧资源的只读索引。
 *
 * <p>实现由 {@code openra2-assets} 提供。本接口只按逻辑标识检索原始字节，不解析具体格式，也不暴露显存句柄。
 */
public interface AssetIndex {

    /**
     * 判断索引中是否存在指定资源。
     *
     * @param id 资源标识，不得为 {@code null}
     * @return 若存在返回 {@code true}
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     */
    boolean contains(AssetId id);

    /**
     * 按标识查找资源的只读字节。
     *
     * @param id 资源标识，不得为 {@code null}
     * @return 命中的字节视图；不存在时为空
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     */
    Optional<AssetBytes> find(AssetId id);

    /**
     * 按标识取得资源的只读字节。
     *
     * @param id 资源标识，不得为 {@code null}
     * @return 字节视图，永不为 {@code null}
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     * @throws IllegalArgumentException 若资源不存在
     */
    AssetBytes require(AssetId id);

    /**
     * 返回索引中全部资源标识，按种类声明顺序再按名称的字典序排列。
     *
     * @return 稳定排序的标识列表，永不为 {@code null}；可能为空列表
     */
    List<AssetId> ids();
}
