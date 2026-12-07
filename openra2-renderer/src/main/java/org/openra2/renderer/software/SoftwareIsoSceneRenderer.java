package org.openra2.renderer.software;

import java.util.Arrays;
import java.util.Objects;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoSceneRenderer;
import org.openra2.renderer.scene.OverlayRenderPass;
import org.openra2.renderer.scene.PagedIndexAtlas;
import org.openra2.renderer.scene.PagedSpriteBatch;
import org.openra2.renderer.scene.PaletteTable;
import org.openra2.renderer.scene.ResidentPaletteTable;
import org.openra2.renderer.scene.SceneAssets;
import org.openra2.renderer.scene.SceneDepth;
import org.openra2.renderer.scene.SpriteBatch;
import org.openra2.renderer.scene.SpriteInstance;

/**
 * 使用最近邻采样的纯 CPU 等距场景渲染器。
 *
 * <p>它消费与 GPU 路径相同的 {@link SpriteBatch} 与 {@link PagedSpriteBatch}，支持每像素深度缓冲遮挡（消费 {@code
 * TMP.zData}/{@code extraZData}）以及全部 5 种 {@link org.openra2.renderer.api.BlendMode}（不透明、50%
 * 阴影半暗、加法、Alpha 混合与 {@code AlphaImage} 明暗调制），以便在没有 Vulkan 设备时仍能进行像素级等价验收。
 */
public final class SoftwareIsoSceneRenderer implements IsoSceneRenderer {

    private boolean closed;

    /** 构造渲染器。 */
    public SoftwareIsoSceneRenderer() {}

    @Override
    public ArgbImage render(IsoRenderRequest request) {
        Objects.requireNonNull(request, "request");
        ensureOpen();
        if (request.plan().terrainCount() == 0 && request.plan().spriteCount() == 0) {
            return new ArgbImage(request.width(), request.height(), request.backgroundArgb());
        }
        SpriteBatch batch = SpriteBatch.pack(request.plan(), request.assets(), request.zoom());
        return rasterize(batch, request.width(), request.height(), request.backgroundArgb());
    }

