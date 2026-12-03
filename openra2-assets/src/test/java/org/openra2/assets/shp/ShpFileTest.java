package org.openra2.assets.shp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class ShpFileTest {

    @Test
    void roundTripsOpaqueCroppedAndTransparentFrames() {
        int width = 16;
        int height = 8;
        byte[] opaque = new byte[width * height];
        for (int i = 0; i < opaque.length; i++) {
            opaque[i] = (byte) (10 + (i % 7));
        }
        byte[] cropped = new byte[width * height];
        // 只在裁剪框四角写入不透明像素，内部保留长段透明，使 RLE-Zero 比未压缩更短。
        cropped[1 * width + 1] = 40;
        cropped[1 * width + (width - 2)] = 41;
        cropped[(height - 2) * width + 1] = 42;
        cropped[(height - 2) * width + (width - 2)] = 43;
        byte[] empty = new byte[width * height];
        ShpFile source =
                ShpFile.ofFrames(
                        AssetId.of(AssetKind.SHP, "demo.shp"),
                        width,
                        height,
                        List.of(opaque, cropped, empty));
        AssetBytes bytes = source.toAssetBytes();
        ShpFile parsed = ShpFile.parse(source.id(), bytes);
        assertEquals(3, parsed.frameCount());
        assertEquals(width, parsed.width(0));
        assertEquals(height, parsed.height(2));
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                assertEquals(source.colorIndex(0, x, y), parsed.colorIndex(0, x, y));
                assertEquals(source.colorIndex(1, x, y), parsed.colorIndex(1, x, y));
                assertEquals(0, parsed.colorIndex(2, x, y));
            }
        }
        assertTrue((frameFlags(bytes, 1) & ShpFile.FLAG_USES_RLE) != 0);
        assertTrue((frameFlags(bytes, 1) & ShpFile.FLAG_HAS_TRANSPARENCY) != 0);
    }

    @Test
    void decodesLiteralRleAndUncompressedTransparency() {
        int width = 4;
        int height = 2;
        // 画布 4x2，裁剪整帧，第一行：1,0,0,2 用 RLE；第二行未压缩同样内容。
        byte[] file = new byte[8 + 24 + 2 + 6 + 8];
        writeU16(file, 2, width);
        writeU16(file, 4, height);
        writeU16(file, 6, 1);
        writeU16(file, 8 + 4, width);
        writeU16(file, 8 + 6, height);
        writeI32(file, 8 + 8, ShpFile.FLAG_HAS_TRANSPARENCY | ShpFile.FLAG_USES_RLE);
        writeI32(file, 8 + 20, 8 + 24);
        int cursor = 8 + 24;
        // 行 0: 长度 8，字面 1，零游程 2，字面 2
        writeU16(file, cursor, 8);
        file[cursor + 2] = 1;
        file[cursor + 3] = 0;
        file[cursor + 4] = 2;
        file[cursor + 5] = 2;
        cursor += 8;
        writeU16(file, cursor, 4);
        file[cursor + 2] = 3;
        file[cursor + 3] = 4;
        // 第二行只写了两个字面值，其余保持透明 0
        ShpFile sprite = ShpFile.parse(AssetId.of(AssetKind.SHP, "rle.shp"), new AssetBytes(file));
        assertEquals(1, sprite.colorIndex(0, 0, 0));
        assertEquals(0, sprite.colorIndex(0, 1, 0));
        assertEquals(0, sprite.colorIndex(0, 2, 0));
        assertEquals(2, sprite.colorIndex(0, 3, 0));
        assertEquals(3, sprite.colorIndex(0, 0, 1));
        assertEquals(4, sprite.colorIndex(0, 1, 1));
        assertEquals(0, sprite.colorIndex(0, 3, 1));
    }

    @Test
    void rejectsUnknownVariantTruncationAndOverflowingCrop() {
        assertThrows(
                AssetFormatException.class,
                () ->
                        ShpFile.parse(
                                AssetId.of(AssetKind.SHP, "td.shp"),
                                new AssetBytes(new byte[] {1, 0, 2, 0})));
        assertThrows(
                AssetFormatException.class,
                () ->
                        ShpFile.parse(
                                AssetId.of(AssetKind.SHP, "short.shp"),
                                new AssetBytes(new byte[6])));
        byte[] croppedOutside = new byte[8 + 24];
        writeU16(croppedOutside, 2, 2);
        writeU16(croppedOutside, 4, 2);
        writeU16(croppedOutside, 6, 1);
        writeU16(croppedOutside, 8, 1);
        writeU16(croppedOutside, 10, 0);
        writeU16(croppedOutside, 12, 2);
        writeU16(croppedOutside, 14, 2);
        writeI32(croppedOutside, 8 + 20, 8 + 24);
        assertThrows(
                AssetFormatException.class,
                () ->
                        ShpFile.parse(
                                AssetId.of(AssetKind.SHP, "overflow.shp"),
                                new AssetBytes(croppedOutside)));
        ShpFile valid =
                ShpFile.ofFrames(
                        AssetId.of(AssetKind.SHP, "ok.shp"),
                        2,
                        2,
                        List.of(new byte[] {1, 2, 3, 4}));
        assertThrows(IllegalArgumentException.class, () -> valid.colorIndex(0, 2, 0));
        assertThrows(IllegalArgumentException.class, () -> valid.width(1));
    }

    @Test
    void clampsTrailingTransparentRunThatExceedsLineWidth() {
        int width = 4;
        int height = 1;
        byte[] file = new byte[8 + 24 + 2 + 5];
        writeU16(file, 2, width);
        writeU16(file, 4, height);
        writeU16(file, 6, 1);
        writeU16(file, 8 + 4, width);
        writeU16(file, 8 + 6, height);
        writeI32(file, 8 + 8, ShpFile.FLAG_HAS_TRANSPARENCY | ShpFile.FLAG_USES_RLE);
        writeI32(file, 8 + 20, 8 + 24);
        int cursor = 8 + 24;
        // 行长度 7：字面 1,2,3 后再跟长度为 2 的透明游程，比宽度多 1。
        writeU16(file, cursor, 7);
        file[cursor + 2] = 1;
        file[cursor + 3] = 2;
        file[cursor + 4] = 3;
        file[cursor + 5] = 0;
        file[cursor + 6] = 2;
        ShpFile sprite =
                ShpFile.parse(AssetId.of(AssetKind.SHP, "clamp.shp"), new AssetBytes(file));
        assertEquals(1, sprite.colorIndex(0, 0, 0));
        assertEquals(2, sprite.colorIndex(0, 1, 0));
        assertEquals(3, sprite.colorIndex(0, 2, 0));
        assertEquals(0, sprite.colorIndex(0, 3, 0));
    }

    @Test
    void stillRejectsLiteralPixelsPastLineWidth() {
        int width = 4;
        int height = 1;
        byte[] file = new byte[8 + 24 + 2 + 5];
        writeU16(file, 2, width);
        writeU16(file, 4, height);
        writeU16(file, 6, 1);
        writeU16(file, 8 + 4, width);
        writeU16(file, 8 + 6, height);
        writeI32(file, 8 + 8, ShpFile.FLAG_HAS_TRANSPARENCY | ShpFile.FLAG_USES_RLE);
        writeI32(file, 8 + 20, 8 + 24);
        int cursor = 8 + 24;
        writeU16(file, cursor, 7);
        file[cursor + 2] = 1;
        file[cursor + 3] = 2;
        file[cursor + 4] = 3;
        file[cursor + 5] = 4;
        file[cursor + 6] = 5;
        assertThrows(
                AssetFormatException.class,
                () ->
                        ShpFile.parse(
                                AssetId.of(AssetKind.SHP, "literal-overflow.shp"),
                                new AssetBytes(file)));
    }

    private static int frameFlags(AssetBytes bytes, int frame) {
        byte[] data = bytes.toByteArray();
        int offset = 8 + frame * 24 + 8;
        return (data[offset] & 0xFF)
                | ((data[offset + 1] & 0xFF) << 8)
                | ((data[offset + 2] & 0xFF) << 16)
                | ((data[offset + 3] & 0xFF) << 24);
    }

    private static void writeU16(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >>> 8);
    }

    private static void writeI32(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >>> 8);
        data[offset + 2] = (byte) (value >>> 16);
        data[offset + 3] = (byte) (value >>> 24);
    }
}
