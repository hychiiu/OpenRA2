package org.openra2.tools.inspect;

import java.util.Objects;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.io.LittleEndianInput;
import org.openra2.core.api.AssetBytes;

/**
 * 官方体素光照查找表 {@code voxels.vpl}，格式对齐 ccmaps-net {@code VplFile}。
 *
 * <p>文件依次为 {@code firstRemap}、{@code lastRemap}、页数、保留字（各 4 字节小端）、768 字节内嵌调色盘，以及页数 × 256
 * 字节的查找页。{@link #remap(int, int)} 对齐 {@code GetPaletteIndex}：用 {@code min(page, 页数-1)}
 * 取页，再按原始颜色索引查出新的调色盘索引。{@code firstRemap}/{@code lastRemap} 与官方一样只读入、不参与换页。
 */
public final class OfficialVplFile {

    private static final int HEADER_SIZE = 16;
    private static final int EMBEDDED_PALETTE_SIZE = 768;
    private static final int PAGE_SIZE = 256;
    private static final int MAX_PAGES = 256;

    private final int firstRemap;
    private final int lastRemap;
    private final byte[][] pages;

    /**
     * 保存已解析的查找页。
     *
     * @param firstRemap 文件头中的起始换色索引，官方未使用
     * @param lastRemap 文件头中的结束换色索引，官方未使用
     * @param pages 每页 256 个字节
     */
    private OfficialVplFile(int firstRemap, int lastRemap, byte[][] pages) {
        this.firstRemap = firstRemap;
        this.lastRemap = lastRemap;
        this.pages = pages;
    }

    /**
     * 解析一份 {@code voxels.vpl}。
     *
     * @param bytes 文件字节，不得为 {@code null}
     * @return 查找表，永不为 {@code null}
     * @throws NullPointerException 若 {@code bytes} 为 {@code null}
     * @throws AssetFormatException 若头部或页数据不完整
     */
    public static OfficialVplFile parse(AssetBytes bytes) {
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.size() < HEADER_SIZE + EMBEDDED_PALETTE_SIZE) {
            throw new AssetFormatException("VPL 文件过短，无法容纳头部和内嵌调色盘");
        }
        LittleEndianInput input = new LittleEndianInput(bytes);
        long firstRemapValue = input.readU32();
        long lastRemapValue = input.readU32();
        long pageCountValue = input.readU32();
        input.readU32();
        if (pageCountValue <= 0 || pageCountValue > MAX_PAGES) {
            throw new AssetFormatException("VPL 页数不合法: " + pageCountValue);
        }
        int pageCount = (int) pageCountValue;
        int expected = HEADER_SIZE + EMBEDDED_PALETTE_SIZE + pageCount * PAGE_SIZE;
        if (bytes.size() < expected) {
            throw new AssetFormatException("VPL 文件过短，需要 " + expected + " 字节，实际 " + bytes.size());
        }
        input.skip(EMBEDDED_PALETTE_SIZE);
        byte[][] pages = new byte[pageCount][];
        for (int i = 0; i < pageCount; i++) {
            pages[i] = input.readBytes(PAGE_SIZE);
        }
        return new OfficialVplFile((int) firstRemapValue, (int) lastRemapValue, pages);
    }

    /**
     * 按光照页把体素颜色索引换成新的调色盘索引，对齐 {@code VplFile.GetPaletteIndex}。
     *
     * @param page {@link OfficialVoxelLighting} 算出的页号，0–255
     * @param color 原始颜色索引，0–255
     * @return 换页后的调色盘索引，0–255
     */
    public int remap(int page, int color) {
        int safeColor = color & 0xFF;
        int last = pages.length - 1;
        int safePage = page < 0 ? 0 : Math.min(page, last);
        return pages[safePage][safeColor] & 0xFF;
    }

    /**
     * 返回查找页数量。
     *
     * @return 页数
     */
    public int pageCount() {
        return pages.length;
    }

    /**
     * 返回文件头中的起始换色索引，供测试锁定解析。
     *
     * @return {@code firstRemap}
     */
    public int firstRemap() {
        return firstRemap;
    }

    /**
     * 返回文件头中的结束换色索引，供测试锁定解析。
     *
     * @return {@code lastRemap}
     */
    public int lastRemap() {
        return lastRemap;
    }
}
