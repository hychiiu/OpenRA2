package org.openra2.renderer.scene;

/**
 * 持久化 GPU 场景渲染器的缓存与资源上传统计快照，用于性能观测与自动化回归测试。
 *
 * @param atlasPageCount 当前常驻图集页数，必须非负
 * @param cachedRegionCount 已缓存的位图区域数，必须非负
 * @param cachedPaletteCount 已缓存的调色盘行数，必须非负
 * @param totalAtlasUploads 累计图集局部或全页上传次数，必须非负
 * @param totalPaletteUploads 累计调色盘局部或整表上传次数，必须非负
 * @param totalTextureAllocations 累计 GPU 纹理分配次数，必须非负
 * @param totalInstanceBufferAllocations 累计动态实例缓冲分配次数，必须非负
 * @param framesRendered 累计提交的渲染或呈现帧数，必须非负
 */
public record GpuCacheStats(
        int atlasPageCount,
        int cachedRegionCount,
        int cachedPaletteCount,
        long totalAtlasUploads,
        long totalPaletteUploads,
        long totalTextureAllocations,
        long totalInstanceBufferAllocations,
        long framesRendered) {

    /**
     * 校验统计数值均非负。
     *
     * @throws IllegalArgumentException 若任一统计字段为负
     */
    public GpuCacheStats {
        if (atlasPageCount < 0
                || cachedRegionCount < 0
                || cachedPaletteCount < 0
                || totalAtlasUploads < 0L
                || totalPaletteUploads < 0L
                || totalTextureAllocations < 0L
                || totalInstanceBufferAllocations < 0L
                || framesRendered < 0L) {
            throw new IllegalArgumentException("GPU 缓存统计数值不能为负");
        }
    }
}
