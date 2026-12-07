package org.openra2.renderer.scene;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.openra2.renderer.api.RenderException;

/**
 * 面向实时渲染的多页持久化 {@code R8G8_UINT} 双通道索引与深度图集（R 通道存调色盘索引，G 通道存 {@code TMP} 像素深度偏移）。
 *
 * <p>单页满载后自动追加新页，从而解除单张 4096×4096 图集上限；所有已写入位图均按 {@link AtlasKey} 常驻缓存并保留 1 像素透明边距。每页维护待上传的垂直脏行区间，使
 * GPU 侧可以通过子区域上传增量同步新增精灵与地形块。
 */
public final class PagedIndexAtlas {

    /** 默认图集页边长（2048×2048）。 */
    public static final int DEFAULT_PAGE_SIZE = 2048;

    /** 允许的最小图集页边长。 */
    public static final int MIN_PAGE_SIZE = 64;

    /** 允许的最大图集页边长。 */
    public static final int MAX_PAGE_SIZE = 4096;

    /** 相邻位图之间保留的透明边（像素）。 */
    public static final int PADDING = 1;

    private final int pageWidth;
    private final int pageHeight;
    private final List<Page> pages = new ArrayList<>();
    private final Map<AtlasKey, PagedAtlasRegion> regions = new LinkedHashMap<>();
    private final Map<AtlasKey, Long> regionRevisions = new LinkedHashMap<>();

    /** 构造使用默认 {@value #DEFAULT_PAGE_SIZE}×{@value #DEFAULT_PAGE_SIZE} 页尺寸的多页图集。 */
    public PagedIndexAtlas() {
        this(DEFAULT_PAGE_SIZE, DEFAULT_PAGE_SIZE);
    }

