package org.openra2.assets.aud;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.assets.mix.MixEntry;
import org.openra2.assets.mix.MixFile;
import org.openra2.assets.mix.MixNameHash;
import org.openra2.assets.mix.MixWriteOptions;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class WavAndAudioBagTest {

    @Test
    void parsesEightBitAndSixteenBitMonoAndStereoPcmWavWithOddExtraChunks() {
        short[] stereoPcm = {1000, -1000, 12000, -12000, -25000, 25000, 0, 500};
        WavFile original =
                WavFile.ofPcm(AssetId.of(AssetKind.AUD, "stereo.wav"), 22050, 2, stereoPcm);
        AssetBytes wav = original.toWavBytes();
        WavFile parsed = WavFile.parse(AssetId.of(AssetKind.AUD, "stereo.wav"), wav);
        assertEquals(22050, parsed.sampleRate());
        assertEquals(2, parsed.channelCount());
        assertEquals(4, parsed.frameCount());
        assertArrayEquals(stereoPcm, AudioSamples.toInterleavedPcm(parsed));

        // 8-bit unsigned mono WAV + odd-length JUNK sub-chunk before data
        byte[] raw8 = {(byte) 128, (byte) 255, 0};
        LittleEndianOutput out = new LittleEndianOutput();
        out.writeFourCc("RIFF");
        out.writeU32(4 + 8 + 16 + 8 + 4 + 8 + raw8.length + 1);
        out.writeFourCc("WAVE");
        out.writeFourCc("fmt ");
        out.writeU32(16);
        out.writeU16(WavFile.FORMAT_PCM);
        out.writeU16(1);
        out.writeU32(11025);
        out.writeU32(11025);
        out.writeU16(1);
        out.writeU16(8);
        out.writeFourCc("JUNK");
        out.writeU32(3);
        out.writeBytes(new byte[] {1, 2, 3, 0});
        out.writeFourCc("data");
        out.writeU32(raw8.length);
        out.writeBytes(raw8);
        out.writeU8(0);

        WavFile parsed8 =
                WavFile.parse(
                        AssetId.of(AssetKind.AUD, "mono8.wav"), new AssetBytes(out.toByteArray()));
        assertEquals(11025, parsed8.sampleRate());
        assertEquals(1, parsed8.channelCount());
        assertEquals(3, parsed8.frameCount());
        assertEquals(0, parsed8.pcm(0, 0));
        assertEquals(127 << 8, parsed8.pcm(0, 1));
        assertEquals(-128 << 8, parsed8.pcm(0, 2));
    }

    @Test
    void decodesMonoAndStereoMicrosoftDviImaAdpcmWavIncludingShortTailBlock() {
        int frames = 600;
        short[] monoSignal = new short[frames];
        short[] stereoSignal = new short[frames * 2];
        for (int i = 0; i < frames; i++) {
            short left = (short) (Math.sin(i * 0.12) * 18000.0);
            short right = (short) (Math.cos(i * 0.07) * 14000.0);
            monoSignal[i] = left;
            stereoSignal[i * 2] = left;
            stereoSignal[i * 2 + 1] = right;
        }
        WavFile monoOrig =
                WavFile.ofPcm(AssetId.of(AssetKind.AUD, "mono-ima.wav"), 22050, 1, monoSignal);
        AssetBytes monoWav = monoOrig.toImaAdpcmWavBytes(256);
        WavFile monoDecoded = WavFile.parse(AssetId.of(AssetKind.AUD, "mono-ima.wav"), monoWav);
        assertEquals(22050, monoDecoded.sampleRate());
        assertEquals(1, monoDecoded.channelCount());
        assertTrue(monoDecoded.frameCount() >= frames);
        assertCloseSignal(monoSignal, AudioSamples.toInterleavedPcm(monoDecoded), 1, 2000);

        WavFile stereoOrig =
                WavFile.ofPcm(AssetId.of(AssetKind.AUD, "stereo-ima.wav"), 44100, 2, stereoSignal);
        AssetBytes stereoWav = stereoOrig.toImaAdpcmWavBytes(512);
        WavFile stereoDecoded =
                WavFile.parse(AssetId.of(AssetKind.AUD, "stereo-ima.wav"), stereoWav);
        assertEquals(44100, stereoDecoded.sampleRate());
        assertEquals(2, stereoDecoded.channelCount());
        assertTrue(stereoDecoded.frameCount() >= frames);
        assertCloseSignal(stereoSignal, AudioSamples.toInterleavedPcm(stereoDecoded), 2, 2400);
    }

    @Test
    void encodesParsesAndDecodesAudioBagArchiveEntriesAndResolvesSideMixRoots(@TempDir Path root)
            throws IOException {
        short[] pcmSamples = {1000, -1000, 2000, -2000, 3000, -3000};
        LittleEndianOutput rawPcm = new LittleEndianOutput(pcmSamples.length * 2);
        for (short s : pcmSamples) {
            rawPcm.writeU16(s & 0xFFFF);
        }

        short[] imaInput = new short[320];
        for (int i = 0; i < imaInput.length; i++) {
            imaInput[i] = (short) (Math.sin(i * 0.15) * 16000.0);
        }
        AssetBytes rawIma =
                WavFile.ofPcm(AssetId.of(AssetKind.AUD, "gishot"), 22050, 1, imaInput)
                        .encodeImaAdpcmRaw(256);
        AssetBytes wrappedWav =
                WavFile.ofPcm(
                                AssetId.of(AssetKind.AUD, "select"),
                                22050,
                                1,
                                new short[] {500, -500, 500, -500})
                        .toWavBytes();

        AudioBagArchive.EncodedPair encoded =
                AudioBagArchive.encode(
                        List.of(
                                new AudioBagArchive.EncodedEntry(
                                        "pcmshot",
                                        new AssetBytes(rawPcm.toByteArray()),
                                        22050,
                                        AudioBagArchive.FLAG_SIXTEEN_BIT,
                                        0),
                                new AudioBagArchive.EncodedEntry(
                                        "gishot",
                                        rawIma,
                                        22050,
                                        AudioBagArchive.FLAG_SIXTEEN_BIT
                                                | AudioBagArchive.FLAG_IMA_ADPCM,
                                        256),
                                new AudioBagArchive.EncodedEntry(
                                        "select",
                                        wrappedWav,
                                        22050,
                                        AudioBagArchive.FLAG_SIXTEEN_BIT,
                                        0)));

        AudioBagArchive bag =
                AudioBagArchive.parse(
                        AssetId.of(AssetKind.AUD, "audio.idx"),
                        encoded.idxBytes(),
                        encoded.bagBytes());
        assertEquals(3, bag.entryCount());
        AudioSample decodedPcm = bag.decode("PCMSHOT.WAV").orElseThrow();
        assertArrayEquals(pcmSamples, AudioSamples.toInterleavedPcm(decodedPcm));

        AudioSample decodedIma = bag.decode("GiShot").orElseThrow();
        assertCloseSignal(imaInput, AudioSamples.toInterleavedPcm(decodedIma), 1, 2000);

        AudioSample decodedWrapped = bag.decode("SELECT.AUD").orElseThrow();
        assertEquals(4, decodedWrapped.frameCount());

        assertThrows(
                AssetFormatException.class,
                () ->
                        AudioBagArchive.parse(
                                AssetId.of(AssetKind.AUD, "bad.idx"),
                                new AssetBytes(new byte[] {1, 2, 3, 4}),
                                encoded.bagBytes()));

        // Verify RetailMixLibrary keeps language.mix searchable even when cameo.mix is extracted!
        AssetBytes cameoMix =
                mixOf(
                        "cameo.mix",
                        List.of(
                                MixEntry.ofName(
                                        "giicon.shp",
                                        MixNameHash.CRC32,
                                        new AssetBytes(new byte[] {0}))));
        AssetBytes languageMix =
                mixOf(
                        "language.mix",
                        List.of(
                                MixEntry.ofName("cameo.mix", MixNameHash.CRC32, cameoMix),
                                MixEntry.ofName("audio.idx", MixNameHash.CRC32, encoded.idxBytes()),
                                MixEntry.ofName("audio.bag", MixNameHash.CRC32, encoded.bagBytes()),
                                MixEntry.ofName("ceva001.wav", MixNameHash.CRC32, wrappedWav)));
        AssetBytes cacheMix =
                mixOf(
                        "cache.mix",
                        List.of(
                                MixEntry.ofName(
                                        "sound.ini",
                                        MixNameHash.CRC32,
                                        new AssetBytes(
                                                "[SoundList]\n"
                                                        .getBytes(StandardCharsets.ISO_8859_1)))));
        AssetBytes ra2Mix =
                mixOf(
                        "ra2.mix",
                        List.of(MixEntry.ofName("cache.mix", MixNameHash.CRC32, cacheMix)));
        Files.write(root.resolve("ra2.mix"), ra2Mix.toByteArray());
        Files.write(root.resolve("language.mix"), languageMix.toByteArray());

        RetailMixLibrary library = RetailMixLibrary.open(root);
        assertTrue(library.find("giicon.shp").isPresent());
        assertTrue(library.find("sound.ini").isPresent());
        assertTrue(library.find("audio.idx").isPresent());
        assertTrue(library.find("audio.bag").isPresent());
        assertTrue(library.find("ceva001.wav").isPresent());
    }

    @Test
    void parsesRetailCompactIdxEntriesWithoutTheReservedDword() {
        short[] pcm = {1000, -1000, 250, -250};
        LittleEndianOutput raw = new LittleEndianOutput();
        for (short sample : pcm) {
            raw.writeU16(sample & 0xFFFF);
        }
        AudioBagArchive.EncodedPair encoded =
                AudioBagArchive.encode(
                        List.of(
                                new AudioBagArchive.EncodedEntry(
                                        "ichratta",
                                        new AssetBytes(raw.toByteArray()),
                                        22050,
                                        AudioBagArchive.FLAG_SIXTEEN_BIT,
                                        0),
                                new AudioBagArchive.EncodedEntry(
                                        "ichrkill",
                                        new AssetBytes(raw.toByteArray()),
                                        22050,
                                        AudioBagArchive.FLAG_SIXTEEN_BIT,
                                        0)));
        byte[] padded = encoded.idxBytes().toByteArray();
        int count = 2;
        byte[] compact =
                new byte
                        [AudioBagArchive.IDX_HEADER_SIZE
                                + count * AudioBagArchive.IDX_ENTRY_SIZE_COMPACT];
        System.arraycopy(padded, 0, compact, 0, AudioBagArchive.IDX_HEADER_SIZE);
        for (int i = 0; i < count; i++) {
            System.arraycopy(
                    padded,
                    AudioBagArchive.IDX_HEADER_SIZE + i * AudioBagArchive.IDX_ENTRY_SIZE,
                    compact,
                    AudioBagArchive.IDX_HEADER_SIZE + i * AudioBagArchive.IDX_ENTRY_SIZE_COMPACT,
                    AudioBagArchive.IDX_ENTRY_SIZE_COMPACT);
        }
        AudioBagArchive bag =
                AudioBagArchive.parse(
                        AssetId.of(AssetKind.AUD, "audio.idx"),
                        new AssetBytes(compact),
                        encoded.bagBytes());
        assertEquals(2, bag.entryCount());
        assertArrayEquals(pcm, AudioSamples.toInterleavedPcm(bag.decode("ichratta").orElseThrow()));
        assertArrayEquals(pcm, AudioSamples.toInterleavedPcm(bag.decode("ichrkill").orElseThrow()));
    }

    private static void assertCloseSignal(
            short[] expected, short[] actual, int channels, int maxAbsDelta) {
        int frames = expected.length / channels;
        assertTrue(actual.length >= expected.length);
        for (int i = 0; i < frames * channels; i++) {
            int diff = Math.abs(expected[i] - actual[i]);
            assertTrue(
                    diff <= maxAbsDelta,
                    "Sample mismatch at "
                            + i
                            + ": expected="
                            + expected[i]
                            + " actual="
                            + actual[i]);
        }
    }

    private static AssetBytes mixOf(String name, List<MixEntry> entries) {
        MixWriteOptions opts = MixWriteOptions.ra2Plain();
        return MixFile.of(AssetId.of(AssetKind.MIX, name), entries, opts).toAssetBytes(opts);
    }
}
