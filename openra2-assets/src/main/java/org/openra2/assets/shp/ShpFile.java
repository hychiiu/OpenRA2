package org.openra2.assets.shp;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;

/**
 * 已解析的 TS/RA2 SHP 精灵。
 *
 * <p>文件以全零的 16 位字开头，随后是画布宽、高和帧数。每帧在公共画布内可以有自己的裁剪矩形；像素以调色盘索引存储，0 表示透明。标志位 0 表示含透明像素，标志位 1 表示该帧使用按行的
 * RLE-Zero 压缩。
 *
 * <p>{@link #width(int)} 与 {@link #height(int)} 返回公共画布尺寸，{@link #colorIndex(int, int, int)}
 * 也在画布坐标系中取值，裁剪区域之外为 0。
 */
public final class ShpFile implements ShpSprite {

    /** 帧含有透明像素（索引 0）时置位。 */
    public static final int FLAG_HAS_TRANSPARENCY = 0x1;

    /** 帧像素使用按行 RLE-Zero 压缩时置位。 */
    public static final int FLAG_USES_RLE = 0x2;

    /** 单个帧目录项的字节数。 */
    private static final int FRAME_ENTRY_SIZE = 24;

    /** 允许的最大画布边长，用于拒绝显然损坏的头部。 */
    private static final int MAX_CANVAS_EDGE = 4096;

    /** 允许的最大帧数。 */
    private static final int MAX_FRAME_COUNT = 16_384;

    private final AssetId id;
    private final int canvasWidth;
    private final int canvasHeight;
    private final Frame[] frames;

    /**
     * 从资源字节解析 TS/RA2 SHP。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 文件字节，不得为 {@code null}
     * @return 解析结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若头部、帧目录或像素数据不合法
     */
    public static ShpFile parse(AssetId id, AssetBytes bytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() < 8) {
            throw new AssetFormatException("SHP 文件过短，无法容纳 8 字节头部：" + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(bytes);
        int marker = input.readU16();
        if (marker != 0) {
            throw new AssetFormatException(
                    "不是 TS/RA2 SHP（文件开头应为 0，实际为 " + marker + "）。这可能是 TD/RA1 或其他未知变体：" + id.name());
        }
        int canvasWidth = input.readU16();
        int canvasHeight = input.readU16();
        int frameCount = input.readU16();
        if (canvasWidth == 0 || canvasHeight == 0) {
            throw new AssetFormatException(
                    "SHP 画布尺寸必须为正: " + canvasWidth + "x" + canvasHeight + "：" + id.name());
        }
        if (canvasWidth > MAX_CANVAS_EDGE || canvasHeight > MAX_CANVAS_EDGE) {
            throw new AssetFormatException(
                    "SHP 画布尺寸超出上限 "
                            + MAX_CANVAS_EDGE
                            + ": "
                            + canvasWidth
                            + "x"
                            + canvasHeight
                            + "："
                            + id.name());
        }
        if (frameCount == 0) {
            throw new AssetFormatException("SHP 至少需要一帧：" + id.name());
        }
        if (frameCount > MAX_FRAME_COUNT) {
            throw new AssetFormatException(
                    "SHP 帧数超出上限 " + MAX_FRAME_COUNT + ": " + frameCount + "：" + id.name());
        }
        int directoryEnd = 8 + frameCount * FRAME_ENTRY_SIZE;
        if (bytes.size() < directoryEnd) {
            throw new AssetFormatException(
                    "SHP 帧目录被截断，需要 " + directoryEnd + " 字节，实际为 " + bytes.size() + "：" + id.name());
        }
        RawFrame[] rawFrames = new RawFrame[frameCount];
        for (int i = 0; i < frameCount; i++) {
            rawFrames[i] = readDirectoryEntry(input);
        }
        Frame[] frames = new Frame[frameCount];
        for (int i = 0; i < frameCount; i++) {
            frames[i] = decodeFrame(rawFrames[i], bytes, canvasWidth, canvasHeight, i, id);
        }
        return new ShpFile(id, canvasWidth, canvasHeight, frames);
    }

    /**
     * 用已解码的画布帧构造精灵，并写出为 TS/RA2 SHP 字节。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param canvasWidth 画布宽度，必须为正
     * @param canvasHeight 画布高度，必须为正
     * @param frames 每帧的画布像素（行优先，长度为宽×高），不得为 {@code null} 或空
     * @return 精灵，永不为 {@code null}
     * @throws NullPointerException 若 {@code id}、{@code frames} 或其中某一帧为 {@code null}
     * @throws IllegalArgumentException 若尺寸或像素长度不合法
     */
    public static ShpFile ofFrames(
            AssetId id, int canvasWidth, int canvasHeight, List<byte[]> frames) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(frames, "frames");
        if (canvasWidth <= 0 || canvasHeight <= 0) {
            throw new IllegalArgumentException("画布尺寸必须为正: " + canvasWidth + "x" + canvasHeight);
        }
        if (canvasWidth > MAX_CANVAS_EDGE || canvasHeight > MAX_CANVAS_EDGE) {
            throw new IllegalArgumentException(
                    "画布尺寸超出上限 " + MAX_CANVAS_EDGE + ": " + canvasWidth + "x" + canvasHeight);
        }
        if (frames.isEmpty()) {
            throw new IllegalArgumentException("至少需要一帧");
        }
        if (frames.size() > MAX_FRAME_COUNT) {
            throw new IllegalArgumentException("帧数超出上限 " + MAX_FRAME_COUNT + ": " + frames.size());
        }
        int plane = canvasWidth * canvasHeight;
        Frame[] decoded = new Frame[frames.size()];
        for (int i = 0; i < frames.size(); i++) {
            byte[] pixels = Objects.requireNonNull(frames.get(i), "frames[" + i + "]");
            if (pixels.length != plane) {
                throw new IllegalArgumentException(
                        "第 " + i + " 帧像素长度应为 " + plane + "，实际为 " + pixels.length);
            }
            decoded[i] = new Frame(pixels.clone());
        }
        return new ShpFile(id, canvasWidth, canvasHeight, decoded);
    }

