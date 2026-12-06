package org.openra2.client.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.scenario.SyntheticRetailFixture;
import org.openra2.client.ui.RetailSidebarSkin;
import org.openra2.client.ui.SyntheticSidebarSkin;

final class DesktopClientMainTest {

    @Test
    void resolveScenarioSupportsSyntheticAndExplicitRetailFixture(@TempDir Path tempDir)
            throws IOException {
        DesktopLaunchOptions syntheticOpts =
                DesktopLaunchOptions.parse(new String[] {"--synthetic"});
        PlayableScenario synthetic = DesktopClientMain.resolveScenario(syntheticOpts);
        assertEquals("synthetic-placement", synthetic.mapName());
        assertInstanceOf(SyntheticSidebarSkin.class, synthetic.sidebarSkin());

        Path emptyDir = tempDir.resolve("empty");
        java.nio.file.Files.createDirectories(emptyDir);
        DesktopLaunchOptions badRetailOpts =
                DesktopLaunchOptions.parse(new String[] {"--retail-dir", emptyDir.toString()});
        assertThrows(
                IllegalStateException.class,
                () -> DesktopClientMain.resolveScenario(badRetailOpts));
        assertEquals(1, DesktopClientMain.run(new String[] {"--retail-dir", emptyDir.toString()}));

        Path retailRoot = tempDir.resolve("retail");
        SyntheticRetailFixture.writeTo(retailRoot);
        DesktopLaunchOptions validRetailOpts =
                DesktopLaunchOptions.parse(
                        new String[] {"--retail-dir", retailRoot.toString(), "--map", "TestMap"});
        PlayableScenario retail = DesktopClientMain.resolveScenario(validRetailOpts);
        assertEquals("TestMap", retail.mapName());
        assertEquals("TEMPERATE", retail.theaterName());
        assertInstanceOf(RetailSidebarSkin.class, retail.sidebarSkin());
    }
}
