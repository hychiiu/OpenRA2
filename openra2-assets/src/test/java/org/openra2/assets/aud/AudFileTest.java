package org.openra2.assets.aud;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class AudFileTest {

    @Test
    void roundTripsUncompressedPcmExactly() {
        short[] pcm = {0, 1234, -30000, 32767, -32768, 16};
        AudFile source =
                AudFile.ofPcm(AssetId.of(AssetKind.AUD, "tone.aud"), 22050, 2, pcm, AudCodec.PCM);
        AudFile parsed = AudFile.parse(source.id(), source.toAssetBytes());
        assertEquals(22050, parsed.sampleRate());
        assertEquals(2, parsed.channelCount());
        assertEquals(3, parsed.frameCount());
        assertEquals(AudCodec.PCM, parsed.codec());
        assertArrayEquals(pcm, parsed.interleavedPcm());
        assertEquals(1234, parsed.pcm(1, 0));
    }

    @Test
    void imaEncodeThenDecodeIsStableAndMonoKnownNibblesMatch() {
        short[] sourcePcm = new short[400];
        for (int i = 0; i < sourcePcm.length; i++) {
            sourcePcm[i] = (short) ((i * 173) % 5000 - 2500);
        }
        AudFile encoded =
                AudFile.ofPcm(
                        AssetId.of(AssetKind.AUD, "ima.aud"),
                        22050,
                        1,
                        sourcePcm,
                        AudCodec.IMA_ADPCM);
        AudFile once = AudFile.parse(encoded.id(), encoded.toAssetBytes());
        AudFile twice = AudFile.parse(once.id(), once.toAssetBytes());
        assertArrayEquals(once.interleavedPcm(), twice.interleavedPcm());
        assertEquals(22050, once.sampleRate());
        assertEquals(sourcePcm.length, once.frameCount());

        ImaAdpcm decoder = new ImaAdpcm();
        // 码 0：增量为 7/8=0，样本保持 0；码 7：增量为 (7*7)/4 + 7/8 = 12。
        assertEquals(0, decoder.decodeNibble(0));
        assertEquals(12, decoder.decodeNibble(7));
        assertEquals(8, decoder.stepIndex());
    }

    @Test
    void decodesHandWrittenImaChunkAndRejectsWestwoodDelta() {
        ImaAdpcm encoder = new ImaAdpcm();
        int n0 = encoder.encodeSample((short) 400);
        int n1 = encoder.encodeSample((short) 800);
        int n2 = encoder.encodeSample((short) 200);
        int n3 = encoder.encodeSample((short) -100);
        byte[] packed = new byte[2];
        packed[0] = (byte) (n0 | (n1 << 4));
        packed[1] = (byte) (n2 | (n3 << 4));
        LittleEndianOutput file = new LittleEndianOutput();
        file.writeU16(22050);
        file.writeU32(AudFile.CHUNK_HEADER_SIZE + packed.length);
        file.writeU32(8);
        file.writeU8(AudFile.FLAG_SIXTEEN_BIT);
        file.writeU8(AudCodec.IMA_ADPCM.code());
        file.writeU16(packed.length);
        file.writeU16(8);
        file.writeI32(AudFile.CHUNK_SIGNATURE);
        file.writeBytes(packed);
        AudFile parsed =
                AudFile.parse(
                        AssetId.of(AssetKind.AUD, "hand.aud"), new AssetBytes(file.toByteArray()));
        ImaAdpcm expected = new ImaAdpcm();
        assertEquals(expected.decodeNibble(n0), parsed.pcm(0, 0));
        assertEquals(expected.decodeNibble(n1), parsed.pcm(0, 1));
        assertEquals(expected.decodeNibble(n2), parsed.pcm(0, 2));
        assertEquals(expected.decodeNibble(n3), parsed.pcm(0, 3));

        LittleEndianOutput rejected = new LittleEndianOutput();
        rejected.writeU16(22050);
        rejected.writeU32(0);
        rejected.writeU32(0);
        rejected.writeU8(AudFile.FLAG_SIXTEEN_BIT);
        rejected.writeU8(AudCodec.WESTWOOD_DELTA.code());
        AssetFormatException exception =
                assertThrows(
                        AssetFormatException.class,
                        () ->
                                AudFile.parse(
                                        AssetId.of(AssetKind.AUD, "ws.aud"),
                                        new AssetBytes(rejected.toByteArray())));
        assertEquals(true, exception.getMessage().contains("类型 1"));
    }

    @Test
    void decodesUnsignedEightBitPcm() {
        LittleEndianOutput file = new LittleEndianOutput();
        file.writeU16(11025);
        file.writeU32(3);
        file.writeU32(6);
        file.writeU8(0);
        file.writeU8(AudCodec.PCM.code());
        file.writeU8(0);
        file.writeU8(128);
        file.writeU8(255);
        AudFile parsed =
                AudFile.parse(
                        AssetId.of(AssetKind.AUD, "u8.aud"), new AssetBytes(file.toByteArray()));
        assertEquals(1, parsed.channelCount());
        assertEquals(3, parsed.frameCount());
        assertEquals((short) ((0 - 128) << 8), parsed.pcm(0, 0));
        assertEquals(0, parsed.pcm(0, 1));
        assertEquals((short) ((255 - 128) << 8), parsed.pcm(0, 2));
    }
}
