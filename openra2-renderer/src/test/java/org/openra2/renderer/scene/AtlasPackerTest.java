package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class AtlasPackerTest {

    @Test
    void packsDistinctBitmapsWithPaddingAndStablePlacement() {
        IndexedBitmap first = solid(AssetId.of(AssetKind.SHP, "a"), 4, 2, (byte) 5);
        IndexedBitmap second = solid(AssetId.of(AssetKind.SHP, "b"), 2, 2, (byte) 9);
        IndexAtlas atlas = AtlasPacker.pack(List.of(first, second, first));
        assertEquals(2, atlas.regionCount());
        AtlasRegion regionA = atlas.region(first.key());
        AtlasRegion regionB = atlas.region(second.key());
        assertEquals(5, atlas.colorIndex(regionA.atlasX(), regionA.atlasY()));
        assertEquals(9, atlas.colorIndex(regionB.atlasX(), regionB.atlasY()));
        if (regionA.atlasX() > 0) {
            assertEquals(0, atlas.colorIndex(regionA.atlasX() - 1, regionA.atlasY()));
        }
        if (regionA.atlasY() > 0) {
            assertEquals(0, atlas.colorIndex(regionA.atlasX(), regionA.atlasY() - 1));
        }
        IndexAtlas again = AtlasPacker.pack(List.of(first, second));
        assertEquals(regionA, again.region(first.key()));
        assertEquals(regionB, again.region(second.key()));
        assertThrows(IllegalArgumentException.class, () -> AtlasPacker.pack(List.of()));
        assertNotEquals(0, atlas.width());
        assertNotEquals(0, atlas.height());
    }

    private static IndexedBitmap solid(AssetId id, int width, int height, byte color) {
        byte[] indices = new byte[width * height];
        java.util.Arrays.fill(indices, color);
        return new IndexedBitmap(AtlasKey.sprite(id, 0), 0, 0, width, height, indices);
    }
}
