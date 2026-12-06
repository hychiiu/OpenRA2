package org.openra2.assets.tmp;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.assets.io.LittleEndianOutput;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/**
 * 已解析的 TS/RA2 TMP 地形模板。
 *
 * <p>文件头为 16 字节：横向图块数、纵向图块数、单个图块像素宽、单个图块像素高。RA2 单元格为 60×30，TS 为 48×24。随后是 {@code tilesX * tilesY}
 * 个小端 32 位偏移，0 表示该网格位置没有图块。每个非空图块以 52 字节图块头开始，然后是菱形打包的主体像素，再按标志位可选地跟 Z
 * 数据与矩形附加图形。原版编码器在未使用的附加图形字段里常填 {@code 0xCDCDCDCD}；没有附加图形标志时把这些值视为 0。
 */
public final class TmpFile {

    /** 文件头长度。 */
    public static final int FILE_HEADER_SIZE = 16;

    /** 单个图块头长度。 */
    public static final int TILE_HEADER_SIZE = 52;

    /** 图块含附加图形时置位。 */
    public static final int FLAG_HAS_EXTRA = 0x01;

    /** 图块含每像素高度数据时置位。 */
    public static final int FLAG_HAS_Z_DATA = 0x02;

    /** 允许的最大网格边长。 */
    private static final int MAX_GRID_EDGE = 256;

    /** 允许的最大单元格边长。 */
    private static final int MAX_TILE_EDGE = 256;

    /** 允许的最大附加图形面积。 */
    private static final int MAX_EXTRA_AREA = 256 * 256;

    private final AssetId id;
    private final int tilesX;
    private final int tilesY;
    private final int tileWidth;
    private final int tileHeight;
    private final TmpTile[][] grid;

