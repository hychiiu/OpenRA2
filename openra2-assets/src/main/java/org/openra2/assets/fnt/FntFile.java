package org.openra2.assets.fnt;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.assets.shp.ShpFile;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;

/**
 * Westwood FONT 第 2 版点阵字。
 *
 * <p>文件头依次是文件长度、版本号 2、最大高度、最大宽度，以及宽度表、位图、落点表三项偏移。偏移 20 起是每枚字形的位图起点（相对位图区，无符号 16 位），宽度表为每字符一字节，落点表为
 * {@code (yOffset, height)} 字节对。位图按行优先存放，每像素一字节：0 表示透明，其余值为覆盖等级或调色盘下标。本解析器根据公开布局独立实现，不依赖任何既有引擎源码。
 */
public final class FntFile {

    /** 本解析器支持的版本号。 */
    public static final int VERSION = 2;

    /** 文件头长度（字节）。 */
    public static final int HEADER_SIZE = 20;

    /** 允许的最大字符表长度。 */
    public static final int MAX_GLYPH_COUNT = 256;

    /** 允许的最大字框边长。 */
    public static final int MAX_CANVAS_EDGE = 64;

    private final AssetId id;
    private final int maxWidth;
    private final int maxHeight;
    private final FntGlyph[] glyphs;

