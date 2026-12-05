package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.RenderException;

final class PagedIndexAtlasTest {

    @Test
    void spillsIntoMultiplePagesAndPreservesPixelsAndTransparentBorders() {
        PagedIndexAtlas atlas = new PagedIndexAtlas(64, 64);
        for (int i = 0; i < 6; i++) {
            AtlasKey key = AtlasKey.sprite(AssetId.of(AssetKind.SHP, "tile-" + i + ".shp"), i);
            byte[] pixels = new byte[30 * 30];
            Arrays.fill(pixels, (byte) (10 + i));
            IndexedBitmap bitmap = new IndexedBitmap(key, 0, 0, 30, 30, pixels);
            PagedAtlasRegion region = atlas.insert(bitmap);
            int expectedPage = i < 4 ? 0 : 1;
            assertEquals(expectedPage, region.pageIndex());
            assertEquals(
                    10 + i, atlas.colorIndex(region.pageIndex(), region.atlasX(), region.atlasY()));
            assertEquals(
                    10 + i,
                    atlas.colorIndex(
                            region.pageIndex(), region.atlasX() + 29, region.atlasY() + 29));
            // 四周 1 像素透明边必须为 0。
            assertEquals(
                    0,
                    atlas.colorIndex(region.pageIndex(), region.atlasX() - 1, region.atlasY() - 1));
            assertEquals(
                    0, atlas.colorIndex(region.pageIndex(), region.atlasX() + 30, region.atlasY()));
        }
        assertEquals(2, atlas.pageCount());
        assertEquals(6, atlas.regionCount());
    }

    @Test
    void cacheHitReturnsExistingRegionWithoutCallingSupplier() {
        PagedIndexAtlas atlas = new PagedIndexAtlas(64, 64);
        AtlasKey key = AtlasKey.sprite(AssetId.of(AssetKind.SHP, "cached.shp"), 0);
        byte[] pixels = new byte[8 * 8];
        Arrays.fill(pixels, (byte) 42);
        IndexedBitmap bitmap = new IndexedBitmap(key, -2, -3, 8, 8, pixels);

        AtomicInteger supplierCalls = new AtomicInteger();
        PagedAtlasRegion first =
                atlas.getOrInsert(
                        key,
                        () -> {
                            supplierCalls.incrementAndGet();
                            return bitmap;
                        });
        PagedAtlasRegion second =
                atlas.getOrInsert(
                        key,
                        () -> {
                            supplierCalls.incrementAndGet();
                            return bitmap;
                        });
        assertEquals(1, supplierCalls.get());
        assertEquals(first, second);
        assertTrue(atlas.find(key).isPresent());
    }

    @Test
    void dirtyRowsTracksIncrementalSpansAndResetsAfterClear() {
        PagedIndexAtlas atlas = new PagedIndexAtlas(64, 64);
        AtlasKey key1 = AtlasKey.sprite(AssetId.of(AssetKind.SHP, "a.shp"), 0);
        byte[] p1 = new byte[10 * 10];
        Arrays.fill(p1, (byte) 7);
        atlas.insert(new IndexedBitmap(key1, 0, 0, 10, 10, p1));

        DirtyRowRange dirty1 = atlas.dirtyRows(0).orElseThrow();
        assertEquals(new DirtyRowRange(0, 12), dirty1);
        byte[] uploaded1 = atlas.copyPageRows(0, dirty1.startY(), dirty1.height());
        assertEquals(64 * 12, uploaded1.length);
        assertEquals(7, uploaded1[64 + 1] & 0xFF);
        atlas.clearDirty(0);
        assertTrue(atlas.dirtyRows(0).isEmpty());

        // 插入宽 60 像素位图，必须换到下一条货架（y = 12），其脏行只包含 [11, 21)。
        AtlasKey key2 = AtlasKey.sprite(AssetId.of(AssetKind.SHP, "b.shp"), 0);
        byte[] p2 = new byte[60 * 8];
        Arrays.fill(p2, (byte) 9);
        PagedAtlasRegion region2 = atlas.insert(new IndexedBitmap(key2, 0, 0, 60, 8, p2));
        assertEquals(0, region2.pageIndex());
        assertEquals(12, region2.atlasY());
        assertEquals(new DirtyRowRange(11, 10), atlas.dirtyRows(0).orElseThrow());
    }

    @Test
    void rejectsOversizedBitmapExceedingSinglePageCapacity() {
        PagedIndexAtlas atlas = new PagedIndexAtlas(64, 64);
        AtlasKey key = AtlasKey.sprite(AssetId.of(AssetKind.SHP, "too-wide.shp"), 0);
        byte[] pixels = new byte[63 * 8];
        assertThrows(
                RenderException.class,
                () -> atlas.insert(new IndexedBitmap(key, 0, 0, 63, 8, pixels)));
    }

    @Test
    void clearResetsPagesAndRegions() {
        PagedIndexAtlas atlas = new PagedIndexAtlas(64, 64);
        AtlasKey key = AtlasKey.sprite(AssetId.of(AssetKind.SHP, "reset.shp"), 0);
        atlas.insert(new IndexedBitmap(key, 0, 0, 12, 12, new byte[12 * 12]));
        assertEquals(1, atlas.pageCount());
        assertEquals(1, atlas.regionCount());

        atlas.clear();
        assertEquals(0, atlas.pageCount());
        assertEquals(0, atlas.regionCount());
        assertTrue(atlas.find(key).isEmpty());
    }
}
