package org.openra2.renderer.vulkan;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.AssetBytes;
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
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.IndexAtlas;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoSceneRenderer;
import org.openra2.renderer.scene.PaletteTable;
import org.openra2.renderer.scene.SpriteBatch;

/**
 * 把调色盘精灵批提交给 Vulkan 的等距场景渲染器。
 *
 * <p>只通过 {@link org.openra2.renderer.api.RenderBackend} 访问 GPU，不把 {@code vk*} 暴露给上层。
 */
public final class VulkanIsoSceneRenderer implements IsoSceneRenderer {

    /** 单位四边形的顶点着色器资源名。 */
    public static final String VERTEX_SHADER = "palette_sprite.vert";

    /** 调色盘查找的片段着色器资源名。 */
    public static final String FRAGMENT_SHADER = "palette_sprite.frag";

    private final VulkanRenderBackend backend;
    private final GpuPipeline pipeline;
    private final GpuBuffer vertexBuffer;
    private final GpuBuffer indexBuffer;
    private boolean closed;

    /**
     * 若探测到可用图形设备，则创建一个离屏渲染器。
     *
     * @param width 初始画布宽度，必须为正
     * @param height 初始画布高度，必须为正
     * @return 渲染器；没有设备时为空
     * @throws IllegalArgumentException 若尺寸不是正数
     */
    public static Optional<VulkanIsoSceneRenderer> tryCreateOffscreen(int width, int height) {
        VulkanProbe probe = VulkanAvailability.probe();
        if (!probe.canRender()) {
            return Optional.empty();
        }
        return Optional.of(
                new VulkanIsoSceneRenderer(VulkanRenderBackend.createOffscreen(width, height)));
    }

    /**
     * 用已经创建的后端构造渲染器，并创建共享的四边形与管线。
     *
     * @param backend 后端，不得为 {@code null}，所有权转移给本实例
     * @throws NullPointerException 若 {@code backend} 为 {@code null}
     * @throws RenderException 若无法创建管线或缓冲
     */
    public VulkanIsoSceneRenderer(VulkanRenderBackend backend) {
        this.backend = Objects.requireNonNull(backend, "backend");
        this.pipeline =
                backend.createPipeline(
                        new PipelineDescriptor("palette-sprite", VERTEX_SHADER, FRAGMENT_SHADER));
        this.vertexBuffer =
                backend.createBuffer(new BufferDescriptor(8L * Float.BYTES, BufferUsage.VERTEX));
        this.indexBuffer = backend.createBuffer(new BufferDescriptor(12L, BufferUsage.INDEX));
        backend.writeBuffer(vertexBuffer, 0L, new AssetBytes(quadVertices()));
        backend.writeBuffer(indexBuffer, 0L, new AssetBytes(quadIndices()));
    }

    @Override
    public ArgbImage render(IsoRenderRequest request) {
        Objects.requireNonNull(request, "request");
        ensureOpen();
        if (request.width() != backend.width() || request.height() != backend.height()) {
            backend.resize(request.width(), request.height());
        }
        SpriteBatch batch = SpriteBatch.pack(request.plan(), request.assets(), request.zoom());
        IndexAtlas atlas = batch.atlas();
        PaletteTable palettes = batch.palettes();
        GpuImage atlasImage =
                backend.createImage(
                        new ImageDescriptor(atlas.width(), atlas.height(), ImageFormat.R8_UINT));
        GpuImage paletteImage =
                backend.createImage(
                        new ImageDescriptor(
                                palettes.width(),
                                palettes.paletteCount(),
                                ImageFormat.R8G8B8A8_UNORM));
        GpuBuffer instanceBuffer =
                backend.createBuffer(
                        new BufferDescriptor(
                                (long) batch.instanceCount()
                                        * org.openra2.renderer.scene.SpriteInstance.strideInBytes(),
                                BufferUsage.VERTEX));
        try {
            backend.writeImage(atlasImage, new AssetBytes(atlas.indicesCopy()));
            backend.writeImage(paletteImage, new AssetBytes(palettes.rgbaCopy()));
            ByteBuffer instances = batch.instanceBytes();
            byte[] instanceBytes = new byte[instances.remaining()];
            instances.get(instanceBytes);
            backend.writeBuffer(instanceBuffer, 0L, new AssetBytes(instanceBytes));
            int background = request.backgroundArgb();
            backend.setClearColor(
                    channel(background, 16), channel(background, 8), channel(background, 0), 1.0f);
            FrameToken frame = backend.beginFrame();
            try {
                backend.bindSampledImages(List.of(atlasImage, paletteImage));
                backend.drawIndexedInstanced(
                        new DrawIndexedCommand(
                                pipeline,
                                vertexBuffer,
                                instanceBuffer,
                                indexBuffer,
                                6,
                                batch.instanceCount(),
                                0,
                                0,
                                0));
            } catch (RuntimeException exception) {
                // 已经 beginFrame，必须配对结束，否则后端无法安全关闭。
                backend.endFrame(frame);
                throw exception;
            }
            backend.endFrame(frame);
            return ArgbImage.fromRgba(
                    request.width(), request.height(), backend.readColorPixels().toByteArray());
        } finally {
            instanceBuffer.close();
            paletteImage.close();
            atlasImage.close();
        }
    }

    @Override
    public String backendName() {
        return "vulkan";
    }

    @Override
    public boolean usesGpu() {
        return true;
    }

    /**
     * 返回底层后端，供窗口循环在同一设备上复用。
     *
     * @return 后端，永不为 {@code null}
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public VulkanRenderBackend backend() {
        ensureOpen();
        return backend;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        indexBuffer.close();
        vertexBuffer.close();
        pipeline.close();
        backend.close();
        closed = true;
    }

    /** 关闭后拒绝再渲染。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("Vulkan 等距渲染器已经关闭");
        }
    }

    /**
     * 提取不透明背景的 0–1 颜色分量。
     *
     * @param argb 颜色
     * @param shift 位移
     * @return 分量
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
