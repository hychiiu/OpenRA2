package org.openra2.renderer.scene;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Supplier;
import org.openra2.assets.pal.Palette;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.api.RenderException;

/**
 * 常驻式 GPU 调色盘表：把多个调色盘按只增不减的行下标稳态存放在 {@code 256 × capacity} 的 RGBA 纹理缓冲中。
 *
 * <p>新增调色盘时只追加新行并标脏该行，已有调色盘的行下标永远保持稳定；仅当行数超过当前纹理容量时按 2 倍扩充容量（最多 {@value #MAX_CAPACITY}
 * 行）并标记容量脏位以触发纹理重分配。
 */
public final class ResidentPaletteTable {

    /** 默认初始行数容量。 */
    public static final int DEFAULT_INITIAL_CAPACITY = 64;

    /** 允许的最大调色盘行数。 */
    public static final int MAX_CAPACITY = 4096;

    private final int initialCapacity;
    private final Map<AssetId, Integer> rows = new LinkedHashMap<>();
    private int capacity;
    private int paletteCount;
    private byte[] rgba;
    private boolean capacityDirty = true;
    private int dirtyMinRow = Integer.MAX_VALUE;
    private int dirtyMaxRow;

    /** 构造使用默认初始容量 {@value #DEFAULT_INITIAL_CAPACITY} 行的常驻调色盘表。 */
    public ResidentPaletteTable() {
        this(DEFAULT_INITIAL_CAPACITY);
    }

    /**
     * 构造指定初始行容量的常驻调色盘表。
     *
     * @param initialCapacity 初始行容量，必须位于 {@code [1, 4096]}
     * @throws IllegalArgumentException 若初始容量超出范围
     */
    public ResidentPaletteTable(int initialCapacity) {
        if (initialCapacity <= 0 || initialCapacity > MAX_CAPACITY) {
            throw new IllegalArgumentException(
                    "初始调色盘容量必须位于 [1, " + MAX_CAPACITY + "]: " + initialCapacity);
        }
        this.initialCapacity = initialCapacity;
        this.capacity = initialCapacity;
        this.rgba = new byte[capacity * Palette.SIZE * 4];
    }

    /**
     * 返回纹理宽度（固定为 256）。
     *
     * @return 256
     */
    public int width() {
        return Palette.SIZE;
    }

    /**
     * 返回当前调色盘纹理分配的总行容量。
     *
     * @return 行容量，恒为正
     */
    public int capacity() {
        return capacity;
    }

    /**
     * 返回已经注册的调色盘行数。
     *
     * @return 已注册调色盘数量，非负
     */
    public int paletteCount() {
        return paletteCount;
    }

    /**
     * 判断表中是否已包含指定调色盘。
     *
     * @param id 调色盘标识，不得为 {@code null}
     * @return 若已注册返回 {@code true}
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     */
    public boolean contains(AssetId id) {
        Objects.requireNonNull(id, "id");
        return rows.containsKey(id);
    }

    /**
     * 查找已注册调色盘所在行，不会触发加载。
     *
     * @param id 调色盘标识，不得为 {@code null}
     * @return 行下标；未命中时为空
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     */
    public OptionalInt findRow(AssetId id) {
        Objects.requireNonNull(id, "id");
        Integer row = rows.get(id);
        return row == null ? OptionalInt.empty() : OptionalInt.of(row);
    }

