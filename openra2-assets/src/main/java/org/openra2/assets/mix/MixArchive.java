package org.openra2.assets.mix;

import java.util.Optional;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;

/**
 * MIX 容器的只读目录契约。
 *
 * <p>实现必须按稳定顺序给出条目名称，不得在遍历时依赖哈希集合顺序。本接口不负责从磁盘解析容器。
 */
public interface MixArchive {

    /**
     * 返回本容器的逻辑标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    AssetId id();

    /**
     * 返回条目数量。
     *
     * @return 条目数量，恒为非负
     */
    int entryCount();

    /**
     * 返回全部条目的逻辑名称，按字典序排列。
     *
     * @return 升序名称数组，永不为 {@code null}；可能为空数组
     */
    String[] entryNames();

    /**
     * 按逻辑名称查找条目字节。
     *
     * @param name 逻辑名称，不得为 {@code null}
     * @return 命中的字节；不存在时为空
     * @throws NullPointerException 若 {@code name} 为 {@code null}
     */
    Optional<AssetBytes> find(String name);
}
