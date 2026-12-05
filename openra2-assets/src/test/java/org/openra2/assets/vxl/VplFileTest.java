package org.openra2.assets.vxl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.core.api.AssetBytes;

/** 锁定 {@code voxels.vpl} 文件布局和页表索引换页规则。 */
final class VplFileTest {

    @Test
    void parsesHeaderAndRemapsThroughClampedPage() {
        VplFile lighting = VplFile.parse(syntheticVpl());
        assertEquals(16, lighting.firstRemap());
        assertEquals(31, lighting.lastRemap());
        assertEquals(17, lighting.pageCount());
        assertEquals(40, lighting.remap(0, 40), "第 0 页保持原色");
        assertEquals(45, lighting.remap(5, 40), "第 5 页把颜色加上页号");
        assertEquals(56, lighting.remap(16, 40));
        assertEquals(56, lighting.remap(200, 40), "页号超出时用最后一页");
        assertEquals(16, lighting.remap(-3, 16), "负页号按第 0 页处理");
    }

    @Test
    void rejectsEmptyOrTruncatedFile() {
        assertThrows(AssetFormatException.class, () -> VplFile.parse(new AssetBytes(new byte[10])));
        byte[] tooShort = new byte[16 + 768 + 10];
        ByteBuffer.wrap(tooShort).order(ByteOrder.LITTLE_ENDIAN).putInt(0).putInt(0).putInt(17);
        assertThrows(AssetFormatException.class, () -> VplFile.parse(new AssetBytes(tooShort)));
    }

    @Test
    void parsesRetailVoxelsVplWhenPresent() throws Exception {
        assumeTrue(RetailPaths.find().isPresent(), "未找到原版游戏目录，跳过 voxels.vpl 零售解析");
        RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
        assertTrue(library.find("voxels.vpl").isPresent(), "零售资源应包含 voxels.vpl");
        VplFile lighting = VplFile.parse(library.find("voxels.vpl").orElseThrow().bytes());
        assertTrue(lighting.pageCount() > 0, "零售 VPL 应至少有一页");
        int identity = lighting.remap(0, 40);
        int lit = lighting.remap(16, 40);
        assertTrue(identity >= 0 && identity <= 255);
        assertTrue(lit >= 0 && lit <= 255);
        assertEquals(identity, lighting.remap(0, 40), "换页必须稳定");
    }

    /**
     * 构造 17 页合成 VPL：第 p 页把颜色 c 映射为 {@code (c + p) & 0xFF}。
     *
     * @return 文件字节
     */
    static AssetBytes syntheticVpl() {
        int pages = 17;
        byte[] data = new byte[16 + 768 + pages * 256];
        ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(16);
        buffer.putInt(31);
        buffer.putInt(pages);
        buffer.putInt(0);
        buffer.position(16 + 768);
        for (int page = 0; page < pages; page++) {
            for (int color = 0; color < 256; color++) {
                buffer.put((byte) ((color + page) & 0xFF));
            }
        }
        return new AssetBytes(data);
    }
}