    /**
     * 先按 {@code worldViewportWidth} 水平裁剪并以像素级深度缓冲栅格化等距世界，再关闭深度测试在全画布叠画 UI/HUD 通道，保持与 {@link
     * org.openra2.renderer.scene.GpuSceneRenderer#render(IsoRenderRequest, OverlayRenderPass, int)}
     * 一致。
     *
     * @param worldRequest 等距世界渲染请求，不得为 {@code null}
     * @param overlay 屏幕界面/HUD 叠加通道，不得为 {@code null}
     * @param worldViewportWidth 世界视口右缘裁剪宽度（像素），必须位于 {@code [1, worldRequest.width()]}
     * @return 合成后的画布，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code worldViewportWidth} 超出画布范围
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public ArgbImage renderWithOverlay(
            IsoRenderRequest worldRequest, OverlayRenderPass overlay, int worldViewportWidth) {
        Objects.requireNonNull(worldRequest, "worldRequest");
        Objects.requireNonNull(overlay, "overlay");
        ensureOpen();
        if (worldViewportWidth <= 0 || worldViewportWidth > worldRequest.width()) {
            throw new IllegalArgumentException(
                    "世界视口裁剪宽度必须位于 [1, " + worldRequest.width() + "]: " + worldViewportWidth);
        }
        ArgbImage image =
                new ArgbImage(
                        worldRequest.width(), worldRequest.height(), worldRequest.backgroundArgb());
        if (worldRequest.plan().terrainCount() > 0 || worldRequest.plan().spriteCount() > 0) {
            SpriteBatch worldBatch =
                    SpriteBatch.pack(
                            worldRequest.plan(), worldRequest.assets(), worldRequest.zoom());
            blitBatch(image, worldBatch, true, worldViewportWidth);
        }
        if (!overlay.isEmpty()) {
            SpriteBatch overlayBatch =
                    SpriteBatch.pack(overlay.plan(), overlay.assets(), overlay.zoom());
            blitBatch(image, overlayBatch, false, image.width());
        }
        return image;
    }

    /**
     * 把已经打包好的精灵批按深度缓冲与混合模式栅格化到画布。公开此方法是为了让测试能直接验证批数据，而不再经过绘制计划。
     *
     * @param batch 精灵批，不得为 {@code null}
     * @param width 画布宽度，必须为正
     * @param height 画布高度，必须为正
     * @param backgroundArgb 背景色
     * @return 画布，永不为 {@code null}
     * @throws NullPointerException 若 {@code batch} 为 {@code null}
     * @throws IllegalArgumentException 若画布尺寸不是正数
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public ArgbImage rasterize(SpriteBatch batch, int width, int height, int backgroundArgb) {
        Objects.requireNonNull(batch, "batch");
        ensureOpen();
        ArgbImage image = new ArgbImage(width, height, backgroundArgb);
        blitBatch(image, batch, true, width);
        return image;
    }

    /**
     * 把多页增量精灵批按其所属图集页与常驻调色盘表栅格化到画布，用于与 GPU 多页批路径做像素级一致性验证。
     *
     * @param batch 多页精灵批，不得为 {@code null}
     * @param atlas 多页索引图集，不得为 {@code null}
     * @param palettes 常驻调色盘表，不得为 {@code null}
     * @param width 画布宽度，必须为正
     * @param height 画布高度，必须为正
     * @param backgroundArgb 背景色
     * @return 画布，永不为 {@code null}
     * @throws NullPointerException 若任一对象参数为 {@code null}
     * @throws IllegalArgumentException 若画布尺寸不是正数
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public ArgbImage rasterize(
            PagedSpriteBatch batch,
            PagedIndexAtlas atlas,
            ResidentPaletteTable palettes,
            int width,
            int height,
            int backgroundArgb) {
        Objects.requireNonNull(batch, "batch");
        Objects.requireNonNull(atlas, "atlas");
        Objects.requireNonNull(palettes, "palettes");
        ensureOpen();
        ArgbImage image = new ArgbImage(width, height, backgroundArgb);
        if (batch.isEmpty()) {
            return image;
        }
        float[] depthBuffer = createDepthBuffer(width, height);
        byte[] paletteRgba = palettes.copyRowsRgba(0, palettes.paletteCount());
        int pageWidth = atlas.pageWidth();
        for (PagedSpriteBatch.DrawRun run : batch.drawRuns()) {
            byte[] pageAtlas = atlas.pageIndicesCopy(run.pageIndex());
            byte[] pageDepths = atlas.pageDepthOffsetsCopy(run.pageIndex());
            for (int i = 0; i < run.instanceCount(); i++) {
                SpriteInstance instance = batch.instances().get(run.firstInstance() + i);
                blit(
                        image,
                        instance,
                        pageAtlas,
                        pageDepths,
                        pageWidth,
                        paletteRgba,
                        depthBuffer,
                        width);
            }
        }
        return image;
    }

    /**
     * 按缩放 1 把一份绘制计划叠画到已有画布上，用于不受摄像机缩放或世界深度缓冲影响的屏幕界面。
     *
     * <p>索引 0 保持透明，不会擦除已经画上的像素。
     *
     * @param image 目标画布，不得为 {@code null}
     * @param plan 绘制计划，不得为 {@code null}
     * @param assets 资源表，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalStateException 若渲染器已经关闭
     */
    public void renderOverlay(ArgbImage image, DrawPlan plan, SceneAssets assets) {
        Objects.requireNonNull(image, "image");
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(assets, "assets");
        ensureOpen();
        if (plan.terrainCount() == 0 && plan.spriteCount() == 0) {
            return;
        }
        SpriteBatch batch = SpriteBatch.pack(plan, assets, 1.0f);
        blitBatch(image, batch, false, image.width());
    }

    /**
     * 把批中的实例叠画到画布上。
     *
     * @param image 画布
     * @param batch 精灵批
     * @param depthTest 是否启用像素级深度缓冲
     * @param clipWidth 水平裁剪宽度（像素，不包含）
     */
    private void blitBatch(ArgbImage image, SpriteBatch batch, boolean depthTest, int clipWidth) {
        PaletteTable palettes = batch.palettes();
        byte[] paletteRgba = palettes.rgbaCopy();
        byte[] atlas = batch.atlas().indicesCopy();
        byte[] depthOffsets = batch.atlas().depthOffsetsCopy();
        int atlasWidth = batch.atlas().width();
        float[] depthBuffer = depthTest ? createDepthBuffer(image.width(), image.height()) : null;
        for (SpriteInstance instance : batch.instances()) {
            blit(
                    image,
                    instance,
                    atlas,
                    depthOffsets,
                    atlasWidth,
                    paletteRgba,
                    depthBuffer,
                    clipWidth);
        }
    }

    @Override
    public String backendName() {
        return "software";
    }

