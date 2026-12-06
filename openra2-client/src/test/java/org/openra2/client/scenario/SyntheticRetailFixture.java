package org.openra2.client.scenario;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.openra2.assets.fnt.FntFile;
import org.openra2.assets.fnt.FntGlyph;
import org.openra2.assets.mix.MixEntry;
import org.openra2.assets.mix.MixFile;
import org.openra2.assets.mix.MixNameHash;
import org.openra2.assets.mix.MixWriteOptions;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.IsoDiamondLayout;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/** 在测试临时目录生成自包含、无版权限制的合成零售 MIX 与官方结构测试地图夹具。 */
public final class SyntheticRetailFixture {

    private SyntheticRetailFixture() {}

    /**
     * 在 {@code root} 下写出包含 {@code ra2.mix} 与 {@code maps/TestMap.map} 的最小合成零售夹具。
     *
     * @param root 目标临时根目录
     * @throws IOException 若写出失败
     */
    public static void writeTo(Path root) throws IOException {
        Files.createDirectories(root.resolve("maps"));
        AssetBytes palBytes = solidPaletteBytes();

        String rulesIni =
                "[General]\n"
                        + "[AudioVisual]\n"
                        + "ConditionYellow=50%\n"
                        + "ConditionRed=25%\n"
                        + "[Colors]\n"
                        + "LightGrey=0,0,220\n"
                        + "Blue=150,255,255\n"
                        + "[Americans]\n"
                        + "Color=Blue\n"
                        + "[ArmorTypes]\n"
                        + "none=100%\n"
                        + "[InfantryTypes]\n"
                        + "0=E1\n"
                        + "[BuildingTypes]\n"
                        + "0=GAPOWR\n"
                        + "1=GAPILE\n"
                        + "[E1]\n"
                        + "Strength=125\n"
                        + "Cost=200\n"
                        + "Speed=4\n"
                        + "TechLevel=1\n"
                        + "[GAPOWR]\n"
                        + "Strength=750\n"
                        + "Cost=800\n"
                        + "Power=200\n"
                        + "TechLevel=1\n"
                        + "[GAPILE]\n"
                        + "Strength=500\n"
                        + "Cost=500\n"
                        + "Power=-10\n"
                        + "TechLevel=1\n";
        String artIni =
                "[E1]\n"
                        + "Image=GI\n"
                        + "Cameo=GIICON\n"
                        + "[GAPOWR]\n"
                        + "Foundation=2x2\n"
                        + "Cameo=POWRICON\n"
                        + "[GAPILE]\n"
                        + "Foundation=2x3\n"
                        + "Cameo=BRRKICON\n";
        String temperatIni =
                "[General]\n"
                        + "ClearTile=0\n"
                        + "WaterSet=2\n"
                        + "[TileSet0000]\n"
                        + "FileName=clear\n"
                        + "TilesInSet=1\n"
                        + "[TileSet0001]\n"
                        + "FileName=green\n"
                        + "TilesInSet=1\n"
                        + "[TileSet0002]\n"
                        + "FileName=water\n"
                        + "TilesInSet=1\n";

        AssetBytes localMix =
                mixOf(
                        "local.mix",
                        List.of(
                                entry("rules.ini", latin1(rulesIni)),
                                entry("art.ini", latin1(artIni)),
                                entry("temperat.ini", latin1(temperatIni))));
        AssetBytes cacheMix =
                mixOf(
                        "cache.mix",
                        List.of(
                                entry("isotem.pal", palBytes),
                                entry("temperat.pal", palBytes),
                                entry("unittem.pal", palBytes),
                                entry("anim.pal", palBytes),
                                entry("cameo.pal", palBytes),
                                entry("grad6fnt.fnt", digitsFontBytes())));
        AssetBytes clearTmp = diamondTmpBytes("clear01.tem", (byte) 1);
        AssetBytes greenTmp = diamondTmpBytes("green01.tem", (byte) 2);
        AssetBytes ruffTmp = diamondTmpBytes("ruff01.tem", (byte) 3);
        AssetBytes paveTmp = diamondTmpBytes("pave01.tem", (byte) 4);
        AssetBytes waterTmp = diamondTmpBytes("water01.tem", (byte) 5);
        AssetBytes isotempMix =
                mixOf(
                        "isotemp.mix",
                        List.of(
                                entry("clear01.tem", clearTmp),
                                entry("green01.tem", greenTmp),
                                entry("ruff01.tem", ruffTmp),
                                entry("pave01.tem", paveTmp),
                                entry("water01.tem", waterTmp)));
        AssetBytes conquerMix =
                mixOf("conquer.mix", List.of(entry("gi.shp", solidShpBytes("gi.shp", 16, 16))));
        AssetBytes genericMix =
                mixOf(
                        "generic.mix",
                        List.of(
                                entry("ggpowr.shp", solidShpBytes("ggpowr.shp", 32, 32)),
                                entry("ggpile.shp", solidShpBytes("ggpile.shp", 32, 32))));
        AssetBytes sidec01Mix =
                mixOf(
                        "sidec01.mix",
                        List.of(
                                entry("sidebar.pal", palBytes),
                                entry("side1.shp", solidShpBytes("side1.shp", 168, 69)),
                                entry("side2.shp", solidShpBytes("side2.shp", 168, 50)),
                                entry("side2b.shp", solidShpBytes("side2b.shp", 168, 50)),
                                entry("side3.shp", solidShpBytes("side3.shp", 168, 33)),
                                entry("top.shp", solidShpBytes("top.shp", 168, 32)),
                                entry("radar.shp", solidShpBytes("radar.shp", 168, 110)),
                                entry("credits.shp", solidShpBytes("credits.shp", 168, 16)),
                                entry("power.shp", solidShpBytes("power.shp", 168, 16)),
                                entry("powerp.shp", solidShpBytes("powerp.shp", 8, 3)),
                                entry("powricon.shp", solidShpBytes("powricon.shp", 60, 48)),
                                entry("brrkicon.shp", solidShpBytes("brrkicon.shp", 60, 48)),
                                entry("giicon.shp", solidShpBytes("giicon.shp", 60, 48))));
        AssetBytes ra2Mix =
                mixOf(
                        "ra2.mix",
                        List.of(
                                entry("local.mix", localMix),
                                entry("cache.mix", cacheMix),
                                entry("isotemp.mix", isotempMix),
                                entry("conquer.mix", conquerMix),
                                entry("generic.mix", genericMix),
                                entry("sidec01.mix", sidec01Mix)));
        Files.write(root.resolve("ra2.mix"), ra2Mix.toByteArray());

        String mapText =
                "[Basic]\n"
                        + "Name=Synthetic Official Map\n"
                        + "[Map]\n"
                        + "Size=0,0,16,16\n"
                        + "LocalSize=0,0,16,16\n"
                        + "Theater=TEMPERATE\n"
                        + "[Lighting]\n"
                        + "Ambient=1.0\n"
                        + "[Waypoints]\n"
                        + "0=8010\n"
                        + "[IsoMapPack5]\n"
                        + "1="
                        + encodeFlatIsoMapPack5(16, 16)
                        + "\n";
        Files.writeString(root.resolve("maps/TestMap.map"), mapText, StandardCharsets.ISO_8859_1);
    }

