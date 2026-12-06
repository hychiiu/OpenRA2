package org.openra2.renderer.scene;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.openra2.core.api.AssetBytes;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.BufferDescriptor;
import org.openra2.renderer.api.BufferUsage;
import org.openra2.renderer.api.DrawIndexedCommand;
import org.openra2.renderer.api.FrameToken;
import org.openra2.renderer.api.GpuBuffer;
import org.openra2.renderer.api.GpuImage;
import org.openra2.renderer.api.GpuPipeline;
import org.openra2.renderer.api.ImageDescriptor;
import org.openra2.renderer.api.ImageFormat;
import org.openra2.renderer.api.PipelineDescriptor;
import org.openra2.renderer.api.RenderBackend;
import org.openra2.renderer.api.RenderException;

/**
 * 基于持久化 GPU 资源池与多页增量图集的后端无关等距场景渲染器。
 *
 * <p>本类完全通过 {@link RenderBackend} 工作，不依赖任何具体图形 API（例如 Vulkan）。双通道索引+深度图集（{@link
 * ImageFormat#R8G8_UINT}）与调色盘表跨帧常驻并按脏行局部上传；5 种 {@link BlendMode} 图形管线与每并发帧槽位环形实例缓冲跨帧复用。
 */
public final class GpuSceneRenderer implements IsoSceneRenderer {

    /** 单位四边形的顶点着色器资源名。 */
    public static final String VERTEX_SHADER = "palette_sprite.vert";

    /** 调色盘查找的片段着色器资源名。 */
    public static final String FRAGMENT_SHADER = "palette_sprite.frag";

    private static final long MIN_INSTANCE_BUFFER_CAPACITY = 256L * SpriteInstance.strideInBytes();

    private final RenderBackend backend;
    private final String backendName;
    private final EnumMap<BlendMode, GpuPipeline> pipelines = new EnumMap<>(BlendMode.class);
    private final EnumMap<BlendMode, GpuPipeline> overlayPipelines = new EnumMap<>(BlendMode.class);
    private final GpuBuffer vertexBuffer;
    private final GpuBuffer indexBuffer;
    private final PagedIndexAtlas atlas;
    private final ResidentPaletteTable palettes;
    private final List<GpuImage> atlasPageImages = new ArrayList<>();
    private final GpuBuffer[] instanceRingBuffers;

    private GpuImage paletteImage;
    private ByteBuffer scratchInstances =
            ByteBuffer.allocate((int) MIN_INSTANCE_BUFFER_CAPACITY).order(ByteOrder.LITTLE_ENDIAN);
    private long totalAtlasUploads;
    private long totalPaletteUploads;
    private long totalTextureAllocations;
    private long totalInstanceBufferAllocations;
    private long framesRendered;
    private boolean closed;

    /**
     * 使用默认图集页尺寸（{@value PagedIndexAtlas#DEFAULT_PAGE_SIZE}）与默认初始调色盘容量构造持久化渲染器。
     *
     * @param backend 图形后端，不得为 {@code null}，所有权转移给本渲染器
     * @param backendName 后端诊断名，不得为 {@code null} 或空白
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code backendName} 为空白
     * @throws RenderException 若初始化管线或基础缓冲失败
     */
    public GpuSceneRenderer(RenderBackend backend, String backendName) {
        this(
                backend,
                backendName,
                PagedIndexAtlas.DEFAULT_PAGE_SIZE,
                PagedIndexAtlas.DEFAULT_PAGE_SIZE,
                ResidentPaletteTable.DEFAULT_INITIAL_CAPACITY);
    }

