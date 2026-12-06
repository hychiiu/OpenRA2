package org.openra2.assets.tmp;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.AssetId;

/**
 * TMP 文件中的一个等距地形图块。
 *
 * <p>{@link #width()} 与 {@link #height()} 是单元格画布尺寸（RA2 为 60×30）。附加图形可能延伸到画布之外，需通过 {@link
 * #extraPixels()} 等访问器读取，而不是 {@link #colorIndex(int, int)}。
 */
public final class TmpTile implements TerrainTile {

    private final AssetId id;
    private final int column;
    private final int row;
    private final int width;
    private final int height;
    private final int cellX;
    private final int cellY;
    private final int extraX;
    private final int extraY;
    private final int extraWidth;
    private final int extraHeight;
    private final int flags;
    private final int heightLevel;
    private final int landType;
    private final int slopeType;
    private final int radarLeftRed;
    private final int radarLeftGreen;
    private final int radarLeftBlue;
    private final int radarRightRed;
    private final int radarRightGreen;
    private final int radarRightBlue;
    private final byte[] pixels;
    private final byte[] extraPixels;
    private final byte[] zData;
    private final byte[] extraZData;

    /**
     * 构造一个不可变图块。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param column 网格列，必须为非负
     * @param row 网格行，必须为非负
     * @param width 单元格宽度，必须为正
     * @param height 单元格高度，必须为正
     * @param cellX 图块在模板中的 X
     * @param cellY 图块在模板中的 Y
     * @param extraX 附加图形 X
     * @param extraY 附加图形 Y
     * @param extraWidth 附加图形宽度，必须为非负
     * @param extraHeight 附加图形高度，必须为非负
     * @param flags 标志位
     * @param heightLevel 地形高度
     * @param landType 地表类型
     * @param slopeType 坡度类型
     * @param radarLeftRed 雷达左上红色，位于 {@code [0, 255]}
     * @param radarLeftGreen 雷达左上绿色
     * @param radarLeftBlue 雷达左上蓝色
     * @param radarRightRed 雷达右下红色
     * @param radarRightGreen 雷达右下绿色
     * @param radarRightBlue 雷达右下蓝色
     * @param pixels 单元格矩形像素，长度必须为 {@code width * height}，不得为 {@code null}
     * @param extraPixels 附加图形像素；没有时为 {@code null}
     * @param zData 每菱形像素的高度；没有时为 {@code null}
     * @throws NullPointerException 若 {@code id} 或 {@code pixels} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸、长度或颜色分量不合法
     */
    public TmpTile(
            AssetId id,
            int column,
            int row,
            int width,
            int height,
            int cellX,
            int cellY,
            int extraX,
            int extraY,
            int extraWidth,
            int extraHeight,
            int flags,
            int heightLevel,
            int landType,
            int slopeType,
            int radarLeftRed,
            int radarLeftGreen,
            int radarLeftBlue,
            int radarRightRed,
            int radarRightGreen,
            int radarRightBlue,
            byte[] pixels,
            byte[] extraPixels,
            byte[] zData) {
        this(
                id,
                column,
                row,
                width,
                height,
                cellX,
                cellY,
                extraX,
                extraY,
                extraWidth,
                extraHeight,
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
                pixels,
                extraPixels,
                zData,
                null);
    }

