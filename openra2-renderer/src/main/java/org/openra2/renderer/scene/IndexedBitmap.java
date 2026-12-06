package org.openra2.renderer.scene;

import java.util.Arrays;
import java.util.Objects;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.tmp.IsoDiamondLayout;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.api.Camera;

/**
 * 一块调色盘索引位图，以及相对于锚点的左上角偏移与可选的每像素深度偏移。
 *
 * <p>地形图块的锚点是单元格菱形位图的左上角（宽×高画布的 (0, 0)）。若包含附加图形，位图会被扩大，{@link #originX()} 或 {@link #originY()}
 * 可能为负。地形图块携带 {@code zData}/{@code extraZData} 时，{@link #depthOffset(int, int)} 记录编码后的突出深度偏移（{@code
 * 0} 表示贴合平坦地表平面，{@code 1..255} 表示按 {@link Camera#CLASSIC_TILE_HEIGHT} 基准校准的 {@code zValue + 1}
 * 突出深度）。
 */
public final class IndexedBitmap {

    private final AtlasKey key;
    private final int originX;
    private final int originY;
    private final int width;
    private final int height;
    private final byte[] indices;
    private final byte[] depthOffsets;

    /**
     * 校验并构造不带像素深度偏移的位图。
     *
     * @param key 图集键，不得为 {@code null}
     * @param originX 位图左上角相对锚点的 X 偏移
     * @param originY 位图左上角相对锚点的 Y 偏移
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param indices 长度为 {@code width * height} 的行主序索引，不得为 {@code null}
     * @throws NullPointerException 若键或像素为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数或长度不匹配
     */
    public IndexedBitmap(
            AtlasKey key, int originX, int originY, int width, int height, byte[] indices) {
        this(key, originX, originY, width, height, indices, null);
    }

