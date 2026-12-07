package org.openra2.client.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

final class DesktopLaunchOptionsTest {

    @Test
    void parsesDefaultsAndCustomOptions() {
        DesktopLaunchOptions defaults = DesktopLaunchOptions.parse(new String[0]);
        assertEquals(DesktopLaunchOptions.DEFAULT_WIDTH, defaults.width());
        assertEquals(DesktopLaunchOptions.DEFAULT_HEIGHT, defaults.height());
        assertEquals(DesktopLaunchOptions.DEFAULT_ZOOM, defaults.zoom());
        assertNull(defaults.mapName());
        assertNull(defaults.retailDirectory());
        assertFalse(defaults.forceSynthetic());
        assertTrue(defaults.edgeScrollEnabled());
        assertEquals(ControlScheme.CLASSIC, defaults.controlScheme());
        assertEquals(1, defaults.pixelScale());
        assertFalse(defaults.helpRequested());

        DesktopLaunchOptions custom =
                DesktopLaunchOptions.parse(
                        new String[] {
                            "--width",
                            "1600",
                            "--height",
                            "900",
                            "--zoom",
                            "1.5",
                            "--map",
                            "RiverRam",
                            "--retail-dir",
                            "/tmp/yr",
                            "--no-edge-scroll",
                            "--control-scheme",
                            "modern",
                            "--pixel-scale",
                            "2",
                            "--synthetic"
                        });
        assertEquals(1600, custom.width());
        assertEquals(900, custom.height());
        assertEquals(1.5f, custom.zoom(), 0.0001f);
        assertEquals("RiverRam", custom.mapName());
        assertEquals(Path.of("/tmp/yr"), custom.retailDirectory());
        assertFalse(custom.edgeScrollEnabled());
        assertEquals(ControlScheme.MODERN, custom.controlScheme());
        assertEquals(2, custom.pixelScale());
        assertTrue(custom.forceSynthetic());
    }

    @Test
    void rejectsInvalidFlagsAndHandlesHelpExitCode() {
        assertThrows(
                IllegalArgumentException.class,
                () -> DesktopLaunchOptions.parse(new String[] {"--pixel-scale", "0"}));
        assertThrows(
                IllegalArgumentException.class,
                () -> DesktopLaunchOptions.parse(new String[] {"--pixel-scale", "9"}));
        assertThrows(
                IllegalArgumentException.class,
                () -> DesktopLaunchOptions.parse(new String[] {"--width", "0"}));
        assertThrows(
                IllegalArgumentException.class,
                () -> DesktopLaunchOptions.parse(new String[] {"--zoom", "-1"}));
        assertThrows(
                IllegalArgumentException.class,
                () -> DesktopLaunchOptions.parse(new String[] {"--map"}));
        assertThrows(
                IllegalArgumentException.class,
                () -> DesktopLaunchOptions.parse(new String[] {"--control-scheme", "invalid"}));
        assertThrows(
                IllegalArgumentException.class,
                () -> DesktopLaunchOptions.parse(new String[] {"--unknown"}));
        assertEquals(0, DesktopClientMain.run(new String[] {"--help"}));
        assertEquals(2, DesktopClientMain.run(new String[] {"--unknown"}));
    }
}
