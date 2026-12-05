package org.openra2.renderer.scene;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;
import org.openra2.renderer.palette.ShadowPalette;

/**
 * 消费常驻多页图集与常驻调色盘表的增量精灵批打包结果。
 *
 * <p>打包时优先查询 {@link PagedIndexAtlas} 与 {@link
 * ResidentPaletteTable}，命中缓存时跳过一切位图解包与调色盘查表；跨页绘制时把相邻同页实例合并为 {@link DrawRun}，严格保留 {@link DrawPlan}
 * 原有的画家算法前后顺序。
 */
public final class PagedSpriteBatch {

    private final List<SpriteInstance> instances;
    private final List<DrawRun> drawRuns;
    private final int pageWidth;
    private final int pageHeight;

    /**
     * 构造多页精灵批。
     *
     * @param instances 已排序实例列表
     * @param drawRuns 合并后的同页绘制段列表
     * @param pageWidth 图集页宽度
     * @param pageHeight 图集页高度
     */
    private PagedSpriteBatch(
            List<SpriteInstance> instances, List<DrawRun> drawRuns, int pageWidth, int pageHeight) {
        this.instances = instances;
        this.drawRuns = drawRuns;
        this.pageWidth = pageWidth;
        this.pageHeight = pageHeight;
    }

    /**
     * 按绘制计划向常驻多页图集和调色盘表打包本帧实例。允许空绘制计划（返回零实例空批）。
     *
     * @param plan 已排序的绘制计划，不得为 {@code null}
     * @param assets 资源表，不得为 {@code null}
     * @param zoom 位图缩放，必须为正的有限值
     * @param atlas 常驻多页图集，不得为 {@code null}
     * @param palettes 常驻调色盘表，不得为 {@code null}
     * @return 打包完成的精灵批，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若缩放不是正的有限值
     * @throws RenderException 若引用的资源不存在或超出单页图集上限
     */
    public static PagedSpriteBatch pack(
            DrawPlan plan,
            SceneAssets assets,
            float zoom,
            PagedIndexAtlas atlas,
            ResidentPaletteTable palettes) {
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(assets, "assets");
        Objects.requireNonNull(atlas, "atlas");
        Objects.requireNonNull(palettes, "palettes");
        if (!(zoom > 0.0f) || Float.isInfinite(zoom)) {
            throw new IllegalArgumentException("缩放必须是正的有限值: " + zoom);
        }
        int totalCount = plan.terrainCount() + plan.spriteCount();
        if (totalCount == 0) {
            return new PagedSpriteBatch(
                    List.of(), List.of(), atlas.pageWidth(), atlas.pageHeight());
        }
        List<SpriteInstance> instances = new ArrayList<>(totalCount);
        List<DrawRun> runs = new ArrayList<>();
        int currentPage = -1;
        int currentStart = 0;
        int currentCount = 0;

        for (TerrainDraw draw : plan.terrain()) {
            AtlasKey key =
                    draw.extraOnly()
                            ? AtlasKey.tileExtra(draw.tile(), draw.column(), draw.row())
                            : AtlasKey.tile(draw.tile(), draw.column(), draw.row());
            PagedAtlasRegion region =
                    atlas.getOrInsert(
                            key,
                            () -> {
                                TmpFile tileset = assets.tileset(draw.tile());
                                TmpTile tile =
                                        tileset.tileAt(draw.column(), draw.row())
                                                .orElseThrow(
                                                        () ->
                                                                new RenderException(
                                                                        "地形模板 "
                                                                                + draw.tile()
                                                                                + " 在 "
                                                                                + draw.column()
                                                                                + ","
                                                                                + draw.row()
                                                                                + " 没有图块"));
                                return IndexedBitmap.fromTile(tile, draw.tile(), draw.extraOnly());
                            });
            int paletteRow =
                    palettes.getOrInsert(draw.palette(), () -> assets.palette(draw.palette()));
            int instanceIndex = instances.size();
            instances.add(
                    instance(region, draw.screenX(), draw.screenY(), zoom, paletteRow, false));
            if (region.pageIndex() == currentPage) {
                currentCount++;
            } else {
                if (currentCount > 0) {
                    runs.add(new DrawRun(currentPage, currentStart, currentCount));
                }
                currentPage = region.pageIndex();
                currentStart = instanceIndex;
                currentCount = 1;
            }
        }

        for (SpriteDraw draw : plan.sprites()) {
            AtlasKey key = AtlasKey.sprite(draw.sprite(), draw.frame());
            PagedAtlasRegion region =
                    atlas.getOrInsert(
                            key,
                            () ->
                                    IndexedBitmap.fromSprite(
                                            assets.sprite(draw.sprite()), draw.frame()));
            int paletteRow =
                    palettes.getOrInsert(draw.palette(), () -> assets.palette(draw.palette()));
            int instanceIndex = instances.size();
            instances.add(
                    instance(
                            region,
                            draw.screenX(),
                            draw.screenY(),
                            zoom,
                            paletteRow,
                            ShadowPalette.ID.equals(draw.palette())));
            if (region.pageIndex() == currentPage) {
                currentCount++;
            } else {
                if (currentCount > 0) {
                    runs.add(new DrawRun(currentPage, currentStart, currentCount));
                }
                currentPage = region.pageIndex();
                currentStart = instanceIndex;
                currentCount = 1;
            }
        }

        if (currentCount > 0) {
            runs.add(new DrawRun(currentPage, currentStart, currentCount));
        }
        return new PagedSpriteBatch(
                Collections.unmodifiableList(instances),
                Collections.unmodifiableList(runs),
                atlas.pageWidth(),
                atlas.pageHeight());
    }

