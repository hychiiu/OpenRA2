package org.openra2.client.scenario;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.openra2.assets.aud.AudCodec;
import org.openra2.assets.aud.AudFile;
import org.openra2.assets.aud.AudioBagArchive;
import org.openra2.assets.aud.WavFile;
import org.openra2.assets.fnt.FntFile;
import org.openra2.assets.fnt.FntGlyph;
import org.openra2.assets.io.LittleEndianOutput;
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
                        + "PlaceBuilding=PlaceBldg\n"
                        + "BuildingSlam=PlaceBldg\n"
                        + "SellSound=SellUnit\n"
                        + "RepairSound=RepairTick\n"
                        + "ClickSound=UiClick\n"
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
                        + "[M60]\n"
                        + "Damage=15\n"
                        + "Range=5\n"
                        + "ROF=20\n"
                        + "Speed=100\n"
                        + "Report=GIWeapon\n"
                        + "[E1]\n"
                        + "Strength=125\n"
                        + "Cost=200\n"
                        + "Speed=4\n"
                        + "TechLevel=1\n"
                        + "Primary=M60\n"
                        + "VoiceSelect=GISelect\n"
                        + "VoiceMove=GIMove\n"
                        + "VoiceAttack=GIAttack\n"
                        + "DieSound=GIDie\n"
                        + "CreateSound=GICreate\n"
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
        String soundIni =
                "[SoundList]\n"
                        + "0=GIWeapon\n"
                        + "1=GISelect\n"
                        + "2=GIMove\n"
                        + "3=GIAttack\n"
                        + "4=GIDie\n"
                        + "5=GICreate\n"
                        + "6=PlaceBldg\n"
                        + "7=SellUnit\n"
                        + "8=RepairTick\n"
                        + "9=UiClick\n"
                        + "[GIWeapon]\n"
                        + "Sounds=gishot\n"
                        + "Volume=80\n"
                        + "Priority=20\n"
                        + "Limit=2\n"
                        + "[GISelect]\n"
                        + "Sounds=giselecta, giselectb\n"
                        + "Control=random\n"
                        + "Type=global\n"
                        + "Priority=60\n"
                        + "[GIMove]\n"
                        + "Sounds=gimove\n"
                        + "Type=global\n"
                        + "Priority=60\n"
                        + "[GIAttack]\n"
                        + "Sounds=giattack\n"
                        + "Type=global\n"
                        + "Priority=60\n"
                        + "[GIDie]\n"
                        + "Sounds=gidie\n"
                        + "Priority=30\n"
                        + "[GICreate]\n"
                        + "Sounds=gicreate\n"
                        + "Priority=40\n"
                        + "[PlaceBldg]\n"
                        + "Sounds=placebldg\n"
                        + "Type=screen\n"
                        + "Priority=75\n"
                        + "[SellUnit]\n"
                        + "Sounds=sellunit\n"
                        + "Type=screen\n"
                        + "Priority=75\n"
                        + "[RepairTick]\n"
                        + "Sounds=repairtick\n"
                        + "Type=screen\n"
                        + "Priority=70\n"
                        + "[UiClick]\n"
                        + "Sounds=uiclick\n"
                        + "Type=screen\n"
                        + "Priority=80\n";
        String evaIni =
                "[DialogList]\n"
                        + "0=EVA_UnitReady\n"
                        + "1=EVA_Building\n"
                        + "2=EVA_ConstructionComplete\n"
                        + "3=EVA_LowPower\n"
                        + "4=EVA_MissionAccomplished\n"
                        + "5=EVA_YouHaveLost\n"
                        + "[EVA_UnitReady]\n"
                        + "Allied=ceva001\n"
                        + "Russian=seva001\n"
                        + "Priority=60\n"
                        + "[EVA_Building]\n"
                        + "Allied=ceva002\n"
                        + "Priority=50\n"
                        + "[EVA_ConstructionComplete]\n"
                        + "Allied=ceva003\n"
                        + "Priority=55\n"
                        + "[EVA_LowPower]\n"
                        + "Allied=ceva004\n"
                        + "Priority=70\n"
                        + "[EVA_MissionAccomplished]\n"
                        + "Allied=ceva005\n"
                        + "Priority=90\n"
                        + "[EVA_YouHaveLost]\n"
                        + "Allied=ceva006\n"
                        + "Priority=90\n";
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
                                entry("sound.ini", latin1(soundIni)),
                                entry("eva.ini", latin1(evaIni)),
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
        Files.write(root.resolve("language.mix"), buildLanguageAudioMix().toByteArray());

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

    private static AssetBytes buildLanguageAudioMix() {
        short[] sine = new short[240];
        for (int i = 0; i < sine.length; i++) {
            sine[i] = (short) (Math.sin(i * 0.2) * 10000.0);
        }
        AssetBytes imaGishot =
                WavFile.ofPcm(AssetId.of(AssetKind.AUD, "gishot"), 22050, 1, sine)
                        .encodeImaAdpcmRaw(256);
        AssetBytes rawPcm = rawPcmBytes(new short[] {1200, -1200, 2400, -2400});
        AudioBagArchive.EncodedPair bag =
                AudioBagArchive.encode(
                        List.of(
                                new AudioBagArchive.EncodedEntry(
                                        "gishot",
                                        imaGishot,
                                        22050,
                                        AudioBagArchive.FLAG_SIXTEEN_BIT
                                                | AudioBagArchive.FLAG_IMA_ADPCM,
                                        256),
                                bagPcm("giselecta", rawPcm),
                                bagPcm("giselectb", rawPcm),
                                bagPcm("gimove", rawPcm),
                                bagPcm("giattack", rawPcm),
                                bagPcm("gidie", rawPcm),
                                bagPcm("gicreate", rawPcm),
                                bagPcm("placebldg", rawPcm),
                                bagPcm("sellunit", rawPcm),
                                bagPcm("repairtick", rawPcm),
                                bagPcm("uiclick", rawPcm),
                                bagPcm("ceva001", rawPcm),
                                bagPcm("ceva002", rawPcm),
                                bagPcm("ceva003", rawPcm),
                                bagPcm("ceva004", rawPcm)));
        AssetBytes looseWav =
                WavFile.ofPcm(
                                AssetId.of(AssetKind.AUD, "ceva005.wav"),
                                22050,
                                1,
                                new short[] {800, -800, 800, -800})
                        .toWavBytes();
        AssetBytes looseAud =
                AudFile.ofPcm(
                                AssetId.of(AssetKind.AUD, "ceva006.aud"),
                                22050,
                                1,
                                new short[] {900, -900, 900, -900},
                                AudCodec.PCM)
                        .toAssetBytes();
        return mixOf(
                "language.mix",
                List.of(
                        entry("audio.idx", bag.idxBytes()),
                        entry("audio.bag", bag.bagBytes()),
                        entry("ceva005.wav", looseWav),
                        entry("ceva006.aud", looseAud)));
    }

    private static AudioBagArchive.EncodedEntry bagPcm(String stem, AssetBytes pcm) {
        return new AudioBagArchive.EncodedEntry(
                stem, pcm, 22050, AudioBagArchive.FLAG_SIXTEEN_BIT, 0);
    }

    private static AssetBytes rawPcmBytes(short[] samples) {
        LittleEndianOutput out = new LittleEndianOutput(samples.length * 2);
        for (int i = 0; i < samples.length; i++) {
            out.writeU16(samples[i] & 0xFFFF);
        }
        return new AssetBytes(out.toByteArray());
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
