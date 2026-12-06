package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.BufferDescriptor;
import org.openra2.renderer.api.BufferUsage;
import org.openra2.renderer.api.DrawIndexedCommand;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.FrameToken;
import org.openra2.renderer.api.GpuBuffer;
import org.openra2.renderer.api.GpuImage;
import org.openra2.renderer.api.GpuPipeline;
import org.openra2.renderer.api.ImageDescriptor;
import org.openra2.renderer.api.ImageFormat;
import org.openra2.renderer.api.PipelineDescriptor;
import org.openra2.renderer.api.RenderBackend;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;

final class GpuSceneRendererTest {

    @Test
    void steadyStateReusesPersistentTexturesAndBuffersWithZeroUploads() {
        RecordingBackend backend = new RecordingBackend(640, 480, true, 1);
        IsoSceneFrames.PreparedScene prepared = IsoSceneFrames.prepareDefault(640, 480, 1.0f);
        try (GpuSceneRenderer renderer = new GpuSceneRenderer(backend, "recording")) {
            ArgbImage frame1 = renderer.render(prepared.request());
            assertEquals(640, frame1.width());
            GpuCacheStats stats1 = renderer.cacheStats();
            assertEquals(1, stats1.atlasPageCount());
            assertEquals(1, stats1.totalAtlasUploads());
            assertEquals(1, stats1.totalPaletteUploads());
            assertEquals(2, stats1.totalTextureAllocations());
            assertEquals(1, stats1.totalInstanceBufferAllocations());
            assertEquals(1L, stats1.framesRendered());

            backend.resetCounters();
            renderer.render(prepared.request());
            GpuCacheStats stats2 = renderer.cacheStats();
            assertEquals(stats1.totalAtlasUploads(), stats2.totalAtlasUploads());
            assertEquals(stats1.totalPaletteUploads(), stats2.totalPaletteUploads());
            assertEquals(stats1.totalTextureAllocations(), stats2.totalTextureAllocations());
            assertEquals(
                    stats1.totalInstanceBufferAllocations(),
                    stats2.totalInstanceBufferAllocations());
            assertEquals(2L, stats2.framesRendered());
            assertEquals(0, backend.imageCreations);
            assertEquals(0, backend.imageRegionWrites);
            assertEquals(0, backend.bufferCreations);
            assertEquals(1, backend.bufferWrites);
            assertEquals(1, backend.drawCalls);
            assertEquals(1, backend.readbacks);
        }
        assertTrue(backend.closed);
    }

    @Test
    void incrementalSpriteAdditionUploadsOnlyDirtyRowsWithoutRecreatingImage() {
        RecordingBackend backend = new RecordingBackend(320, 240, true, 1);
        IsoSceneFrames.PreparedScene prepared = IsoSceneFrames.prepareDefault(320, 240, 1.0f);
        AssetId extraSpriteId = AssetId.of(AssetKind.SHP, "extra-inc.shp");
        byte[] extraPixels = new byte[12 * 10];
        Arrays.fill(extraPixels, (byte) 4);
        MemorySceneAssets extendedAssets =
                MemorySceneAssets.builder()
                        .addPalette(SyntheticIsoScenes.palette())
                        .addTileset(SyntheticIsoScenes.tileset())
                        .addSprite(SyntheticIsoScenes.marker())
                        .addSprite(ShpFile.ofFrames(extraSpriteId, 12, 10, List.of(extraPixels)))
                        .build();
        try (GpuSceneRenderer renderer = new GpuSceneRenderer(backend, "recording", 128, 128, 8)) {
            renderer.render(
                    new IsoRenderRequest(
                            prepared.plan(),
                            extendedAssets,
                            320,
                            240,
                            SyntheticIsoScenes.DEFAULT_BACKGROUND,
                            1.0f));
            backend.resetCounters();

            DrawPlan secondPlan =
                    copyPlan(prepared.plan())
                            .addSprite(
                                    new SpriteDraw(
                                            extraSpriteId,
                                            0,
                                            40.0f,
                                            50.0f,
                                            10,
                                            SyntheticIsoScenes.PALETTE_ID,
                                            SpriteDraw.NO_FACTION_COLOR))
                            .build();
            renderer.render(
                    new IsoRenderRequest(
                            secondPlan,
                            extendedAssets,
                            320,
                            240,
                            SyntheticIsoScenes.DEFAULT_BACKGROUND,
                            1.0f));
            assertEquals(0, backend.imageCreations);
            assertEquals(1, backend.imageRegionWrites);
            ImageWriteRecord write = backend.imageWriteRecords.get(0);
            assertEquals(ImageFormat.R8G8_UINT, write.image.format());
            assertTrue(write.height < 128);
            assertEquals(0, backend.bufferCreations);
        }
    }

