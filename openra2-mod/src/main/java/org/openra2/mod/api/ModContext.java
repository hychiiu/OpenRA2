package org.openra2.mod.api;

import java.nio.file.Path;
import org.openra2.core.api.AssetIndex;

/**
 * 内容包初始化时可使用的只读上下文。
 *
 * <p>上下文提供内容根目录和资源索引，不暴露模拟或渲染的内部实现。
 */
public interface ModContext {

    /**
     * 返回本内容包的根目录。
     *
     * @return 根目录，永不为 {@code null}
     */
    Path root();

    /**
     * 返回可供内容包检索的资源索引。
     *
     * @return 资源索引，永不为 {@code null}
     */
    AssetIndex assets();
}
