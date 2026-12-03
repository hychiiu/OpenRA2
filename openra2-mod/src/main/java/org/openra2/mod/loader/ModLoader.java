package org.openra2.mod.loader;

import java.util.List;
import java.util.Optional;
import org.openra2.mod.api.Mod;
import org.openra2.mod.api.ModContext;
import org.openra2.mod.api.ModDescriptor;

/**
 * 内容包发现与加载契约。
 *
 * <p>实现根据内容根目录下的 {@code mod.json} 发现可用内容包。加载过程不得解析原版 INI，那是具体内容包自己的职责。
 */
public interface ModLoader {

    /**
     * 发现当前可见的全部内容包清单，按标识字典序排列。
     *
     * @return 稳定排序的清单列表，永不为 {@code null}；可能为空列表
     */
    List<ModDescriptor> discover();

    /**
     * 按标识加载内容包，但不自动初始化。
     *
     * @param id 内容包标识，不得为 {@code null}
     * @return 已构造但可能尚未初始化的内容包；不存在时为空
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     */
    Optional<Mod> load(String id);

    /**
     * 按标识加载并使用给定上下文初始化内容包。
     *
     * @param id 内容包标识，不得为 {@code null}
     * @param context 初始化上下文，不得为 {@code null}
     * @return 已初始化的内容包，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若标识无法对应到内容包
     * @throws IllegalStateException 若初始化失败
     */
    Mod loadAndInitialize(String id, ModContext context);
}
