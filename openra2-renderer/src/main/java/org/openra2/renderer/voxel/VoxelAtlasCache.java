package org.openra2.renderer.voxel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.VplFile;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.math.Angle;
import org.openra2.renderer.scene.AtlasKey;
import org.openra2.renderer.scene.IndexedBitmap;
import org.openra2.renderer.scene.PagedAtlasRegion;
import org.openra2.renderer.scene.PagedIndexAtlas;

/**
 * 面向实时渲染的 VXL 体素按需 32/64 朝向图集缓存。
 *
 * <p>保留 {@link VoxelRasterizer} 与 {@code voxels.vpl} 的原版像素级投影观感，同时把任意 0–255 地图方向或 {@link Angle}
 * 量化到指定朝向桶数（常用 {@link #FACINGS_32} 或 {@link #FACINGS_64}）后仅光栅化一次，将主体与阴影直接写入常驻 {@link
 * PagedIndexAtlas}，避免每帧对运动载具重复运行软件体素光栅化。
 */
public final class VoxelAtlasCache {

    /** 标准 32 朝向分桶数（每步 11.25 度）。 */
    public static final int FACINGS_32 = 32;

    /** 高精度 64 朝向分桶数（每步 5.625 度）。 */
    public static final int FACINGS_64 = 64;

    /** 允许的最小朝向分桶数。 */
    public static final int MIN_FACINGS = 1;

    /** 允许的最大朝向分桶数。 */
    public static final int MAX_FACINGS = 256;

    private final PagedIndexAtlas atlas;
    private final Map<CacheKey, CachedEntry> cache = new LinkedHashMap<>();
    private long rasterizationCount;
    private long cacheHits;
    private long cacheMisses;

    /**
     * 基于给定的持久化多页图集构造体素方向缓存。
     *
     * @param atlas 宿主多页图集，不得为 {@code null}
     * @throws NullPointerException 若 {@code atlas} 为 {@code null}
     */
    public VoxelAtlasCache(PagedIndexAtlas atlas) {
        this.atlas = Objects.requireNonNull(atlas, "atlas");
    }

    /**
     * 返回宿主多页图集。
     *
     * @return 多页图集，永不为 {@code null}
     */
    public PagedIndexAtlas atlas() {
        return atlas;
    }

    /**
     * 把 0–255 地图方向按最近邻四舍五入（含 0/256 环绕）量化到 {@code [0, facingCount)} 朝向桶。
     *
     * @param direction256 地图朝向（只取低 8 位）
     * @param facingCount 目标朝向桶数，必须位于 {@code [1, 256]}
     * @return 量化后的朝向桶下标 {@code [0, facingCount)}
     * @throws IllegalArgumentException 若 {@code facingCount} 超出范围
     */
    public static int quantizeFacing(int direction256, int facingCount) {
        checkFacingCount(facingCount);
        int wrapped = direction256 & 0xFF;
        return ((int) Math.floor((wrapped * facingCount + 128.0) / 256.0)) % facingCount;
    }

    /**
     * 把确定性角度 {@link Angle} 按最近邻（含满周环绕）量化到 {@code [0, facingCount)} 朝向桶。
     *
     * @param angle 确定性角度，不得为 {@code null}
     * @param facingCount 目标朝向桶数，必须位于 {@code [1, 256]}
     * @return 量化后的朝向桶下标 {@code [0, facingCount)}
     * @throws NullPointerException 若 {@code angle} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code facingCount} 超出范围
     */
    public static int quantizeAngle(Angle angle, int facingCount) {
        Objects.requireNonNull(angle, "angle");
        checkFacingCount(facingCount);
        long halfTurn = Angle.FULL_TURN / 2L;
        return (int) (((long) angle.toBrads() * facingCount + halfTurn) / Angle.FULL_TURN)
                % facingCount;
    }

    /**
     * 把朝向桶下标换算回对应的标准 0–255 地图方向。
     *
     * @param facingBucket 朝向桶下标，必须位于 {@code [0, facingCount)}
     * @param facingCount 朝向桶数，必须位于 {@code [1, 256]}
     * @return 位于 {@code [0, 255]} 的代表性方向
     * @throws IllegalArgumentException 若参数越界
     */
    public static int quantizedDirection(int facingBucket, int facingCount) {
        checkFacingCount(facingCount);
        if (facingBucket < 0 || facingBucket >= facingCount) {
            throw new IllegalArgumentException(
                    "朝向桶下标越界: " + facingBucket + ", facingCount=" + facingCount);
        }
        return (int) Math.round(facingBucket * 256.0 / facingCount) & 0xFF;
    }

