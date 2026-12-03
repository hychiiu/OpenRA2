package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.image.BufferedImage;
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
import org.openra2.assets.aud.AudCodec;
import org.openra2.assets.aud.AudFile;
import org.openra2.assets.csf.CsfEntry;
import org.openra2.assets.csf.CsfFile;
import org.openra2.assets.index.MemoryAssetIndex;
import org.openra2.assets.mix.MixEntry;
import org.openra2.assets.mix.MixFile;
import org.openra2.assets.mix.MixNameHash;
import org.openra2.assets.mix.MixWriteOptions;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.HvaTransform;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.assets.vxl.VxlSection;
import org.openra2.assets.vxl.VxlVoxel;
import org.openra2.client.ui.RetailUiAssets;
import org.openra2.client.ui.SyntheticUiAssets;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.math.Fixed16;
import org.openra2.renderer.scene.SyntheticIsoScenes;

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

    @Test
    void rendersVoxelPreviewAndWritesWav() throws IOException {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        greens[1] = 255;
        reds[2] = 255;
        PalFile colors =
                PalFile.ofRgb(AssetId.of(AssetKind.PAL, "unittem.pal"), reds, greens, blues);
        VxlSection section =
                VxlSection.of(
                        "body",
                        0,
                        3,
                        1,
                        2,
                        Fixed16.ONE,
                        HvaTransform.identity(),
                        new Fixed16[] {Fixed16.ZERO, Fixed16.ZERO, Fixed16.ZERO},
                        new Fixed16[] {Fixed16.fromInt(3), Fixed16.ONE, Fixed16.fromInt(2)},
                        VxlFile.DEFAULT_NORMALS_MODE,
                        List.of(new VxlVoxel(0, 0, 0, 1, 0), new VxlVoxel(2, 0, 0, 2, 0)));
        VxlFile model = VxlFile.of(AssetId.of(AssetKind.VXL, "unit.vxl"), colors, List.of(section));
        HvaFile animation =
                HvaFile.of(
                        AssetId.of(AssetKind.HVA, "unit.hva"),
                        "unit",
                        List.of("body"),
                        new HvaTransform[][] {{HvaTransform.identity()}});
        AudFile audio =
                AudFile.ofPcm(
                        AssetId.of(AssetKind.AUD, "tone.aud"),
                        22050,
                        1,
                        new short[] {0, 1234, -1234, 8000},
                        AudCodec.IMA_ADPCM);
        Path vxlFile = tempDirectory.resolve("unit.vxl");
        Path hvaFile = tempDirectory.resolve("unit.hva");
        Path palFile = tempDirectory.resolve("unittem.pal");
        Path audFile = tempDirectory.resolve("tone.aud");
        Files.write(vxlFile, model.toAssetBytes().toByteArray());
        Files.write(hvaFile, animation.toAssetBytes().toByteArray());
        Files.write(palFile, colors.toAssetBytes().toByteArray());
        Files.write(audFile, audio.toAssetBytes().toByteArray());

        Path preview = tempDirectory.resolve("unit.png");
        InspectApplication app = new InspectApplication();
        StringWriter previewOut = new StringWriter();
        int previewCode =
                app.run(
                        new String[] {
                            "vxl-png",
                            vxlFile.toString(),
                            palFile.toString(),
                            preview.toString(),
                            "--hva",
                            hvaFile.toString(),
                            "--frame",
                            "0"
                        },
                        new PrintWriter(previewOut, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, previewCode);
        assertTrue(previewOut.toString().contains("voxels=2"));
        BufferedImage image = ImageIO.read(preview.toFile());
        boolean sawGreen = false;
        boolean sawRed = false;
        int firstGreenX = -1;
        int firstRedX = -1;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int pixel = image.getRGB(x, y);
                if (pixel == 0xFF00FF00 && !sawGreen) {
                    sawGreen = true;
                    firstGreenX = x;
                }
                if (pixel == 0xFFFF0000 && !sawRed) {
                    sawRed = true;
                    firstRedX = x;
                }
            }
        }
        assertTrue(sawGreen);
        assertTrue(sawRed);
        assertTrue(firstGreenX != firstRedX);

        StandardAssetInspector inspector = new StandardAssetInspector();
        MemoryAssetIndex index = MemoryAssetIndex.of(model.id(), model.toAssetBytes());
        assertTrue(inspector.describe(index, model.id()).contains("sections=1"));

        StringWriter infoOut = new StringWriter();
        int infoCode =
                app.run(
                        new String[] {"aud-info", audFile.toString()},
                        new PrintWriter(infoOut, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, infoCode);
        assertTrue(infoOut.toString().contains("IMA_ADPCM"));

        Path wavFile = tempDirectory.resolve("tone.wav");
        int wavCode =
                app.run(
                        new String[] {"aud-wav", audFile.toString(), wavFile.toString()},
                        new PrintWriter(new StringWriter(), true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, wavCode);
        byte[] wav = Files.readAllBytes(wavFile);
        assertEquals("RIFF", new String(wav, 0, 4, StandardCharsets.US_ASCII));
        assertEquals("WAVE", new String(wav, 8, 4, StandardCharsets.US_ASCII));
        assertTrue(wav.length > 44);

        MemoryAssetIndex audIndex = MemoryAssetIndex.of(audio.id(), audio.toAssetBytes());
        assertTrue(inspector.describe(audIndex, audio.id()).contains("AUD"));
        MemoryAssetIndex hvaIndex = MemoryAssetIndex.of(animation.id(), animation.toAssetBytes());
        assertTrue(inspector.describe(hvaIndex, animation.id()).contains("frames=1"));
    }

    @Test
    void rendersSyntheticIsoSceneToPng() throws IOException {
        Path output = tempDirectory.resolve("scene.png");
        InspectApplication app = new InspectApplication();
        StringWriter out = new StringWriter();
        int code =
                app.run(
                        new String[] {
                            "scene-png",
                            output.toString(),
                            "--backend",
                            "software",
                            "--width",
                            "320",
                            "--height",
                            "240"
                        },
                        new PrintWriter(out, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code);
        assertTrue(out.toString().contains("backend=software"));
        BufferedImage image = ImageIO.read(output.toFile());
        assertEquals(320, image.getWidth());
        assertEquals(240, image.getHeight());
        assertEquals(
                org.openra2.renderer.scene.SyntheticIsoScenes.DEFAULT_BACKGROUND,
                image.getRGB(0, 0));
    }

    @Test
    void rendersSimulationSnapshotToPng() throws IOException {
        Path output = tempDirectory.resolve("sim.png");
        InspectApplication app = new InspectApplication();
        StringWriter out = new StringWriter();
        int code =
                app.run(
                        new String[] {
                            "sim-png",
                            output.toString(),
                            "--ticks",
                            "60",
                            "--width",
                            "320",
                            "--height",
                            "240"
                        },
                        new PrintWriter(out, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code);
        String text = out.toString();
        assertTrue(text.contains("tick=60"));
        assertTrue(text.contains("pos=3,1") || text.contains("pos=3,3"));
        assertTrue(Files.size(output) > 0);
        BufferedImage image = ImageIO.read(output.toFile());
        assertEquals(320, image.getWidth());
        assertEquals(240, image.getHeight());
        assertEquals(
                org.openra2.renderer.scene.SyntheticIsoScenes.DEFAULT_BACKGROUND,
                image.getRGB(0, 0));
        boolean sawTerrain = false;
        boolean sawMarker = false;
        int grass = org.openra2.renderer.scene.SyntheticIsoScenes.LIGHT_GRASS_ARGB;
        int dark = org.openra2.renderer.scene.SyntheticIsoScenes.DARK_GRASS_ARGB;
        int marker = org.openra2.renderer.scene.SyntheticIsoScenes.MARKER_ARGB;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int pixel = image.getRGB(x, y);
                if (pixel == grass || pixel == dark) {
                    sawTerrain = true;
                }
                if (pixel == marker) {
                    sawMarker = true;
                }
            }
        }
        assertTrue(sawTerrain);
        assertTrue(sawMarker);
    }

    @Test
    void rendersSidebarOverSimulationSnapshot() throws IOException {
        Path output = tempDirectory.resolve("sidebar.png");
        InspectApplication app = new InspectApplication();
        StringWriter out = new StringWriter();
        int code =
                app.run(
                        new String[] {
                            "sidebar-png",
                            output.toString(),
                            "--scenario",
                            "produce",
                            "--width",
                            "320",
                            "--height",
                            "240"
                        },
                        new PrintWriter(out, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code);
        assertTrue(out.toString().contains("sidebar=true"));
        assertTrue(Files.size(output) > 0);
        BufferedImage image = ImageIO.read(output.toFile());
        boolean sawPanel = false;
        for (int y = 8; y < image.getHeight() - 8; y++) {
            int pixel = image.getRGB(image.getWidth() - 20, y);
            if (pixel == SyntheticUiAssets.PANEL_ARGB) {
                sawPanel = true;
                break;
            }
        }
        assertTrue(sawPanel);
    }

    @Test
    void saveRoundtripCommandMatchesControlChecksum() throws IOException {
        Path output = tempDirectory.resolve("game.or2s");
        InspectApplication app = new InspectApplication();
        StringWriter out = new StringWriter();
        int code =
                app.run(
                        new String[] {
                            "save-roundtrip",
                            output.toString(),
                            "--scenario",
                            "move",
                            "--ticks",
                            "20",
                            "--continue-ticks",
                            "15"
                        },
                        new PrintWriter(out, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code);
        assertTrue(out.toString().contains("tick=35"));
        assertTrue(Files.size(output) > 8);
    }

    @Test
    void audioCuesCommandListsAttackHints() {
        InspectApplication app = new InspectApplication();
        StringWriter out = new StringWriter();
        int code =
                app.run(
                        new String[] {"audio-cues", "--scenario", "attack", "--ticks", "80"},
                        new PrintWriter(out, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code);
        String text = out.toString();
        assertTrue(text.contains("FIRE"));
        assertTrue(text.contains("DEATH"));
    }

    @Test
    void runsMissionPngAndReportsVictory() throws IOException {
        Path output = tempDirectory.resolve("mission.png");
        InspectApplication app = new InspectApplication();
        StringWriter out = new StringWriter();
        int code =
                app.run(
                        new String[] {
                            "mission-png",
                            output.toString(),
                            "--mission",
                            "first-strike",
                            "--width",
                            "320",
                            "--height",
                            "240"
                        },
                        new PrintWriter(out, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code);
        assertTrue(out.toString().contains("status=VICTORY"));
        assertTrue(Files.size(output) > 0);
    }

    @Test
    void runsLockstepPngAndReportsAgreement() throws IOException {
        Path output = tempDirectory.resolve("lockstep.png");
        InspectApplication app = new InspectApplication();
        StringWriter out = new StringWriter();
        int code =
                app.run(
                        new String[] {
                            "lockstep-png",
                            output.toString(),
                            "--ticks",
                            "30",
                            "--width",
                            "320",
                            "--height",
                            "240"
                        },
                        new PrintWriter(out, true),
                        new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code);
        assertTrue(out.toString().contains("lockstep=ok"));
        assertTrue(Files.size(output) > 0);
    }

    @Test
    void helpMentionsRetailPngAndRetailFlag() {
        StringWriter out = new StringWriter();
        int code =
                new InspectApplication()
                        .run(
                                new String[] {"help"},
                                new PrintWriter(out, true),
                                new PrintWriter(new StringWriter(), true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code);
        assertTrue(out.toString().contains("retail-png"));
        assertTrue(out.toString().contains("--retail"));
    }

    @Test
    void retailPngFailsClearlyWhenRetailDirectoryIsMissing() throws IOException {
        Path output = tempDirectory.resolve("missing-retail.png");
        Path missing = tempDirectory.resolve("no-retail");
        Files.createDirectories(missing);
        StringWriter error = new StringWriter();
        int code =
                new InspectApplication()
                        .run(
                                new String[] {
                                    "retail-png",
                                    output.toString(),
                                    "--retail-dir",
                                    missing.toString()
                                },
                                new PrintWriter(new StringWriter(), true),
                                new PrintWriter(error, true));
        assertEquals(InspectApplication.EXIT_FAILURE, code);
        assertTrue(error.toString().contains("ra2.mix") || error.toString().contains("原版"));
        assertTrue(Files.notExists(output));
    }

    @Test
    void retailPngFailsClearlyWhenNamedOfficialMapIsMissing() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过缺失地图名校验");
        Path output = tempDirectory.resolve("missing-map.png");
        StringWriter error = new StringWriter();
        int code =
                new InspectApplication()
                        .run(
                                new String[] {
                                    "retail-png",
                                    output.toString(),
                                    "--retail-dir",
                                    RetailPaths.require().toString(),
                                    "--map",
                                    "NoSuchOfficialMap"
                                },
                                new PrintWriter(new StringWriter(), true),
                                new PrintWriter(error, true));
        assertEquals(InspectApplication.EXIT_FAILURE, code, error.toString());
        assertTrue(error.toString().contains("NoSuchOfficialMap"), error.toString());
        assertTrue(
                error.toString().contains("找不到") || error.toString().contains("未在零售目录"),
                error.toString());
        assertTrue(Files.notExists(output));
    }

    @Test
    void retailPngRendersOriginalArtWhenRetailDirectoryIsPresent() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版资源目录（例如 GitHub CI 无 /workspace/yr-retail），跳过原版 retail-png 校验");
        Path output = tempDirectory.resolve("openra2-retail-place.png");
        StringWriter out = new StringWriter();
        StringWriter error = new StringWriter();
        int code =
                new InspectApplication()
                        .run(
                                new String[] {
                                    "retail-png",
                                    output.toString(),
                                    "--retail-dir",
                                    RetailPaths.require().toString()
                                },
                                new PrintWriter(out, true),
                                new PrintWriter(error, true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code, error.toString());
        assertTrue(out.toString().contains("retail=true"));
        assertTrue(out.toString().contains("cache.mix::unittem.pal"));
        assertTrue(out.toString().contains("isotemp.mix::clear01.tem"));
        assertTrue(
                out.toString().contains("retail-map=IsleLand")
                        || out.toString().contains("retail-map=Unrepent")
                        || out.toString().contains("retail-map=RiverRam")
                        || out.toString().contains("retail-map=EB2"),
                out.toString());
        assertTrue(out.toString().contains("theater=TEMPERATE"), out.toString());
        assertTrue(
                out.toString().contains("green01.tem") || out.toString().contains("water01.tem"),
                out.toString());
        assertTrue(out.toString().contains("conquer.mix::gi.shp"));
        assertTrue(out.toString().contains("generic.mix::ggpowr.shp"));
        assertTrue(out.toString().contains("generic.mix::ggpile.shp"));
        assertTrue(out.toString().contains("retail-rules="));
        assertTrue(out.toString().contains("rules.ini"));
        assertTrue(out.toString().contains("art.ini"));
        assertTrue(out.toString().contains("rulesmd.ini"));
        assertTrue(out.toString().contains("GAPOWR"));
        assertTrue(out.toString().contains("GAPILE"));
        assertTrue(out.toString().contains("ggpowr.shp"));
        assertFalse(out.toString().contains("gapowr.shp"));
        assertTrue(Files.size(output) > 0);
        assertTrue(out.toString().contains("retail-ui=RetailSidebarSkin"));
        assertTrue(out.toString().contains("sidec01.mix::side1.shp"));
        assertTrue(out.toString().contains("language.mix/cameo.mix::powricon.shp"));
        assertFalse(out.toString().contains("SyntheticSidebarSkin"));
        BufferedImage image = ImageIO.read(output.toFile());
        assertTrue(image.getWidth() > SimPngCommand.DEFAULT_RETAIL_WIDTH, out.toString());
        assertTrue(image.getHeight() > SimPngCommand.DEFAULT_RETAIL_HEIGHT, out.toString());
        assertTrue(out.toString().contains("size=89x88"), out.toString());
        assertTrue(out.toString().contains("terrain-objects="), out.toString());
        assertFalse(out.toString().contains("terrain-objects=0"), out.toString());
        assertTrue(out.toString().contains("overlays="), out.toString());
        assertTrue(out.toString().contains("shadows="), out.toString());
        assertFalse(out.toString().contains("shadows=0"), out.toString());
        assertTrue(
                out.toString().contains("tree21.tem") || out.toString().contains("tree22.tem"),
                out.toString());
        assertFalse(isUniformArgb(image, SyntheticIsoScenes.DEFAULT_BACKGROUND));
        assertFalse(isOnlySyntheticDemoColors(image));
        int sidebarLeft = image.getWidth() - RetailUiAssets.SIDEBAR_WIDTH;
        assertFalse(isMostlySyntheticSidebar(image, sidebarLeft));
        assertTrue(uniqueColors(image, sidebarLeft) > 16);
    }

    @Test
    void retailPngRendersASecondOfficialMapAtADifferentSize() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版游戏目录（例如 GitHub CI 无 /workspace/yr-retail），跳过第二张官方图校验");
        Path output = tempDirectory.resolve("openra2-retail-riverram.png");
        StringWriter out = new StringWriter();
        StringWriter error = new StringWriter();
        int code =
                new InspectApplication()
                        .run(
                                new String[] {
                                    "retail-png",
                                    output.toString(),
                                    "--retail-dir",
                                    RetailPaths.require().toString(),
                                    "--map",
                                    "RiverRam",
                                    "--scenario",
                                    "path"
                                },
                                new PrintWriter(out, true),
                                new PrintWriter(error, true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code, error.toString());
        assertTrue(out.toString().contains("retail-map=RiverRam"), out.toString());
        assertTrue(out.toString().contains("size=52x61"), out.toString());
        assertTrue(out.toString().contains("terrain-objects="), out.toString());
        assertFalse(out.toString().contains("terrain-objects=0"), out.toString());
        BufferedImage image = ImageIO.read(output.toFile());
        assertTrue(image.getWidth() > SimPngCommand.DEFAULT_RETAIL_WIDTH, out.toString());
        assertTrue(image.getHeight() > 1000, out.toString());
        assertFalse(isUniformArgb(image, SyntheticIsoScenes.DEFAULT_BACKGROUND));
        int sidebarLeft = image.getWidth() - RetailUiAssets.SIDEBAR_WIDTH;
        assertFalse(isMostlySyntheticSidebar(image, sidebarLeft));
    }

    @Test
    void retailPngCentersASmallerMapWhenTheViewportIsLarger() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版游戏目录（例如 GitHub CI 无 /workspace/yr-retail），跳过大视口边界校验");
        Path output = tempDirectory.resolve("openra2-retail-riverram-wide.png");
        StringWriter out = new StringWriter();
        StringWriter error = new StringWriter();
        int width = 5000;
        int height = 3000;
        int code =
                new InspectApplication()
                        .run(
                                new String[] {
                                    "retail-png",
                                    output.toString(),
                                    "--retail-dir",
                                    RetailPaths.require().toString(),
                                    "--map",
                                    "RiverRam",
                                    "--scenario",
                                    "path",
                                    "--width",
                                    Integer.toString(width),
                                    "--height",
                                    Integer.toString(height)
                                },
                                new PrintWriter(out, true),
                                new PrintWriter(error, true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code, error.toString());
        BufferedImage image = ImageIO.read(output.toFile());
        assertEquals(width, image.getWidth());
        assertEquals(height, image.getHeight());
        int background = SyntheticIsoScenes.DEFAULT_BACKGROUND;
        int inset = 8;
        int sidebarLeft = image.getWidth() - RetailUiAssets.SIDEBAR_WIDTH;
        assertEquals(background, image.getRGB(inset, inset));
        assertEquals(background, image.getRGB(sidebarLeft - 1 - inset, inset));
        assertEquals(background, image.getRGB(inset, height - 1 - inset));
        assertEquals(background, image.getRGB(sidebarLeft - 1 - inset, height - 1 - inset));
        assertFalse(isUniformArgb(image, background));
        assertFalse(isMostlySyntheticSidebar(image, sidebarLeft));
    }

    @Test
    void retailPngRendersAFixedScaleGameWindowFocusedOnTheAction() throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版游戏目录（例如 GitHub CI 无 /workspace/yr-retail），跳过固定比例游戏窗口校验");
        Path output = tempDirectory.resolve("openra2-retail-window.png");
        StringWriter out = new StringWriter();
        StringWriter error = new StringWriter();
        int width = SimPngCommand.DEFAULT_GAME_WINDOW_WIDTH;
        int height = SimPngCommand.DEFAULT_GAME_WINDOW_HEIGHT;
        int code =
                new InspectApplication()
                        .run(
                                new String[] {
                                    "retail-png",
                                    output.toString(),
                                    "--retail-dir",
                                    RetailPaths.require().toString(),
                                    "--width",
                                    Integer.toString(width),
                                    "--height",
                                    Integer.toString(height)
                                },
                                new PrintWriter(out, true),
                                new PrintWriter(error, true));
        assertEquals(InspectApplication.EXIT_SUCCESS, code, error.toString());
        assertTrue(out.toString().contains("zoom=1.0"), out.toString());
        assertTrue(out.toString().contains("view=window"), out.toString());
        assertTrue(out.toString().contains("retail-map=IsleLand"), out.toString());
        assertFalse(out.toString().contains("size=5510x"), out.toString());
        BufferedImage image = ImageIO.read(output.toFile());
        assertEquals(width, image.getWidth());
        assertEquals(height, image.getHeight());
        int sidebarLeft = image.getWidth() - RetailUiAssets.SIDEBAR_WIDTH;
        assertFalse(isMostlySyntheticSidebar(image, sidebarLeft));
        assertTrue(uniqueColors(image, sidebarLeft) > 16);
        assertFalse(isUniformArgb(image, SyntheticIsoScenes.DEFAULT_BACKGROUND));
        // 镜头应对准放置位置，世界区中心不应是铺满的背景色。
        int centerX = sidebarLeft / 2;
        int centerY = height / 2;
        assertNotEquals(SyntheticIsoScenes.DEFAULT_BACKGROUND, image.getRGB(centerX, centerY));
        assertTrue(out.toString().contains("focus="), out.toString());
    }

    private static boolean isUniformArgb(BufferedImage image, int argb) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != argb) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isOnlySyntheticDemoColors(BufferedImage image) {
        int background = SyntheticIsoScenes.DEFAULT_BACKGROUND;
        int light = SyntheticIsoScenes.LIGHT_GRASS_ARGB;
        int dark = SyntheticIsoScenes.DARK_GRASS_ARGB;
        int marker = SyntheticIsoScenes.MARKER_ARGB;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int pixel = image.getRGB(x, y);
                if (pixel != background && pixel != light && pixel != dark && pixel != marker) {
                    return false;
                }
            }
        }
        return true;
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

    private static boolean isMostlySyntheticSidebar(BufferedImage image, int left) {
        int total = 0;
        int synthetic = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = left; x < image.getWidth(); x++) {
                int pixel = image.getRGB(x, y);
                if ((pixel >>> 24) == 0) {
                    continue;
                }
                total++;
                int rgb = pixel | 0xFF000000;
                if (rgb == SyntheticUiAssets.PANEL_ARGB || rgb == 0xFF141624 || rgb == 0xFFF4D03F) {
                    synthetic++;
                }
            }
        }
        return total > 0 && synthetic * 5 >= total * 4;
    }

    private static int uniqueColors(BufferedImage image, int left) {
        java.util.HashSet<Integer> colors = new java.util.HashSet<>();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = left; x < image.getWidth(); x++) {
                colors.add(image.getRGB(x, y));
            }
        }
        return colors.size();
    }
}
