package org.openra2.assets.retail;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openra2.assets.mix.MixEntry;
import org.openra2.assets.mix.MixFile;
import org.openra2.assets.mix.MixNameHash;
import org.openra2.assets.mix.MixWriteOptions;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/** 验证 {@link RetailMapLocator} 在 {@code maps/} 与零售根目录均能正确定位松散地图、包装地图与战役包地图。 */
final class RetailMapLocatorTest {

    @TempDir Path tempDirectory;

    @Test
    void findsMapAndYroInsideMapsDirectory() throws IOException {
        Path mapsDir = tempDirectory.resolve(RetailMapLocator.MAPS_DIRECTORY);
        Files.createDirectories(mapsDir);
        byte[] mapBytes = "[Map]\nTheater=TEMPERATE\n".getBytes(StandardCharsets.UTF_8);
        Files.write(mapsDir.resolve("Alpha.map"), mapBytes);
        byte[] yroBody = "[Map]\nTheater=URBAN\n".getBytes(StandardCharsets.UTF_8);
        writePackedYro(mapsDir.resolve("Beta.yro"), "beta.map", yroBody);

        RetailMapLocator.LocatedMap alpha = RetailMapLocator.require(tempDirectory, "Alpha");
        assertEquals("maps/Alpha.map", alpha.sourceLabel());
        assertArrayEquals(mapBytes, alpha.body().toByteArray());

        RetailMapLocator.LocatedMap beta = RetailMapLocator.require(tempDirectory, "Beta");
        assertTrue(beta.sourceLabel().startsWith("maps/Beta.yro::"));
        assertArrayEquals(yroBody, beta.body().toByteArray());
    }

    @Test
    void findsMapAndYroDirectlyInRetailRootWhenMapsDirectoryIsAbsent() throws IOException {
        byte[] mapBytes = "[Map]\nTheater=DESERT\n".getBytes(StandardCharsets.UTF_8);
        Files.write(tempDirectory.resolve("RootMap.map"), mapBytes);
        byte[] yroBody = "[Map]\nTheater=SNOW\n".getBytes(StandardCharsets.UTF_8);
        writePackedYro(tempDirectory.resolve("IsleLand.yro"), "isleland.map", yroBody);

        RetailMapLocator.LocatedMap rootMap = RetailMapLocator.require(tempDirectory, "RootMap");
        assertEquals("RootMap.map", rootMap.sourceLabel());
        assertArrayEquals(mapBytes, rootMap.body().toByteArray());

        RetailMapLocator.LocatedMap defaultMap = RetailMapLocator.requireDefault(tempDirectory);
        assertEquals("IsleLand", defaultMap.logicalName());
        assertTrue(defaultMap.sourceLabel().startsWith("IsleLand.yro::"));
        assertArrayEquals(yroBody, defaultMap.body().toByteArray());
    }

    @Test
    void prefersMapsDirectoryOverRetailRootWhenBothExist() throws IOException {
        Path mapsDir = tempDirectory.resolve(RetailMapLocator.MAPS_DIRECTORY);
        Files.createDirectories(mapsDir);
        byte[] preferred = "[Map]\nTheater=TEMPERATE\n".getBytes(StandardCharsets.UTF_8);
        byte[] fallback = "[Map]\nTheater=LUNAR\n".getBytes(StandardCharsets.UTF_8);
        Files.write(mapsDir.resolve("RiverRam.map"), preferred);
        Files.write(tempDirectory.resolve("RiverRam.map"), fallback);

        RetailMapLocator.LocatedMap found = RetailMapLocator.require(tempDirectory, "RiverRam");
        assertEquals("maps/RiverRam.map", found.sourceLabel());
        assertArrayEquals(preferred, found.body().toByteArray());
    }

    @Test
    void findsCampaignMapInMapsmdMixAtRetailRoot() throws IOException {
        byte[] missionBody = "[Basic]\nName=Allied01\n".getBytes(StandardCharsets.UTF_8);
        MixFile mix =
                MixFile.of(
                        AssetId.of(AssetKind.MIX, "mapsmd03.mix"),
                        List.of(
                                MixEntry.ofName(
                                        "all01umd.map",
                                        MixNameHash.CRC32,
                                        new AssetBytes(missionBody))),
                        MixWriteOptions.ra2Plain());
        Files.write(
                tempDirectory.resolve("mapsmd03.mix"),
                mix.toAssetBytes(MixWriteOptions.ra2Plain()).toByteArray());

        RetailMapLocator.LocatedMap found = RetailMapLocator.require(tempDirectory, "all01");
        assertEquals("mapsmd03.mix::all01umd.map", found.sourceLabel());
        assertArrayEquals(missionBody, found.body().toByteArray());
    }

    private static void writePackedYro(Path target, String entryName, byte[] body)
            throws IOException {
        MixFile packed =
                MixFile.of(
                        AssetId.of(AssetKind.MIX, target.getFileName().toString()),
                        List.of(
                                MixEntry.ofName(
                                        entryName, MixNameHash.CRC32, new AssetBytes(body))),
                        MixWriteOptions.ra2Plain());
        Files.write(target, packed.toAssetBytes(MixWriteOptions.ra2Plain()).toByteArray());
    }
}
