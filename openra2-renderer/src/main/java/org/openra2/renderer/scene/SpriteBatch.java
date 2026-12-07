package org.openra2.renderer.scene;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.openra2.assets.pal.Palette;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.RenderException;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;
import org.openra2.renderer.palette.ShadowPalette;

/**
 * 一次调色盘精灵批：已排序的实例，加上它们共享的索引图集和调色盘表。
 *
 * <p>地形图块先于精灵，且都保持 {@link DrawPlan} 中的画家算法顺序。所有实例在一次绘制中提交，而不是每个精灵单独提交。
 */
public final class SpriteBatch {

    private final IndexAtlas atlas;
    private final PaletteTable palettes;
    private final List<SpriteInstance> instances;

    /**
     * 保存已经打包好的批。
     *
     * @param atlas 图集
     * @param palettes 调色盘表
     * @param instances 实例
     */
    private SpriteBatch(IndexAtlas atlas, PaletteTable palettes, List<SpriteInstance> instances) {
        this.atlas = atlas;
        this.palettes = palettes;
        this.instances = instances;
    }

    /**
     * 按绘制计划打包精灵批。
     *
     * @param plan 已排序的绘制计划，不得为 {@code null}，且至少包含一项
     * @param assets 资源表，不得为 {@code null}
     * @param zoom 位图缩放，必须为正的有限值；通常等于摄像机缩放
     * @return 精灵批，永不为 {@code null}
     * @throws NullPointerException 若 {@code plan} 或 {@code assets} 为 {@code null}
     * @throws IllegalArgumentException 若计划为空或缩放不合法
     * @throws RenderException 若引用的资源或图块不存在
     */
    public static SpriteBatch pack(DrawPlan plan, SceneAssets assets, float zoom) {
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(assets, "assets");
        if (!(zoom > 0.0f) || Float.isInfinite(zoom)) {
            throw new IllegalArgumentException("缩放必须是正的有限值: " + zoom);
        }
        if (plan.terrainCount() == 0 && plan.spriteCount() == 0) {
            throw new IllegalArgumentException("不能为完全空白的绘制计划打包精灵批");
        }
        List<IndexedBitmap> bitmaps = new ArrayList<>();
        List<Palette> uniquePalettes = new ArrayList<>();
        Set<AssetId> seenPalettes = new LinkedHashSet<>();
        Set<AtlasKey> seenKeys = new LinkedHashSet<>();
        for (TerrainDraw draw : plan.terrain()) {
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
            IndexedBitmap bitmap = IndexedBitmap.fromTile(tile, draw.tile(), draw.extraOnly());
            if (seenKeys.add(bitmap.key())) {
                bitmaps.add(bitmap);
            }
            addPalette(assets, seenPalettes, uniquePalettes, draw.palette());
        }
        for (SpriteDraw draw : plan.sprites()) {
            IndexedBitmap bitmap =
                    IndexedBitmap.fromSprite(assets.sprite(draw.sprite()), draw.frame());
            if (seenKeys.add(bitmap.key())) {
                bitmaps.add(bitmap);
            }
            addPalette(assets, seenPalettes, uniquePalettes, draw.palette());
        }
        IndexAtlas atlas = AtlasPacker.pack(bitmaps);
        PaletteTable paletteTable = new PaletteTable(uniquePalettes);
        SceneDepth.Scale depthScale = SceneDepth.fromPlan(plan, zoom);
        float terrainDepthOffsetScale = depthScale.terrainDepthOffsetScale();
        List<SpriteInstance> instances = new ArrayList<>();
        List<TerrainDraw> terrainDraws = plan.terrain();
        for (int i = 0; i < terrainDraws.size(); i++) {
            TerrainDraw draw = terrainDraws.get(i);
            AtlasKey key =
                    draw.extraOnly()
                            ? AtlasKey.tileExtra(draw.tile(), draw.column(), draw.row())
                            : AtlasKey.tile(draw.tile(), draw.column(), draw.row());
            instances.add(
                    instance(
                            atlas.region(key),
                            draw.screenX(),
                            draw.screenY(),
                            zoom,
                            paletteTable.rowOf(draw.palette()),
                            BlendMode.OPAQUE,
                            1.0f,
                            depthScale.groundBaseDepth(i),
                            depthScale.terrainWorldBase(draw),
                            terrainDepthOffsetScale,
                            draw.tint()));
        }
        for (SpriteDraw draw : plan.sprites()) {
            BlendMode blendMode =
                    draw.blendMode() == BlendMode.OPAQUE && ShadowPalette.ID.equals(draw.palette())
                            ? BlendMode.SHADOW
                            : draw.blendMode();
            float baseDepth = depthScale.spriteBaseDepth(draw);
            instances.add(
                    instance(
                            atlas.region(AtlasKey.sprite(draw.sprite(), draw.frame())),
                            draw.screenX(),
                            draw.screenY(),
                            zoom * draw.scale(),
                            paletteTable.rowOf(draw.palette()),
                            blendMode,
                            draw.opacity(),
                            baseDepth,
                            baseDepth,
                            0.0f,
                            draw.tint()));
        }
        return new SpriteBatch(atlas, paletteTable, Collections.unmodifiableList(instances));
    }