    private static MixEntry entry(String name, AssetBytes bytes) {
        return MixEntry.ofName(name, MixNameHash.CRC32, bytes);
    }

    private static AssetBytes mixOf(String name, List<MixEntry> entries) {
        MixWriteOptions options = MixWriteOptions.ra2Plain();
        return MixFile.of(AssetId.of(AssetKind.MIX, name), entries, options).toAssetBytes(options);
    }

    private static AssetBytes latin1(String text) {
        return new AssetBytes(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    private static AssetBytes solidPaletteBytes() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        for (int i = 1; i < 256; i++) {
            reds[i] = 40 + ((i * 37) % 200);
            greens[i] = 50 + ((i * 53) % 200);
            blues[i] = 60 + ((i * 71) % 190);
        }
        return PalFile.ofRgb(AssetId.of(AssetKind.PAL, "test.pal"), reds, greens, blues)
                .toAssetBytes();
    }

    private static AssetBytes solidShpBytes(String name, int width, int height) {
        byte[] pixels = new byte[width * height];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = (byte) ((i % 7) + 1);
        }
        return ShpFile.ofFrames(AssetId.of(AssetKind.SHP, name), width, height, List.of(pixels))
                .toAssetBytes();
    }

    private static AssetBytes diamondTmpBytes(String name, byte fill) {
        byte[] pixels = new byte[60 * 30];
        int halfW = 30;
        int halfH = 15;
        for (int y = 0; y < 30; y++) {
            int dy = Math.abs(y - (halfH - 1));
            int dxSpan = halfW - 1 - dy * 2;
            for (int x = Math.max(0, halfW - 1 - dxSpan); x <= Math.min(59, halfW + dxSpan); x++) {
                pixels[y * 60 + x] = fill;
            }
        }
        TmpTile tile =
                new TmpTile(
                        AssetId.of(AssetKind.TMP, name + "#0,0"),
                        0,
                        0,
                        60,
                        30,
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
                        pixels,
                        null,
                        new byte[IsoDiamondLayout.packedLength(60, 30)]);
        return TmpFile.ofTiles(AssetId.of(AssetKind.TMP, name), 1, 1, 60, 30, List.of(tile))
                .toAssetBytes();
    }

