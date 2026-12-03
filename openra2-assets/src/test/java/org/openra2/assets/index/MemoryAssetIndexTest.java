package org.openra2.assets.index;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class MemoryAssetIndexTest {

    @Test
    void findsRequiresAndListsInKindThenNameOrder() {
        AssetId pal = AssetId.of(AssetKind.PAL, "z.pal");
        AssetId shp = AssetId.of(AssetKind.SHP, "a.shp");
        AssetId mix = AssetId.of(AssetKind.MIX, "m.mix");
        MemoryAssetIndex index =
                MemoryAssetIndex.of(
                        pal,
                        new AssetBytes(new byte[] {1}),
                        shp,
                        new AssetBytes(new byte[] {2, 3}),
                        mix,
                        new AssetBytes(new byte[] {4}));
        assertTrue(index.contains(shp));
        assertEquals(2, index.require(shp).size());
        assertEquals(List.of(mix, shp, pal), index.ids());
        assertFalse(index.find(AssetId.of(AssetKind.CSF, "missing.csf")).isPresent());
        assertThrows(
                IllegalArgumentException.class,
                () -> index.require(AssetId.of(AssetKind.TMP, "no.tmp")));
        assertThrows(IllegalArgumentException.class, () -> MemoryAssetIndex.of(shp));
    }
}