    /**
     * 按 0–255 方向在默认 0 号阴影部件与给定分桶精度下按需获取或光栅化体素，并缓存进 {@link PagedIndexAtlas}。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 配套 HVA，不得为 {@code null}
     * @param direction256 地图朝向（只取低 8 位）
     * @param facingCount 目标朝向分桶数，必须位于 {@code [1, 256]}
     * @param lighting VPL 查找表，不得为 {@code null}
     * @return 已写入图集的缓存条目，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code facingCount} 超出范围
     */
    public Entry getOrRasterize(
            VxlFile model,
            Optional<HvaFile> animation,
            int direction256,
            int facingCount,
            Optional<VplFile> lighting) {
        return getOrRasterize(model, animation, direction256, facingCount, lighting, 0);
    }

    /**
     * 按 {@link Angle} 在指定阴影部件与分桶精度下按需获取或光栅化体素，并缓存进 {@link PagedIndexAtlas}。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 配套 HVA，不得为 {@code null}
     * @param angle 确定性角度，不得为 {@code null}
     * @param facingCount 目标朝向分桶数，必须位于 {@code [1, 256]}
     * @param lighting VPL 查找表，不得为 {@code null}
     * @param shadowSection 阴影部件下标，必须非负
     * @return 已写入图集的缓存条目，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若参数不合法
     */
    public Entry getOrRasterize(
            VxlFile model,
            Optional<HvaFile> animation,
            Angle angle,
            int facingCount,
            Optional<VplFile> lighting,
            int shadowSection) {
        Objects.requireNonNull(angle, "angle");
        checkFacingCount(facingCount);
        int bucket = quantizeAngle(angle, facingCount);
        int dir256 = quantizedDirection(bucket, facingCount);
        return getOrRasterize(model, animation, dir256, facingCount, lighting, shadowSection);
    }

    /**
     * 按 0–255 方向在指定阴影部件与分桶精度下按需获取或光栅化体素，并缓存进 {@link PagedIndexAtlas}。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 配套 HVA，不得为 {@code null}
     * @param direction256 地图朝向（只取低 8 位）
     * @param facingCount 目标朝向分桶数，必须位于 {@code [1, 256]}
     * @param lighting VPL 查找表，不得为 {@code null}
     * @param shadowSection 阴影部件下标，必须非负
     * @return 已写入图集的缓存条目，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code facingCount} 或 {@code shadowSection} 不合法
     */
    public Entry getOrRasterize(
            VxlFile model,
            Optional<HvaFile> animation,
            int direction256,
            int facingCount,
            Optional<VplFile> lighting,
            int shadowSection) {
        return getOrCreate(model, animation, direction256, facingCount, lighting, shadowSection)
                .entry();
    }

    /**
     * 按需获取或光栅化量化朝向对应的双帧（主体+阴影）{@link ShpFile}，供与 {@code DrawPlan}/{@code SceneAssets} 管线对接。
     *
     * @param model 体素模型，不得为 {@code null}
     * @param animation 配套 HVA，不得为 {@code null}
     * @param direction256 地图朝向（只取低 8 位）
     * @param facingCount 目标朝向分桶数，必须位于 {@code [1, 256]}
     * @param lighting VPL 查找表，不得为 {@code null}
     * @param shadowSection 阴影部件下标，必须非负
     * @return 缓存的 2 帧精灵，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若 {@code facingCount} 或 {@code shadowSection} 不合法
     */
    public ShpFile getOrBuildSprite(
            VxlFile model,
            Optional<HvaFile> animation,
            int direction256,
            int facingCount,
            Optional<VplFile> lighting,
            int shadowSection) {
        return getOrCreate(model, animation, direction256, facingCount, lighting, shadowSection)
                .sprite();
    }