    private static AssetBytes digitsFontBytes() {
        List<FntGlyph> glyphs = new ArrayList<>();
        byte[] pixels = new byte[4 * 6];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = 1;
        }
        for (int code = '0'; code <= '9'; code++) {
            glyphs.add(new FntGlyph(code, 4, 6, 0, pixels.clone()));
        }
        return FntFile.of(AssetId.of(AssetKind.FNT, "grad6fnt.fnt"), 6, 8, glyphs).toAssetBytes();
    }

    private static String encodeFlatIsoMapPack5(int width, int height) {
        ByteArrayOutputStream packedStream = new ByteArrayOutputStream();
        ByteArrayOutputStream chunkRaw = new ByteArrayOutputStream();
        int batchCount = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int isoX = x + y + 1;
                int isoY = y - x + width;
                chunkRaw.write(isoX & 0xFF);
                chunkRaw.write((isoX >>> 8) & 0xFF);
                chunkRaw.write(isoY & 0xFF);
                chunkRaw.write((isoY >>> 8) & 0xFF);
                int tile = ((x + y) & 1) == 0 ? 0 : 1;
                chunkRaw.write(tile & 0xFF);
                chunkRaw.write(0);
                chunkRaw.write(0);
                chunkRaw.write(0);
                chunkRaw.write(0);
                chunkRaw.write(0);
                chunkRaw.write(0);
                batchCount++;
                if (batchCount == 20) {
                    writeLzoChunk(packedStream, chunkRaw.toByteArray());
                    chunkRaw.reset();
                    batchCount = 0;
                }
            }
        }
        if (batchCount > 0) {
            writeLzoChunk(packedStream, chunkRaw.toByteArray());
        }
        return Base64.getEncoder().encodeToString(packedStream.toByteArray());
    }

    private static void writeLzoChunk(ByteArrayOutputStream packedStream, byte[] raw) {
        ByteArrayOutputStream lzo = new ByteArrayOutputStream();
        lzo.write(17 + raw.length);
        lzo.write(raw, 0, raw.length);
        lzo.write(0x11);
        lzo.write(0);
        lzo.write(0);
        byte[] comp = lzo.toByteArray();
        packedStream.write(comp.length & 0xFF);
        packedStream.write((comp.length >>> 8) & 0xFF);
        packedStream.write(raw.length & 0xFF);
        packedStream.write((raw.length >>> 8) & 0xFF);
        packedStream.write(comp, 0, comp.length);
    }
}