    /**
     * 从资源字节解析 TMP 模板。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param bytes 文件字节，不得为 {@code null}
     * @return 解析结果，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws AssetFormatException 若头部、偏移表或图块数据不合法
     */
    public static TmpFile parse(AssetId id, AssetBytes bytes) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() < FILE_HEADER_SIZE) {
            throw new AssetFormatException("TMP 文件过短，无法容纳 16 字节头部：" + id.name());
        }
        LittleEndianInput input = new LittleEndianInput(bytes);
        long tilesXValue = input.readU32();
        long tilesYValue = input.readU32();
        long tileWidthValue = input.readU32();
        long tileHeightValue = input.readU32();
        int tilesX = toCount(tilesXValue, "横向图块数", id);
        int tilesY = toCount(tilesYValue, "纵向图块数", id);
        int tileWidth = toCount(tileWidthValue, "图块宽度", id);
        int tileHeight = toCount(tileHeightValue, "图块高度", id);
        if (tilesX > MAX_GRID_EDGE || tilesY > MAX_GRID_EDGE) {
            throw new AssetFormatException(
                    "TMP 网格过大: "
                            + tilesX
                            + "x"
                            + tilesY
                            + "，上限为 "
                            + MAX_GRID_EDGE
                            + "："
                            + id.name());
        }
        try {
            IsoDiamondLayout.packedLength(tileWidth, tileHeight);
        } catch (IllegalArgumentException exception) {
            throw new AssetFormatException(
                    "不支持的 TMP 图块尺寸 " + tileWidth + "x" + tileHeight + "：" + id.name(), exception);
        }
        if (tileWidth > MAX_TILE_EDGE || tileHeight > MAX_TILE_EDGE) {
            throw new AssetFormatException(
                    "TMP 图块尺寸超出上限 "
                            + MAX_TILE_EDGE
                            + ": "
                            + tileWidth
                            + "x"
                            + tileHeight
                            + "："
                            + id.name());
        }
        int tileCount = tilesX * tilesY;
        int tableEnd = FILE_HEADER_SIZE + tileCount * 4;
        if (bytes.size() < tableEnd) {
            throw new AssetFormatException(
                    "TMP 偏移表被截断，需要 " + tableEnd + " 字节，实际为 " + bytes.size() + "：" + id.name());
        }
        long[] offsets = new long[tileCount];
        for (int i = 0; i < tileCount; i++) {
            offsets[i] = input.readU32();
        }
        TmpTile[][] grid = new TmpTile[tilesY][tilesX];
        for (int index = 0; index < tileCount; index++) {
            if (offsets[index] == 0) {
                continue;
            }
            if (offsets[index] > bytes.size() - TILE_HEADER_SIZE) {
                throw new AssetFormatException(
                        "第 " + index + " 个图块偏移 " + offsets[index] + " 超出文件范围：" + id.name());
            }
            int tileEndOffset = bytes.size();
            for (int other = 0; other < tileCount; other++) {
                long candidate = offsets[other];
                if (candidate > offsets[index] && candidate < tileEndOffset) {
                    tileEndOffset = (int) candidate;
                }
            }
            int column = index % tilesX;
            int row = index / tilesX;
            input.seek((int) offsets[index]);
            grid[row][column] =
                    readTile(input, id, column, row, tileWidth, tileHeight, tileEndOffset);
        }
        return new TmpFile(id, tilesX, tilesY, tileWidth, tileHeight, grid);
    }

    /**
     * 用网格中的图块构造模板。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param tilesX 横向图块数，必须为正
     * @param tilesY 纵向图块数，必须为正
     * @param tileWidth 单元格宽度
     * @param tileHeight 单元格高度
     * @param tiles 非空图块列表，不得为 {@code null}；同一网格位置不得重复
     * @return 模板，永不为 {@code null}
     * @throws NullPointerException 若 {@code id}、{@code tiles} 或其中元素为 {@code null}
     * @throws IllegalArgumentException 若尺寸、位置或图块画布不匹配
     */
    public static TmpFile ofTiles(
            AssetId id,
            int tilesX,
            int tilesY,
            int tileWidth,
            int tileHeight,
            List<TmpTile> tiles) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tiles, "tiles");
        if (tilesX <= 0 || tilesY <= 0) {
            throw new IllegalArgumentException("网格尺寸必须为正: " + tilesX + "x" + tilesY);
        }
        IsoDiamondLayout.packedLength(tileWidth, tileHeight);
        TmpTile[][] grid = new TmpTile[tilesY][tilesX];
        for (TmpTile tile : tiles) {
            Objects.requireNonNull(tile, "tile");
            if (tile.width() != tileWidth || tile.height() != tileHeight) {
                throw new IllegalArgumentException(
                        "图块 "
                                + tile.id().name()
                                + " 的尺寸为 "
                                + tile.width()
                                + "x"
                                + tile.height()
                                + "，与模板 "
                                + tileWidth
                                + "x"
                                + tileHeight
                                + " 不一致");
            }
            if (tile.column() >= tilesX || tile.row() >= tilesY) {
                throw new IllegalArgumentException(
                        "图块 "
                                + tile.id().name()
                                + " 的位置 "
                                + tile.column()
                                + ","
                                + tile.row()
                                + " 超出网格 "
                                + tilesX
                                + "x"
                                + tilesY);
            }
            if (grid[tile.row()][tile.column()] != null) {
                throw new IllegalArgumentException(
                        "网格位置 " + tile.column() + "," + tile.row() + " 重复");
            }
            grid[tile.row()][tile.column()] = tile;
        }
        return new TmpFile(id, tilesX, tilesY, tileWidth, tileHeight, grid);
    }

    /**
     * 把本模板编码为 TMP 文件字节。
     *
     * @return 文件字节，永不为 {@code null}
     */
    public AssetBytes toAssetBytes() {
        int tileCount = tilesX * tilesY;
        int tableEnd = FILE_HEADER_SIZE + tileCount * 4;
        LittleEndianOutput[] encoded = new LittleEndianOutput[tileCount];
        int[] sizes = new int[tileCount];
        int cursor = tableEnd;
        int[] offsets = new int[tileCount];
        for (int index = 0; index < tileCount; index++) {
            TmpTile tile = grid[index / tilesX][index % tilesX];
            if (tile == null) {
                continue;
            }
            LittleEndianOutput tileBytes = encodeTile(tile, tileWidth, tileHeight);
            encoded[index] = tileBytes;
            sizes[index] = tileBytes.size();
            offsets[index] = cursor;
            cursor += sizes[index];
        }
        LittleEndianOutput output = new LittleEndianOutput(cursor);
        output.writeU32(tilesX);
        output.writeU32(tilesY);
        output.writeU32(tileWidth);
        output.writeU32(tileHeight);
        for (int index = 0; index < tileCount; index++) {
            output.writeU32(encoded[index] == null ? 0 : offsets[index]);
        }
        for (int index = 0; index < tileCount; index++) {
            if (encoded[index] != null) {
                output.writeBytes(encoded[index].toByteArray());
            }
        }
        return new AssetBytes(output.toByteArray());
    }

    /**
     * 返回模板的逻辑标识。
     *
     * @return 逻辑标识，永不为 {@code null}
     */
    public AssetId id() {
        return id;
    }

    /**
     * 返回横向图块数。
     *
     * @return 列数，恒为正
     */
    public int tilesX() {
        return tilesX;
    }

    /**
     * 返回纵向图块数。
     *
     * @return 行数，恒为正
     */
    public int tilesY() {
        return tilesY;
    }

    /**
     * 返回单元格宽度。
     *
     * @return 宽度，恒为正
     */
    public int tileWidth() {
        return tileWidth;
    }

    /**
     * 返回单元格高度。
     *
     * @return 高度，恒为正
     */
    public int tileHeight() {
        return tileHeight;
    }

    /**
     * 按网格位置查找图块。
     *
     * @param column 列，必须位于 {@code [0, tilesX())}
     * @param row 行，必须位于 {@code [0, tilesY())}
     * @return 若该位置有图块则返回图块，否则为空
     * @throws IllegalArgumentException 若坐标越界
     */
    public Optional<TmpTile> tileAt(int column, int row) {
        if (column < 0 || column >= tilesX || row < 0 || row >= tilesY) {
            throw new IllegalArgumentException(
                    "网格坐标越界: " + column + "," + row + ", size=" + tilesX + "x" + tilesY);
        }
        return Optional.ofNullable(grid[row][column]);
    }

    /**
     * 返回全部非空图块，按行优先、从左到右的稳定顺序。
     *
     * @return 图块列表，永不为 {@code null}
     */
    public List<TmpTile> tiles() {
        List<TmpTile> list = new ArrayList<>();
        for (int row = 0; row < tilesY; row++) {
            for (int column = 0; column < tilesX; column++) {
                TmpTile tile = grid[row][column];
                if (tile != null) {
                    list.add(tile);
                }
            }
        }
        return List.copyOf(list);
    }

    /**
     * 使用解码后的图块网格构造 TMP 文件实例。
     *
     * @param id 资产标识
     * @param tilesX 水平方向图块列数
     * @param tilesY 垂直方向图块行数
     * @param tileWidth 单个图块宽度（像素）
     * @param tileHeight 单个图块高度（像素）
     * @param grid 按行列排列的图块二维数组
     */
    private TmpFile(
            AssetId id, int tilesX, int tilesY, int tileWidth, int tileHeight, TmpTile[][] grid) {
        this.id = id;
        this.tilesX = tilesX;
        this.tilesY = tilesY;
        this.tileWidth = tileWidth;
        this.tileHeight = tileHeight;
        this.grid = grid;
    }

    /**
     * 从当前偏移读取一个图块。
     *
     * @param input 读取器
     * @param fileId 文件标识
     * @param column 列
     * @param row 行
     * @param tileWidth 单元格宽
     * @param tileHeight 单元格高
     * @param tileEndOffset 当前图块允许读取的结束偏移（字节）
     * @return 图块
     */
    private static TmpTile readTile(
            LittleEndianInput input,
            AssetId fileId,
            int column,
            int row,
            int tileWidth,
            int tileHeight,
            int tileEndOffset) {
        int cellX = input.readI32();
        int cellY = input.readI32();
        input.readU32();
        input.readU32();
        long extraZOffset = input.readU32();
        int extraX = input.readI32();
        int extraY = input.readI32();
        int extraWidth = input.readI32();
        int extraHeight = input.readI32();
        int flags = input.readI32();
        int heightLevel = input.readU8();
        int landType = input.readU8();
        int slopeType = input.readU8();
        int radarLeftRed = input.readU8();
        int radarLeftGreen = input.readU8();
        int radarLeftBlue = input.readU8();
        int radarRightRed = input.readU8();
        int radarRightGreen = input.readU8();
        int radarRightBlue = input.readU8();
        input.skip(3);
        boolean hasExtra = (flags & FLAG_HAS_EXTRA) != 0;
        boolean hasZ = (flags & FLAG_HAS_Z_DATA) != 0;
        if (hasExtra) {
            if (extraWidth <= 0 || extraHeight <= 0) {
                throw new AssetFormatException(
                        "图块 "
                                + column
                                + ","
                                + row
                                + " 声明了附加图形，但尺寸为 "
                                + extraWidth
                                + "x"
                                + extraHeight
                                + "："
                                + fileId.name());
            }
            long extraArea = (long) extraWidth * (long) extraHeight;
            if (extraArea > MAX_EXTRA_AREA) {
                throw new AssetFormatException(
                        "图块 "
                                + column
                                + ","
                                + row
                                + " 的附加图形面积过大: "
                                + extraWidth
                                + "x"
                                + extraHeight
                                + "："
                                + fileId.name());
            }
        } else {
            // 原版 TMP 常用 0xCDCDCDCD 填充未使用的附加图形字段。
            extraX = 0;
            extraY = 0;
            extraWidth = 0;
            extraHeight = 0;
        }
        int packedLength = IsoDiamondLayout.packedLength(tileWidth, tileHeight);
        byte[] packed;
        try {
            packed = input.readBytes(packedLength);
        } catch (AssetFormatException exception) {
            throw new AssetFormatException(
                    "图块 " + column + "," + row + " 的菱形像素被截断：" + fileId.name(), exception);
        }
        byte[] zData = null;
        if (hasZ) {
            try {
                zData = input.readBytes(packedLength);
            } catch (AssetFormatException exception) {
                throw new AssetFormatException(
                        "图块 " + column + "," + row + " 的 Z 数据被截断：" + fileId.name(), exception);
            }
        }
        byte[] extraPixels = null;
        if (hasExtra) {
            try {
                extraPixels = input.readBytes(extraWidth * extraHeight);
            } catch (AssetFormatException exception) {
                throw new AssetFormatException(
                        "图块 " + column + "," + row + " 的附加图形被截断：" + fileId.name(), exception);
            }
        }
        byte[] extraZData = null;
        if (hasExtra && hasZ) {
            int extraSize = extraWidth * extraHeight;
            boolean declaredExtraZ = extraZOffset != 0L && extraZOffset != 0xCDCDCDCDL;
            if (declaredExtraZ || tileEndOffset - input.position() >= extraSize) {
                try {
                    extraZData = input.readBytes(extraSize);
                } catch (AssetFormatException exception) {
                    throw new AssetFormatException(
                            "图块 " + column + "," + row + " 的附加 Z 数据被截断：" + fileId.name(),
                            exception);
                }
            }
        }
        byte[] rectangle = IsoDiamondLayout.unpack(packed, tileWidth, tileHeight);
        AssetId tileId = AssetId.of(AssetKind.TMP, fileId.name() + "#" + column + "," + row);
        return new TmpTile(
                tileId,
                column,
                row,
                tileWidth,
                tileHeight,
                cellX,
                cellY,
                extraX,
                extraY,
                hasExtra ? extraWidth : 0,
                hasExtra ? extraHeight : 0,
                flags,
                heightLevel,
                landType,
                slopeType,
                radarLeftRed,
                radarLeftGreen,
                radarLeftBlue,
                radarRightRed,
                radarRightGreen,
                radarRightBlue,
                rectangle,
                extraPixels,
                zData,
                extraZData);
    }

    /**
     * 把一个图块编码为头和数据。
     *
     * @param tile 图块
     * @param tileWidth 单元格宽
     * @param tileHeight 单元格高
     * @return 写出器
     */
    private static LittleEndianOutput encodeTile(TmpTile tile, int tileWidth, int tileHeight) {
        byte[] packed = IsoDiamondLayout.pack(tile.pixels(), tileWidth, tileHeight);
        byte[] extra = tile.extraPixels().orElse(null);
        byte[] zData = tile.zData().orElse(null);
        byte[] extraZData = tile.extraZData().orElse(null);
        if (extraZData != null && zData == null) {
            zData = new byte[packed.length];
        }
        int flags = tile.flags() & ~(FLAG_HAS_EXTRA | FLAG_HAS_Z_DATA);
        if (extra != null) {
            flags |= FLAG_HAS_EXTRA;
        }
        if (zData != null) {
            flags |= FLAG_HAS_Z_DATA;
        }
        int dataOffset = TILE_HEADER_SIZE;
        int zOffset = 0;
        int extraOffset = 0;
        int extraZOffset = 0;
        if (zData != null) {
            zOffset = dataOffset + packed.length;
            if (extra != null) {
                extraOffset = zOffset + zData.length;
                if (extraZData != null) {
                    extraZOffset = extraOffset + extra.length;
                }
            }
        } else if (extra != null) {
            extraOffset = dataOffset + packed.length;
        }
        LittleEndianOutput output = new LittleEndianOutput(TILE_HEADER_SIZE + packed.length + 16);
        output.writeI32(tile.cellX());
        output.writeI32(tile.cellY());
        output.writeU32(extraOffset);
        output.writeU32(zOffset);
        output.writeU32(extraZOffset);
        output.writeI32(tile.extraX());
        output.writeI32(tile.extraY());
        output.writeI32(tile.extraWidth());
        output.writeI32(tile.extraHeight());
        output.writeI32(flags);
        output.writeU8(tile.heightLevel());
        output.writeU8(tile.landType());
        output.writeU8(tile.slopeType());
        output.writeU8(tile.radarLeftRed());
        output.writeU8(tile.radarLeftGreen());
        output.writeU8(tile.radarLeftBlue());
        output.writeU8(tile.radarRightRed());
        output.writeU8(tile.radarRightGreen());
        output.writeU8(tile.radarRightBlue());
        output.writeU8(0);
        output.writeU8(0);
        output.writeU8(0);
        output.writeBytes(packed);
        if (zData != null) {
            output.writeBytes(zData);
        }
        if (extra != null) {
            output.writeBytes(extra);
        }
        if (extraZData != null) {
            output.writeBytes(extraZData);
        }
        return output;
    }

    /**
     * 把无符号 32 位计数转为正 {@code int}。
     *
     * @param value 原值
     * @param label 字段名
     * @param id 资源标识
     * @return 正整数
     */
    private static int toCount(long value, String label, AssetId id) {
        if (value <= 0 || value > Integer.MAX_VALUE) {
            throw new AssetFormatException(label + " 必须为正，实际为 " + value + "：" + id.name());
        }
        return (int) value;
    }
}
