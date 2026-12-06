package org.openra2.renderer.software;

import java.util.Objects;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.IsoSceneRenderer;
import org.openra2.renderer.scene.PagedIndexAtlas;
import org.openra2.renderer.scene.PagedSpriteBatch;
import org.openra2.renderer.scene.PaletteTable;
import org.openra2.renderer.scene.ResidentPaletteTable;
import org.openra2.renderer.scene.SceneAssets;
import org.openra2.renderer.scene.SpriteBatch;
import org.openra2.renderer.scene.SpriteInstance;

/**
 * 使用最近邻采样的纯 CPU 等距场景渲染器。
 *
 * <p>它消费与 GPU 路径相同的 {@link SpriteBatch} 与 {@link PagedSpriteBatch}，以便在没有 Vulkan
 * 设备时仍能验收绘制计划、多页批打包和调色盘查找。索引 0 保持透明，不覆盖已经画上的像素。使用 {@link
 * org.openra2.renderer.palette.ShadowPalette} 的精灵按阴影叠画规则把目标像素 RGB 各整除 2。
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
     * 把已经打包好的精灵批栅格化到画布。公开此方法是为了让测试能直接验证批数据，而不再经过绘制计划。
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
        blitBatch(image, batch);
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
        byte[] paletteRgba = palettes.copyRowsRgba(0, palettes.paletteCount());
        int pageWidth = atlas.pageWidth();
        for (PagedSpriteBatch.DrawRun run : batch.drawRuns()) {
            byte[] pageAtlas = atlas.pageIndicesCopy(run.pageIndex());
            for (int i = 0; i < run.instanceCount(); i++) {
                SpriteInstance instance = batch.instances().get(run.firstInstance() + i);
                blit(image, instance, pageAtlas, pageWidth, paletteRgba);
            }
        }
        return image;
    }

    /**
     * 按缩放 1 把一份绘制计划叠画到已有画布上，用于不受摄像机缩放影响的屏幕界面。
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
        blitBatch(image, batch);
    }

    /**
     * 把批中的实例叠画到画布上。
     *
     * @param image 画布
     * @param batch 精灵批
     */
    private void blitBatch(ArgbImage image, SpriteBatch batch) {
        PaletteTable palettes = batch.palettes();
        byte[] paletteRgba = palettes.rgbaCopy();
        byte[] atlas = batch.atlas().indicesCopy();
        int atlasWidth = batch.atlas().width();
        for (SpriteInstance instance : batch.instances()) {
            blit(image, instance, atlas, atlasWidth, paletteRgba);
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
     * 用最近邻把一个实例画到画布上。
     *
     * @param image 画布
     * @param instance 实例
     * @param atlas 图集索引
     * @param atlasWidth 图集宽度
     * @param paletteRgba 调色盘表
     */
    private static void blit(
            ArgbImage image,
            SpriteInstance instance,
            byte[] atlas,
            int atlasWidth,
            byte[] paletteRgba) {
        int destX = Math.round(instance.destX());
        int destY = Math.round(instance.destY());
        int destWidth = Math.max(1, Math.round(instance.destWidth()));
        int destHeight = Math.max(1, Math.round(instance.destHeight()));
        int srcWidth = instance.atlasWidth();
        int srcHeight = instance.atlasHeight();
        int paletteRow = instance.paletteRow();
        for (int y = 0; y < destHeight; y++) {
            int srcY = y * srcHeight / destHeight;
            for (int x = 0; x < destWidth; x++) {
                int srcX = x * srcWidth / destWidth;
                int index =
                        atlas[(instance.atlasY() + srcY) * atlasWidth + (instance.atlasX() + srcX)]
                                & 0xFF;
                if (index == 0) {
                    continue;
                }
                if (instance.darkenDestination()) {
                    // 对齐 VoxelDrawable.BlitVoxelToSurface / ShpRenderer.DrawShadow：目标通道整除 2。
                    image.darkenPixelByHalfIfVisible(destX + x, destY + y);
                    continue;
                }
                int base = (paletteRow * 256 + index) * 4;
                int argb =
                        0xFF000000
                                | ((paletteRgba[base] & 0xFF) << 16)
                                | ((paletteRgba[base + 1] & 0xFF) << 8)
                                | (paletteRgba[base + 2] & 0xFF);
                image.setPixelIfVisible(destX + x, destY + y, argb);
            }
        }
    }

    /** 关闭后拒绝再渲染。 */
    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("软件渲染器已经关闭");
        }
    }
}
