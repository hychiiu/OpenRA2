package org.openra2.assets.vxl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.math.Fixed16;

final class HvaFileTest {

    @Test
    void roundTripsIdentityAndTranslatedFrames() {
        HvaTransform[][] transforms = {
            {
                HvaTransform.identity(),
                HvaTransform.translation(Fixed16.fromInt(3), Fixed16.ONE, Fixed16.ZERO)
            },
            {
                HvaTransform.translation(Fixed16.fromInt(-2), Fixed16.ZERO, Fixed16.fromInt(4)),
                HvaTransform.identity()
            }
        };
        HvaFile source =
                HvaFile.of(
                        AssetId.of(AssetKind.HVA, "tank.hva"),
                        "tank.hva",
                        List.of("body", "turret"),
                        transforms);
        HvaFile parsed = HvaFile.parse(source.id(), source.toAssetBytes());
        assertEquals("tank.hva", parsed.internalName());
        assertEquals(2, parsed.frameCount());
        assertEquals(2, parsed.sectionCount());
        assertEquals("turret", parsed.sectionName(1));
        assertEquals(3, parsed.translationX(1, 0).toIntExact());
        assertEquals(1, parsed.translationY(1, 0).toIntExact());
        assertEquals(-2, parsed.translationX(0, 1).toIntExact());
        assertEquals(4, parsed.translationZ(0, 1).toIntExact());
        assertEquals(Fixed16.ONE, parsed.rotation(0, 0, 0, 0));
        assertEquals(Fixed16.ZERO, parsed.rotation(0, 0, 0, 1));
    }

    @Test
    void rejectsTruncatedAndEmptyFiles() {
        assertThrows(
                AssetFormatException.class,
                () ->
                        HvaFile.parse(
                                AssetId.of(AssetKind.HVA, "short.hva"),
                                new AssetBytes(new byte[8])));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        HvaFile.of(
                                AssetId.of(AssetKind.HVA, "empty.hva"),
                                "empty",
                                List.of(),
                                new HvaTransform[0][0]));
    }
}