    /**
     * 使用自定义图集页尺寸与初始调色盘容量构造持久化渲染器，便于测试与不同硬件档位调优。
     *
     * @param backend 图形后端，不得为 {@code null}，所有权转移给本渲染器
     * @param backendName 后端诊断名，不得为 {@code null} 或空白
     * @param atlasPageWidth 图集页宽度（像素）
     * @param atlasPageHeight 图集页高度（像素）
     * @param initialPaletteCapacity 初始调色盘表行容量
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若名称空白或容量参数不合法
     * @throws RenderException 若初始化管线或基础缓冲失败
     */
    public GpuSceneRenderer(
            RenderBackend backend,
            String backendName,
            int atlasPageWidth,
            int atlasPageHeight,
            int initialPaletteCapacity) {
        this.backend = Objects.requireNonNull(backend, "backend");
        Objects.requireNonNull(backendName, "backendName");
        if (backendName.isBlank()) {
            throw new IllegalArgumentException("后端名称不能为空白");
        }
        this.backendName = backendName;
        this.atlas = new PagedIndexAtlas(atlasPageWidth, atlasPageHeight);
        this.palettes = new ResidentPaletteTable(initialPaletteCapacity);
        int slots = backend.maxFramesInFlight();
        if (slots <= 0) {
            throw new IllegalArgumentException("并发帧槽位数量必须为正: " + slots);
        }
        this.instanceRingBuffers = new GpuBuffer[slots];
        try {
            for (BlendMode mode : BlendMode.values()) {
                PipelineDescriptor descriptor =
                        new PipelineDescriptor(
                                "palette-sprite-" + mode.name().toLowerCase(Locale.ROOT),
                                VERTEX_SHADER,
                                FRAGMENT_SHADER,
                                mode,
                                true,
                                mode.writesDepth());
                this.pipelines.put(mode, backend.createPipeline(descriptor));
            }
            for (BlendMode mode : BlendMode.values()) {
                PipelineDescriptor overlayDescriptor =
                        new PipelineDescriptor(
                                "palette-overlay-" + mode.name().toLowerCase(Locale.ROOT),
                                VERTEX_SHADER,
                                FRAGMENT_SHADER,
                                mode,
                                false,
                                false);
                this.overlayPipelines.put(mode, backend.createPipeline(overlayDescriptor));
            }
            this.vertexBuffer =
                    backend.createBuffer(
                            new BufferDescriptor(8L * Float.BYTES, BufferUsage.VERTEX));
            this.indexBuffer = backend.createBuffer(new BufferDescriptor(12L, BufferUsage.INDEX));
            backend.writeBuffer(vertexBuffer, 0L, new AssetBytes(quadVertices()));
            backend.writeBuffer(indexBuffer, 0L, new AssetBytes(quadIndices()));
        } catch (RuntimeException exception) {
            for (GpuPipeline created : pipelines.values()) {
                created.close();
            }
            pipelines.clear();
            for (GpuPipeline created : overlayPipelines.values()) {
                created.close();
            }
            overlayPipelines.clear();
            throw exception;
        }
    }

    /**
     * 以零读回方式向窗口或实时呈现表面提交一帧，不在 CPU 侧等待像素回读。
     *
     * @param request 渲染请求，不得为 {@code null}
     * @throws NullPointerException 若 {@code request} 为 {@code null}
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public void present(IsoRenderRequest request) {
        Objects.requireNonNull(request, "request");
        ensureOpen();
        submitFrame(request, null, request.width());
    }

    /**
     * 在同一次零读回帧提交中先以裁剪视口与深度缓冲绘制等距世界，再关闭深度测试在全画布叠画 UI/HUD 通道。
     *
     * @param worldRequest 等距世界渲染请求，不得为 {@code null}
     * @param overlay 屏幕界面/HUD 叠加通道，不得为 {@code null}
     * @param worldViewportWidth 世界视口右缘裁剪宽度（像素），必须位于 {@code [1, worldRequest.width()]}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code worldViewportWidth} 超出画布范围
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public void present(
            IsoRenderRequest worldRequest, OverlayRenderPass overlay, int worldViewportWidth) {
        Objects.requireNonNull(worldRequest, "worldRequest");
        Objects.requireNonNull(overlay, "overlay");
        ensureOpen();
        submitFrame(worldRequest, overlay, worldViewportWidth);
    }

    @Override
    public ArgbImage render(IsoRenderRequest request) {
        Objects.requireNonNull(request, "request");
        ensureOpen();
        if (!backend.supportsReadback()) {
            throw new IllegalStateException("当前渲染后端处于零回读窗口呈现模式，请调用 present(IsoRenderRequest)");
        }
        submitFrame(request, null, request.width());
        return ArgbImage.fromRgba(
                request.width(), request.height(), backend.readColorPixels().toByteArray());
    }

    /**
     * 在离屏可读回模式中同帧绘制裁剪后的等距世界与全屏 UI/HUD 叠加通道，并读回合成像素。
     *
     * @param worldRequest 等距世界渲染请求，不得为 {@code null}
     * @param overlay 屏幕界面/HUD 叠加通道，不得为 {@code null}
     * @param worldViewportWidth 世界视口右缘裁剪宽度（像素），必须位于 {@code [1, worldRequest.width()]}
     * @return 合成后的画布，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code worldViewportWidth} 超出画布范围
     * @throws IllegalStateException 若渲染器已经关闭或后端不支持读回
     */
    public ArgbImage render(
            IsoRenderRequest worldRequest, OverlayRenderPass overlay, int worldViewportWidth) {
        Objects.requireNonNull(worldRequest, "worldRequest");
        Objects.requireNonNull(overlay, "overlay");
        ensureOpen();
        if (!backend.supportsReadback()) {
            throw new IllegalStateException(
                    "当前渲染后端处于零回读窗口呈现模式，请调用 present(IsoRenderRequest, OverlayRenderPass, int)");
        }
        submitFrame(worldRequest, overlay, worldViewportWidth);
        return ArgbImage.fromRgba(
                worldRequest.width(),
                worldRequest.height(),
                backend.readColorPixels().toByteArray());
    }