    /**
     * 优先返回已注册的行下标；未命中时才调用 {@code paletteSupplier} 追加写入新行，必要时触发容量翻倍。
     *
     * @param id 调色盘标识，不得为 {@code null}
     * @param paletteSupplier 未命中时的调色盘提供器，不得为 {@code null}
     * @return 行下标，位于 {@code [0, paletteCount())}
     * @throws NullPointerException 若任一参数或提供器结果为 {@code null}
     * @throws IllegalArgumentException 若提供器返回的调色盘标识与 {@code id} 不一致
     * @throws RenderException 若调色盘数量达到 {@value #MAX_CAPACITY} 上限
     */
    public int getOrInsert(AssetId id, Supplier<Palette> paletteSupplier) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(paletteSupplier, "paletteSupplier");
        Integer existing = rows.get(id);
        if (existing != null) {
            return existing;
        }
        Palette palette = Objects.requireNonNull(paletteSupplier.get(), "paletteSupplier result");
        if (!id.equals(palette.id())) {
            throw new IllegalArgumentException(
                    "调色盘标识不匹配: expected=" + id + ", actual=" + palette.id());
        }
        if (paletteCount == capacity) {
            if (capacity >= MAX_CAPACITY) {
                throw new RenderException("常驻调色盘表已达到上限: " + MAX_CAPACITY);
            }
            int nextCapacity = Math.min(MAX_CAPACITY, capacity * 2);
            byte[] grown = new byte[nextCapacity * Palette.SIZE * 4];
            System.arraycopy(rgba, 0, grown, 0, paletteCount * Palette.SIZE * 4);
            this.rgba = grown;
            this.capacity = nextCapacity;
            this.capacityDirty = true;
        }
        int row = paletteCount++;
        rows.put(id, row);
        PaletteLookup.of(palette).copyRgbaRow(rgba, row * Palette.SIZE * 4);
        dirtyMinRow = Math.min(dirtyMinRow, row);
        dirtyMaxRow = Math.max(dirtyMaxRow, row + 1);
        return row;
    }

    /**
     * 直接注册一份调色盘；若相同标识已存在则返回其原有行号。
     *
     * @param palette 调色盘，不得为 {@code null}
     * @return 所在行下标
     * @throws NullPointerException 若 {@code palette} 为 {@code null}
     * @throws RenderException 若达到容量上限
     */
    public int register(Palette palette) {
        Objects.requireNonNull(palette, "palette");
        return getOrInsert(palette.id(), () -> palette);
    }

    /**
     * 查找已注册调色盘所在行，不存在时抛出渲染异常。
     *
     * @param id 调色盘标识，不得为 {@code null}
     * @return 行下标，位于 {@code [0, paletteCount())}
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     * @throws RenderException 若表中没有该调色盘
     */
    public int rowOf(AssetId id) {
        Objects.requireNonNull(id, "id");
        Integer row = rows.get(id);
        if (row == null) {
            throw new RenderException("常驻调色盘表中没有: " + id);
        }
        return row;
    }

    /**
     * 判断自上次 {@link #clearDirty()} 后是否发生了初始化或容量扩充（需要重建 GPU 调色盘纹理）。
     *
     * @return 需要重建 GPU 纹理时返回 {@code true}
     */
    public boolean isCapacityDirty() {
        return capacityDirty;
    }

    /**
     * 返回自上次 {@link #clearDirty()} 以来新增调色盘行的连续脏行区间。
     *
     * @return 脏行区间；若无新增行则为空
     */
    public Optional<DirtyRowRange> dirtyRows() {
        if (dirtyMaxRow <= dirtyMinRow) {
            return Optional.empty();
        }
        return Optional.of(new DirtyRowRange(dirtyMinRow, dirtyMaxRow - dirtyMinRow));
    }

    /**
     * 复制 {@code [startRow, startRow + rowCount)} 行调色盘的紧密排列 RGBA 字节。
     *
     * @param startRow 起始行下标，必须非负
     * @param rowCount 行数，必须为正，且不得超过当前容量
     * @return 长度为 {@code rowCount * 256 * 4} 的 RGBA 字节数组，永不为 {@code null}
     * @throws IllegalArgumentException 若行区间越界
     */
    public byte[] copyRowsRgba(int startRow, int rowCount) {
        if (startRow < 0 || rowCount <= 0 || startRow + rowCount > capacity) {
            throw new IllegalArgumentException(
                    "调色盘行复制区间越界: startRow="
                            + startRow
                            + ", rowCount="
                            + rowCount
                            + ", capacity="
                            + capacity);
        }
        int rowStride = Palette.SIZE * 4;
        byte[] copy = new byte[rowCount * rowStride];
        System.arraycopy(rgba, startRow * rowStride, copy, 0, copy.length);
        return copy;
    }

    /**
     * 返回整张调色盘缓冲（{@code capacity × 256 × 4}）的防御性副本。
     *
     * @return 副本，永不为 {@code null}
     */
    public byte[] rgbaCopy() {
        return rgba.clone();
    }

    /** 清除容量脏位与行增量脏标记，通常在 GPU 上传完成后调用。 */
    public void clearDirty() {
        this.capacityDirty = false;
        this.dirtyMinRow = Integer.MAX_VALUE;
        this.dirtyMaxRow = 0;
    }

    /** 清空所有调色盘条目并将容量重置为初始容量，下一次渲染会重新分配 GPU 调色盘纹理。 */
    public void clear() {
        rows.clear();
        paletteCount = 0;
        capacity = initialCapacity;
        rgba = new byte[capacity * Palette.SIZE * 4];
        capacityDirty = true;
        dirtyMinRow = Integer.MAX_VALUE;
        dirtyMaxRow = 0;
    }
}
