package org.openra2.renderer.vulkan;

import java.util.Objects;
import java.util.Optional;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.GpuCacheStats;
import org.openra2.renderer.scene.GpuSceneRenderer;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoSceneRenderer;
import org.openra2.renderer.scene.OverlayRenderPass;

/**
 * 基于持久化多页图集、常驻调色盘表与 {@link VulkanRenderBackend} 的 Vulkan 等距场景渲染器。
 *
 * <p>实际批打包、增量同步与环形实例缓冲管理均委托给后端无关的 {@link GpuSceneRenderer}，本类仅负责封装 Vulkan 后端构造与窗口呈现入口。
 */
public final class VulkanIsoSceneRenderer implements IsoSceneRenderer {

    /** 单位四边形的顶点着色器资源名。 */
    public static final String VERTEX_SHADER = GpuSceneRenderer.VERTEX_SHADER;

    /** 调色盘查找的片段着色器资源名。 */
    public static final String FRAGMENT_SHADER = GpuSceneRenderer.FRAGMENT_SHADER;

    private final VulkanRenderBackend backend;
    private final GpuSceneRenderer delegate;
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
     * 用已经创建的后端构造渲染器，初始化持久化 GPU 场景管线与图集缓存。
     *
     * @param backend Vulkan 后端，不得为 {@code null}，所有权转移给本实例
     * @throws NullPointerException 若 {@code backend} 为 {@code null}
     * @throws RenderException 若无法创建管线或基础缓冲
     */
    public VulkanIsoSceneRenderer(VulkanRenderBackend backend) {
        this.backend = Objects.requireNonNull(backend, "backend");
        this.delegate = new GpuSceneRenderer(backend, "vulkan");
    }

    /**
     * 以零读回方式向窗口表面呈现一帧场景，不在 CPU 侧等待像素回读。
     *
     * @param request 渲染请求，不得为 {@code null}
     * @throws NullPointerException 若 {@code request} 为 {@code null}
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public void present(IsoRenderRequest request) {
        Objects.requireNonNull(request, "request");
        ensureOpen();
        delegate.present(request);
    }

    /**
     * 以零读回方式向窗口表面呈现裁剪后的等距世界与全屏 UI/HUD 叠加通道。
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
        delegate.present(worldRequest, overlay, worldViewportWidth);
    }

    @Override
    public ArgbImage render(IsoRenderRequest request) {
        Objects.requireNonNull(request, "request");
        ensureOpen();
        return delegate.render(request);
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
        return delegate.render(worldRequest, overlay, worldViewportWidth);
    }

    @Override
    public String backendName() {
        return delegate.backendName();
    }

    @Override
    public boolean usesGpu() {
        return delegate.usesGpu();
    }

    /**
     * 返回当前累计的 GPU 缓存与上传统计快照。
     *
     * @return 统计快照，永不为 {@code null}
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public GpuCacheStats cacheStats() {
        ensureOpen();
        return delegate.cacheStats();
    }

    /**
     * 释放并清空常驻图集与调色盘表，供切换地图时清理显存。
     *
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public void clearCache() {
        ensureOpen();
        delegate.clearCache();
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
        delegate.close();
        closed = true;
    }

    /** 关闭后拒绝再渲染。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("Vulkan 等距渲染器已经关闭");
        }
    }
}