    /**
     * 把本精灵编码为 TS/RA2 SHP 文件字节。
     *
     * <p>编码器会计算每帧的裁剪矩形：全透明帧的数据偏移为 0；含透明像素的帧优先使用 RLE-Zero，若压缩后反而更大则改存未压缩数据。
     *
     * @return 文件字节，永不为 {@code null}
     */
    public AssetBytes toAssetBytes() {
        int frameCount = frames.length;
        List<EncodedFrame> encoded = new ArrayList<>(frameCount);
        for (Frame frame : frames) {
            encoded.add(encodeFrame(frame.pixels, canvasWidth, canvasHeight));
        }
        int dataOffset = 8 + frameCount * FRAME_ENTRY_SIZE;
        LittleEndianOutput output = new LittleEndianOutput(dataOffset + 64);
        output.writeU16(0);
        output.writeU16(canvasWidth);
        output.writeU16(canvasHeight);
        output.writeU16(frameCount);
        int[] offsets = new int[frameCount];
        int cursor = dataOffset;
        for (int i = 0; i < frameCount; i++) {
            EncodedFrame item = encoded.get(i);
            if (item.data.length == 0) {
                offsets[i] = 0;
            } else {
                // 与原版文件一样把像素数据对齐到 8 字节，便于对照公开格式约定。
                while ((cursor & 7) != 0) {
                    cursor++;
                }
                offsets[i] = cursor;
                cursor += item.data.length;
            }
        }
        for (int i = 0; i < frameCount; i++) {
            EncodedFrame item = encoded.get(i);
            output.writeU16(item.offsetX);
            output.writeU16(item.offsetY);
            output.writeU16(item.width);
            output.writeU16(item.height);
            output.writeU32(item.flags);
            output.writeU8(item.radarRed);
            output.writeU8(item.radarGreen);
            output.writeU8(item.radarBlue);
            output.writeU8(0);
            output.writeU32(0);
            output.writeU32(offsets[i]);
        }
        int position = dataOffset;
        for (int i = 0; i < frameCount; i++) {
            EncodedFrame item = encoded.get(i);
            if (item.data.length == 0) {
                continue;
            }
            while (position < offsets[i]) {
                output.writeU8(0);
                position++;
            }
            output.writeBytes(item.data);
            position += item.data.length;
        }
        return new AssetBytes(output.toByteArray());
    }