    @Test
    void paletteGrowthWaitsIdleReplacesTextureAndUploadsExistingRows() {
        RecordingBackend backend = new RecordingBackend(128, 128, true, 1);
        AssetId pal0Id = AssetId.of(AssetKind.PAL, "p0.pal");
        AssetId pal1Id = AssetId.of(AssetKind.PAL, "p1.pal");
        AssetId spriteId = AssetId.of(AssetKind.SHP, "unit.shp");
        byte[] pixels = new byte[8 * 8];
        Arrays.fill(pixels, (byte) 1);
        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(solidPalette(pal0Id, 200, 0, 0))
                        .addPalette(solidPalette(pal1Id, 0, 200, 0))
                        .addSprite(ShpFile.ofFrames(spriteId, 8, 8, List.of(pixels)))
                        .build();
        try (GpuSceneRenderer renderer = new GpuSceneRenderer(backend, "recording", 64, 64, 1)) {
            DrawPlan plan0 =
                    DrawPlan.builder()
                            .addSprite(
                                    new SpriteDraw(
                                            spriteId,
                                            0,
                                            10.0f,
                                            10.0f,
                                            0,
                                            pal0Id,
                                            SpriteDraw.NO_FACTION_COLOR))
                            .build();
            renderer.render(new IsoRenderRequest(plan0, assets, 128, 128, 0xFF000000, 1.0f));
            assertEquals(2, backend.createdImages.size());
            FakeGpuImage firstPaletteImg = backend.createdImages.get(1);
            assertEquals(1, firstPaletteImg.height());

            backend.resetCounters();
            DrawPlan plan1 =
                    copyPlan(plan0)
                            .addSprite(
                                    new SpriteDraw(
                                            spriteId,
                                            0,
                                            24.0f,
                                            10.0f,
                                            1,
                                            pal1Id,
                                            SpriteDraw.NO_FACTION_COLOR))
                            .build();
            renderer.render(new IsoRenderRequest(plan1, assets, 128, 128, 0xFF000000, 1.0f));

            assertTrue(firstPaletteImg.closed);
            assertTrue(backend.waitIdleCalls >= 1);
            assertEquals(1, backend.imageCreations);
            ImageWriteRecord paletteWrite = backend.imageWriteRecords.get(0);
            assertEquals(ImageFormat.R8G8B8A8_UNORM, paletteWrite.image.format());
            assertEquals(2, paletteWrite.image.height());
            assertEquals(0, paletteWrite.offsetY);
            assertEquals(2, paletteWrite.height);
        }
    }

    @Test
    void multiPageSceneSubmitsOrderedDrawRunsWithAccurateFirstInstance() {
        RecordingBackend backend = new RecordingBackend(640, 480, true, 1);
        IsoSceneFrames.PreparedScene prepared = IsoSceneFrames.prepareDefault(640, 480, 1.0f);
        try (GpuSceneRenderer renderer = new GpuSceneRenderer(backend, "recording", 64, 64, 8)) {
            renderer.render(prepared.request());
            GpuCacheStats stats = renderer.cacheStats();
            assertEquals(2, stats.atlasPageCount());
            assertEquals(2, backend.drawCalls);
            assertEquals(2, backend.sampledBindings.size());
            DrawIndexedCommand run0 = backend.drawCommands.get(0);
            DrawIndexedCommand run1 = backend.drawCommands.get(1);
            assertEquals(0, run0.firstInstance());
            assertEquals(prepared.plan().terrainCount(), run0.instanceCount());
            assertEquals(prepared.plan().terrainCount(), run1.firstInstance());
            assertEquals(prepared.plan().spriteCount(), run1.instanceCount());
        }
    }

