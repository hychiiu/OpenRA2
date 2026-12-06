package org.openra2.mod.retail;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceLoader;

/** 使用 {@link ServiceLoader} 发现并获取已挂载的 {@link RetailContentProvider} 实现。 */
public final class RetailContentProviders {

    /** 默认原版/尤里复仇内容包标识。 */
    public static final String DEFAULT_MOD_ID = "yr";

    /** 禁止实例化。 */
    private RetailContentProviders() {}

    /**
     * 按内容包标识查找匹配的零售内容提供者。
     *
     * @param modId 目标内容包标识，不得为 {@code null} 或空白
     * @return 匹配的提供者；未找到时为空
     * @throws NullPointerException 若 {@code modId} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code modId} 为空白
     */
    public static Optional<RetailContentProvider> find(String modId) {
        Objects.requireNonNull(modId, "modId");
        if (modId.isBlank()) {
            throw new IllegalArgumentException("内容包标识不能为空白");
        }
        for (RetailContentProvider provider : loadAll()) {
            if (modId.equalsIgnoreCase(provider.modId())) {
                return Optional.of(provider);
            }
        }
        return Optional.empty();
    }

    /**
     * 返回默认的零售内容提供者：优先返回 {@code yr}；若仅注册了一个提供者则返回该提供者；否则抛出异常。
     *
     * @return 默认提供者，永不为 {@code null}
     * @throws IllegalStateException 若类路径中没有任何 {@link RetailContentProvider}，或存在多个非默认提供者
     */
    public static RetailContentProvider requireDefault() {
        List<RetailContentProvider> all = loadAll();
        for (int i = 0; i < all.size(); i++) {
            RetailContentProvider provider = all.get(i);
            if (DEFAULT_MOD_ID.equalsIgnoreCase(provider.modId())) {
                return provider;
            }
        }
        if (all.size() == 1) {
            return all.get(0);
        }
        if (all.isEmpty()) {
            throw new IllegalStateException("未在类路径上发现任何 RetailContentProvider 实现（缺少 mods/yr 依赖？）");
        }
        throw new IllegalStateException("存在多个零售内容提供者且不包含默认 " + DEFAULT_MOD_ID + "，请显式指定内容包标识");
    }

    /** 加载类路径可见的全部提供者实现。 */
    private static List<RetailContentProvider> loadAll() {
        List<RetailContentProvider> providers = new ArrayList<>();
        ServiceLoader<RetailContentProvider> loader =
                ServiceLoader.load(RetailContentProvider.class);
        for (RetailContentProvider provider : loader) {
            providers.add(provider);
        }
        return List.copyOf(providers);
    }
}