    /**
     * 返回公共画布宽度。
     *
     * @return 宽度，恒为正
     */
    public int canvasWidth() {
        return canvasWidth;
    }

    /**
     * 返回公共画布高度。
     *
     * @return 高度，恒为正
     */
    public int canvasHeight() {
        return canvasHeight;
    }

    private ShpFile(AssetId id, int canvasWidth, int canvasHeight, Frame[] frames) {
        this.id = id;
        this.canvasWidth = canvasWidth;
        this.canvasHeight = canvasHeight;
        this.frames = frames;
    }

    @Override
    public AssetId id() {
        return id;
    }

    @Override
    public int frameCount() {
        return frames.length;
    }

    @Override
    public int width(int frame) {
        checkFrame(frame);
        return canvasWidth;
    }

    @Override
    public int height(int frame) {
        checkFrame(frame);
        return canvasHeight;
    }

    @Override
    public int colorIndex(int frame, int x, int y) {
        checkFrame(frame);
        if (x < 0 || x >= canvasWidth || y < 0 || y >= canvasHeight) {
            throw new IllegalArgumentException(
                    "像素坐标越界: frame="
                            + frame
                            + ", x="
                            + x
                            + ", y="
                            + y
                            + ", canvas="
                            + canvasWidth
                            + "x"
                            + canvasHeight);
        }
        return frames[frame].pixels[y * canvasWidth + x] & 0xFF;
    }

    /**
     * 读取一个 24 字节帧目录项。
     *
     * @param input 读取器
     * @return 原始目录项
     */
    private static RawFrame readDirectoryEntry(LittleEndianInput input) {
        int offsetX = input.readU16();
        int offsetY = input.readU16();
        int width = input.readU16();
        int height = input.readU16();
        int flags = input.readI32();
        int radarRed = input.readU8();
        int radarGreen = input.readU8();
        int radarBlue = input.readU8();
        input.readU8();
        input.readI32();
        long dataOffset = input.readU32();
        return new RawFrame(
                offsetX,
                offsetY,
                width,
                height,
                flags,
                radarRed,
                radarGreen,
                radarBlue,
                dataOffset);
    }