    /**
     * 查询已经缓存的朝向条目，未命中时不会触发体素光栅化。
     *
     * @param modelId 模型标识，不得为 {@code null}
     * @param direction256 地图朝向（只取低 8 位）
     * @param facingCount 朝向分桶数，必须位于 {@code [1, 256]}
     * @param shadowSection 阴影部件下标，必须非负
     * @return 缓存条目；未命中时为空
     * @throws NullPointerException 若 {@code modelId} 为 {@code null}
     * @throws IllegalArgumentException 若参数不合法
     */
    public Optional<Entry> find(
            AssetId modelId, int direction256, int facingCount, int shadowSection) {
        Objects.requireNonNull(modelId, "modelId");
        checkFacingCount(facingCount);
        if (shadowSection < 0) {
            throw new IllegalArgumentException("阴影部件下标必须非负: " + shadowSection);
        }
        int bucket = quantizeFacing(direction256, facingCount);
        CachedEntry found = cache.get(new CacheKey(modelId, facingCount, bucket, shadowSection));
        return Optional.ofNullable(found).map(CachedEntry::entry);
    }

    /** 清空方向缓存索引（不清除宿主 {@link PagedIndexAtlas} 中共用的其它场景纹理）。 */
    public void clear() {
        cache.clear();
    }

    /**
     * 返回实际执行软件体素光栅化的总次数。
     *
     * @return 光栅化次数，非负
     */
    public long rasterizationCount() {
        return rasterizationCount;
    }

    /**
     * 返回命中缓存的次数。
     *
     * @return 缓存命中次数，非负
     */
    public long cacheHits() {
        return cacheHits;
    }

    /**
     * 返回未命中缓存并触发光栅化的次数。
     *
     * @return 缓存未命中次数，非负
     */
    public long cacheMisses() {
        return cacheMisses;
    }

    /**
     * 返回当前缓存的不同朝向条目数量。
     *
     * @return 条目数量，非负
     */
    public int cachedEntryCount() {
        return cache.size();
    }

