package org.openra2.assets.index;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetIndex;

/**
 * 将逻辑标识映射到只读字节的内存资源索引。
 *
 * <p>插入顺序被保留；{@link #ids()} 仍按种类再按名称排序，以满足稳定遍历约定。
 */
public final class MemoryAssetIndex implements AssetIndex {

    private final Map<AssetId, AssetBytes> entries;

    /**
     * 用已有条目构造索引。
     *
     * @param entries 标识到字节的映射，不得为 {@code null}，不得含 {@code null} 键或值
     * @throws NullPointerException 若映射、任一键或任一值为 {@code null}
     */
    public MemoryAssetIndex(Map<AssetId, AssetBytes> entries) {
        Objects.requireNonNull(entries, "entries");
        Map<AssetId, AssetBytes> copy = new LinkedHashMap<>();
        for (Map.Entry<AssetId, AssetBytes> entry : entries.entrySet()) {
            Objects.requireNonNull(entry.getKey(), "entries.key");
            Objects.requireNonNull(entry.getValue(), "entries.value");
            copy.put(entry.getKey(), entry.getValue());
        }
        this.entries = copy;
    }

    /**
     * 用交替的标识与字节参数构造索引。
     *
     * @param idAndBytes 偶数个参数，成对为 {@link AssetId} 与 {@link AssetBytes}
     * @return 新的索引，永不为 {@code null}
     * @throws NullPointerException 若数组或任一元素为 {@code null}
     * @throws IllegalArgumentException 若参数个数不是偶数，或类型不匹配，或标识重复
     */
    public static MemoryAssetIndex of(Object... idAndBytes) {
        Objects.requireNonNull(idAndBytes, "idAndBytes");
        if ((idAndBytes.length & 1) != 0) {
            throw new IllegalArgumentException("参数必须成对出现: 长度为 " + idAndBytes.length);
        }
        Map<AssetId, AssetBytes> map = new LinkedHashMap<>();
        for (int i = 0; i < idAndBytes.length; i += 2) {
            Object idObject = Objects.requireNonNull(idAndBytes[i], "idAndBytes[" + i + "]");
            Object bytesObject =
                    Objects.requireNonNull(idAndBytes[i + 1], "idAndBytes[" + (i + 1) + "]");
            if (!(idObject instanceof AssetId id)) {
                throw new IllegalArgumentException(
                        "第 " + i + " 个参数必须是 AssetId: " + idObject.getClass().getName());
            }
            if (!(bytesObject instanceof AssetBytes bytes)) {
                throw new IllegalArgumentException(
                        "第 " + (i + 1) + " 个参数必须是 AssetBytes: " + bytesObject.getClass().getName());
            }
            if (map.containsKey(id)) {
                throw new IllegalArgumentException("重复的资源标识: " + id);
            }
            map.put(id, bytes);
        }
        return new MemoryAssetIndex(map);
    }

    @Override
    public boolean contains(AssetId id) {
        Objects.requireNonNull(id, "id");
        return entries.containsKey(id);
    }

    @Override
    public Optional<AssetBytes> find(AssetId id) {
        Objects.requireNonNull(id, "id");
        return Optional.ofNullable(entries.get(id));
    }

    @Override
    public AssetBytes require(AssetId id) {
        return find(id).orElseThrow(() -> new IllegalArgumentException("资源不存在: " + id));
    }

    @Override
    public List<AssetId> ids() {
        List<AssetId> list = new ArrayList<>(entries.keySet());
        list.sort(Comparator.comparing(AssetId::kind).thenComparing(AssetId::name));
        return List.copyOf(list);
    }
}