    /**
     * 从资源字节解析一款第 2 版字体。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 文件字节，不得为 {@code null}
     * @return 字体，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若不是可识别的第 2 版字体，或表项越界
     */
    public static FntFile parse(AssetId id, AssetBytes bytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() < HEADER_SIZE) {
            throw new AssetFormatException("FONT 文件过短: " + bytes.size());
        }
        LittleEndianInput input = new LittleEndianInput(bytes);
        int fileSize = input.readU16();
        int version = input.readU16();
        int maxHeight = input.readU16();
        int maxWidth = input.readU16();
        int widthTableOffset = input.readU16();
        int bitmapOffset = input.readU16();
        int destTableOffset = input.readU16();
        input.readU16();
        if (version != VERSION) {
            throw new AssetFormatException("不支持的 FONT 版本: " + version);
        }
        if (maxWidth <= 0
                || maxHeight <= 0
                || maxWidth > MAX_CANVAS_EDGE
                || maxHeight > MAX_CANVAS_EDGE) {
            throw new AssetFormatException("字框尺寸不合法: " + maxWidth + "x" + maxHeight);
        }
        if (widthTableOffset < HEADER_SIZE || ((widthTableOffset - HEADER_SIZE) & 1) != 0) {
            throw new AssetFormatException("宽度表偏移不合法: " + widthTableOffset);
        }
        int count = (widthTableOffset - HEADER_SIZE) / 2;
        if (count <= 0 || count > MAX_GLYPH_COUNT) {
            throw new AssetFormatException("字形数量不合法: " + count);
        }
        int expectedDest = widthTableOffset + count;
        if (destTableOffset < expectedDest) {
            throw new AssetFormatException("落点表与宽度表重叠: dest=" + destTableOffset);
        }
        int expectedBitmap = destTableOffset + count * 2;
        if (bitmapOffset < expectedBitmap) {
            throw new AssetFormatException("位图区与落点表重叠: bitmap=" + bitmapOffset);
        }
        if (bytes.size() < expectedBitmap) {
            throw new AssetFormatException(
                    "FONT 表项超出文件: need=" + expectedBitmap + " size=" + bytes.size());
        }
        if (fileSize != 0 && fileSize > bytes.size()) {
            throw new AssetFormatException("FONT 声明长度超出缓冲: " + fileSize + " > " + bytes.size());
        }
        FntGlyph[] glyphs = new FntGlyph[count];
        for (int code = 0; code < count; code++) {
            input.seek(HEADER_SIZE + code * 2);
            int glyphOffset = input.readU16();
            input.seek(widthTableOffset + code);
            int width = input.readU8();
            input.seek(destTableOffset + code * 2);
            int yOffset = input.readU8();
            int height = input.readU8();
            if (width > MAX_CANVAS_EDGE || yOffset + height > MAX_CANVAS_EDGE) {
                throw new AssetFormatException(
                        "字形 " + code + " 超出上限: " + width + "x" + height + " y=" + yOffset);
            }
            byte[] pixels = new byte[width * height];
            if (width > 0 && height > 0) {
                int start = bitmapOffset + glyphOffset;
                int end = start + pixels.length;
                if (start < bitmapOffset || end > bytes.size()) {
                    throw new AssetFormatException(
                            "字形 "
                                    + code
                                    + " 位图越界: offset="
                                    + glyphOffset
                                    + " size="
                                    + pixels.length);
                }
                input.seek(start);
                for (int i = 0; i < pixels.length; i++) {
                    pixels[i] = (byte) input.readU8();
                }
            }
            glyphs[code] = new FntGlyph(code, width, height, yOffset, pixels);
        }
        int canvasWidth = maxWidth;
        int canvasHeight = maxHeight;
        for (int i = 0; i < glyphs.length; i++) {
            FntGlyph glyph = glyphs[i];
            if (glyph.width() > canvasWidth) {
                canvasWidth = glyph.width();
            }
            int bottom = glyph.yOffset() + glyph.height();
            if (bottom > canvasHeight) {
                canvasHeight = bottom;
            }
        }
        return new FntFile(id, canvasWidth, canvasHeight, glyphs);
    }

    /**
     * 用已有字形构造字体，缺失的编码填空白字形。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param maxWidth 字框宽度，必须为正且不超过 {@link #MAX_CANVAS_EDGE}
     * @param maxHeight 字框高度，必须为正且不超过 {@link #MAX_CANVAS_EDGE}
     * @param glyphs 字形列表，不得为 {@code null}
     * @return 字体，永不为 {@code null}
     * @throws NullPointerException 若标识或列表为 {@code null}
     * @throws IllegalArgumentException 若尺寸或字形不合法
     */
    public static FntFile of(AssetId id, int maxWidth, int maxHeight, List<FntGlyph> glyphs) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(glyphs, "glyphs");
        if (maxWidth <= 0
                || maxHeight <= 0
                || maxWidth > MAX_CANVAS_EDGE
                || maxHeight > MAX_CANVAS_EDGE) {
            throw new IllegalArgumentException("字框尺寸不合法: " + maxWidth + "x" + maxHeight);
        }
        if (glyphs.isEmpty()) {
            throw new IllegalArgumentException("至少需要一枚字形");
        }
        int count = 0;
        for (int i = 0; i < glyphs.size(); i++) {
            FntGlyph glyph = Objects.requireNonNull(glyphs.get(i), "glyphs[" + i + "]");
            if (glyph.width() > maxWidth || glyph.yOffset() + glyph.height() > maxHeight) {
                throw new IllegalArgumentException("字形 " + glyph.code() + " 超出字框");
            }
            if (glyph.code() + 1 > count) {
                count = glyph.code() + 1;
            }
        }
        if (count > MAX_GLYPH_COUNT) {
            throw new IllegalArgumentException("字形数量超出上限: " + count);
        }
        FntGlyph[] table = new FntGlyph[count];
        for (int i = 0; i < count; i++) {
            table[i] = new FntGlyph(i, 0, 0, 0, new byte[0]);
        }
        for (int i = 0; i < glyphs.size(); i++) {
            FntGlyph glyph = glyphs.get(i);
            table[glyph.code()] = glyph;
        }
        return new FntFile(id, maxWidth, maxHeight, table);
    }

    private FntFile(AssetId id, int maxWidth, int maxHeight, FntGlyph[] glyphs) {
        this.id = id;
        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;
        this.glyphs = glyphs;
    }

    /**
     * 返回逻辑标识。
     *
     * @return 标识，永不为 {@code null}
     */
    public AssetId id() {
        return id;
    }

    /**
     * 返回字框宽度。
     *
     * @return 宽度，恒为正
     */
    public int maxWidth() {
        return maxWidth;
    }

    /**
     * 返回字框高度。
     *
     * @return 高度，恒为正
     */
    public int maxHeight() {
        return maxHeight;
    }

    /**
     * 返回字符表长度，编码范围为 {@code [0, characterCount)}。
     *
     * @return 数量，恒为正
     */
    public int characterCount() {
        return glyphs.length;
    }

    /**
     * 按编码查找字形。
     *
     * @param code 字符编码
     * @return 字形；编码越界时为空
     */
    public Optional<FntGlyph> glyph(int code) {
        if (code < 0 || code >= glyphs.length) {
            return Optional.empty();
        }
        return Optional.of(glyphs[code]);
    }

    /**
     * 判断编码对应的字形是否有宽度。
     *
     * @param code 字符编码
     * @return 若存在且非空返回 {@code true}
     */
    public boolean hasGlyph(int code) {
        return glyph(code).filter(item -> !item.blank()).isPresent();
    }

    /**
     * 读取字形在字框坐标上的像素；透明或越界字形返回 0。
     *
     * @param code 字符编码
     * @param x 列
     * @param y 行
     * @return 像素值
     */
    public int colorIndex(int code, int x, int y) {
        Optional<FntGlyph> found = glyph(code);
        if (found.isEmpty()) {
            return 0;
        }
        FntGlyph item = found.get();
        int localY = y - item.yOffset();
        if (x < 0 || localY < 0 || x >= item.width() || localY >= item.height()) {
            return 0;
        }
        return item.colorIndex(x, localY);
    }

    /**
     * 按原始像素值把每枚字形转成一帧 SHP，画布为字框大小，字形放在 {@code (0, yOffset)}。
     *
     * @param spriteId 精灵标识，不得为 {@code null}
     * @return 精灵，永不为 {@code null}
     * @throws NullPointerException 若 {@code spriteId} 为 {@code null}
     */
    public ShpFile toShp(AssetId spriteId) {
        return toShp(spriteId, null);
    }

    /**
     * 把每枚字形转成一帧 SHP；若提供重映射表，则非 0 像素按表替换调色盘下标。
     *
     * @param spriteId 精灵标识，不得为 {@code null}
     * @param coverageToIndex 覆盖值到调色盘下标的映射，下标 0 忽略；{@code null} 表示保持原值
     * @return 精灵，永不为 {@code null}
     * @throws NullPointerException 若 {@code spriteId} 为 {@code null}
     * @throws IllegalArgumentException 若映射表含越界下标
     */
    public ShpFile toShp(AssetId spriteId, int[] coverageToIndex) {
        Objects.requireNonNull(spriteId, "spriteId");
        if (coverageToIndex != null) {
            for (int i = 0; i < coverageToIndex.length; i++) {
                int index = coverageToIndex[i];
                if (index < 0 || index > 255) {
                    throw new IllegalArgumentException("调色盘下标越界: " + index);
                }
            }
        }
        int plane = maxWidth * maxHeight;
        List<byte[]> frames = new ArrayList<>(glyphs.length);
        for (int code = 0; code < glyphs.length; code++) {
            byte[] frame = new byte[plane];
            FntGlyph item = glyphs[code];
            if (!item.blank()) {
                byte[] source = item.pixels();
                for (int row = 0; row < item.height(); row++) {
                    int destY = item.yOffset() + row;
                    for (int column = 0; column < item.width(); column++) {
                        int value = source[row * item.width() + column] & 0xFF;
                        if (value == 0) {
                            continue;
                        }
                        if (coverageToIndex != null && value < coverageToIndex.length) {
                            value = coverageToIndex[value];
                        }
                        if (value != 0) {
                            frame[destY * maxWidth + column] = (byte) value;
                        }
                    }
                }
            }
            frames.add(frame);
        }
        return ShpFile.ofFrames(spriteId, maxWidth, maxHeight, frames);
    }

    /**
     * 按第 2 版布局写出文件字节，供合成夹具往返。
     *
     * @return 文件字节，永不为 {@code null}
     */
    public AssetBytes toAssetBytes() {
        int count = glyphs.length;
        int widthTableOffset = HEADER_SIZE + count * 2;
        int destTableOffset = widthTableOffset + count;
        int bitmapOffset = destTableOffset + count * 2;
        LittleEndianOutput bitmap = new LittleEndianOutput(64);
        int[] offsets = new int[count];
        int cursor = 0;
        for (int i = 0; i < count; i++) {
            offsets[i] = cursor;
            byte[] pixels = glyphs[i].pixels();
            if (pixels.length > 0) {
                bitmap.writeBytes(pixels);
                cursor += pixels.length;
            }
        }
        LittleEndianOutput output = new LittleEndianOutput(bitmapOffset + cursor);
        int fileSize = bitmapOffset + cursor;
        output.writeU16(fileSize);
        output.writeU16(VERSION);
        output.writeU16(maxHeight);
        output.writeU16(maxWidth);
        output.writeU16(widthTableOffset);
        output.writeU16(bitmapOffset);
        output.writeU16(destTableOffset);
        output.writeU16(0);
        output.writeU16(0);
        output.writeU16(0);
        for (int i = 0; i < count; i++) {
            output.writeU16(offsets[i]);
        }
        for (int i = 0; i < count; i++) {
            output.writeU8(glyphs[i].width());
        }
        for (int i = 0; i < count; i++) {
            output.writeU8(glyphs[i].yOffset());
            output.writeU8(glyphs[i].height());
        }
        output.writeBytes(bitmap.toByteArray());
        return AssetBytes.adopt(output.toByteArray());
    }
}