    /**
     * 返回共享图集。
     *
     * @return 图集，永不为 {@code null}
     */
    public IndexAtlas atlas() {
        return atlas;
    }

    /**
     * 返回共享调色盘表。
     *
     * @return 调色盘表，永不为 {@code null}
     */
    public PaletteTable palettes() {
        return palettes;
    }

    /**
     * 返回已排序的实例列表。
     *
     * @return 不可变列表，永不为 {@code null}
     */
    public List<SpriteInstance> instances() {
        return instances;
    }

    /**
     * 返回实例数量。
     *
     * @return 数量，恒为正
     */
    public int instanceCount() {
        return instances.size();
    }

    /**
     * 把实例数据按 72 字节顶点布局写成小端字节：{@code dest(vec4)}、{@code uv(vec4)}、{@code depthParams(vec4)}、{@code
     * paletteRow(uint)}、{@code blendMode(uint)}、{@code tint(vec4)}。
     *
     * <p>UV 使用图集归一化坐标，覆盖子矩形的左上到右下边缘，由光栅化在像素中心取样。
     *
     * @return 字节缓冲，位置为 0，永不为 {@code null}
     */
    public ByteBuffer instanceBytes() {
        ByteBuffer buffer =
                ByteBuffer.allocate(instances.size() * SpriteInstance.strideInBytes())
                        .order(ByteOrder.LITTLE_ENDIAN);
        float atlasWidth = atlas.width();
        float atlasHeight = atlas.height();
        for (SpriteInstance instance : instances) {
            buffer.putFloat(instance.destX());
            buffer.putFloat(instance.destY());
            buffer.putFloat(instance.destWidth());
            buffer.putFloat(instance.destHeight());
            buffer.putFloat(instance.atlasX() / atlasWidth);
            buffer.putFloat(instance.atlasY() / atlasHeight);
            buffer.putFloat((instance.atlasX() + instance.atlasWidth()) / atlasWidth);
            buffer.putFloat((instance.atlasY() + instance.atlasHeight()) / atlasHeight);
            buffer.putFloat(instance.baseDepth());
            buffer.putFloat(instance.worldDepthBase());
            buffer.putFloat(instance.depthOffsetScale());
            buffer.putFloat(instance.opacity());
            buffer.putInt(instance.paletteRow());
            buffer.putInt(instance.blendMode().shaderId());
            buffer.putFloat(instance.tintR());
            buffer.putFloat(instance.tintG());
            buffer.putFloat(instance.tintB());
            buffer.putFloat(0.0f);
        }
        buffer.flip();
        return buffer;
    }

    /**
     * 注册调色盘，保持首次出现的顺序。
     *
     * @param assets 资源表
     * @param seen 已出现的标识
     * @param unique 顺序列表
     * @param id 调色盘标识
     */
    private static void addPalette(
            SceneAssets assets, Set<AssetId> seen, List<Palette> unique, AssetId id) {
        if (seen.add(id)) {
            unique.add(assets.palette(id));
        }
    }

    /**
     * 按图集区域和屏幕锚点生成实例。
     *
     * @param region 图集区域
     * @param screenX 锚点 X
     * @param screenY 锚点 Y
     * @param zoom 缩放
     * @param paletteRow 调色盘行
     * @param blendMode 混合模式
     * @param opacity 不透明度
     * @param baseDepth 基准深度
     * @param worldDepthBase 世界深度起点
     * @param depthOffsetScale 深度偏移步长
     * @param tint RGB 染色倍率
     * @return 实例
     */
    private static SpriteInstance instance(
            AtlasRegion region,
            float screenX,
            float screenY,
            float zoom,
            int paletteRow,
            BlendMode blendMode,
            float opacity,
            float baseDepth,
            float worldDepthBase,
            float depthOffsetScale,
            RgbTint tint) {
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
                blendMode,
                opacity,
                baseDepth,
                worldDepthBase,
                depthOffsetScale,
                tint.red(),
                tint.green(),
                tint.blue());
    }
}
