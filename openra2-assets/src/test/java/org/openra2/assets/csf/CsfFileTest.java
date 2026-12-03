package org.openra2.assets.csf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class CsfFileTest {

    @Test
    void roundTripsValuesExtraDataAndCaseInsensitiveLookup() {
        CsfEntry ping = CsfEntry.of("MSG:PingInfo", "Ping = %dms");
        CsfEntry cancelled = CsfEntry.of("VOX:ceva051", "Canceled.", "ceva051e");
        CsfFile table =
                CsfFile.of(
                        AssetId.of(AssetKind.CSF, "ra2.csf"),
                        CsfFile.VERSION_RA2,
                        CsfLanguage.US_ENGLISH.code(),
                        List.of(ping, cancelled));
        CsfFile parsed = CsfFile.parse(table.id(), table.toAssetBytes());
        assertEquals(2, parsed.size());
        assertEquals(CsfFile.VERSION_RA2, parsed.version());
        assertEquals(Optional.of(CsfLanguage.US_ENGLISH), parsed.language());
        assertEquals(Optional.of("Ping = %dms"), parsed.find("msg:pinginfo"));
        assertEquals("Canceled.", parsed.findEntry("VOX:ceva051").orElseThrow().value());
        assertEquals(
                Optional.of("ceva051e"), parsed.findEntry("vox:ceva051").orElseThrow().extra());
        assertEquals("MSG:PingInfo", parsed.keys()[0]);
    }

    @Test
    void laterDuplicateKeysWinAndEmptyLabelsBecomeEmptyStrings() {
        CsfFile table =
                CsfFile.of(
                        AssetId.of(AssetKind.CSF, "dup.csf"),
                        2,
                        9,
                        List.of(CsfEntry.of("GUI:OK", "first"), CsfEntry.of("gui:ok", "second")));
        assertEquals(1, table.size());
        assertEquals(Optional.of("second"), table.find("GUI:OK"));
        CsfFile parsed = CsfFile.parse(table.id(), table.toAssetBytes());
        assertEquals(Optional.of("second"), parsed.find("gui:ok"));
        assertEquals(Optional.of(CsfLanguage.CHINESE), parsed.language());
    }

    @Test
    void rejectsUnknownSignatureVersionAndTruncation() {
        assertThrows(
                AssetFormatException.class,
                () ->
                        CsfFile.parse(
                                AssetId.of(AssetKind.CSF, "bad.csf"),
                                new AssetBytes(new byte[24])));
        byte[] header = new byte[24];
        header[0] = ' ';
        header[1] = 'F';
        header[2] = 'S';
        header[3] = 'C';
        header[4] = 9;
        assertThrows(
                AssetFormatException.class,
                () -> CsfFile.parse(AssetId.of(AssetKind.CSF, "ver.csf"), new AssetBytes(header)));
        header[4] = 3;
        header[8] = 1;
        assertThrows(
                AssetFormatException.class,
                () ->
                        CsfFile.parse(
                                AssetId.of(AssetKind.CSF, "trunc.csf"), new AssetBytes(header)));
        CsfFile table = CsfFile.of(AssetId.of(AssetKind.CSF, "ok.csf"), 3, 0, List.of());
        assertTrue(table.find("missing").isEmpty());
        assertEquals(0, table.keys().length);
    }
}
