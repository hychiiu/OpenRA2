package org.openra2.assets.mix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class MixNameHashTest {

    @Test
    void hashesAreCaseInsensitiveAndStable() {
        assertEquals(MixNameHash.CRC32.hash("units.shp"), MixNameHash.CRC32.hash("UNITS.SHP"));
        assertEquals(
                MixNameHash.CLASSIC.hash("conquer.mix"), MixNameHash.CLASSIC.hash("CONQUER.MIX"));
        assertNotEquals(MixNameHash.CRC32.hash("a.shp"), MixNameHash.CRC32.hash("b.shp"));
        // 长度不是 4 的倍数时，CRC-32 会追加填充，结果仍应稳定。
        assertEquals(2, "ok.shp".length() % 4);
        assertEquals(MixNameHash.CRC32.hash("ok.shp"), MixNameHash.CRC32.hash("OK.SHP"));
    }

    @Test
    void rejectsBlankAndNonAsciiNames() {
        assertThrows(IllegalArgumentException.class, () -> MixNameHash.CRC32.hash("  "));
        assertThrows(IllegalArgumentException.class, () -> MixNameHash.CLASSIC.hash("单位.shp"));
    }
}