    /**
     * 按量化朝向桶读取或按需光栅化体素模型的缓存条目。
     *
     * @param model 体素模型资产，不可为 {@code null}
     * @param animation 可选 HVA 骨骼动画资产，不可为 {@code null}
     * @param direction256 256 级离散朝向角
     * @param facingCount 朝向量化分桶数
     * @param lighting 可选 VPL 光照表，不可为 {@code null}
     * @param shadowSection 单独渲染阴影时使用的节索引，或负数表示默认模式
     * @return 已命中或新建的缓存条目，永不为 {@code null}
     */
    private CachedEntry getOrCreate(
            VxlFile model,
            Optional<HvaFile> animation,
            int direction256,
            int facingCount,
            Optional<VplFile> lighting,
            int shadowSection) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(animation, "animation");
        Objects.requireNonNull(lighting, "lighting");
        checkFacingCount(facingCount);
        if (shadowSection < 0) {
            throw new IllegalArgumentException("阴影部件下标必须非负: " + shadowSection);
        }
        int clampedShadow =
                model.sectionCount() > 0 ? Math.min(shadowSection, model.sectionCount() - 1) : 0;
        int bucket = quantizeFacing(direction256, facingCount);
        CacheKey key = new CacheKey(model.id(), facingCount, bucket, clampedShadow);
        CachedEntry existing = cache.get(key);
        if (existing != null) {
            cacheHits++;
            return existing;
        }
        cacheMisses++;
        rasterizationCount++;
        int quantizedDir = quantizedDirection(bucket, facingCount);
        VoxelRaster raster =
                VoxelRasterizer.render(model, animation, quantizedDir, lighting, clampedShadow);
        AtlasKey bodyKey = AtlasKey.voxelBody(model.id(), quantizedDir, clampedShadow);
        AtlasKey shadowKey = AtlasKey.voxelShadow(model.id(), quantizedDir, clampedShadow);
        PagedAtlasRegion bodyRegion =
                atlas.getOrInsert(
                        bodyKey,
                        () ->
                                new IndexedBitmap(
                                        bodyKey,
                                        0,
                                        0,
                                        raster.width(),
                                        raster.height(),
                                        raster.body()));
        PagedAtlasRegion shadowRegion =
                atlas.getOrInsert(
                        shadowKey,
                        () ->
                                new IndexedBitmap(
                                        shadowKey,
                                        0,
                                        0,
                                        raster.width(),
                                        raster.height(),
                                        raster.shadow()));
        Entry entry =
                new Entry(
                        bucket,
                        quantizedDir,
                        raster.width(),
                        raster.height(),
                        bodyKey,
                        bodyRegion,
                        shadowKey,
                        shadowRegion,
                        raster.hasBody(),
                        containsNonZero(raster.shadow()));
        ShpFile sprite = raster.toSprite(VoxelRasterizer.spriteId(model.id().name(), quantizedDir));
        CachedEntry created = new CachedEntry(entry, sprite);
        cache.put(key, created);
        return created;
    }

    /**
     * 检查光栅化缓冲中是否存在非透明像素索引。
     *
     * @param data 索引像素缓冲，不可为 {@code null}
     * @return 若至少包含一个非 {@code 0} 像素则返回 {@code true}
     */
    private static boolean containsNonZero(byte[] data) {
        for (int i = 0; i < data.length; i++) {
            if (data[i] != 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * 校验朝向分桶数量是否处于引擎允许范围 {@code [MIN_FACINGS, MAX_FACINGS]}。
     *
     * @param facingCount 待校验的朝向分桶数
     * @throws IllegalArgumentException 当 {@code facingCount} 越界时抛出
     */
    private static void checkFacingCount(int facingCount) {
        if (facingCount < MIN_FACINGS || facingCount > MAX_FACINGS) {
            throw new IllegalArgumentException(
                    "朝向分桶数必须位于 [" + MIN_FACINGS + ", " + MAX_FACINGS + "]: " + facingCount);
        }
    }

    /**
     * 单条已写入多页图集的体素朝向缓存结果。
     *
     * @param facingBucket 量化后的朝向桶下标
     * @param quantizedDirection 量化后的 0–255 地图朝向
     * @param width 裁剪画布宽度（像素）
     * @param height 裁剪画布高度（像素）
     * @param bodyKey 主体位图在图集中的键，不得为 {@code null}
     * @param bodyRegion 主体位图在多页图集中的区域，不得为 {@code null}
     * @param shadowKey 阴影位图在图集中的键，不得为 {@code null}
     * @param shadowRegion 阴影位图在多页图集中的区域，不得为 {@code null}
     * @param hasBody 主体是否包含非透明像素
     * @param hasShadow 阴影是否包含非透明像素
     */
    public record Entry(
            int facingBucket,
            int quantizedDirection,
            int width,
            int height,
            AtlasKey bodyKey,
            PagedAtlasRegion bodyRegion,
            AtlasKey shadowKey,
            PagedAtlasRegion shadowRegion,
            boolean hasBody,
            boolean hasShadow) {

        /**
         * 校验缓存条目字段。
         *
         * @throws NullPointerException 若任一键或区域为 {@code null}
         * @throws IllegalArgumentException 若朝向、方向或画布尺寸不合法
         */
        public Entry {
            Objects.requireNonNull(bodyKey, "bodyKey");
            Objects.requireNonNull(bodyRegion, "bodyRegion");
            Objects.requireNonNull(shadowKey, "shadowKey");
            Objects.requireNonNull(shadowRegion, "shadowRegion");
            if (facingBucket < 0 || quantizedDirection < 0 || quantizedDirection > 255) {
                throw new IllegalArgumentException(
                        "朝向字段不合法: bucket=" + facingBucket + ", dir=" + quantizedDirection);
            }
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("画布尺寸必须为正: " + width + "x" + height);
            }
        }
    }

    /**
     * 用于索引已缓存体素朝向条目的复合查找键。
     *
     * @param modelId 体素模型资产标识，永不为 {@code null}
     * @param facingCount 朝向量化分桶数
     * @param facingBucket 量化后的朝向桶索引
     * @param shadowSection 单独渲染阴影的部件索引，或负数表示常规模式
     */
    private record CacheKey(
            AssetId modelId, int facingCount, int facingBucket, int shadowSection) {}

    /**
     * 缓存表内部存储的条目元数据与对应精灵帧。
     *
     * @param entry 对外暴露的多页图集缓存条目描述，永不为 {@code null}
     * @param sprite 光栅化生成的单帧 SHP 精灵数据，永不为 {@code null}
     */
    private record CachedEntry(Entry entry, ShpFile sprite) {}
}