    @Override
    public String backendName() {
        return backendName;
    }

    @Override
    public boolean usesGpu() {
        return true;
    }

    /**
     * 返回底层图形后端。
     *
     * @return 图形后端，永不为 {@code null}
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public RenderBackend backend() {
        ensureOpen();
        return backend;
    }

    /**
     * 返回常驻多页索引与深度图集，供体素方向缓存等上层缓存模块协同使用。
     *
     * @return 多页图集，永不为 {@code null}
     */
    public PagedIndexAtlas atlas() {
        return atlas;
    }

    /**
     * 返回当前累计的 GPU 缓存与上传统计快照。
     *
     * @return 统计快照，永不为 {@code null}
     */
    public GpuCacheStats cacheStats() {
        return new GpuCacheStats(
                atlas.pageCount(),
                atlas.regionCount(),
                palettes.paletteCount(),
                totalAtlasUploads,
                totalPaletteUploads,
                totalTextureAllocations,
                totalInstanceBufferAllocations,
                framesRendered);
    }

    /**
     * 释放并清空当前常驻图集与调色盘纹理，通常用于切换地图时回收显存。
     *
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public void clearCache() {
        ensureOpen();
        backend.waitIdle();
        for (GpuImage pageImage : atlasPageImages) {
            pageImage.close();
        }
        atlasPageImages.clear();
        if (paletteImage != null) {
            paletteImage.close();
            paletteImage = null;
        }
        atlas.clear();
        palettes.clear();
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        if (!backend.isClosed()) {
            backend.waitIdle();
        }
        for (int i = 0; i < instanceRingBuffers.length; i++) {
            if (instanceRingBuffers[i] != null) {
                instanceRingBuffers[i].close();
                instanceRingBuffers[i] = null;
            }
        }
        for (GpuImage pageImage : atlasPageImages) {
            pageImage.close();
        }
        atlasPageImages.clear();
        if (paletteImage != null) {
            paletteImage.close();
            paletteImage = null;
        }
        indexBuffer.close();
        vertexBuffer.close();
        for (GpuPipeline modePipeline : pipelines.values()) {
            modePipeline.close();
        }
        pipelines.clear();
        for (GpuPipeline overlayPipeline : overlayPipelines.values()) {
            overlayPipeline.close();
        }
        overlayPipelines.clear();
        backend.close();
        closed = true;
    }

    /**
     * 完成增量纹理同步、环形实例缓冲确保，并在同帧内先后提交裁剪后的世界通道与全屏界面叠加通道。
     *
     * @param request 等距世界渲染请求
     * @param overlay 可空界面叠加通道
     * @param worldViewportWidth 世界视口裁剪宽度
     */
    private void submitFrame(
            IsoRenderRequest request, OverlayRenderPass overlay, int worldViewportWidth) {
        if (worldViewportWidth <= 0 || worldViewportWidth > request.width()) {
            throw new IllegalArgumentException(
                    "世界视口裁剪宽度必须位于 [1, " + request.width() + "]: " + worldViewportWidth);
        }
        if (request.width() != backend.width() || request.height() != backend.height()) {
            backend.resize(request.width(), request.height());
        }
        PagedSpriteBatch worldBatch =
                PagedSpriteBatch.pack(
                        request.plan(), request.assets(), request.zoom(), atlas, palettes);
        PagedSpriteBatch overlayBatch =
                overlay == null || overlay.isEmpty()
                        ? null
                        : PagedSpriteBatch.pack(
                                overlay.plan(), overlay.assets(), overlay.zoom(), atlas, palettes);
        syncAtlasTextures();
        syncPaletteTexture();
        int worldCount = worldBatch.instanceCount();
        int overlayCount = overlayBatch == null ? 0 : overlayBatch.instanceCount();
        int totalInstances = worldCount + overlayCount;
        if (totalInstances > 0) {
            ensureInstanceRingBuffers((long) totalInstances * SpriteInstance.strideInBytes());
        }
        int background = request.backgroundArgb();
        backend.setClearColor(
                channel(background, 16), channel(background, 8), channel(background, 0), 1.0f);
        FrameToken frame = backend.beginFrame();
        try {
            if (totalInstances > 0) {
                GpuBuffer instanceBuffer = instanceRingBuffers[frame.frameSlot()];
                scratchInstances.clear();
                if (!worldBatch.isEmpty()) {
                    worldBatch.writeInstanceBytes(scratchInstances);
                }
                if (overlayBatch != null && !overlayBatch.isEmpty()) {
                    overlayBatch.writeInstanceBytes(scratchInstances);
                }
                scratchInstances.flip();
                backend.writeBuffer(instanceBuffer, 0L, scratchInstances);
                if (!worldBatch.isEmpty()) {
                    backend.setScissor(0, 0, worldViewportWidth, request.height());
                    submitRuns(worldBatch, pipelines, instanceBuffer, 0);
                }
                if (overlayBatch != null && !overlayBatch.isEmpty()) {
                    backend.setScissor(0, 0, request.width(), request.height());
                    submitRuns(overlayBatch, overlayPipelines, instanceBuffer, worldCount);
                }
            }
        } catch (RuntimeException exception) {
            // 已经 beginFrame，必须配对结束，否则后端状态无法继续复用或安全关闭。
            backend.endFrame(frame);
            throw exception;
        }
        backend.endFrame(frame);
        framesRendered++;
    }

