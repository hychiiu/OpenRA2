package org.openra2.assets.csf;

import java.util.Optional;
import org.openra2.core.api.AssetId;

/**
 * 字符串表的只读 CPU 侧数据。
 *
 * <p>键为逻辑名称，值为对应语言的文本。遍历键时必须使用稳定顺序。本接口不负责解码文件。
 */
public interface StringTable {

    /**
     * 返回本字符串表的逻辑标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    AssetId id();

    /**
     * 返回条目数量。
     *
     * @return 条目数量，恒为非负
     */
    int size();

    /**
     * 返回全部逻辑键，按字典序排列。
     *
     * @return 升序键数组，永不为 {@code null}；可能为空数组
     */
    String[] keys();

    /**
     * 按逻辑键查找文本。
     *
     * @param key 逻辑键，不得为 {@code null}
     * @return 命中的文本；不存在时为空
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     */
    Optional<String> find(String key);
}
