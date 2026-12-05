package org.openra2.renderer.vulkan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.Test;
import org.openra2.renderer.api.TerrainDraw;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.GpuCacheStats;
import org.openra2.renderer.scene.IsoSceneFrames;
import org.openra2.renderer.scene.SyntheticIsoScenes;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class VulkanOffscreenRendererTest {

    private static final Logger LOGGER = LoggerFactory.getLogger(VulkanOffscreenRendererTest.class);

    @Test
    void probeDocumentsWhyGpuPathMayBeSkipped() {
        VulkanProbe probe = VulkanAvailability.probe();
        LOGGER.info("Vulkan 探测结果: {}", probe.summary());
        assertEquals(true, !probe.summary().isBlank());
        if (!probe.canRender()) {
            LOGGER.warn("跳过 GPU 验收，原因: {}", probe.summary());
        }
    }

    @Test
    void offscreenGpuImageMatchesSoftwareKeyPixelsAndReusesPersistentCache() {
        VulkanProbe probe = VulkanAvailability.probe();
        assumeTrue(probe.canRender(), probe.summary());
        IsoSceneFrames.PreparedScene prepared =
                IsoSceneFrames.prepareDefault(
                        SyntheticIsoScenes.DEFAULT_WIDTH, SyntheticIsoScenes.DEFAULT_HEIGHT, 1.0f);
        ArgbImage software;
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            software = renderer.render(prepared.request());
        }
        ArgbImage gpu;
        ArgbImage secondFrame;
        try (VulkanIsoSceneRenderer renderer =
                VulkanIsoSceneRenderer.tryCreateOffscreen(
                                prepared.request().width(), prepared.request().height())
                        .orElseThrow()) {
            gpu = renderer.render(prepared.request());
            assertEquals("vulkan", renderer.backendName());
            assertEquals(true, renderer.usesGpu());
            GpuCacheStats firstStats = renderer.cacheStats();
            secondFrame = renderer.render(prepared.request());
            GpuCacheStats secondStats = renderer.cacheStats();
            assertEquals(firstStats.totalAtlasUploads(), secondStats.totalAtlasUploads());
            assertEquals(firstStats.totalPaletteUploads(), secondStats.totalPaletteUploads());
            assertEquals(
                    firstStats.totalTextureAllocations(), secondStats.totalTextureAllocations());
            assertEquals(2L, secondStats.framesRendered());
        }
        assertEquals(software.width(), gpu.width());
        assertEquals(software.height(), gpu.height());
        assertEquals(software.pixel(0, 0), gpu.pixel(0, 0));
        TerrainDraw first = prepared.plan().terrain().get(0);
        int centerX = Math.round(first.screenX()) + 30;
        int centerY = Math.round(first.screenY()) + 14;
        assertEquals(software.pixel(centerX, centerY), gpu.pixel(centerX, centerY));
        int spriteX = Math.round(prepared.plan().sprites().get(0).screenX()) + 8;
        int spriteY = Math.round(prepared.plan().sprites().get(0).screenY()) + 8;
        assertEquals(software.pixel(spriteX, spriteY), gpu.pixel(spriteX, spriteY));
        assertEquals(software.checksum(), gpu.checksum());
        assertEquals(gpu.checksum(), secondFrame.checksum());
    }
}