    /**
     * 按批内合并好的绘制段顺序绑定纹理并提交实例化绘制。
     *
     * @param batch 多页精灵批
     * @param modePipelines 按混合模式映射的管线表
     * @param instanceBuffer 当前帧槽位实例缓冲
     * @param baseInstanceOffset 该批在合并实例缓冲中的起始下标
     */
    private void submitRuns(
            PagedSpriteBatch batch,
            EnumMap<BlendMode, GpuPipeline> modePipelines,
            GpuBuffer instanceBuffer,
            int baseInstanceOffset) {
        for (PagedSpriteBatch.DrawRun run : batch.drawRuns()) {
            backend.bindSampledImages(List.of(atlasPageImages.get(run.pageIndex()), paletteImage));
            backend.drawIndexedInstanced(
                    new DrawIndexedCommand(
                            modePipelines.get(run.blendMode()),
                            vertexBuffer,
                            instanceBuffer,
                            indexBuffer,
                            6,
                            run.instanceCount(),
                            0,
                            0,
                            baseInstanceOffset + run.firstInstance()));
        }
    }

    /** 懒分配新增图集页并增量上传所有包含脏行区间的 {@link ImageFormat#R8G8_UINT} 双通道图集页。 */
    private void syncAtlasTextures() {
        for (int page = 0; page < atlas.pageCount(); page++) {
            if (page >= atlasPageImages.size()) {
                atlasPageImages.add(
                        backend.createImage(
                                new ImageDescriptor(
                                        atlas.pageWidth(),
                                        atlas.pageHeight(),
                                        ImageFormat.R8G8_UINT)));
                totalTextureAllocations++;
            }
            var dirty = atlas.dirtyRows(page);
            if (dirty.isPresent()) {
                DirtyRowRange range = dirty.get();
                byte[] rows = atlas.copyPageIndexDepthRows(page, range.startY(), range.height());
                backend.writeImageRegion(
                        atlasPageImages.get(page),
                        0,
                        range.startY(),
                        atlas.pageWidth(),
                        range.height(),
                        new AssetBytes(rows));
                atlas.clearDirty(page);
                totalAtlasUploads++;
            }
        }
    }

    /** 仅在调色盘表扩容时重建纹理，平时只增量上传新增调色盘行。 */
    private void syncPaletteTexture() {
        if (palettes.paletteCount() == 0) {
            return;
        }
        if (paletteImage == null || palettes.isCapacityDirty()) {
            if (paletteImage != null) {
                backend.waitIdle();
                paletteImage.close();
                paletteImage = null;
            }
            paletteImage =
                    backend.createImage(
                            new ImageDescriptor(
                                    palettes.width(),
                                    palettes.capacity(),
                                    ImageFormat.R8G8B8A8_UNORM));
            totalTextureAllocations++;
            byte[] rows = palettes.copyRowsRgba(0, palettes.paletteCount());
            backend.writeImageRegion(
                    paletteImage,
                    0,
                    0,
                    palettes.width(),
                    palettes.paletteCount(),
                    new AssetBytes(rows));
            palettes.clearDirty();
            totalPaletteUploads++;
            return;
        }
        var dirty = palettes.dirtyRows();
        if (dirty.isPresent()) {
            DirtyRowRange range = dirty.get();
            byte[] rows = palettes.copyRowsRgba(range.startY(), range.height());
            backend.writeImageRegion(
                    paletteImage,
                    0,
                    range.startY(),
                    palettes.width(),
                    range.height(),
                    new AssetBytes(rows));
            palettes.clearDirty();
            totalPaletteUploads++;
        }
    }

