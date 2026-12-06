package org.openra2.assets.retail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class RetailPathsTest {

    @TempDir Path tempDirectory;

    @Test
    void rejectsDirectoriesWithoutRa2Mix() {
        assertFalse(RetailPaths.looksLikeRetail(tempDirectory));
        IllegalStateException exception =
                assertThrows(IllegalStateException.class, () -> RetailPaths.require(tempDirectory));
        assertTrue(exception.getMessage().contains("ra2.mix"));
        assertEquals("retail.dir", RetailPaths.LOCAL_DIRECTORY_KEY);
        assertEquals("/workspace/yr-retail", RetailPaths.DEFAULT_DIRECTORY.toString());
    }

    @Test
    void resolvesNestedGameDirectoryWhenParentContainsGameRa2Mix() throws IOException {
        Path gameDir = tempDirectory.resolve("Game");
        Files.createDirectories(gameDir);
        Files.write(gameDir.resolve(RetailPaths.PRIMARY_MIX), new byte[] {1, 2, 3});
        assertFalse(RetailPaths.looksLikeRetail(tempDirectory));
        assertTrue(RetailPaths.looksLikeRetail(gameDir));
        assertEquals(gameDir, RetailPaths.require(tempDirectory));
        assertEquals(gameDir, RetailPaths.require(gameDir));
    }

    @Test
    void findsDefaultWorkspaceRetailWhenPresent() {
        assumeTrue(
                RetailPaths.looksLikeRetail(RetailPaths.DEFAULT_DIRECTORY),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版路径校验");
        Path found = RetailPaths.find().orElseThrow();
        assertEquals(RetailPaths.DEFAULT_DIRECTORY.toString(), found.toString());
        assertTrue(RetailPaths.looksLikeRetail(found));
    }
}