    @Test
    void windowPresentModeSkipsReadbackAndAlternatesFrameRingBuffers() {
        RecordingBackend backend = new RecordingBackend(640, 480, false, 2);
        IsoSceneFrames.PreparedScene prepared = IsoSceneFrames.prepareDefault(640, 480, 1.0f);
        try (GpuSceneRenderer renderer = new GpuSceneRenderer(backend, "recording")) {
            assertThrows(IllegalStateException.class, () -> renderer.render(prepared.request()));

            renderer.present(prepared.request());
            renderer.present(prepared.request());
            renderer.present(prepared.request());

            assertEquals(0, backend.readbacks);
            assertEquals(3, backend.drawCommands.size());
            GpuBuffer slot0 = backend.drawCommands.get(0).instanceBuffer();
            GpuBuffer slot1 = backend.drawCommands.get(1).instanceBuffer();
            GpuBuffer slot2 = backend.drawCommands.get(2).instanceBuffer();
            assertTrue(slot0 != slot1);
            assertEquals(slot0, slot2);
        }
    }

    @Test
    void emptyDrawPlanBeginsAndEndsFrameWithoutDrawCalls() {
        RecordingBackend backend = new RecordingBackend(128, 128, false, 2);
        IsoRenderRequest emptyRequest =
                new IsoRenderRequest(
                        DrawPlan.builder().build(),
                        SyntheticIsoScenes.assets(),
                        128,
                        128,
                        0xFF102030,
                        1.0f);
        try (GpuSceneRenderer renderer = new GpuSceneRenderer(backend, "recording")) {
            backend.resetCounters();
            renderer.present(emptyRequest);
            assertEquals(1, backend.begunFrames);
            assertEquals(1, backend.endedFrames);
            assertEquals(0, backend.drawCalls);
            assertEquals(0, backend.imageCreations);
            assertEquals(0, backend.bufferCreations);
            assertEquals(0L, renderer.cacheStats().totalInstanceBufferAllocations());
        }
    }

    @Test
    void clearCacheReleasesGpuImagesAndReuploadsCleanly() {
        RecordingBackend backend = new RecordingBackend(320, 240, true, 1);
        IsoSceneFrames.PreparedScene prepared = IsoSceneFrames.prepareDefault(320, 240, 1.0f);
        try (GpuSceneRenderer renderer = new GpuSceneRenderer(backend, "recording")) {
            renderer.render(prepared.request());
            List<FakeGpuImage> initialImages = List.copyOf(backend.createdImages);
            assertEquals(2, initialImages.size());

            backend.resetCounters();
            renderer.clearCache();
            assertTrue(backend.waitIdleCalls >= 1);
            for (FakeGpuImage img : initialImages) {
                assertTrue(img.closed);
            }
            assertEquals(0, renderer.cacheStats().atlasPageCount());
            assertEquals(0, renderer.cacheStats().cachedRegionCount());

            renderer.render(prepared.request());
            assertEquals(2, backend.imageCreations);
            assertEquals(2, backend.imageRegionWrites);
        }
    }