    /**
     * 按目录项解码一帧到公共画布。
     *
     * @param raw 目录项
     * @param bytes 整个文件
     * @param canvasWidth 画布宽
     * @param canvasHeight 画布高
     * @param index 帧下标，仅用于错误信息
     * @param id 资源标识，仅用于错误信息
     * @return 解码帧
     */
    private static Frame decodeFrame(
            RawFrame raw,
            AssetBytes bytes,
            int canvasWidth,
            int canvasHeight,
            int index,
            AssetId id) {
        byte[] canvas = new byte[canvasWidth * canvasHeight];
        if (raw.width == 0 || raw.height == 0 || raw.dataOffset == 0) {
            return new Frame(canvas);
        }
        if (raw.offsetX < 0
                || raw.offsetY < 0
                || raw.offsetX + raw.width > canvasWidth
                || raw.offsetY + raw.height > canvasHeight) {
            throw new AssetFormatException(
                    "第 "
                            + index
                            + " 帧的裁剪矩形 ("
                            + raw.offsetX
                            + ","
                            + raw.offsetY
                            + " "
                            + raw.width
                            + "x"
                            + raw.height
                            + ") 超出画布 "
                            + canvasWidth
                            + "x"
                            + canvasHeight
                            + "："
                            + id.name());
        }
        if (raw.dataOffset > bytes.size()) {
            throw new AssetFormatException(
                    "第 "
                            + index
                            + " 帧数据偏移 "
                            + raw.dataOffset
                            + " 超出文件长度 "
                            + bytes.size()
                            + "："
                            + id.name());
        }
        LittleEndianInput data = new LittleEndianInput(bytes);
        data.seek(toIntOffset(raw.dataOffset, index, id));
        boolean usesRle = (raw.flags & FLAG_USES_RLE) != 0;
        byte[] packed =
                usesRle
                        ? decodeRle(data, raw.width, raw.height, index, id)
                        : decodeRaw(data, raw.width, raw.height, index, id);
        blit(canvas, canvasWidth, packed, raw.width, raw.height, raw.offsetX, raw.offsetY);
        return new Frame(canvas);
    }

    /**
     * 读取未压缩的裁剪帧像素。
     *
     * @param input 位于像素数据起始处的读取器
     * @param width 裁剪宽
     * @param height 裁剪高
     * @param index 帧下标
     * @param id 资源标识
     * @return 裁剪像素
     */
    private static byte[] decodeRaw(
            LittleEndianInput input, int width, int height, int index, AssetId id) {
        int length = width * height;
        try {
            return input.readBytes(length);
        } catch (AssetFormatException exception) {
            throw new AssetFormatException("第 " + index + " 帧的未压缩像素被截断：" + id.name(), exception);
        }
    }

    /**
     * 解码按行存储的 RLE-Zero 数据。
     *
     * <p>每行以包含自身的 16 位长度字段开头；值为 0 的字节表示随后一个字节是透明像素的重复次数，其余字节为字面调色盘索引。
     *
     * @param input 位于压缩数据起始处的读取器
     * @param width 裁剪宽
     * @param height 裁剪高
     * @param index 帧下标
     * @param id 资源标识
     * @return 裁剪像素
     */
    private static byte[] decodeRle(
            LittleEndianInput input, int width, int height, int index, AssetId id) {
        byte[] packed = new byte[width * height];
        for (int y = 0; y < height; y++) {
            int lineLength;
            try {
                lineLength = input.readU16();
            } catch (AssetFormatException exception) {
                throw new AssetFormatException(
                        "第 " + index + " 帧第 " + y + " 行缺少长度字段：" + id.name(), exception);
            }
            if (lineLength < 2) {
                throw new AssetFormatException(
                        "第 " + index + " 帧第 " + y + " 行长度 " + lineLength + " 小于 2：" + id.name());
            }
            int remaining = lineLength - 2;
            int x = 0;
            while (remaining > 0) {
                int value;
                try {
                    value = input.readU8();
                } catch (AssetFormatException exception) {
                    throw new AssetFormatException(
                            "第 "
                                    + index
                                    + " 帧第 "
                                    + y
                                    + " 行在还剩 "
                                    + remaining
                                    + " 字节时被截断："
                                    + id.name(),
                            exception);
                }
                remaining--;
                if (value != 0) {
                    if (x >= width) {
                        throw new AssetFormatException(
                                "第 "
                                        + index
                                        + " 帧第 "
                                        + y
                                        + " 行的字面像素超出宽度 "
                                        + width
                                        + "："
                                        + id.name());
                    }
                    packed[y * width + x] = (byte) value;
                    x++;
                    continue;
                }
                if (remaining <= 0) {
                    throw new AssetFormatException(
                            "第 " + index + " 帧第 " + y + " 行的 RLE 零游程缺少计数：" + id.name());
                }
                int count;
                try {
                    count = input.readU8();
                } catch (AssetFormatException exception) {
                    throw new AssetFormatException(
                            "第 " + index + " 帧第 " + y + " 行的 RLE 零游程计数被截断：" + id.name(), exception);
                }
                remaining--;
                if (x + count > width) {
                    throw new AssetFormatException(
                            "第 "
                                    + index
                                    + " 帧第 "
                                    + y
                                    + " 行的透明游程 "
                                    + count
                                    + " 超出宽度 "
                                    + width
                                    + "："
                                    + id.name());
                }
                x += count;
            }
            if (x > width) {
                throw new AssetFormatException(
                        "第 "
                                + index
                                + " 帧第 "
                                + y
                                + " 行解码后宽度为 "
                                + x
                                + "，期望不超过 "
                                + width
                                + "："
                                + id.name());
            }
        }
        return packed;
    }

