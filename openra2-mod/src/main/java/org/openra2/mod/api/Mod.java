package org.openra2.mod.api;

import org.openra2.core.api.Rules;

/**
 * 一个已加载内容包的生命周期契约。
 *
 * <p>内容包在 {@link #initialize(ModContext)} 完成后必须能够提供引擎内部 {@link Rules}。人类与 AI
 * 都通过引擎指令与规则交互，而不是直接调用内容包私有逻辑。
 */
public interface Mod {

    /**
     * 返回本内容包的清单。
     *
     * @return 清单，永不为 {@code null}
     */
    ModDescriptor descriptor();

    /**
     * 使用给定上下文初始化内容包。重复初始化必须被拒绝。
     *
     * @param context 初始化上下文，不得为 {@code null}
     * @throws NullPointerException 若 {@code context} 为 {@code null}
     * @throws IllegalStateException 若已经初始化
     */
    void initialize(ModContext context);

    /**
     * 判断内容包是否已经初始化。
     *
     * @return 若已初始化返回 {@code true}
     */
    boolean isInitialized();

    /**
     * 返回初始化后的规则表。
     *
     * @return 规则表，永不为 {@code null}
     * @throws IllegalStateException 若尚未初始化
     */
    Rules rules();
}