    @Test
    void selectsBlendModePipelinesPerDrawRun() {
        RecordingBackend backend = new RecordingBackend(128, 128, true, 1);
        AssetId palId = AssetId.of(AssetKind.PAL, "blend.pal");
        AssetId spriteId = AssetId.of(AssetKind.SHP, "fx.shp");
        byte[] pixels = new byte[8 * 8];
        Arrays.fill(pixels, (byte) 1);
        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(solidPalette(palId, 200, 120, 40))
                        .addSprite(ShpFile.ofFrames(spriteId, 8, 8, List.of(pixels)))
                        .build();
        try (GpuSceneRenderer renderer = new GpuSceneRenderer(backend, "recording")) {
            assertEquals(BlendMode.values().length * 2, backend.createdPipelines.size());
            for (int i = 0; i < BlendMode.values().length; i++) {
                BlendMode expectedMode = BlendMode.values()[i];
                PipelineDescriptor descriptor = backend.createdPipelines.get(i);
                assertEquals(expectedMode, descriptor.blendMode());
                assertTrue(descriptor.depthTestEnabled());
                assertEquals(expectedMode.writesDepth(), descriptor.depthWriteEnabled());

                PipelineDescriptor overlayDescriptor =
                        backend.createdPipelines.get(BlendMode.values().length + i);
                assertEquals(expectedMode, overlayDescriptor.blendMode());
                assertEquals(false, overlayDescriptor.depthTestEnabled());
                assertEquals(false, overlayDescriptor.depthWriteEnabled());
            }

            DrawPlan.Builder planBuilder = DrawPlan.builder();
            for (int i = 0; i < BlendMode.values().length; i++) {
                BlendMode mode = BlendMode.values()[i];
                planBuilder.addSprite(
                        new SpriteDraw(
                                spriteId,
                                0,
                                10.0f + i,
                                10.0f + i,
                                i,
                                palId,
                                SpriteDraw.NO_FACTION_COLOR,
                                10.0f + i,
                                mode,
                                0.5f));
            }
            renderer.render(
                    new IsoRenderRequest(planBuilder.build(), assets, 128, 128, 0xFF000000, 1.0f));
            assertEquals(BlendMode.values().length, backend.drawCalls);
            for (int i = 0; i < BlendMode.values().length; i++) {
                BlendMode expectedMode = BlendMode.values()[i];
                String expectedPipelineName = backend.createdPipelines.get(i).name();
                assertEquals(
                        expectedPipelineName,
                        backend.drawCommands.get(i).pipeline().name(),
                        expectedMode::name);
                assertEquals(i, backend.drawCommands.get(i).firstInstance());
                assertEquals(1, backend.drawCommands.get(i).instanceCount());
            }
        }
    }