    /**
     * 把裁剪像素写入画布。
     *
     * @param canvas 画布
     * @param canvasWidth 画布宽
     * @param packed 裁剪像素
     * @param width 裁剪宽
     * @param height 裁剪高
     * @param offsetX 左上角 X
     * @param offsetY 左上角 Y
     */
    private static void blit(
            byte[] canvas,
            int canvasWidth,
            byte[] packed,
            int width,
            int height,
            int offsetX,
            int offsetY) {
        for (int y = 0; y < height; y++) {
            System.arraycopy(
                    packed, y * width, canvas, (offsetY + y) * canvasWidth + offsetX, width);
        }
    }

    /**
     * 把一帧画布编码为目录项和像素数据。
     *
     * @param pixels 画布像素
     * @param canvasWidth 画布宽
     * @param canvasHeight 画布高
     * @return 编码结果
     */
    private static EncodedFrame encodeFrame(byte[] pixels, int canvasWidth, int canvasHeight) {
        int minX = canvasWidth;
        int minY = canvasHeight;
        int maxX = -1;
        int maxY = -1;
        boolean hasTransparency = false;
        int redTotal = 0;
        int opaqueCount = 0;
        for (int y = 0; y < canvasHeight; y++) {
            for (int x = 0; x < canvasWidth; x++) {
                int index = pixels[y * canvasWidth + x] & 0xFF;
                if (index == 0) {
                    hasTransparency = true;
                    continue;
                }
                if (x < minX) {
                    minX = x;
                }
                if (y < minY) {
                    minY = y;
                }
                if (x > maxX) {
                    maxX = x;
                }
                if (y > maxY) {
                    maxY = y;
                }
                opaqueCount++;
                // 雷达色只作查看器提示，取不透明像素索引的平均值即可；真正的阵营色替换发生在渲染阶段。
                redTotal += index;
            }
        }
        if (maxX < minX) {
            return new EncodedFrame(0, 0, 0, 0, 0, 0, 0, 0, new byte[0]);
        }
        int width = maxX - minX + 1;
        int height = maxY - minY + 1;
        byte[] cropped = new byte[width * height];
        for (int y = 0; y < height; y++) {
            System.arraycopy(pixels, (minY + y) * canvasWidth + minX, cropped, y * width, width);
        }
        int flags = 0;
        if (hasTransparency) {
            flags |= FLAG_HAS_TRANSPARENCY;
        }
        byte[] raw = cropped;
        byte[] rle = hasTransparency ? encodeRle(cropped, width, height) : null;
        byte[] data = raw;
        if (rle != null && rle.length < raw.length) {
            data = rle;
            flags |= FLAG_USES_RLE;
        }
        int radar = opaqueCount == 0 ? 0 : redTotal / opaqueCount;
        return new EncodedFrame(minX, minY, width, height, flags, radar, radar, radar, data);
    }