    @Override
    public boolean usesGpu() {
        return false;
    }

    @Override
    public void close() {
        closed = true;
    }

    /**
     * 用最近邻把一个实例按深度测试、水平裁剪和混合模式画到画布上。
     *
     * @param image 画布
     * @param instance 实例
     * @param atlas 图集索引
     * @param depthOffsets 图集深度偏移
     * @param atlasWidth 图集宽度
     * @param paletteRgba 调色盘表
     * @param depthBuffer 可空深度缓冲，非空时启用 {@code <=} 测试并在不透明模式写入
     * @param clipWidth 水平裁剪上限（不包含）
     */
    private static void blit(
            ArgbImage image,
            SpriteInstance instance,
            byte[] atlas,
            byte[] depthOffsets,
            int atlasWidth,
            byte[] paletteRgba,
            float[] depthBuffer,
            int clipWidth) {
        int imageWidth = image.width();
        int imageHeight = image.height();
        int maxDestX = Math.min(imageWidth, clipWidth);
        int destX = Math.round(instance.destX());
        int destY = Math.round(instance.destY());
        int destWidth = Math.max(1, Math.round(instance.destWidth()));
        int destHeight = Math.max(1, Math.round(instance.destHeight()));
        int srcWidth = instance.atlasWidth();
        int srcHeight = instance.atlasHeight();
        int paletteRow = instance.paletteRow();
        float opacity = instance.opacity();
        for (int y = 0; y < destHeight; y++) {
            int py = destY + y;
            if (py < 0 || py >= imageHeight) {
                continue;
            }
            int srcY = y * srcHeight / destHeight;
            for (int x = 0; x < destWidth; x++) {
                int px = destX + x;
                if (px < 0 || px >= maxDestX) {
                    continue;
                }
                int srcX = x * srcWidth / destWidth;
                int srcOffset =
                        (instance.atlasY() + srcY) * atlasWidth + (instance.atlasX() + srcX);
                int index = atlas[srcOffset] & 0xFF;
                if (index == 0) {
                    continue;
                }
                if (depthBuffer != null) {
                    int depthOffset = depthOffsets[srcOffset] & 0xFF;
                    float pixelDepth = SceneDepth.pixelDepth(instance, depthOffset);
                    int dstIndex = py * imageWidth + px;
                    if (pixelDepth > depthBuffer[dstIndex]) {
                        continue;
                    }
                    if (instance.blendMode().writesDepth()) {
                        depthBuffer[dstIndex] = pixelDepth;
                    }
                }
                int base = (paletteRow * 256 + index) * 4;
                int red = paletteRgba[base] & 0xFF;
                int green = paletteRgba[base + 1] & 0xFF;
                int blue = paletteRgba[base + 2] & 0xFF;
                if (instance.hasTint()) {
                    red = clampByte(Math.round(red * instance.tintR()));
                    green = clampByte(Math.round(green * instance.tintG()));
                    blue = clampByte(Math.round(blue * instance.tintB()));
                }
                switch (instance.blendMode()) {
                    case OPAQUE ->
                            image.setPixelIfVisible(
                                    px, py, 0xFF000000 | (red << 16) | (green << 8) | blue);
                    case SHADOW -> image.darkenPixelByHalfIfVisible(px, py);
                    case ADDITIVE -> image.addPixelIfVisible(px, py, red, green, blue, opacity);
                    case ALPHA -> image.blendPixelAlphaIfVisible(px, py, red, green, blue, opacity);
                    case ALPHA_IMAGE -> {
                        float factor = 1.0f + (index / 128.0f - 1.0f) * opacity;
                        image.modulatePixelIfVisible(px, py, factor);
                    }
                }
            }
        }
    }

    /** 将整数颜色通道钳位到 {@code [0, 255]}。 */
    private static int clampByte(int value) {
        if (value <= 0) {
            return 0;
        }
        if (value >= 255) {
            return 255;
        }
        return value;
    }

    /**
     * 分配并初始化填充为最远深度 {@code 1.0f} 的软件深度缓冲。
     *
     * @param width 画布宽度（像素）
     * @param height 画布高度（像素）
     * @return 初始化后的深度缓冲数组，永不为 {@code null}
     */
    private static float[] createDepthBuffer(int width, int height) {
        float[] depth = new float[width * height];
        Arrays.fill(depth, 1.0f);
        return depth;
    }

    /** 关闭后拒绝再渲染。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("软件渲染器已经关闭");
        }
    }
}