    /**
     * 确保 CPU 暂存区及全部并发帧槽位的实例环形缓冲都足够大。
     *
     * @param requiredBytes 当前帧所需实例字节数
     */
    private void ensureInstanceRingBuffers(long requiredBytes) {
        if (scratchInstances.capacity() < requiredBytes) {
            long targetScratch = growCapacity(scratchInstances.capacity(), requiredBytes);
            scratchInstances =
                    ByteBuffer.allocate((int) targetScratch).order(ByteOrder.LITTLE_ENDIAN);
        }
        boolean needsGrowth = false;
        boolean hasExisting = false;
        long targetCapacity = MIN_INSTANCE_BUFFER_CAPACITY;
        for (GpuBuffer buffer : instanceRingBuffers) {
            if (buffer == null) {
                needsGrowth = true;
            } else {
                hasExisting = true;
                if (buffer.sizeInBytes() < requiredBytes) {
                    needsGrowth = true;
                    targetCapacity =
                            Math.max(
                                    targetCapacity,
                                    growCapacity(buffer.sizeInBytes(), requiredBytes));
                } else {
                    targetCapacity = Math.max(targetCapacity, buffer.sizeInBytes());
                }
            }
        }
        targetCapacity =
                Math.max(targetCapacity, growCapacity(MIN_INSTANCE_BUFFER_CAPACITY, requiredBytes));
        if (!needsGrowth) {
            return;
        }
        if (hasExisting) {
            backend.waitIdle();
        }
        for (int i = 0; i < instanceRingBuffers.length; i++) {
            GpuBuffer current = instanceRingBuffers[i];
            if (current == null || current.sizeInBytes() < requiredBytes) {
                if (current != null) {
                    current.close();
                }
                instanceRingBuffers[i] =
                        backend.createBuffer(
                                new BufferDescriptor(targetCapacity, BufferUsage.VERTEX));
                totalInstanceBufferAllocations++;
            }
        }
    }

    /**
     * 按 2 倍向上计算能容纳 {@code requiredBytes} 的容量。
     *
     * @param current 当前容量
     * @param requiredBytes 需求字节数
     * @return 扩容后的容量
     */
    private static long growCapacity(long current, long requiredBytes) {
        long capacity = Math.max(MIN_INSTANCE_BUFFER_CAPACITY, current);
        while (capacity < requiredBytes) {
            if (capacity > Long.MAX_VALUE / 2L) {
                return requiredBytes;
            }
            capacity <<= 1;
        }
        return capacity;
    }

    /** 关闭后拒绝继续调用。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("GPU 场景渲染器已经关闭");
        }
    }

    /**
     * 提取不透明背景的 0–1 颜色分量。
     *
     * @param argb ARGB 颜色
     * @param shift 右移位数
     * @return 归一化分量
     */
    private static float channel(int argb, int shift) {
        return ((argb >>> shift) & 0xFF) / 255.0f;
    }

    /**
     * 单位四边形的四个顶点：左上、右上、右下、左下。
     *
     * @return 小端 float 字节
     */
    private static byte[] quadVertices() {
        ByteBuffer buffer = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putFloat(0.0f).putFloat(0.0f);
        buffer.putFloat(1.0f).putFloat(0.0f);
        buffer.putFloat(1.0f).putFloat(1.0f);
        buffer.putFloat(0.0f).putFloat(1.0f);
        return buffer.array();
    }

    /**
     * 两个三角形的 16 位索引。
     *
     * @return 小端索引字节
     */
    private static byte[] quadIndices() {
        ByteBuffer buffer = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putShort((short) 0);
        buffer.putShort((short) 1);
        buffer.putShort((short) 2);
        buffer.putShort((short) 2);
        buffer.putShort((short) 3);
        buffer.putShort((short) 0);
        return buffer.array();
    }
}
