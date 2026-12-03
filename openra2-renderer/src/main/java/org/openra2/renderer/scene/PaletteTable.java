package org.openra2.renderer.scene;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.openra2.assets.pal.Palette;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.api.RenderException;

/**
 * 把多个调色盘堆成一张 256×N 的 RGBA 纹理数据。
 *
 * <p>第 {@code y} 行对应第 {@code y} 个调色盘，第 {@code x} 列对应索引 {@code x}。索引 0 的四个通道均为 0。
 */
public final class PaletteTable {

    private final Map<AssetId, Integer> rows;
    private final byte[] rgba;
    private final int paletteCount;

    /**
     * 按给定顺序构造调色盘表。相同标识只保留第一次出现的调色盘。
     *
     * @param palettes 调色盘列表，不得为 {@code null} 或空，元素不得为 {@code null}
     * @throws NullPointerException 若列表或其元素为 {@code null}
     * @throws IllegalArgumentException 若列表为空
     */
    public PaletteTable(List<Palette> palettes) {
        Objects.requireNonNull(palettes, "palettes");
        if (palettes.isEmpty()) {
            throw new IllegalArgumentException("调色盘表不能为空");
        }
        Map<AssetId, Integer> assigned = new LinkedHashMap<>();
        List<PaletteLookup> lookups = new ArrayList<>();
        for (Palette palette : palettes) {
            Objects.requireNonNull(palette, "palettes element");
            if (!assigned.containsKey(palette.id())) {
                assigned.put(palette.id(), lookups.size());
                lookups.add(PaletteLookup.of(palette));
            }
        }
        this.rows = Collections.unmodifiableMap(assigned);
        this.paletteCount = lookups.size();
        this.rgba = new byte[paletteCount * Palette.SIZE * 4];
        for (int row = 0; row < lookups.size(); row++) {
            lookups.get(row).copyRgbaRow(rgba, row * Palette.SIZE * 4);
        }
    }

    /**
     * 返回调色盘数量，亦即纹理高度。
     *
     * @return 数量，恒为正
     */
    public int paletteCount() {
        return paletteCount;
    }

    /**
     * 返回纹理宽度，固定为 256。
     *
     * @return 256
     */
    public int width() {
        return Palette.SIZE;
    }

    /**
     * 查找调色盘所在行。
     *
     * @param id 标识，不得为 {@code null}
     * @return 行下标，位于 {@code [0, paletteCount())}
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     * @throws RenderException 若表中没有该调色盘
     */
    public int rowOf(AssetId id) {
        Objects.requireNonNull(id, "id");
        Integer row = rows.get(id);
        if (row == null) {
            throw new RenderException("调色盘表中没有: " + id);
        }
        return row;
    }

    /**
     * 返回 RGBA 字节的防御性副本。
     *
     * @return 副本，永不为 {@code null}
     */
    public byte[] rgbaCopy() {
        return rgba.clone();
    }
}
