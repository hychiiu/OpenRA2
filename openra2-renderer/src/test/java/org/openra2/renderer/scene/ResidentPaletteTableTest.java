package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class ResidentPaletteTableTest {

    @Test
    void assignsStableRowsAndSkipsSupplierOnCacheHit() {
        ResidentPaletteTable table = new ResidentPaletteTable(4);
        PalFile pal0 = palette("p0.pal", 10, 20, 30);
        PalFile pal1 = palette("p1.pal", 40, 50, 60);

        AtomicInteger calls = new AtomicInteger();
        int row0First =
                table.getOrInsert(
                        pal0.id(),
                        () -> {
                            calls.incrementAndGet();
                            return pal0;
                        });
        int row0Second =
                table.getOrInsert(
                        pal0.id(),
                        () -> {
                            calls.incrementAndGet();
                            return pal0;
                        });
        int row1 = table.register(pal1);

        assertEquals(0, row0First);
        assertEquals(0, row0Second);
        assertEquals(1, row1);
        assertEquals(1, calls.get());
        assertEquals(2, table.paletteCount());
        assertTrue(table.contains(pal0.id()));
        assertEquals(1, table.findRow(pal1.id()).orElseThrow());
    }

    @Test
    void tracksDirtyRowsAndPreservesExistingColorsAcrossCapacityGrowth() {
        ResidentPaletteTable table = new ResidentPaletteTable(2);
        assertTrue(table.isCapacityDirty());
        assertEquals(2, table.capacity());

        PalFile pal0 = palette("g0.pal", 11, 22, 33);
        PalFile pal1 = palette("g1.pal", 44, 55, 66);
        PalFile pal2 = palette("g2.pal", 77, 88, 99);

        assertEquals(0, table.register(pal0));
        assertEquals(new DirtyRowRange(0, 1), table.dirtyRows().orElseThrow());
        table.clearDirty();
        assertFalse(table.isCapacityDirty());
        assertTrue(table.dirtyRows().isEmpty());

        assertEquals(1, table.register(pal1));
        assertFalse(table.isCapacityDirty());
        assertEquals(new DirtyRowRange(1, 1), table.dirtyRows().orElseThrow());
        byte[] row1Bytes = table.copyRowsRgba(1, 1);
        assertEquals(256 * 4, row1Bytes.length);
        assertEquals(44, row1Bytes[4] & 0xFF);
        assertEquals(55, row1Bytes[5] & 0xFF);
        assertEquals(66, row1Bytes[6] & 0xFF);
        assertEquals(0xFF, row1Bytes[7] & 0xFF);
        table.clearDirty();

        // 写入第 3 条调色盘应把容量翻倍到 4，并标脏容量但保留既有两行颜色。
        assertEquals(2, table.register(pal2));
        assertTrue(table.isCapacityDirty());
        assertEquals(4, table.capacity());
        assertEquals(3, table.paletteCount());
        assertEquals(new DirtyRowRange(2, 1), table.dirtyRows().orElseThrow());
        byte[] allRows = table.copyRowsRgba(0, 3);
        assertEquals(11, allRows[4] & 0xFF);
        assertEquals(44, allRows[256 * 4 + 4] & 0xFF);
        assertEquals(77, allRows[2 * 256 * 4 + 4] & 0xFF);

        table.clear();
        assertEquals(0, table.paletteCount());
        assertEquals(2, table.capacity());
        assertTrue(table.isCapacityDirty());
        assertTrue(table.dirtyRows().isEmpty());
    }

    private static PalFile palette(String name, int red, int green, int blue) {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = red;
        greens[1] = green;
        blues[1] = blue;
        return PalFile.ofRgb(AssetId.of(AssetKind.PAL, name), reds, greens, blues);
    }
}
