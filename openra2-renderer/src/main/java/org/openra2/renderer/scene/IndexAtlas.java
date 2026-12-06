package org.openra2.renderer.scene;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.openra2.renderer.api.RenderException;

/**
 * 把多块调色盘索引位图打包后的只读图集。
 *
 * <p>像素与深度偏移分别按行主序存放，相邻位图之间至少保留 1 像素的透明边，避免缩放采样时发生串色。本类型使用普通类而不是 record，因为像素数组不能作为 record 组件。
 */
public final class IndexAtlas {

    private final int width;
    private final int height;
    private final byte[] indices;
    private final byte[] depthOffsets;
    private final Map<AtlasKey, AtlasRegion> regions;

    /**
     * 固化不带额外深度偏移的图集。
     *
     * @param width 图集宽度，必须为正
     * @param height 图集高度，必须为正
     * @param indices 长度为 {@code width * height} 的索引，不得为 {@code null}
     * @param regions 已打包区域，不得为 {@code null}
     * @throws NullPointerException 若像素或区域映射为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数或长度不匹配
     */
    public IndexAtlas(int width, int height, byte[] indices, Map<AtlasKey, AtlasRegion> regions) {
        this(width, height, indices, null, regions);
    }

    /**
     * 固化携带可选每像素深度偏移的图集。
     *
     * @param width 图集宽度，必须为正
     * @param height 图集高度，必须为正
     * @param indices 长度为 {@code width * height} 的索引，不得为 {@code null}
     * @param depthOffsets 长度为 {@code width * height} 的深度偏移；无深度偏移时可为 {@code null}
     * @param regions 已打包区域，不得为 {@code null}
     * @throws NullPointerException 若像素或区域映射为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数或数组长度不匹配
     */
    public IndexAtlas(
            int width,
            int height,
            byte[] indices,
            byte[] depthOffsets,
            Map<AtlasKey, AtlasRegion> regions) {
        Objects.requireNonNull(indices, "indices");
        Objects.requireNonNull(regions, "regions");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("图集尺寸必须为正: " + width + "x" + height);
        }
        int expectedLength = width * height;
        if (indices.length != expectedLength) {
            throw new IllegalArgumentException(
                    "图集索引长度应为 " + expectedLength + "，实际为 " + indices.length);
        }
        if (depthOffsets != null && depthOffsets.length != expectedLength) {
            throw new IllegalArgumentException(
                    "图集深度偏移长度应为 " + expectedLength + "，实际为 " + depthOffsets.length);
        }
        this.width = width;
        this.height = height;
        this.indices = indices.clone();
        this.depthOffsets = depthOffsets == null ? new byte[expectedLength] : depthOffsets.clone();
        Map<AtlasKey, AtlasRegion> copy = new LinkedHashMap<>();
        for (Map.Entry<AtlasKey, AtlasRegion> entry : regions.entrySet()) {
            Objects.requireNonNull(entry.getKey(), "regions key");
            Objects.requireNonNull(entry.getValue(), "regions value");
            copy.put(entry.getKey(), entry.getValue());
        }
        this.regions = Collections.unmodifiableMap(copy);
    }

    /**
     * 返回图集宽度。
     *
     * @return 宽度，恒为正
     */
    public int width() {
        return width;
    }

    /**
     * 返回图集高度。
     *
     * @return 高度，恒为正
     */
    public int height() {
        return height;
    }

    /**
     * 返回索引数组的防御性副本。
     *
     * @return 副本，永不为 {@code null}
     */
    public byte[] indicesCopy() {
        return indices.clone();
    }

    /**
     * 返回每像素深度偏移数组的防御性副本。
     *
     * @return 副本，永不为 {@code null}
     */
    public byte[] depthOffsetsCopy() {
        return depthOffsets.clone();
    }

    /**
     * 读取图集中指定像素的索引。
     *
     * @param x 像素 X
     * @param y 像素 Y
     * @return 索引
     * @throws IllegalArgumentException 若坐标越界
     */
    public int colorIndex(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IllegalArgumentException(
                    "图集坐标越界: " + x + "," + y + " 于 " + width + "x" + height);
        }
        return indices[y * width + x] & 0xFF;
    }

    /**
     * 读取图集中指定像素的深度偏移。
     *
     * @param x 像素 X
     * @param y 像素 Y
     * @return 位于 {@code [0, 255]} 的深度偏移
     * @throws IllegalArgumentException 若坐标越界
     */
    public int depthOffset(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IllegalArgumentException(
                    "图集坐标越界: " + x + "," + y + " 于 " + width + "x" + height);
        }
        return depthOffsets[y * width + x] & 0xFF;
    }

    /**
     * 查找一块已打包的区域。
     *
     * @param key 键，不得为 {@code null}
     * @return 区域，永不为 {@code null}
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     * @throws RenderException 若图集中没有该键
     */
    public AtlasRegion region(AtlasKey key) {
        Objects.requireNonNull(key, "key");
        AtlasRegion region = regions.get(key);
        if (region == null) {
            throw new RenderException("图集中没有条目: " + key);
        }
        return region;
    }

    /**
     * 返回已打包的条目数量。
     *
     * @return 数量，恒为非负
     */
    public int regionCount() {
        return regions.size();
    }

    /**
     * 按尺寸、像素和区域比较。
     *
     * @param obj 另一个对象，可以为 {@code null}
     * @return 当且仅当内容相同时返回 {@code true}
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof IndexAtlas other)) {
            return false;
        }
        return width == other.width
                && height == other.height
                && Arrays.equals(indices, other.indices)
                && Arrays.equals(depthOffsets, other.depthOffsets)
                && regions.equals(other.regions);
    }

    /**
     * 返回基于尺寸、像素和区域的哈希码。
     *
     * @return 哈希码
     */
    @Override
    public int hashCode() {
        int result = Objects.hash(width, height, regions);
        result = 31 * result + Arrays.hashCode(indices);
        result = 31 * result + Arrays.hashCode(depthOffsets);
        return result;
    }
}