    /**
     * 校验并构造可携带每像素深度偏移的位图。
     *
     * @param key 图集键，不得为 {@code null}
     * @param originX 位图左上角相对锚点的 X 偏移
     * @param originY 位图左上角相对锚点的 Y 偏移
     * @param width 宽度，必须为正
     * @param height 高度，必须为正
     * @param indices 长度为 {@code width * height} 的行主序索引，不得为 {@code null}
     * @param depthOffsets 可选的每像素深度偏移（长度必须为 {@code width * height}）；无深度数据时为 {@code null}
     * @throws NullPointerException 若键或像素为 {@code null}
     * @throws IllegalArgumentException 若尺寸不是正数或数组长度不匹配
     */
    public IndexedBitmap(
            AtlasKey key,
            int originX,
            int originY,
            int width,
            int height,
            byte[] indices,
            byte[] depthOffsets) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(indices, "indices");
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("位图尺寸必须为正: " + width + "x" + height);
        }
        int expectedLength = width * height;
        if (indices.length != expectedLength) {
            throw new IllegalArgumentException(
                    "索引长度应为 " + expectedLength + "，实际为 " + indices.length);
        }
        if (depthOffsets != null && depthOffsets.length != expectedLength) {
            throw new IllegalArgumentException(
                    "深度偏移长度应为 " + expectedLength + "，实际为 " + depthOffsets.length);
        }
        this.key = key;
        this.originX = originX;
        this.originY = originY;
        this.width = width;
        this.height = height;
        this.indices = indices.clone();
        this.depthOffsets =
                depthOffsets == null || isAllZero(depthOffsets) ? null : depthOffsets.clone();
    }

    /**
     * 返回图集键。
     *
     * @return 键，永不为 {@code null}
     */
    public AtlasKey key() {
        return key;
    }

    /**
     * 返回位图左上角相对锚点的 X 偏移。
     *
     * @return X 偏移
     */
    public int originX() {
        return originX;
    }

    /**
     * 返回位图左上角相对锚点的 Y 偏移。
     *
     * @return Y 偏移
     */
    public int originY() {
        return originY;
    }

    /**
     * 返回宽度。
     *
     * @return 宽度，恒为正
     */
    public int width() {
        return width;
    }

    /**
     * 返回高度。
     *
     * @return 高度，恒为正
     */
    public int height() {
        return height;
    }

    /**
     * 读取指定像素的调色盘索引。
     *
     * @param x 像素 X，必须位于 {@code [0, width)}
     * @param y 像素 Y，必须位于 {@code [0, height)}
     * @return 索引，位于 {@code [0, 255]}
     * @throws IllegalArgumentException 若坐标越界
     */
    public int colorIndex(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IllegalArgumentException(
                    "像素坐标越界: " + x + "," + y + " 于 " + width + "x" + height);
        }
        return indices[y * width + x] & 0xFF;
    }

    /**
     * 判断本位图是否带有非零每像素深度偏移。
     *
     * @return 若存在深度偏移返回 {@code true}
     */
    public boolean hasDepthOffsets() {
        return depthOffsets != null;
    }

    /**
     * 读取指定像素的深度偏移（0 表示无额外深度偏移）。
     *
     * @param x 像素 X，必须位于 {@code [0, width)}
     * @param y 像素 Y，必须位于 {@code [0, height)}
     * @return 深度偏移，位于 {@code [0, 255]}
     * @throws IllegalArgumentException 若坐标越界
     */
    public int depthOffset(int x, int y) {
        if (x < 0 || x >= width || y < 0 || y >= height) {
            throw new IllegalArgumentException(
                    "像素坐标越界: " + x + "," + y + " 于 " + width + "x" + height);
        }
        return depthOffsets == null ? 0 : (depthOffsets[y * width + x] & 0xFF);
    }

    /**
     * 返回索引数组的防御性副本。
     *
     * @return 副本，永不为 {@code null}
     */
    public byte[] indicesCopy() {
        return indices.clone();
    }

    /**
     * 返回每像素深度偏移数组的防御性副本；若本位图不带深度偏移则返回全 0 数组。
     *
     * @return 长度为 {@code width * height} 的深度偏移副本，永不为 {@code null}
     */
    public byte[] depthOffsetsCopy() {
        return depthOffsets == null ? new byte[width * height] : depthOffsets.clone();
    }

    /**
     * 把位图索引逐行写入目标图集缓冲的指定位置，避免额外数组分配。
     *
     * @param destination 目标缓冲
     * @param destinationStride 目标缓冲行跨度（像素）
     * @param destinationX 目标左上角 X
     * @param destinationY 目标左上角 Y
     */
    void copyTo(byte[] destination, int destinationStride, int destinationX, int destinationY) {
        checkDestination(destination, destinationStride, destinationX, destinationY);
        for (int row = 0; row < height; row++) {
            System.arraycopy(
                    indices,
                    row * width,
                    destination,
                    (destinationY + row) * destinationStride + destinationX,
                    width);
        }
    }

    /**
     * 把每像素深度偏移逐行写入目标图集深度缓冲的指定位置；若本位图不带深度偏移则清零目标子矩形。
     *
     * @param destination 目标深度缓冲
     * @param destinationStride 目标缓冲行跨度（像素）
     * @param destinationX 目标左上角 X
     * @param destinationY 目标左上角 Y
     */
    void copyDepthTo(
            byte[] destination, int destinationStride, int destinationX, int destinationY) {
        checkDestination(destination, destinationStride, destinationX, destinationY);
        if (depthOffsets == null) {
            for (int row = 0; row < height; row++) {
                int dstRow = (destinationY + row) * destinationStride + destinationX;
                Arrays.fill(destination, dstRow, dstRow + width, (byte) 0);
            }
            return;
        }
        for (int row = 0; row < height; row++) {
            System.arraycopy(
                    depthOffsets,
                    row * width,
                    destination,
                    (destinationY + row) * destinationStride + destinationX,
                    width);
        }
    }

    /**
     * 把一帧精灵展开为索引位图。
     *
     * @param sprite 精灵，不得为 {@code null}
     * @param frame 帧下标
     * @return 位图，永不为 {@code null}
     * @throws NullPointerException 若 {@code sprite} 为 {@code null}
     * @throws IllegalArgumentException 若帧下标越界
     */
    public static IndexedBitmap fromSprite(ShpSprite sprite, int frame) {
        Objects.requireNonNull(sprite, "sprite");
        int width = sprite.width(frame);
        int height = sprite.height(frame);
        byte[] indices = new byte[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                indices[y * width + x] = (byte) sprite.colorIndex(frame, x, y);
            }
        }
        return new IndexedBitmap(AtlasKey.sprite(sprite.id(), frame), 0, 0, width, height, indices);
    }

    /**
     * 把一个地形图块（含可选附加图形与每像素 Z 数据）合成到一张索引位图中。附加图形按相对图块基座原点（{@code extra - cell}）对齐。
     *
     * @param tile 图块，不得为 {@code null}
     * @param tilesetId 模板标识，用作图集键，不得为 {@code null}
     * @return 位图，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static IndexedBitmap fromTile(TmpTile tile, AssetId tilesetId) {
        return fromTile(tile, tilesetId, false);
    }

    /**
     * 把一个地形图块合成到索引位图中；{@code extraOnly} 为真时只保留向上的立面附加图形，并按平坦地表基准平面剔除仅贴合地面的 {@code zData}/{@code
     * extraZData} 梯度，仅保留真正向上突出的悬崖/坡道深度偏移。
     *
     * @param tile 图块，不得为 {@code null}
     * @param tilesetId 模板标识，用作图集键，不得为 {@code null}
     * @param extraOnly 是否只画附加图形
     * @return 位图，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static IndexedBitmap fromTile(TmpTile tile, AssetId tilesetId, boolean extraOnly) {
        Objects.requireNonNull(tile, "tile");
        Objects.requireNonNull(tilesetId, "tilesetId");
        int relExtraX = tile.extraX() - tile.cellX();
        int relExtraY = tile.extraY() - tile.cellY();
        if (extraOnly) {
            int width = Math.max(1, tile.extraWidth());
            int height = Math.max(1, tile.extraHeight());
            byte[] extraIndices = new byte[width * height];
            boolean hasExtraZ = tile.hasExtraGraphics() && tile.hasExtraZData();
            byte[] extraDepths = hasExtraZ ? new byte[width * height] : null;
            if (tile.hasExtraGraphics()) {
                for (int y = 0; y < tile.extraHeight(); y++) {
                    for (int x = 0; x < tile.extraWidth(); x++) {
                        int color = tile.extraColorIndex(x, y);
                        if (color != 0) {
                            extraIndices[y * width + x] = (byte) color;
                            if (extraDepths != null) {
                                extraDepths[y * width + x] =
                                        (byte)
                                                encodeTerrainDepthOffset(
                                                        tile.height(),
                                                        relExtraY + y,
                                                        tile.extraZValue(x, y));
                            }
                        }
                    }
                }
            }
            return new IndexedBitmap(
                    AtlasKey.tileExtra(tilesetId, tile.column(), tile.row()),
                    relExtraX,
                    relExtraY,
                    width,
                    height,
                    extraIndices,
                    extraDepths);
        }
        int minX = 0;
        int minY = 0;
        int maxX = tile.width();
        int maxY = tile.height();
        if (tile.hasExtraGraphics()) {
            minX = Math.min(minX, relExtraX);
            minY = Math.min(minY, relExtraY);
            maxX = Math.max(maxX, relExtraX + tile.extraWidth());
            maxY = Math.max(maxY, relExtraY + tile.extraHeight());
        }
        int width = maxX - minX;
        int height = maxY - minY;
        byte[] indices = new byte[width * height];
        boolean hasBaseZ = tile.hasZData();
        boolean hasExtraZ = tile.hasExtraGraphics() && tile.hasExtraZData();
        byte[] depthOffsets = (hasBaseZ || hasExtraZ) ? new byte[width * height] : null;
        for (int y = 0; y < tile.height(); y++) {
            int span = IsoDiamondLayout.rowWidth(y, tile.width(), tile.height());
            int startX = IsoDiamondLayout.rowStartX(y, tile.width(), tile.height());
            for (int x = 0; x < span; x++) {
                int srcX = startX + x;
                int color = tile.colorIndex(srcX, y);
                if (color != 0) {
                    int destX = srcX - minX;
                    int destY = y - minY;
                    indices[destY * width + destX] = (byte) color;
                    if (depthOffsets != null && hasBaseZ) {
                        depthOffsets[destY * width + destX] =
                                (byte)
                                        encodeTerrainDepthOffset(
                                                tile.height(), y, tile.zValue(srcX, y));
                    }
                }
            }
        }
        if (tile.hasExtraGraphics()) {
            for (int y = 0; y < tile.extraHeight(); y++) {
                for (int x = 0; x < tile.extraWidth(); x++) {
                    int color = tile.extraColorIndex(x, y);
                    if (color != 0) {
                        int destX = relExtraX + x - minX;
                        int destY = relExtraY + y - minY;
                        indices[destY * width + destX] = (byte) color;
                        if (depthOffsets != null) {
                            depthOffsets[destY * width + destX] =
                                    (byte)
                                            (hasExtraZ
                                                    ? encodeTerrainDepthOffset(
                                                            tile.height(),
                                                            relExtraY + y,
                                                            tile.extraZValue(x, y))
                                                    : 0);
                        }
                    }
                }
            }
        }
        return new IndexedBitmap(
                AtlasKey.tile(tilesetId, tile.column(), tile.row()),
                minX,
                minY,
                width,
                height,
                indices,
                depthOffsets);
    }

    /**
     * 将 Westwood {@code TMP.zData}/{@code extraZData} 编码为图集 G 通道深度偏移。
     *
     * <p>Westwood TMP 中的 {@code zData} 表示朝屏幕内侧的深度（数值越大越靠后），平坦地表的第 {@code tileLocalY} 行恒满足 {@code
     * zValue == (tileHeight - 1) - tileLocalY}。只有当 {@code zValue < flatZ} 时像素才真正凸出于地表平面之上，编码为
     * {@code 1..255}；否则返回 {@code 0} 以保留在平坦地表深度段中。
     *
     * @param tileHeight 单元格图块高度（像素）
     * @param tileLocalY 相对图块顶边的局部 Y 坐标（像素）
     * @param zValue 原始无符号 {@code zData} 值
     * @return 编码后的深度偏移（{@code 0} 表示贴地平坦像素，{@code 1..255} 表示突出地形）
     */
    private static int encodeTerrainDepthOffset(int tileHeight, int tileLocalY, int zValue) {
        int flatZ = (tileHeight - 1) - tileLocalY;
        if (zValue >= flatZ) {
            return 0;
        }
        int encoded = zValue + (Camera.CLASSIC_TILE_HEIGHT - tileHeight) + 1;
        if (encoded <= 1) {
            return 1;
        }
        return Math.min(255, encoded);
    }

    /**
     * 按键、偏移、尺寸、索引与深度数据比较。
     *
     * @param obj 另一个对象，可以为 {@code null}
     * @return 当且仅当内容相同时返回 {@code true}
     */
    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof IndexedBitmap other)) {
            return false;
        }
        return originX == other.originX
                && originY == other.originY
                && width == other.width
                && height == other.height
                && key.equals(other.key)
                && Arrays.equals(indices, other.indices)
                && Arrays.equals(depthOffsets, other.depthOffsets);
    }

    /**
     * 返回基于键、偏移、尺寸、索引与深度数据的哈希码。
     *
     * @return 哈希码
     */
    @Override
    public int hashCode() {
        int result = Objects.hash(key, originX, originY, width, height);
        result = 31 * result + Arrays.hashCode(indices);
        result = 31 * result + Arrays.hashCode(depthOffsets);
        return result;
    }

    /**
     * 校验目标图集缓冲的偏移坐标、行跨度与剩余容量是否足够写入当前位图。
     *
     * @param destination 目标索引像素数组，不可为 {@code null}
     * @param destinationStride 目标数组每行像素跨度
     * @param destinationX 写入起点的横坐标（像素）
     * @param destinationY 写入起点的纵坐标（像素）
     * @throws NullPointerException 当 {@code destination} 为 {@code null} 时抛出
     * @throws IllegalArgumentException 当写入区域越界或缓冲长度不足时抛出
     */
    private void checkDestination(
            byte[] destination, int destinationStride, int destinationX, int destinationY) {
        Objects.requireNonNull(destination, "destination");
        if (destinationX < 0 || destinationY < 0 || destinationX + width > destinationStride) {
            throw new IllegalArgumentException(
                    "目标图集坐标或行跨度越界: x="
                            + destinationX
                            + ", y="
                            + destinationY
                            + ", stride="
                            + destinationStride);
        }
        long endIndex =
                (long) (destinationY + height - 1) * destinationStride + destinationX + width;
        if (endIndex > destination.length) {
            throw new IllegalArgumentException("目标图集缓冲长度不足: need=" + endIndex);
        }
    }

    /**
     * 检查字节数组中所有元素是否全部为 {@code 0}。
     *
     * @param values 待检查的字节数组，不可为 {@code null}
     * @return 若所有元素均为 {@code 0} 则返回 {@code true}
     */
    private static boolean isAllZero(byte[] values) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] != 0) {
                return false;
            }
        }
        return true;
    }
}