    /**
     * 构造指定页尺寸的多页图集。
     *
     * @param pageWidth 单页宽度（像素），必须位于 {@code [64, 4096]}
     * @param pageHeight 单页高度（像素），必须位于 {@code [64, 4096]}
     * @throws IllegalArgumentException 若页尺寸超出允许范围
     */
    public PagedIndexAtlas(int pageWidth, int pageHeight) {
        if (pageWidth < MIN_PAGE_SIZE
                || pageWidth > MAX_PAGE_SIZE
                || pageHeight < MIN_PAGE_SIZE
                || pageHeight > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "图集页尺寸必须位于 ["
                            + MIN_PAGE_SIZE
                            + ", "
                            + MAX_PAGE_SIZE
                            + "]: "
                            + pageWidth
                            + "x"
                            + pageHeight);
        }
        this.pageWidth = pageWidth;
        this.pageHeight = pageHeight;
    }

    /**
     * 返回单页宽度（像素）。
     *
     * @return 页宽度
     */
    public int pageWidth() {
        return pageWidth;
    }

    /**
     * 返回单页高度（像素）。
     *
     * @return 页高度
     */
    public int pageHeight() {
        return pageHeight;
    }

    /**
     * 返回当前已经分配的图集页数量。
     *
     * @return 页数，非负
     */
    public int pageCount() {
        return pages.size();
    }

    /**
     * 返回当前缓存的位图区域总数。
     *
     * @return 区域数量，非负
     */
    public int regionCount() {
        return regions.size();
    }

    /**
     * 按键查找已经常驻的图集区域，不会触发加载。
     *
     * @param key 图集键，不得为 {@code null}
     * @return 已存在的区域；未命中时为空
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     */
    public Optional<PagedAtlasRegion> find(AtlasKey key) {
        Objects.requireNonNull(key, "key");
        return Optional.ofNullable(regions.get(key));
    }

    /**
     * 优先返回已缓存的区域；未命中时才向 {@code bitmapSupplier} 请求解包位图并追加打包进图集页。
     *
     * @param key 图集键，不得为 {@code null}
     * @param bitmapSupplier 未命中时的位图提供器，不得为 {@code null}
     * @return 对应的多页图集区域，永不为 {@code null}
     * @throws NullPointerException 若任一参数或提供器结果为 {@code null}
     * @throws IllegalArgumentException 若提供的位图键与 {@code key} 不一致
     * @throws RenderException 若单个位图加上透明边距后仍超出单页容量
     */
    public PagedAtlasRegion getOrInsert(AtlasKey key, Supplier<IndexedBitmap> bitmapSupplier) {
        return getOrUpdate(key, 0L, bitmapSupplier);
    }

    /**
     * 带修订版本号的增量图集查询与原位覆写接口：若条目已存在且修订号一致，直接 O(1)
     * 返回；若修订号变化且新位图与原槽位尺寸一致，则在原槽位就地覆写像素并扩展所在页的脏行区间，不消耗新货架空间。
     *
     * @param key 图集键，不得为 {@code null}
     * @param revision 当前资源修订版本号
     * @param bitmapSupplier 缺失或修订号变更时的位图提供器，不得为 {@code null}
     * @return 对应的多页图集区域，永不为 {@code null}
     * @throws NullPointerException 若任一参数或提供器结果为 {@code null}
     * @throws IllegalArgumentException 若提供的位图键与 {@code key} 不一致，或原位更新尺寸变化
     * @throws RenderException 若单个位图加上透明边距后仍超出单页容量
     */
    public PagedAtlasRegion getOrUpdate(
            AtlasKey key, long revision, Supplier<IndexedBitmap> bitmapSupplier) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(bitmapSupplier, "bitmapSupplier");
        PagedAtlasRegion existing = regions.get(key);
        if (existing != null) {
            Long cachedRevision = regionRevisions.get(key);
            if (cachedRevision != null && cachedRevision.longValue() == revision) {
                return existing;
            }
            IndexedBitmap updated =
                    Objects.requireNonNull(bitmapSupplier.get(), "bitmapSupplier result");
            if (!key.equals(updated.key())) {
                throw new IllegalArgumentException(
                        "位图键不匹配: expected=" + key + ", actual=" + updated.key());
            }
            if (updated.width() != existing.width() || updated.height() != existing.height()) {
                throw new IllegalArgumentException(
                        "动态原位更新尺寸必须保持一致: expected="
                                + existing.width()
                                + "x"
                                + existing.height()
                                + ", actual="
                                + updated.width()
                                + "x"
                                + updated.height());
            }
            pages.get(existing.pageIndex()).overwrite(existing, updated);
            regionRevisions.put(key, revision);
            return existing;
        }
        IndexedBitmap bitmap =
                Objects.requireNonNull(bitmapSupplier.get(), "bitmapSupplier result");
        if (!key.equals(bitmap.key())) {
            throw new IllegalArgumentException(
                    "位图键不匹配: expected=" + key + ", actual=" + bitmap.key());
        }
        if (bitmap.width() + PADDING * 2 > pageWidth
                || bitmap.height() + PADDING * 2 > pageHeight) {
            throw new RenderException(
                    "单个位图超出单页图集容量: bitmap="
                            + bitmap.width()
                            + "x"
                            + bitmap.height()
                            + ", page="
                            + pageWidth
                            + "x"
                            + pageHeight);
        }
        PagedAtlasRegion placed = null;
        if (!pages.isEmpty()) {
            int lastIndex = pages.size() - 1;
            placed = pages.get(lastIndex).tryInsert(lastIndex, bitmap);
        }
        if (placed == null) {
            int newIndex = pages.size();
            Page newPage = new Page(pageWidth, pageHeight);
            pages.add(newPage);
            placed = newPage.tryInsert(newIndex, bitmap);
        }
        if (placed == null) {
            throw new RenderException("新建图集页仍无法容纳位图: " + key);
        }
        regions.put(key, placed);
        regionRevisions.put(key, revision);
        return placed;
    }

    /**
     * 直接把一张位图插入图集；若相同键已存在则返回原区域。
     *
     * @param bitmap 待插入位图，不得为 {@code null}
     * @return 对应的图集区域，永不为 {@code null}
     * @throws NullPointerException 若 {@code bitmap} 为 {@code null}
     * @throws RenderException 若位图超出单页容量
     */
    public PagedAtlasRegion insert(IndexedBitmap bitmap) {
        Objects.requireNonNull(bitmap, "bitmap");
        return getOrInsert(bitmap.key(), () -> bitmap);
    }

    /**
     * 查找已缓存的区域，不存在时抛出渲染异常。
     *
     * @param key 图集键，不得为 {@code null}
     * @return 区域，永不为 {@code null}
     * @throws NullPointerException 若 {@code key} 为 {@code null}
     * @throws RenderException 若键不在图集中
     */
    public PagedAtlasRegion region(AtlasKey key) {
        Objects.requireNonNull(key, "key");
        PagedAtlasRegion region = regions.get(key);
        if (region == null) {
            throw new RenderException("多页图集中没有条目: " + key);
        }
        return region;
    }

    /**
     * 返回指定页尚待同步到 GPU 的连续脏行区间；若该页自上次清理后无写入则返回空。
     *
     * @param pageIndex 页下标，必须位于 {@code [0, pageCount())}
     * @return 脏行区间
     * @throws IllegalArgumentException 若页下标越界
     */
    public Optional<DirtyRowRange> dirtyRows(int pageIndex) {
        Page page = pageAt(pageIndex);
        if (page.dirtyMaxY <= page.dirtyMinY) {
            return Optional.empty();
        }
        return Optional.of(new DirtyRowRange(page.dirtyMinY, page.dirtyMaxY - page.dirtyMinY));
    }

    /**
     * 复制指定页中 {@code [startY, startY + height)} 行的紧密排列索引字节，供增量上传 GPU。
     *
     * @param pageIndex 页下标，必须位于 {@code [0, pageCount())}
     * @param startY 起始行，必须非负
     * @param height 行数，必须为正，且不得超过 {@link #pageHeight()}
     * @return 长度为 {@code pageWidth() * height} 的索引字节数组，永不为 {@code null}
     * @throws IllegalArgumentException 若页下标或行区间越界
     */
    public byte[] copyPageRows(int pageIndex, int startY, int height) {
        Page page = pageAt(pageIndex);
        if (startY < 0 || height <= 0 || startY + height > pageHeight) {
            throw new IllegalArgumentException(
                    "图集行复制区间越界: startY="
                            + startY
                            + ", height="
                            + height
                            + ", pageHeight="
                            + pageHeight);
        }
        byte[] copy = new byte[pageWidth * height];
        System.arraycopy(page.indices, startY * pageWidth, copy, 0, copy.length);
        return copy;
    }

    /**
     * 复制指定页中 {@code [startY, startY + height)} 行的交错 {@code R8G8_UINT} 索引与深度字节（每像素 2 字节），供增量上传 GPU。
     *
     * @param pageIndex 页下标，必须位于 {@code [0, pageCount())}
     * @param startY 起始行，必须非负
     * @param height 行数，必须为正，且不得超过 {@link #pageHeight()}
     * @return 长度为 {@code pageWidth() * height * 2} 的交错字节数组，永不为 {@code null}
     * @throws IllegalArgumentException 若页下标或行区间越界
     */
    public byte[] copyPageIndexDepthRows(int pageIndex, int startY, int height) {
        Page page = pageAt(pageIndex);
        if (startY < 0 || height <= 0 || startY + height > pageHeight) {
            throw new IllegalArgumentException(
                    "图集行复制区间越界: startY="
                            + startY
                            + ", height="
                            + height
                            + ", pageHeight="
                            + pageHeight);
        }
        int pixels = pageWidth * height;
        int startPixel = startY * pageWidth;
        byte[] interleaved = new byte[pixels * 2];
        for (int i = 0; i < pixels; i++) {
            interleaved[i * 2] = page.indices[startPixel + i];
            interleaved[i * 2 + 1] = page.depthOffsets[startPixel + i];
        }
        return interleaved;
    }

    /**
     * 清除指定页的脏行标记，通常在 GPU 上传完成后调用。
     *
     * @param pageIndex 页下标，必须位于 {@code [0, pageCount())}
     * @throws IllegalArgumentException 若页下标越界
     */
    public void clearDirty(int pageIndex) {
        Page page = pageAt(pageIndex);
        page.dirtyMinY = Integer.MAX_VALUE;
        page.dirtyMaxY = 0;
    }

    /**
     * 读取指定页上某像素的调色盘索引。
     *
     * @param pageIndex 页下标，必须位于 {@code [0, pageCount())}
     * @param x 像素 X，必须位于 {@code [0, pageWidth())}
     * @param y 像素 Y，必须位于 {@code [0, pageHeight())}
     * @return 调色盘索引 {@code [0, 255]}
     * @throws IllegalArgumentException 若页下标或像素坐标越界
     */
    public int colorIndex(int pageIndex, int x, int y) {
        Page page = pageAt(pageIndex);
        if (x < 0 || x >= pageWidth || y < 0 || y >= pageHeight) {
            throw new IllegalArgumentException(
                    "图集像素坐标越界: " + x + "," + y + " 于 " + pageWidth + "x" + pageHeight);
        }
        return page.indices[y * pageWidth + x] & 0xFF;
    }

    /**
     * 读取指定页上某像素的深度偏移。
     *
     * @param pageIndex 页下标，必须位于 {@code [0, pageCount())}
     * @param x 像素 X，必须位于 {@code [0, pageWidth())}
     * @param y 像素 Y，必须位于 {@code [0, pageHeight())}
     * @return 深度偏移 {@code [0, 255]}
     * @throws IllegalArgumentException 若页下标或像素坐标越界
     */
    public int depthOffset(int pageIndex, int x, int y) {
        Page page = pageAt(pageIndex);
        if (x < 0 || x >= pageWidth || y < 0 || y >= pageHeight) {
            throw new IllegalArgumentException(
                    "图集像素坐标越界: " + x + "," + y + " 于 " + pageWidth + "x" + pageHeight);
        }
        return page.depthOffsets[y * pageWidth + x] & 0xFF;
    }

    /**
     * 返回指定页完整索引数组的防御性副本。
     *
     * @param pageIndex 页下标，必须位于 {@code [0, pageCount())}
     * @return 副本，永不为 {@code null}
     * @throws IllegalArgumentException 若页下标越界
     */
    public byte[] pageIndicesCopy(int pageIndex) {
        return pageAt(pageIndex).indices.clone();
    }

    /**
     * 返回指定页完整深度偏移数组的防御性副本。
     *
     * @param pageIndex 页下标，必须位于 {@code [0, pageCount())}
     * @return 副本，永不为 {@code null}
     * @throws IllegalArgumentException 若页下标越界
     */
    public byte[] pageDepthOffsetsCopy(int pageIndex) {
        return pageAt(pageIndex).depthOffsets.clone();
    }

    /** 清空全部已打包页与区域缓存，供切换地图或释放图集内存时使用。 */
    public void clear() {
        pages.clear();
        regions.clear();
        regionRevisions.clear();
    }

    /**
     * 校验并获取图集页。
     *
     * @param pageIndex 页下标
     * @return 图集页
     */
    private Page pageAt(int pageIndex) {
        if (pageIndex < 0 || pageIndex >= pages.size()) {
            throw new IllegalArgumentException(
                    "图集页下标越界: " + pageIndex + ", pageCount=" + pages.size());
        }
        return pages.get(pageIndex);
    }

    /** 单页可变货架图集。 */
    private static final class Page {

        private final int pageWidth;
        private final int pageHeight;
        private final byte[] indices;
        private final byte[] depthOffsets;
        private int cursorX = PADDING;
        private int cursorY = PADDING;
        private int shelfHeight;
        private int dirtyMinY = Integer.MAX_VALUE;
        private int dirtyMaxY;

        /**
         * 构造一张空白图集页。
         *
         * @param pageWidth 页宽
         * @param pageHeight 页高
         */
        private Page(int pageWidth, int pageHeight) {
            this.pageWidth = pageWidth;
            this.pageHeight = pageHeight;
            this.indices = new byte[pageWidth * pageHeight];
            this.depthOffsets = new byte[pageWidth * pageHeight];
        }

        /** 就地覆写既有图集区域像素并标记最小脏行范围，不重新分配货架槽位。 */
        private void overwrite(PagedAtlasRegion existing, IndexedBitmap bitmap) {
            int destX = existing.atlasX();
            int destY = existing.atlasY();
            bitmap.copyTo(indices, pageWidth, destX, destY);
            bitmap.copyDepthTo(depthOffsets, pageWidth, destX, destY);
            int rowStart = Math.max(0, destY - PADDING);
            int rowEnd = Math.min(pageHeight, destY + existing.height() + PADDING);
            dirtyMinY = Math.min(dirtyMinY, rowStart);
            dirtyMaxY = Math.max(dirtyMaxY, rowEnd);
        }

        /**
         * 尝试把位图写入本页当前或下一条货架；若空间不足则返回 {@code null}。
         *
         * @param pageIndex 当前页在宿主中的下标
         * @param bitmap 位图
         * @return 放置结果，空间不足时为 {@code null}
         */
        private PagedAtlasRegion tryInsert(int pageIndex, IndexedBitmap bitmap) {
            int width = bitmap.width();
            int height = bitmap.height();
            int destX;
            int destY;
            if (cursorX + width + PADDING <= pageWidth
                    && cursorY + Math.max(shelfHeight, height) + PADDING <= pageHeight) {
                destX = cursorX;
                destY = cursorY;
                cursorX += width + PADDING;
                shelfHeight = Math.max(shelfHeight, height);
            } else {
                int nextY = cursorY + shelfHeight + PADDING;
                if (PADDING + width + PADDING > pageWidth
                        || nextY + height + PADDING > pageHeight) {
                    return null;
                }
                destX = PADDING;
                destY = nextY;
                cursorX = PADDING + width + PADDING;
                cursorY = nextY;
                shelfHeight = height;
            }
            bitmap.copyTo(indices, pageWidth, destX, destY);
            bitmap.copyDepthTo(depthOffsets, pageWidth, destX, destY);
            int rowStart = Math.max(0, destY - PADDING);
            int rowEnd = Math.min(pageHeight, destY + height + PADDING);
            dirtyMinY = Math.min(dirtyMinY, rowStart);
            dirtyMaxY = Math.max(dirtyMaxY, rowEnd);
            return new PagedAtlasRegion(
                    pageIndex,
                    bitmap.key(),
                    destX,
                    destY,
                    width,
                    height,
                    bitmap.originX(),
                    bitmap.originY());
        }
    }
}
