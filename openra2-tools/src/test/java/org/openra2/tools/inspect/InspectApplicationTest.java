package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openra2.assets.csf.CsfEntry;
import org.openra2.assets.csf.CsfFile;
import org.openra2.assets.index.MemoryAssetIndex;
import org.openra2.assets.mix.MixEntry;
import org.openra2.assets.mix.MixFile;
import org.openra2.assets.mix.MixNameHash;
import org.openra2.assets.mix.MixWriteOptions;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class InspectApplicationTest {

    @TempDir Path tempDirectory;

    @Test
    void listsExtractsAndRendersSyntheticAssets() throws IOException {
        PalFile palette = solidPalette(0, 255, 0);
        byte[] frame = new byte[4 * 4];
        frame[0] = 1;
        frame[5] = 1;
        ShpFile sprite =
                ShpFile.ofFrames(AssetId.of(AssetKind.SHP, "dot.shp"), 4, 4, List.of(frame));
        byte[] tilePixels = new byte[48 * 24];
        tilePixels[12 * 48 + 24] = 1;
        TmpTile tile =
                new TmpTile(
                        AssetId.of(AssetKind.TMP, "cell.tmp#0,0"),
                        0,
                        0,
                        48,
                        24,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        tilePixels,
                        null,
                        null);
        TmpFile tileset =
                TmpFile.ofTiles(AssetId.of(AssetKind.TMP, "cell.tmp"), 1, 1, 48, 24, List.of(tile));
        CsfFile strings =
                CsfFile.of(
                        AssetId.of(AssetKind.CSF, "demo.csf"),
                        3,
                        0,
                        List.of(CsfEntry.of("GUI:OK", "确认")));
        MixFile mix =
                MixFile.of(
                        AssetId.of(AssetKind.MIX, "demo.mix"),
                        List.of(
                                MixEntry.ofName(
                                        "dot.shp", MixNameHash.CRC32, sprite.toAssetBytes()),
                                MixEntry.ofName(
                                        "unittem.pal", MixNameHash.CRC32, palette.toAssetBytes()),
                                MixEntry.ofName(
                                        "cell.tmp", MixNameHash.CRC32, tileset.toAssetBytes()),
                                MixEntry.ofName(
                                        "demo.csf", MixNameHash.CRC32, strings.toAssetBytes())),
                        MixWriteOptions.ra2Plain());
        Path mixFile = tempDirectory.resolve("demo.mix");
        Path namesFile = tempDirectory.resolve("names.txt");
        Files.write(mixFile, mix.toAssetBytes(MixWriteOptions.ra2Plain()).toByteArray());
        Files.writeString(
                namesFile, "dot.shp\nunittem.pal\ncell.tmp\ndemo.csf\n", StandardCharsets.UTF_8);

        InspectApplication app = new InspectApplication();
        StringWriter listOut = new StringWriter();
        int listCode =
                app.run(
                        new String[] {"list", mixFile.toString(), "--names", namesFile.toString()},
                        new PrintWriter(listOut, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, listCode);
        assertTrue(listOut.toString().contains("dot.shp"));
        assertTrue(listOut.toString().contains("encrypted=false"));

        Path extracted = tempDirectory.resolve("dot.shp");
        StringWriter extractOut = new StringWriter();
        int extractCode =
                app.run(
                        new String[] {
                            "extract",
                            mixFile.toString(),
                            "dot.shp",
                            extracted.toString(),
                            "--names",
                            namesFile.toString()
                        },
                        new PrintWriter(extractOut, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, extractCode);
        assertEquals(sprite.toAssetBytes().size(), Files.size(extracted));

        Path shpDir = tempDirectory.resolve("shp");
        StringWriter shpOut = new StringWriter();
        int shpCode =
                app.run(
                        new String[] {
                            "shp-png",
                            mixFile + InspectApplication.MIX_ENTRY_SEPARATOR + "dot.shp",
                            mixFile + InspectApplication.MIX_ENTRY_SEPARATOR + "unittem.pal",
                            shpDir.toString(),
                            "--names",
                            namesFile.toString()
                        },
                        new PrintWriter(shpOut, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, shpCode);
        Path framePng = shpDir.resolve("dot_000.png");
        assertTrue(Files.exists(framePng));
        assertEquals(0xFF00FF00, ImageIO.read(framePng.toFile()).getRGB(0, 0));
        assertEquals(0, ImageIO.read(framePng.toFile()).getRGB(1, 0));

        Path tmpDir = tempDirectory.resolve("tmp");
        int tmpCode =
                app.run(
                        new String[] {
                            "tmp-png",
                            mixFile + InspectApplication.MIX_ENTRY_SEPARATOR + "cell.tmp",
                            mixFile + InspectApplication.MIX_ENTRY_SEPARATOR + "unittem.pal",
                            tmpDir.toString(),
                            "--names",
                            namesFile.toString()
                        },
                        new PrintWriter(new StringWriter(), true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, tmpCode);
        assertTrue(Files.exists(tmpDir.resolve("cell_0_0.png")));

        Path palPng = tempDirectory.resolve("palette.png");
        int palCode =
                app.run(
                        new String[] {
                            "pal-png",
                            mixFile + InspectApplication.MIX_ENTRY_SEPARATOR + "unittem.pal",
                            palPng.toString(),
                            "--names",
                            namesFile.toString()
                        },
                        new PrintWriter(new StringWriter(), true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, palCode);
        assertEquals(IndexedPngWriter.SWATCH_SIZE * 16, ImageIO.read(palPng.toFile()).getWidth());

        StringWriter csfOut = new StringWriter();
        int csfCode =
                app.run(
                        new String[] {
                            "csf-list",
                            mixFile + InspectApplication.MIX_ENTRY_SEPARATOR + "demo.csf",
                            "--names",
                            namesFile.toString()
                        },
                        new PrintWriter(csfOut, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, csfCode);
        assertTrue(csfOut.toString().contains("GUI:OK"));
        assertTrue(csfOut.toString().contains("确认"));
    }

    @Test
    void describesIndexedAssetsAndRejectsUnknownCommands() {
        PalFile palette = solidPalette(1, 2, 3);
        MemoryAssetIndex index = MemoryAssetIndex.of(palette.id(), palette.toAssetBytes());
        StandardAssetInspector inspector = new StandardAssetInspector();
        assertEquals(List.of(palette.id()), inspector.list(index));
        assertTrue(inspector.describe(index, palette.id()).contains("PAL"));
        StringWriter error = new StringWriter();
        int code =
                new InspectApplication()
                        .run(
                                new String[] {"unknown"},
                                new PrintWriter(new StringWriter(), true),
                                new PrintWriter(error, true));
        assertEquals(InspectApplication.EXIT_USAGE, code);
        assertTrue(error.toString().contains("未知命令"));
    }

    private static PalFile solidPalette(int red, int green, int blue) {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = red;
        greens[1] = green;
        blues[1] = blue;
        return PalFile.ofRgb(AssetId.of(AssetKind.PAL, "unittem.pal"), reds, greens, blues);
    }
}