    /**
     * 按行编码 RLE-Zero 数据。
     *
     * @param cropped 裁剪像素
     * @param width 宽
     * @param height 高
     * @return 压缩后的字节
     */
    private static byte[] encodeRle(byte[] cropped, int width, int height) {
        LittleEndianOutput output = new LittleEndianOutput(cropped.length + height * 2);
        for (int y = 0; y < height; y++) {
            LittleEndianOutput line = new LittleEndianOutput(width + 8);
            int zeroRun = 0;
            for (int x = 0; x <= width; x++) {
                boolean atEnd = x == width;
                int value = atEnd ? -1 : (cropped[y * width + x] & 0xFF);
                if (!atEnd && value == 0) {
                    zeroRun++;
                    if (zeroRun == 255) {
                        line.writeU8(0);
                        line.writeU8(255);
                        zeroRun = 0;
                    }
                    continue;
                }
                if (zeroRun > 0) {
                    line.writeU8(0);
                    line.writeU8(zeroRun);
                    zeroRun = 0;
                }
                if (!atEnd) {
                    line.writeU8(value);
                }
            }
            byte[] payload = line.toByteArray();
            output.writeU16(payload.length + 2);
            output.writeBytes(payload);
        }
        return output.toByteArray();
    }

    /**
     * 把无符号 32 位偏移转为非负 {@code int}。
     *
     * @param offset 偏移
     * @param index 帧下标
     * @param id 资源标识
     * @return 非负偏移
     */
    private static int toIntOffset(long offset, int index, AssetId id) {
        if (offset > Integer.MAX_VALUE) {
            throw new AssetFormatException("第 " + index + " 帧数据偏移过大: " + offset + "：" + id.name());
        }
        return (int) offset;
    }

    /**
     * 校验帧下标。
     *
     * @param frame 下标
     */
    private void checkFrame(int frame) {
        if (frame < 0 || frame >= frames.length) {
            throw new IllegalArgumentException("帧下标越界: " + frame + ", frameCount=" + frames.length);
        }
    }

    /**
     * 文件中的原始帧目录项。
     *
     * @param offsetX 裁剪左上角 X
     * @param offsetY 裁剪左上角 Y
     * @param width 裁剪宽
     * @param height 裁剪高
     * @param flags 标志
     * @param radarRed 雷达红
     * @param radarGreen 雷达绿
     * @param radarBlue 雷达蓝
     * @param dataOffset 数据偏移
     */
    private record RawFrame(
            int offsetX,
            int offsetY,
            int width,
            int height,
            int flags,
            int radarRed,
            int radarGreen,
            int radarBlue,
            long dataOffset) {}

    /** 已解码的一帧画布。 */
    private static final class Frame {
        private final byte[] pixels;

        /**
         * 保存像素数组的引用，调用方必须传入已复制或不被共享的缓冲。
         *
         * @param pixels 行优先的调色盘索引
         */
        private Frame(byte[] pixels) {
            this.pixels = pixels;
        }
    }

    /** 已编码、等待写出的一帧。 */
    private static final class EncodedFrame {
        private final int offsetX;
        private final int offsetY;
        private final int width;
        private final int height;
        private final int flags;
        private final int radarRed;
        private final int radarGreen;
        private final int radarBlue;
        private final byte[] data;

        /**
         * 保存一帧的目录字段与像素数据。
         *
         * @param offsetX 裁剪 X
         * @param offsetY 裁剪 Y
         * @param width 裁剪宽
         * @param height 裁剪高
         * @param flags 标志
         * @param radarRed 雷达红
         * @param radarGreen 雷达绿
         * @param radarBlue 雷达蓝
         * @param data 像素或压缩数据，空数组表示空帧
         */
        private EncodedFrame(
                int offsetX,
                int offsetY,
                int width,
                int height,
                int flags,
                int radarRed,
                int radarGreen,
                int radarBlue,
                byte[] data) {
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.width = width;
            this.height = height;
            this.flags = flags;
            this.radarRed = radarRed;
            this.radarGreen = radarGreen;
            this.radarBlue = radarBlue;
            this.data = data;
        }
    }
}
