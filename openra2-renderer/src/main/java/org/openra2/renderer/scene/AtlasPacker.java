package org.openra2.renderer.scene;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.openra2.renderer.api.RenderException;

/**
 * 把索引位图按货架算法打包进一张图集。
 *
 * <p>先按高度降序、再按宽度降序、再按键的稳定字符串顺序排列，保证同一组输入得到同一张图集。每块位图四周留下 1 像素透明边。
 */
public final class AtlasPacker {

    /** 相邻位图之间的透明边（像素）。 */
    public static final int PADDING = 1;

    /** 图集边长上限，避免异常输入构造出过大纹理。 */
    public static final int MAX_EDGE = 4096;

    private AtlasPacker() {}

    /**
     * 打包一组位图。相同键只保留第一次出现的位图。
     *
     * @param bitmaps 位图列表，不得为 {@code null} 或空，元素不得为 {@code null}
     * @return 图集，永不为 {@code null}
     * @throws NullPointerException 若列表或其元素为 {@code null}
     * @throws IllegalArgumentException 若列表为空
     * @throws RenderException 若打包后超出 {@link #MAX_EDGE}
     */
    public static IndexAtlas pack(List<IndexedBitmap> bitmaps) {
        Objects.requireNonNull(bitmaps, "bitmaps");
        if (bitmaps.isEmpty()) {
            throw new IllegalArgumentException("不能打包空的位图列表");
        }
        Map<AtlasKey, IndexedBitmap> unique = new LinkedHashMap<>();
        for (IndexedBitmap bitmap : bitmaps) {
            Objects.requireNonNull(bitmap, "bitmaps element");
            unique.putIfAbsent(bitmap.key(), bitmap);
        }
        List<IndexedBitmap> ordered = new ArrayList<>(unique.values());
        ordered.sort(
                Comparator.comparingInt(IndexedBitmap::height)
                        .reversed()
                        .thenComparing(Comparator.comparingInt(IndexedBitmap::width).reversed())
                        .thenComparing(bitmap -> bitmap.key().toString()));
        int packedWidth = chooseWidth(ordered);
        ShelfState state = new ShelfState(packedWidth);
        Map<AtlasKey, AtlasRegion> regions = new LinkedHashMap<>();
        for (IndexedBitmap bitmap : ordered) {
            Placement placement = state.place(bitmap.width(), bitmap.height());
            regions.put(
                    bitmap.key(),
                    new AtlasRegion(
                            bitmap.key(),
                            placement.x,
                            placement.y,
                            bitmap.width(),
                            bitmap.height(),
                            bitmap.originX(),
                            bitmap.originY()));
        }
        int packedHeight = state.currentHeight();
        if (packedWidth > MAX_EDGE || packedHeight > MAX_EDGE) {
            throw new RenderException(
                    "图集尺寸超出上限 " + MAX_EDGE + ": " + packedWidth + "x" + packedHeight);
        }
        byte[] indices = new byte[packedWidth * packedHeight];
        for (IndexedBitmap bitmap : ordered) {
            AtlasRegion region = regions.get(bitmap.key());
            byte[] source = bitmap.indicesCopy();
            for (int row = 0; row < bitmap.height(); row++) {
                System.arraycopy(
                        source,
                        row * bitmap.width(),
                        indices,
                        (region.atlasY() + row) * packedWidth + region.atlasX(),
                        bitmap.width());
            }
        }
        return new IndexAtlas(packedWidth, packedHeight, indices, regions);
    }

    /**
     * 选择一个足够放下最宽位图、又不会过于细长的图集宽度。
     *
     * @param bitmaps 已排序的位图
     * @return 宽度
     */
    private static int chooseWidth(List<IndexedBitmap> bitmaps) {
        int maxWidth = 0;
        long area = 0L;
        for (IndexedBitmap bitmap : bitmaps) {
            int padded = bitmap.width() + PADDING * 2;
            maxWidth = Math.max(maxWidth, padded);
            area += (long) padded * (bitmap.height() + PADDING * 2);
        }
        int fromArea = ceilToPowerOfTwo((int) Math.ceil(Math.sqrt((double) area)));
        int width = Math.max(ceilToPowerOfTwo(maxWidth), fromArea);
        return Math.min(width, MAX_EDGE);
    }

    /**
     * 把正整数向上取到 2 的幂；已经是 2 的幂则原样返回。
     *
     * @param value 正整数
     * @return 2 的幂
     */
    private static int ceilToPowerOfTwo(int value) {
        int v = 1;
        while (v < value) {
            if (v > MAX_EDGE / 2) {
                return MAX_EDGE;
            }
            v <<= 1;
        }
        return v;
    }

    /**
     * 一次成功放置的左上角。
     *
     * @param x X
     * @param y Y
     */
    private record Placement(int x, int y) {}

    /** 货架打包状态：当前行写满后换下一行。 */
    private static final class ShelfState {
        private final int atlasWidth;
        private int cursorX = PADDING;
        private int shelfY = PADDING;
        private int shelfHeight = 0;
        private int bottom = PADDING;

        /**
         * 用图集宽度构造状态。
         *
         * @param atlasWidth 宽度
         */
        private ShelfState(int atlasWidth) {
            this.atlasWidth = atlasWidth;
        }

        /**
         * 放置一块位图并返回内容区左上角（不含边距）。
         *
         * @param width 位图宽
         * @param height 位图高
         * @return 位置
         */
        private Placement place(int width, int height) {
            int step = width + PADDING;
            if (cursorX + width + PADDING > atlasWidth) {
                shelfY += shelfHeight + PADDING;
                cursorX = PADDING;
                shelfHeight = 0;
            }
            Placement placement = new Placement(cursorX, shelfY);
            cursorX += step;
            shelfHeight = Math.max(shelfHeight, height);
            bottom = Math.max(bottom, shelfY + height + PADDING);
            return placement;
        }

        /**
         * 返回包含底边距的当前高度。
         *
         * @return 高度
         */
        private int currentHeight() {
            return Math.max(bottom, 1);
        }
    }
}