    /**
     * 构造一个可同时携带附加图形 Z 数据的不可变图块。
     *
     * @param id 逻辑标识，不得为 {@code null}
     * @param column 网格列，必须为非负
     * @param row 网格行，必须为非负
     * @param width 单元格宽度，必须为正
     * @param height 单元格高度，必须为正
     * @param cellX 图块在模板中的 X
     * @param cellY 图块在模板中的 Y
     * @param extraX 附加图形 X
     * @param extraY 附加图形 Y
     * @param extraWidth 附加图形宽度，必须为非负
     * @param extraHeight 附加图形高度，必须为非负
     * @param flags 标志位
     * @param heightLevel 地形高度
     * @param landType 地表类型
     * @param slopeType 坡度类型
     * @param radarLeftRed 雷达左上红色，位于 {@code [0, 255]}
     * @param radarLeftGreen 雷达左上绿色
     * @param radarLeftBlue 雷达左上蓝色
     * @param radarRightRed 雷达右下红色
     * @param radarRightGreen 雷达右下绿色
     * @param radarRightBlue 雷达右下蓝色
     * @param pixels 单元格矩形像素，长度必须为 {@code width * height}，不得为 {@code null}
     * @param extraPixels 附加图形像素；没有时为 {@code null}
     * @param zData 每菱形像素的高度；没有时为 {@code null}
     * @param extraZData 每附加图形像素的高度；没有时为 {@code null}
     * @throws NullPointerException 若 {@code id} 或 {@code pixels} 为 {@code null}
     * @throws IllegalArgumentException 若尺寸、长度或颜色分量不合法
     */
    public TmpTile(
            AssetId id,
            int column,
            int row,
            int width,
            int height,
            int cellX,
            int cellY,
            int extraX,
            int extraY,
            int extraWidth,
            int extraHeight,
            int flags,
            int heightLevel,
            int landType,
            int slopeType,
            int radarLeftRed,
            int radarLeftGreen,
            int radarLeftBlue,
            int radarRightRed,
            int radarRightGreen,
            int radarRightBlue,
            byte[] pixels,
            byte[] extraPixels,
            byte[] zData,
            byte[] extraZData) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(pixels, "pixels");
        if (column < 0 || row < 0) {
            throw new IllegalArgumentException("网格坐标不能为负: " + column + "," + row);
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("图块尺寸必须为正: " + width + "x" + height);
        }
        if (extraWidth < 0 || extraHeight < 0) {
            throw new IllegalArgumentException("附加图形尺寸不能为负: " + extraWidth + "x" + extraHeight);
        }
        if (pixels.length != width * height) {
            throw new IllegalArgumentException(
                    "像素长度应为 " + (width * height) + "，实际为 " + pixels.length);
        }
        if (extraPixels != null && extraPixels.length != extraWidth * extraHeight) {
            throw new IllegalArgumentException(
                    "附加像素长度应为 " + (extraWidth * extraHeight) + "，实际为 " + extraPixels.length);
        }
        if (zData != null && zData.length != IsoDiamondLayout.packedLength(width, height)) {
            throw new IllegalArgumentException(
                    "Z 数据长度应为 "
                            + IsoDiamondLayout.packedLength(width, height)
                            + "，实际为 "
                            + zData.length);
        }
        if (extraZData != null) {
            if (extraPixels == null) {
                throw new IllegalArgumentException("没有附加图形时不能提供附加 Z 数据");
            }
            if (extraZData.length != extraWidth * extraHeight) {
                throw new IllegalArgumentException(
                        "附加 Z 数据长度应为 " + (extraWidth * extraHeight) + "，实际为 " + extraZData.length);
            }
        }
        this.id = id;
        this.column = column;
        this.row = row;
        this.width = width;
        this.height = height;
        this.cellX = cellX;
        this.cellY = cellY;
        this.extraX = extraX;
        this.extraY = extraY;
        this.extraWidth = extraWidth;
        this.extraHeight = extraHeight;
        this.flags = flags;
        this.heightLevel = heightLevel;
        this.landType = landType;
        this.slopeType = slopeType;
        this.radarLeftRed = requireChannel("radarLeftRed", radarLeftRed);
        this.radarLeftGreen = requireChannel("radarLeftGreen", radarLeftGreen);
        this.radarLeftBlue = requireChannel("radarLeftBlue", radarLeftBlue);
        this.radarRightRed = requireChannel("radarRightRed", radarRightRed);
        this.radarRightGreen = requireChannel("radarRightGreen", radarRightGreen);
        this.radarRightBlue = requireChannel("radarRightBlue", radarRightBlue);
        this.pixels = pixels.clone();
        this.extraPixels = extraPixels == null ? null : extraPixels.clone();
        this.zData = zData == null ? null : zData.clone();
        this.extraZData = extraZData == null ? null : extraZData.clone();
    }

    @Override
    public AssetId id() {
        return id;
    }

    /**
     * 返回该图块在文件网格中的列下标。
     *
     * @return 列，恒为非负
     */
    public int column() {
        return column;
    }

    /**
     * 返回该图块在文件网格中的行下标。
     *
     * @return 行，恒为非负
     */
    public int row() {
        return row;
    }

    /**
     * 复制本图块到新的网格位置，像素与附加数据保持不变。
     *
     * @param newId 新的逻辑标识，不得为 {@code null}
     * @param newColumn 新的列下标，必须为非负
     * @param newRow 新的行下标，必须为非负
     * @return 新图块，永不为 {@code null}
     * @throws NullPointerException 若 {@code newId} 为 {@code null}
     * @throws IllegalArgumentException 若坐标为负
     */
    public TmpTile relocatedTo(AssetId newId, int newColumn, int newRow) {
        return new TmpTile(
                newId,
                newColumn,
                newRow,
                width,
                height,
                newColumn,
                newRow,
                extraX,
                extraY,
                extraWidth,
                extraHeight,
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
                pixels,
                extraPixels,
                zData,
                extraZData);
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }

    /**
     * 返回图块在模板坐标系中的 X。
     *
     * @return X 坐标
     */
    public int cellX() {
        return cellX;
    }

    /**
     * 返回图块在模板坐标系中的 Y。
     *
     * @return Y 坐标
     */
    public int cellY() {
        return cellY;
    }

    /**
     * 返回附加图形左上角 X。
     *
     * @return X 坐标
     */
    public int extraX() {
        return extraX;
    }

    /**
     * 返回附加图形左上角 Y。
     *
     * @return Y 坐标
     */
    public int extraY() {
        return extraY;
    }

    /**
     * 返回附加图形宽度。
     *
     * @return 宽度，恒为非负
     */
    public int extraWidth() {
        return extraWidth;
    }

    /**
     * 返回附加图形高度。
     *
     * @return 高度，恒为非负
     */
    public int extraHeight() {
        return extraHeight;
    }

    /**
     * 返回原始标志位。
     *
     * @return 标志
     */
    public int flags() {
        return flags;
    }

    /**
     * 判断是否带有附加图形。
     *
     * @return 若存在附加像素返回 {@code true}
     */
    public boolean hasExtraGraphics() {
        return extraPixels != null;
    }

    /**
     * 判断是否带有每像素高度数据。
     *
     * @return 若存在 Z 数据返回 {@code true}
     */
    public boolean hasZData() {
        return zData != null;
    }

    /**
     * 判断是否带有附加图形的每像素高度数据。
     *
     * @return 若存在附加 Z 数据返回 {@code true}
     */
    public boolean hasExtraZData() {
        return extraZData != null;
    }

    /**
     * 返回地形高度档位。
     *
     * @return 高度
     */
    public int heightLevel() {
        return heightLevel;
    }

    /**
     * 返回地表类型编号。
     *
     * @return 类型
     */
    public int landType() {
        return landType;
    }

    /**
     * 返回坡度类型编号。
     *
     * @return 类型
     */
    public int slopeType() {
        return slopeType;
    }

    /**
     * 返回雷达左上颜色的红色分量。
     *
     * @return 位于 {@code [0, 255]}
     */
    public int radarLeftRed() {
        return radarLeftRed;
    }

    /**
     * 返回雷达左上颜色的绿色分量。
     *
     * @return 位于 {@code [0, 255]}
     */
    public int radarLeftGreen() {
        return radarLeftGreen;
    }

    /**
     * 返回雷达左上颜色的蓝色分量。
     *
     * @return 位于 {@code [0, 255]}
     */
    public int radarLeftBlue() {
        return radarLeftBlue;
    }

    /**
     * 返回雷达右下颜色的红色分量。
     *
     * @return 位于 {@code [0, 255]}
     */
    public int radarRightRed() {
        return radarRightRed;
    }

    /**
     * 返回雷达右下颜色的绿色分量。
     *
     * @return 位于 {@code [0, 255]}
     */
    public int radarRightGreen() {
        return radarRightGreen;
    }

    /**
     * 返回雷达右下颜色的蓝色分量。
     *
     * @return 位于 {@code [0, 255]}
     */
    public int radarRightBlue() {
        return radarRightBlue;
    }

    @Override
    public int colorIndex(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IllegalArgumentException(
                    "像素坐标越界: x=" + x + ", y=" + y + ", size=" + width + "x" + height);
        }
        return pixels[y * width + x] & 0xFF;
    }

    /**
     * 返回单元格矩形像素的副本。
     *
     * @return 像素数组，永不为 {@code null}
     */
    public byte[] pixels() {
        return pixels.clone();
    }

    /**
     * 返回附加图形像素的副本。
     *
     * @return 若存在附加图形则为像素数组，否则为空
     */
    public Optional<byte[]> extraPixels() {
        return extraPixels == null ? Optional.empty() : Optional.of(extraPixels.clone());
    }

    /**
     * 返回指定附加图形像素的调色盘索引。
     *
     * @param x 附加图形内的 X，必须位于 {@code [0, extraWidth())}
     * @param y 附加图形内的 Y，必须位于 {@code [0, extraHeight())}
     * @return 调色盘索引
     * @throws IllegalStateException 若本图块没有附加图形
     * @throws IllegalArgumentException 若坐标越界
     */
    public int extraColorIndex(int x, int y) {
        if (extraPixels == null) {
            throw new IllegalStateException("图块没有附加图形: " + id.name());
        }
        if (x < 0 || x >= extraWidth || y < 0 || y >= extraHeight) {
            throw new IllegalArgumentException(
                    "附加图形坐标越界: x=" + x + ", y=" + y + ", size=" + extraWidth + "x" + extraHeight);
        }
        return extraPixels[y * extraWidth + x] & 0xFF;
    }

    /**
     * 返回菱形打包的高度数据副本。
     *
     * @return 若存在 Z 数据则为字节数组，否则为空
     */
    public Optional<byte[]> zData() {
        return zData == null ? Optional.empty() : Optional.of(zData.clone());
    }

    /**
     * 返回附加图形的每像素高度数据副本。
     *
     * @return 若存在附加 Z 数据则为字节数组，否则为空
     */
    public Optional<byte[]> extraZData() {
        return extraZData == null ? Optional.empty() : Optional.of(extraZData.clone());
    }

    /**
     * 返回单元格菱形内指定像素的 Z 深度偏移（无符号 byte）。若无 Z 数据或坐标落在菱形外则返回 0。
     *
     * @param x 像素 X，必须位于 {@code [0, width())}
     * @param y 像素 Y，必须位于 {@code [0, height())}
     * @return 位于 {@code [0, 255]} 的深度偏移
     * @throws IllegalArgumentException 若坐标越界
     */
    public int zValue(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IllegalArgumentException(
                    "像素坐标越界: x=" + x + ", y=" + y + ", size=" + width + "x" + height);
        }
        if (zData == null) {
            return 0;
        }
        int packedIndex = IsoDiamondLayout.packedIndex(x, y, width, height);
        return packedIndex < 0 ? 0 : (zData[packedIndex] & 0xFF);
    }

    /**
     * 返回附加图形内指定像素的 Z 深度偏移（无符号 byte）。若没有附加 Z 数据则返回 0。
     *
     * @param x 附加图形内 X，必须位于 {@code [0, extraWidth())}
     * @param y 附加图形内 Y，必须位于 {@code [0, extraHeight())}
     * @return 位于 {@code [0, 255]} 的深度偏移
     * @throws IllegalStateException 若本图块没有附加图形
     * @throws IllegalArgumentException 若坐标越界
     */
    public int extraZValue(int x, int y) {
        if (extraPixels == null) {
            throw new IllegalStateException("图块没有附加图形: " + id.name());
        }
        if (x < 0 || x >= extraWidth || y < 0 || y >= extraHeight) {
            throw new IllegalArgumentException(
                    "附加图形坐标越界: x=" + x + ", y=" + y + ", size=" + extraWidth + "x" + extraHeight);
        }
        return extraZData == null ? 0 : (extraZData[y * extraWidth + x] & 0xFF);
    }

    /**
     * 校验颜色分量。
     *
     * @param label 参数名
     * @param value 分量
     * @return 原值
     */
    private static int requireChannel(String label, int value) {
        if (value < 0 || value > 255) {
            throw new IllegalArgumentException(label + " 超出 [0, 255]: " + value);
        }
        return value;
    }

    /**
     * 按标识与像素内容比较。
     *
     * @param obj 另一个对象，可以为 {@code null}
     * @return 当且仅当关键字段相同返回 {@code true}
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof TmpTile other)) {
            return false;
        }
        return id.equals(other.id)
                && column == other.column
                && row == other.row
                && width == other.width
                && height == other.height
                && Arrays.equals(pixels, other.pixels)
                && Arrays.equals(extraPixels, other.extraPixels)
                && Arrays.equals(zData, other.zData)
                && Arrays.equals(extraZData, other.extraZData);
    }

    /**
     * 返回基于标识、网格位置与像素的哈希码。
     *
     * @return 哈希码
     */
    @Override
    public int hashCode() {
        int result = Objects.hash(id, column, row, width, height);
        result = 31 * result + Arrays.hashCode(pixels);
        result = 31 * result + Arrays.hashCode(extraPixels);
        result = 31 * result + Arrays.hashCode(zData);
        result = 31 * result + Arrays.hashCode(extraZData);
        return result;
    }
}
