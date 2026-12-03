package org.openra2.tools.inspect;

import java.util.List;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetIndex;

/**
 * 资源查看器契约。
 *
 * <p>查看器只接受 {@link AssetIndex} 中的逻辑资源，用于检查自有或合成夹具，不得捆绑或默认加载原版游戏文件。
 */
public interface AssetInspector {

    /**
     * 列出索引中可见的全部资源标识，按种类再按名称排序。
     *
     * @param index 资源索引，不得为 {@code null}
     * @return 稳定排序的标识列表，永不为 {@code null}
     * @throws NullPointerException 若 {@code index} 为 {@code null}
     */
    List<AssetId> list(AssetIndex index);

    /**
     * 返回指定资源的简要说明，供命令行或查看界面展示。
     *
     * @param index 资源索引，不得为 {@code null}
     * @param id 资源标识，不得为 {@code null}
     * @return 说明文本，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若资源不存在
     */
    String describe(AssetIndex index, AssetId id);
}
