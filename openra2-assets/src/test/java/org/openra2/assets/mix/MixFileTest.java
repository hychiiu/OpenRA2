package org.openra2.assets.mix;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class MixFileTest {

    @Test
    void writesAndReadsPlainRa2MixByName() {
        AssetBytes units = new AssetBytes(new byte[] {1, 2, 3, 4});
        AssetBytes palette = new AssetBytes(new byte[] {9, 8, 7});
        MixFile source =
                MixFile.of(
                        AssetId.of(AssetKind.MIX, "demo.mix"),
                        List.of(
                                MixEntry.ofName("units.shp", MixNameHash.CRC32, units),
                                MixEntry.ofName("unittem.pal", MixNameHash.CRC32, palette)),
                        MixWriteOptions.ra2Plain());
        MixFile parsed =
                MixFile.parse(source.id(), source.toAssetBytes(MixWriteOptions.ra2Plain()));
        assertTrue(parsed.extended());
        assertFalse(parsed.encrypted());
        assertEquals(2, parsed.entryCount());
        assertArrayEquals(
                units.toByteArray(), parsed.find("UNITS.SHP").orElseThrow().toByteArray());
        assertArrayEquals(
                palette.toByteArray(), parsed.find("unittem.pal").orElseThrow().toByteArray());
        MixFile named =
                MixFile.parse(
                        source.id(),
                        source.toAssetBytes(MixWriteOptions.ra2Plain()),
                        List.of("units.shp"));
        assertEquals(
                "units.shp",
                named.entryNames()[1].equals("units.shp")
                        ? named.entryNames()[1]
                        : named.entryNames()[0]);
        assertTrue(named.find("units.shp").isPresent());
        assertTrue(named.find("unittem.pal").isPresent());
    }

    @Test
    void writesAndReadsEncryptedAndChecksumMix() {
        byte[] key = new byte[MixHeaderCipher.BLOWFISH_KEY_LENGTH];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i * 3 + 1);
        }
        AssetBytes payload = new AssetBytes(new byte[] {10, 20, 30, 40, 50});
        MixWriteOptions options =
                new MixWriteOptions(
                        true, true, true, MixNameHash.CRC32, java.util.Optional.of(key));
        MixFile source =
                MixFile.of(
                        AssetId.of(AssetKind.MIX, "secret.mix"),
                        List.of(MixEntry.ofName("rules.ini", MixNameHash.CRC32, payload)),
                        options);
        AssetBytes encoded = source.toAssetBytes(options);
        assertEquals(3, encoded.toByteArray()[2] & 0xFF);
        MixFile parsed = MixFile.parse(source.id(), encoded, List.of("rules.ini"));
        assertTrue(parsed.encrypted());
        assertTrue(parsed.hasChecksum());
        assertArrayEquals(
                payload.toByteArray(), parsed.find("rules.ini").orElseThrow().toByteArray());
        assertEquals("rules.ini", parsed.entryNames()[0]);
    }

    @Test
    void wrapsAndDerivesBlowfishKeyAsInverse() {
        byte[] key = new byte[MixHeaderCipher.BLOWFISH_KEY_LENGTH];
        key[0] = 7;
        key[55] = 9;
        assertArrayEquals(key, MixHeaderCipher.deriveKey(MixHeaderCipher.wrapKey(key)));
    }

    @Test
    void writesClassicHeaderAndLooksUpByEitherHash() {
        AssetBytes body = new AssetBytes(new byte[] {65});
        MixWriteOptions classic =
                new MixWriteOptions(
                        false, false, false, MixNameHash.CLASSIC, java.util.Optional.empty());
        MixFile source =
                MixFile.of(
                        AssetId.of(AssetKind.MIX, "old.mix"),
                        List.of(MixEntry.ofName("snow.pal", MixNameHash.CLASSIC, body)),
                        classic);
        AssetBytes encoded = source.toAssetBytes(classic);
        assertEquals(1, encoded.get(0) & 0xFF);
        assertEquals(0, encoded.get(1));
        MixFile parsed = MixFile.parse(source.id(), encoded);
        assertFalse(parsed.extended());
        assertArrayEquals(body.toByteArray(), parsed.find("snow.pal").orElseThrow().toByteArray());
        String idName = parsed.entryNames()[0];
        assertTrue(idName.startsWith(MixEntry.ID_NAME_PREFIX));
        assertArrayEquals(body.toByteArray(), parsed.find(idName).orElseThrow().toByteArray());
    }

    @Test
    void rejectsUnknownFlagsTruncationBadChecksumAndMissingEntries() {
        byte[] unknownFlags = new byte[10];
        unknownFlags[2] = 0x04;
        assertThrows(
                AssetFormatException.class,
                () ->
                        MixFile.parse(
                                AssetId.of(AssetKind.MIX, "flag.mix"),
                                new AssetBytes(unknownFlags)));
        assertThrows(
                AssetFormatException.class,
                () ->
                        MixFile.parse(
                                AssetId.of(AssetKind.MIX, "short.mix"),
                                new AssetBytes(new byte[3])));
        MixFile source =
                MixFile.of(
                        AssetId.of(AssetKind.MIX, "sum.mix"),
                        List.of(
                                MixEntry.ofName(
                                        "a.bin",
                                        MixNameHash.CRC32,
                                        new AssetBytes(new byte[] {1}))),
                        new MixWriteOptions(
                                true, false, true, MixNameHash.CRC32, java.util.Optional.empty()));
        byte[] withChecksum =
                source.toAssetBytes(
                                new MixWriteOptions(
                                        true,
                                        false,
                                        true,
                                        MixNameHash.CRC32,
                                        java.util.Optional.empty()))
                        .toByteArray();
        withChecksum[withChecksum.length - 1] ^= 1;
        assertThrows(
                AssetFormatException.class,
                () -> MixFile.parse(source.id(), new AssetBytes(withChecksum)));
        MixFile empty =
                MixFile.of(
                        AssetId.of(AssetKind.MIX, "empty.mix"),
                        List.of(),
                        MixWriteOptions.ra2Plain());
        MixFile parsedEmpty =
                MixFile.parse(empty.id(), empty.toAssetBytes(MixWriteOptions.ra2Plain()));
        assertEquals(0, parsedEmpty.entryCount());
        assertTrue(parsedEmpty.find("missing.shp").isEmpty());
    }
}
