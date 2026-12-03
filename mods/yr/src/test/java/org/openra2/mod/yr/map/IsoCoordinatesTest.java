package org.openra2.mod.yr.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class IsoCoordinatesTest {

    @Test
    void roundTripsEveryCellOfIsleLandSizedMap() {
        MapSize size = new MapSize(0, 0, 89, 88);
        int mapped = 0;
        for (int y = 0; y < size.height(); y++) {
            for (int x = 0; x < size.width(); x++) {
                IsoCoordinates.IsoPair iso = IsoCoordinates.toIso(x, y, size);
                var maybe = IsoCoordinates.toRect(iso.isoX(), iso.isoY(), size);
                assertTrue(maybe.isPresent(), "丢失单元格 " + x + "," + y);
                IsoCoordinates.CellIndex back = maybe.get();
                assertEquals(x, back.cellX());
                assertEquals(y, back.cellY());
                mapped++;
            }
        }
        assertEquals(89 * 88, mapped);
        assertTrue(IsoCoordinates.toRect(89, 1, size).isPresent());
        assertEquals(88, IsoCoordinates.toRect(89, 1, size).orElseThrow().cellX());
        assertEquals(0, IsoCoordinates.toRect(89, 1, size).orElseThrow().cellY());
    }

    @Test
    void parsesSizeAndLocalSizeFields() {
        MapSize size = MapSize.parse("0,0,89,88");
        assertEquals(0, size.originX());
        assertEquals(89, size.width());
        assertEquals(88, size.height());
        MapSize compact = MapSize.parse("12,10");
        assertEquals(12, compact.width());
        assertEquals(10, compact.height());
        assertTrue(size.contains(2, 4));
    }
}