    /**
     * 返回按画家算法排好序的全体实例列表。
     *
     * @return 不可变实例列表，永不为 {@code null}
     */
    public List<SpriteInstance> instances() {
        return instances;
    }

    /**
     * 返回连续同页合并后的绘制段列表，保持与 {@link #instances()} 完全一致的提交顺序。
     *
     * @return 不可变绘制段列表，永不为 {@code null}
     */
    public List<DrawRun> drawRuns() {
        return drawRuns;
    }

    /**
     * 返回实例总数。
     *
     * @return 实例数，非负
     */
    public int instanceCount() {
        return instances.size();
    }

    /**
     * 判断本批是否为空（无任何绘制实例）。
     *
     * @return 若实例数为 0 返回 {@code true}
     */
    public boolean isEmpty() {
        return instances.isEmpty();
    }

    /**
     * 返回本批归一化 UV 时所使用的图集页宽度。
     *
     * @return 页宽度，恒为正
     */
    public int pageWidth() {
        return pageWidth;
    }

    /**
     * 返回本批归一化 UV 时所使用的图集页高度。
     *
     * @return 页高度，恒为正
     */
    public int pageHeight() {
        return pageHeight;
    }

    /**
     * 把全部实例数据按 40 字节顶点布局以小端字节序写入预分配的 {@code destination} 当前位置，避免每帧堆分配；调用结束后保留原缓冲字节序，position 前进
     * {@code instanceCount() * 40} 字节。
     *
     * @param destination 目标字节缓冲，不得为 {@code null}
     * @return 实际写入的字节数
     * @throws NullPointerException 若 {@code destination} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code destination.remaining()} 不足以容纳全部实例
     */
    public int writeInstanceBytes(ByteBuffer destination) {
        Objects.requireNonNull(destination, "destination");
        int requiredBytes = instances.size() * SpriteInstance.strideInBytes();
        if (destination.remaining() < requiredBytes) {
            throw new IllegalArgumentException(
                    "目标实例缓冲剩余空间不足: need="
                            + requiredBytes
                            + ", remaining="
                            + destination.remaining());
        }
        ByteOrder previousOrder = destination.order();
        destination.order(ByteOrder.LITTLE_ENDIAN);
        try {
            float atlasWidth = pageWidth;
            float atlasHeight = pageHeight;
            for (SpriteInstance instance : instances) {
                destination.putFloat(instance.destX());
                destination.putFloat(instance.destY());
                destination.putFloat(instance.destWidth());
                destination.putFloat(instance.destHeight());
                destination.putFloat(instance.atlasX() / atlasWidth);
                destination.putFloat(instance.atlasY() / atlasHeight);
                destination.putFloat((instance.atlasX() + instance.atlasWidth()) / atlasWidth);
                destination.putFloat((instance.atlasY() + instance.atlasHeight()) / atlasHeight);
                destination.putInt(instance.paletteRow());
                destination.putInt(instance.darkenDestination() ? 1 : 0);
            }
        } finally {
            destination.order(previousOrder);
        }
        return requiredBytes;
    }

    /**
     * 分配一个新的小端 {@link ByteBuffer} 并写入全部实例数据。
     *
     * @return 位置为 0 的字节缓冲，永不为 {@code null}
     */
    public ByteBuffer instanceBytes() {
        ByteBuffer buffer =
                ByteBuffer.allocate(instances.size() * SpriteInstance.strideInBytes())
                        .order(ByteOrder.LITTLE_ENDIAN);
        writeInstanceBytes(buffer);
        buffer.flip();
        return buffer;
    }

    /**
     * 构造单个图集区域的屏幕实例。
     *
     * @param region 多页图集区域
     * @param screenX 屏幕锚点 X
     * @param screenY 屏幕锚点 Y
     * @param zoom 缩放倍数
     * @param paletteRow 调色盘行下标
     * @param darkenDestination 是否启用 50% 阴影半暗混合
     * @return 实例
     */
    private static SpriteInstance instance(
            PagedAtlasRegion region,
            float screenX,
            float screenY,
            float zoom,
            int paletteRow,
            boolean darkenDestination) {
        return new SpriteInstance(
                screenX + region.originX() * zoom,
                screenY + region.originY() * zoom,
                region.width() * zoom,
                region.height() * zoom,
                region.atlasX(),
                region.atlasY(),
                region.width(),
                region.height(),
                paletteRow,
                darkenDestination);
    }

    /**
     * 连续使用同一张图集页的实例化绘制段，保证跨页时仍精确遵循画家算法绘制顺序。
     *
     * @param pageIndex 图集页下标，必须非负
     * @param firstInstance 起始实例下标，必须非负
     * @param instanceCount 实例数量，必须为正
     */
    public record DrawRun(int pageIndex, int firstInstance, int instanceCount) {

        /**
         * 校验绘制段参数。
         *
         * @throws IllegalArgumentException 若下标为负或实例数量非正
         */
        public DrawRun {
            if (pageIndex < 0) {
                throw new IllegalArgumentException("图集页下标必须非负: " + pageIndex);
            }
            if (firstInstance < 0) {
                throw new IllegalArgumentException("起始实例下标必须非负: " + firstInstance);
            }
            if (instanceCount <= 0) {
                throw new IllegalArgumentException("绘制段实例数必须为正: " + instanceCount);
            }
        }
    }
}