    @Test
    void presentsClippedWorldAndFullWidthOverlayInSingleFrame() {
        RecordingBackend backend = new RecordingBackend(640, 480, false, 2);
        IsoSceneFrames.PreparedScene prepared = IsoSceneFrames.prepareDefault(640, 480, 1.0f);
        DrawPlan overlayPlan =
                DrawPlan.builder()
                        .addSprite(
                                new SpriteDraw(
                                        SyntheticIsoScenes.SPRITE_ID,
                                        0,
                                        500.0f,
                                        20.0f,
                                        0,
                                        SyntheticIsoScenes.PALETTE_ID,
                                        SpriteDraw.NO_FACTION_COLOR))
                        .build();
        OverlayRenderPass overlay = OverlayRenderPass.unscaled(overlayPlan, prepared.assets());
        int worldViewportWidth = 480;
        try (GpuSceneRenderer renderer = new GpuSceneRenderer(backend, "recording")) {
            backend.resetCounters();
            renderer.present(prepared.request(), overlay, worldViewportWidth);

            assertEquals(1, backend.bufferWrites);
            assertEquals(2, backend.drawCalls);
            assertEquals(
                    List.of(
                            new ScissorRecord(0, 0, worldViewportWidth, 480),
                            new ScissorRecord(0, 0, 640, 480)),
                    backend.scissors);
            DrawIndexedCommand worldDraw = backend.drawCommands.get(0);
            DrawIndexedCommand overlayDraw = backend.drawCommands.get(1);
            assertTrue(worldDraw.pipeline().name().startsWith("palette-sprite-"));
            assertTrue(overlayDraw.pipeline().name().startsWith("palette-overlay-"));
            assertEquals(0, worldDraw.firstInstance());
            int worldInstances = prepared.plan().terrainCount() + prepared.plan().spriteCount();
            assertEquals(worldInstances, overlayDraw.firstInstance());
            assertEquals(1, overlayDraw.instanceCount());

            // 稳态下一帧世界与叠加层共用常驻纹理，零图集与调色盘上传。
            backend.resetCounters();
            renderer.present(prepared.request(), overlay, worldViewportWidth);
            assertEquals(0, backend.imageCreations);
            assertEquals(0, backend.imageRegionWrites);
            assertEquals(1, backend.bufferWrites);

            assertThrows(
                    IllegalArgumentException.class,
                    () -> renderer.present(prepared.request(), overlay, 0));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> renderer.present(prepared.request(), overlay, 641));
        }
    }

    private static DrawPlan.Builder copyPlan(DrawPlan plan) {
        DrawPlan.Builder builder = DrawPlan.builder();
        for (TerrainDraw terrain : plan.terrain()) {
            builder.addTerrain(terrain);
        }
        for (SpriteDraw sprite : plan.sprites()) {
            builder.addSprite(sprite);
        }
        return builder;
    }

    private static PalFile solidPalette(AssetId id, int red, int green, int blue) {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = red;
        greens[1] = green;
        blues[1] = blue;
        return PalFile.ofRgb(id, reds, greens, blues);
    }

    private record ImageWriteRecord(
            FakeGpuImage image, int offsetX, int offsetY, int width, int height) {}

    private record ScissorRecord(int x, int y, int width, int height) {}

    private static final class RecordingBackend implements RenderBackend {

        private final boolean readback;
        private final int slots;
        private final List<FakeGpuImage> createdImages = new ArrayList<>();
        private final List<PipelineDescriptor> createdPipelines = new ArrayList<>();
        private final List<ImageWriteRecord> imageWriteRecords = new ArrayList<>();
        private final List<List<GpuImage>> sampledBindings = new ArrayList<>();
        private final List<DrawIndexedCommand> drawCommands = new ArrayList<>();
        private final List<ScissorRecord> scissors = new ArrayList<>();
        private int width;
        private int height;
        private long nextSequence;
        private FrameToken currentFrame;
        private boolean hasCompletedFrame;
        private boolean closed;
        private int imageCreations;
        private int imageRegionWrites;
        private int bufferCreations;
        private int bufferWrites;
        private int drawCalls;
        private int readbacks;
        private int waitIdleCalls;
        private int begunFrames;
        private int endedFrames;

        private RecordingBackend(int width, int height, boolean readback, int slots) {
            this.width = width;
            this.height = height;
            this.readback = readback;
            this.slots = slots;
        }

        private void resetCounters() {
            imageCreations = 0;
            imageRegionWrites = 0;
            bufferCreations = 0;
            bufferWrites = 0;
            drawCalls = 0;
            readbacks = 0;
            waitIdleCalls = 0;
            begunFrames = 0;
            endedFrames = 0;
            imageWriteRecords.clear();
            sampledBindings.clear();
            drawCommands.clear();
            scissors.clear();
        }

        @Override
        public int width() {
            return width;
        }

        @Override
        public int height() {
            return height;
        }

        @Override
        public boolean supportsReadback() {
            return readback;
        }

        @Override
        public int maxFramesInFlight() {
            return slots;
        }

        @Override
        public void waitIdle() {
            waitIdleCalls++;
        }

        @Override
        public GpuBuffer createBuffer(BufferDescriptor descriptor) {
            bufferCreations++;
            return new FakeGpuBuffer(descriptor.sizeInBytes(), descriptor.usage());
        }

        @Override
        public void writeBuffer(GpuBuffer buffer, long offset, AssetBytes data) {
            bufferWrites++;
        }

        @Override
        public void writeBuffer(GpuBuffer buffer, long offset, ByteBuffer data) {
            bufferWrites++;
        }

        @Override
        public GpuImage createImage(ImageDescriptor descriptor) {
            imageCreations++;
            FakeGpuImage image =
                    new FakeGpuImage(descriptor.width(), descriptor.height(), descriptor.format());
            createdImages.add(image);
            return image;
        }

        @Override
        public GpuPipeline createPipeline(PipelineDescriptor descriptor) {
            createdPipelines.add(descriptor);
            return new FakeGpuPipeline(descriptor.name());
        }

        @Override
        public FrameToken beginFrame() {
            int slot = (int) (nextSequence % slots);
            currentFrame = new FrameToken(nextSequence++, slot);
            begunFrames++;
            return currentFrame;
        }

        @Override
        public void drawIndexedInstanced(DrawIndexedCommand command) {
            drawCalls++;
            drawCommands.add(command);
        }

        @Override
        public void endFrame(FrameToken token) {
            if (!Objects.equals(token, currentFrame)) {
                throw new IllegalArgumentException("token mismatch");
            }
            currentFrame = null;
            hasCompletedFrame = true;
            endedFrames++;
        }

        @Override
        public void resize(int newWidth, int newHeight) {
            this.width = newWidth;
            this.height = newHeight;
        }

        @Override
        public void writeImage(GpuImage image, AssetBytes pixels) {
            writeImageRegion(image, 0, 0, image.width(), image.height(), pixels);
        }

        @Override
        public void writeImageRegion(
                GpuImage image,
                int offsetX,
                int offsetY,
                int regionWidth,
                int regionHeight,
                AssetBytes pixels) {
            imageRegionWrites++;
            imageWriteRecords.add(
                    new ImageWriteRecord(
                            (FakeGpuImage) image, offsetX, offsetY, regionWidth, regionHeight));
        }

        @Override
        public void setClearColor(float red, float green, float blue, float alpha) {}

        @Override
        public void setScissor(int x, int y, int scissorWidth, int scissorHeight) {
            if (x < 0
                    || y < 0
                    || scissorWidth <= 0
                    || scissorHeight <= 0
                    || (long) x + scissorWidth > width
                    || (long) y + scissorHeight > height) {
                throw new IllegalArgumentException("scissor out of bounds");
            }
            scissors.add(new ScissorRecord(x, y, scissorWidth, scissorHeight));
        }

        @Override
        public void bindSampledImages(List<GpuImage> images) {
            sampledBindings.add(List.copyOf(images));
        }

        @Override
        public AssetBytes readColorPixels() {
            if (!readback || !hasCompletedFrame) {
                throw new IllegalStateException("readback unavailable");
            }
            readbacks++;
            return new AssetBytes(new byte[width * height * 4]);
        }

        @Override
        public boolean isClosed() {
            return closed;
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    private static final class FakeGpuBuffer implements GpuBuffer {

        private final long sizeInBytes;
        private final BufferUsage usage;

        private FakeGpuBuffer(long sizeInBytes, BufferUsage usage) {
            this.sizeInBytes = sizeInBytes;
            this.usage = usage;
        }

        @Override
        public long sizeInBytes() {
            return sizeInBytes;
        }

        @Override
        public BufferUsage usage() {
            return usage;
        }

        @Override
        public void close() {}
    }

    private static final class FakeGpuImage implements GpuImage {

        private final int width;
        private final int height;
        private final ImageFormat format;
        private boolean closed;

        private FakeGpuImage(int width, int height, ImageFormat format) {
            this.width = width;
            this.height = height;
            this.format = format;
        }

        @Override
        public int width() {
            return width;
        }

        @Override
        public int height() {
            return height;
        }

        @Override
        public ImageFormat format() {
            return format;
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    private static final class FakeGpuPipeline implements GpuPipeline {

        private final String name;

        private FakeGpuPipeline(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public void close() {}
    }
}
