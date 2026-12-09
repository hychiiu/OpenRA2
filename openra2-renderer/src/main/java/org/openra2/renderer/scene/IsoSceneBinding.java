package org.openra2.renderer.scene;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.EntityView;

/**
 * 把地形标识和单位类型映射到场景资源。
 *
 * <p>默认仍可把所有实体画成同一精灵。开启 {@link #singleSpriteBuildings()} 后，多格建筑只在占地矩形的几何中心放一个 SHP，而不是按格子盖章。
 */
public final class IsoSceneBinding {

    private final AssetId tileset;
    private final AssetId terrainPalette;
    private final int maxTileColumn;
    private final SpriteChoice defaultSprite;
    private final SpriteChoice[] byType;
    private final boolean singleSpriteBuildings;

    /**
     * 用构建器字段构造绑定。
     *
     * @param tileset 地形模板
     * @param terrainPalette 地形调色盘
     * @param maxTileColumn 地形列下标上限
     * @param defaultSprite 默认精灵
     * @param byType 按类型的覆盖表，允许出现 {@code null} 槽
     * @param singleSpriteBuildings 多格建筑是否只用一个精灵
     */
    private IsoSceneBinding(
            AssetId tileset,
            AssetId terrainPalette,
            int maxTileColumn,
            SpriteChoice defaultSprite,
            SpriteChoice[] byType,
            boolean singleSpriteBuildings) {
        this.tileset = tileset;
        this.terrainPalette = terrainPalette;
        this.maxTileColumn = maxTileColumn;
        this.defaultSprite = defaultSprite;
        this.byType = byType;
        this.singleSpriteBuildings = singleSpriteBuildings;
    }

    /**
     * 创建一个构建器。
     *
     * @return 构建器，永不为 {@code null}
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 用单一地形模板、调色盘和单位精灵构造绑定；多格建筑仍按格盖章，以保持历史行为。
     *
     * @param tileset 地形模板，不得为 {@code null}
     * @param palette 共用调色盘，不得为 {@code null}
     * @param unitSprite 单位精灵，不得为 {@code null}
     * @return 绑定，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static IsoSceneBinding uniform(AssetId tileset, AssetId palette, AssetId unitSprite) {
        return builder()
                .tileset(tileset)
                .terrainPalette(palette)
                .defaultSprite(unitSprite, 0, palette)
                .singleSpriteBuildings(false)
                .build();
    }

    /**
     * 返回地形模板标识。
     *
     * @return 标识，永不为 {@code null}
     */
    public AssetId tileset() {
        return tileset;
    }

    /**
     * 返回地形调色盘标识。
     *
     * @return 标识，永不为 {@code null}
     */
    public AssetId terrainPalette() {
        return terrainPalette;
    }

    /**
     * 把地图地形标识映射为模板列下标。
     *
     * @param terrainId 单元格地形标识
     * @return 列下标，恒为非负且不超过 {@link #maxTileColumn()}
     */
    public int tileColumn(int terrainId) {
        if (terrainId < 0) {
            return 0;
        }
        if (terrainId > maxTileColumn) {
            return maxTileColumn;
        }
        return terrainId;
    }

    /**
     * 返回模板中最大可用列下标。
     *
     * @return 列下标，恒为非负
     */
    public int maxTileColumn() {
        return maxTileColumn;
    }

    /**
     * 为指定单位类型选择精灵。未单独注册的类型使用默认精灵。
     *
     * @param typeId 单位类型标识
     * @return 精灵选择，永不为 {@code null}
     */
    public SpriteChoice choiceFor(int typeId) {
        if (typeId >= 0 && typeId < byType.length && byType[typeId] != null) {
            return byType[typeId];
        }
        return defaultSprite;
    }

    /**
     * 为实体选择精灵。
     *
     * @param entity 实体，不得为 {@code null}
     * @return 精灵选择，永不为 {@code null}
     * @throws NullPointerException 若 {@code entity} 为 {@code null}
     */
    public SpriteChoice choiceFor(EntityView entity) {
        Objects.requireNonNull(entity, "entity");
        return choiceFor(entity.typeId());
    }

    /**
     * 多格建筑是否只在占地中心放置一个精灵。
     *
     * @return 若是则为 {@code true}
     */
    public boolean singleSpriteBuildings() {
        return singleSpriteBuildings;
    }

    /**
     * 一次精灵选择。可选的 {@code overlay} 在同一世界坐标叠画在主体之上，用于原版建筑的 {@code ActiveAnim}；当 {@code facingCount >
     * 1} 时由实体朝向映射对应离散朝向帧；提供 {@code infantryAnim} 时按 8 方向与行走/待机序列选取帧号；提供 {@code buildupAnim}
     * 时在新建筑部署早期播放 {@code *mk.shp} 建造序列。
     *
     * @param sprite 精灵标识，不得为 {@code null}
     * @param frame 帧下标，必须为非负
     * @param palette 调色盘标识，不得为 {@code null}
     * @param overlay 叠加精灵标识；没有叠加时为 {@code null}
     * @param overlayFrame 叠加帧下标，必须为非负
     * @param overlayAnimation 可选的叠加动画时钟步进规格；静态叠加或无叠加时为 {@code null}
     * @param facingCount 多朝向精灵帧数；小于等于 1 时始终使用固定 {@code frame}
     * @param infantryAnim 可选的 8 方向步兵动作序列；非步兵或静态回退时为 {@code null}
     * @param buildupAnim 可选的建筑建造动画规格；无建造动画时为 {@code null}
     * @param shadowFrameOffset 主体阴影帧偏移（{@code 0} 表示无阴影帧）
     * @param layers 多格建筑的附加图层（地基 {@code BibShape} 与全部 {@code *Anim} 活动动画），不得为 {@code null}
     * @param screenOffsetX 多格建筑精灵画布中心相对占地中心格菱形顶点的屏幕 X 偏移（缩放 1 像素）
     * @param screenOffsetY 多格建筑精灵画布中心相对占地中心格菱形顶点的屏幕 Y 偏移（缩放 1 像素）
     */
    public record SpriteChoice(
            AssetId sprite,
            int frame,
            AssetId palette,
            AssetId overlay,
            int overlayFrame,
            SpriteAnimation overlayAnimation,
            int facingCount,
            InfantryAnimSpec infantryAnim,
            BuildupAnimSpec buildupAnim,
            int shadowFrameOffset,
            List<StructureLayer> layers,
            int screenOffsetX,
            int screenOffsetY) {

        /**
         * 校验精灵与调色盘不得为 {@code null}，且帧下标与阴影偏移非负，并固化附加图层只读副本。
         *
         * @throws NullPointerException 若精灵、调色盘或图层列表为 {@code null}
         * @throws IllegalArgumentException 若帧下标、朝向帧数或阴影偏移为负
         */
        public SpriteChoice {
            Objects.requireNonNull(sprite, "sprite");
            Objects.requireNonNull(palette, "palette");
            Objects.requireNonNull(layers, "layers");
            if (frame < 0) {
                throw new IllegalArgumentException("帧下标不能为负: " + frame);
            }
            if (overlayFrame < 0) {
                throw new IllegalArgumentException("叠加帧下标不能为负: " + overlayFrame);
            }
            if (facingCount < 0) {
                throw new IllegalArgumentException("朝向帧数不能为负: " + facingCount);
            }
            if (shadowFrameOffset < 0) {
                throw new IllegalArgumentException("阴影帧偏移不能为负: " + shadowFrameOffset);
            }
            layers = List.copyOf(layers);
        }

        /**
         * 兼容不带附加图层与屏幕偏移的 10 参构造器（图层为空、偏移为 0）。
         *
         * @param sprite 精灵标识
         * @param frame 帧下标
         * @param palette 调色盘标识
         * @param overlay 叠加精灵标识
         * @param overlayFrame 叠加帧下标
         * @param overlayAnimation 叠加动画规格
         * @param facingCount 朝向帧数
         * @param infantryAnim 步兵动作序列
         * @param buildupAnim 建造动画规格
         * @param shadowFrameOffset 阴影帧偏移
         */
        public SpriteChoice(
                AssetId sprite,
                int frame,
                AssetId palette,
                AssetId overlay,
                int overlayFrame,
                SpriteAnimation overlayAnimation,
                int facingCount,
                InfantryAnimSpec infantryAnim,
                BuildupAnimSpec buildupAnim,
                int shadowFrameOffset) {
            this(
                    sprite,
                    frame,
                    palette,
                    overlay,
                    overlayFrame,
                    overlayAnimation,
                    facingCount,
                    infantryAnim,
                    buildupAnim,
                    shadowFrameOffset,
                    List.of(),
                    0,
                    0);
        }

        /**
         * 兼容不带步兵动作、建造动画与阴影偏移的 7 参构造器。
         *
         * @param sprite 精灵标识
         * @param frame 帧下标
         * @param palette 调色盘标识
         * @param overlay 叠加精灵标识
         * @param overlayFrame 叠加帧下标
         * @param overlayAnimation 叠加动画规格
         * @param facingCount 朝向帧数
         */
        public SpriteChoice(
                AssetId sprite,
                int frame,
                AssetId palette,
                AssetId overlay,
                int overlayFrame,
                SpriteAnimation overlayAnimation,
                int facingCount) {
            this(
                    sprite,
                    frame,
                    palette,
                    overlay,
                    overlayFrame,
                    overlayAnimation,
                    facingCount,
                    null,
                    null,
                    0);
        }

        /**
         * 兼容没有动画与朝向分桶的 5 参构造器。
         *
         * @param sprite 精灵标识
         * @param frame 帧下标
         * @param palette 调色盘标识
         * @param overlay 叠加精灵标识
         * @param overlayFrame 叠加帧下标
         */
        public SpriteChoice(
                AssetId sprite, int frame, AssetId palette, AssetId overlay, int overlayFrame) {
            this(sprite, frame, palette, overlay, overlayFrame, null, 0, null, null, 0);
        }

        /**
         * 构造没有叠加层的选择。
         *
         * @param sprite 精灵标识，不得为 {@code null}
         * @param frame 帧下标，必须为非负
         * @param palette 调色盘标识，不得为 {@code null}
         */
        public SpriteChoice(AssetId sprite, int frame, AssetId palette) {
            this(sprite, frame, palette, null, 0, null, 0, null, null, 0);
        }

        /**
         * 判断是否有叠加层。
         *
         * @return 若有叠加精灵返回 {@code true}
         */
        public boolean hasOverlay() {
            return overlay != null;
        }
    }

    /**
     * 步兵 8 方向待机与行走动画序列规格（遵循 Westwood CCWP 北起逆时针朝向顺序）。
     *
     * @param readyStart 待机序列起始帧
     * @param readyCount 待机序列每朝向帧数
     * @param readyFacingStride 待机序列相邻朝向步长
     * @param walkStart 行走序列起始帧
     * @param walkCount 行走序列每朝向帧数
     * @param walkFacingStride 行走序列相邻朝向步长
     * @param walkFps 行走动画播速（帧/秒），必须为正有限值
     * @param bodyFrameCount 主体有效帧总数，必须为正
     * @param shadowFrameOffset 阴影帧相对主体帧的偏移（{@code 0} 表示无阴影）
     */
    public record InfantryAnimSpec(
            int readyStart,
            int readyCount,
            int readyFacingStride,
            int walkStart,
            int walkCount,
            int walkFacingStride,
            float walkFps,
            int bodyFrameCount,
            int shadowFrameOffset) {

        /**
         * 校验步兵动作序列参数合法性。
         *
         * @throws IllegalArgumentException 若下标为负或计数/帧率非正
         */
        public InfantryAnimSpec {
            if (readyStart < 0
                    || readyFacingStride < 0
                    || walkStart < 0
                    || walkFacingStride < 0
                    || shadowFrameOffset < 0) {
                throw new IllegalArgumentException("步兵动画下标与偏移不能为负");
            }
            if (readyCount <= 0 || walkCount <= 0 || bodyFrameCount <= 0) {
                throw new IllegalArgumentException("步兵动画帧数必须为正");
            }
            if (!Float.isFinite(walkFps) || walkFps <= 0.0f) {
                throw new IllegalArgumentException("行走动画帧率必须为正有限值: " + walkFps);
            }
        }
    }

    /**
     * 建筑放置初期的一次性建造展开动画（{@code *mk.shp}）规格。
     *
     * @param sprite 建造动画精灵标识，不得为 {@code null}
     * @param frameCount 主体有效帧数，必须为正
     * @param fps 播放帧率（帧/秒），必须为正有限值
     * @param shadowFrameOffset 阴影帧偏移（{@code 0} 表示无阴影帧）
     */
    public record BuildupAnimSpec(
            AssetId sprite, int frameCount, float fps, int shadowFrameOffset) {

        /**
         * 校验建筑建造动画规格参数。
         *
         * @throws NullPointerException 若 {@code sprite} 为 {@code null}
         * @throws IllegalArgumentException 若帧数、帧率或阴影偏移非法
         */
        public BuildupAnimSpec {
            Objects.requireNonNull(sprite, "sprite");
            if (frameCount <= 0) {
                throw new IllegalArgumentException("建造动画帧数必须为正: " + frameCount);
            }
            if (!Float.isFinite(fps) || fps <= 0.0f) {
                throw new IllegalArgumentException("建造动画帧率必须为正有限值: " + fps);
            }
            if (shadowFrameOffset < 0
                    || (shadowFrameOffset != 0 && shadowFrameOffset < frameCount)) {
                throw new IllegalArgumentException("建造阴影偏移非法: " + shadowFrameOffset);
            }
        }

        /**
         * 返回整段建造动画的总持续时间（秒）。
         *
         * @return 持续时长（秒）
         */
        public double durationSeconds() {
            return frameCount / (double) fps;
        }
    }

    /**
     * 多格建筑在主体之外叠画的一个附加图层：地基 {@code BibShape}（压在主体与阴影之下）或 {@code IdleAnim}/{@code
     * ActiveAnim*}/{@code SuperAnim} 活动动画（叠在主体之上）。
     *
     * <p>原版建筑的完整外观由主体 SHP 与这些图层共同组成：例如战车工厂的出口坡道只存在于 {@code BibShape}，苏军建造厂的吊臂只存在于第二个活动动画中。
     * 全部图层与主体共用同一画布中心锚点。
     *
     * @param sprite 图层精灵标识，不得为 {@code null}
     * @param frame 初始帧下标，必须为非负
     * @param animation 可选的循环动画时钟规格；静态图层为 {@code null}
     * @param zAdjust 原版 {@code *ZAdjust} 深度微调（负值更靠前），相对建筑占地左上（后缘）格计算
     * @param belowBody 是否为压在主体与阴影之下的地基图层
     * @param ySort 原版 {@code *YSort}，正值把排序点向屏幕下方推，避免吊臂被近处地形深度裁掉
     */
    public record StructureLayer(
            AssetId sprite,
            int frame,
            SpriteAnimation animation,
            int zAdjust,
            boolean belowBody,
            int ySort) {

        /**
         * 校验图层精灵与帧下标。
         *
         * @throws NullPointerException 若 {@code sprite} 为 {@code null}
         * @throws IllegalArgumentException 若帧下标为负
         */
        public StructureLayer {
            Objects.requireNonNull(sprite, "sprite");
            if (frame < 0) {
                throw new IllegalArgumentException("图层帧下标不能为负: " + frame);
            }
        }
    }

    /**
     * 计算多格建筑 SHP 画布中心相对占地中心格菱形顶点的屏幕 X 偏移（经典 60×30 图块、缩放 1 像素）。
     *
     * <p>原版建筑 SHP 的画布中心对齐占地左上格的格中心，{@code W×H} 地基菱形中心位于画布中心右下 {@code ((W-H)·15, (W+H)·7.5-15)}
     * 处。为使地基菱形中心与模拟占地区域中心（中心格菱形顶点下方半格）重合，画布中心需相对中心格顶点偏移 {@code (-(W-H)·15, 30-(W+H)·7.5)}； {@code
     * 1×1} 时退化为格中心 {@code (0, 15)}，与单格实体的半格中心约定一致。
     *
     * @param footprintWidth 占地宽度（格），必须为正
     * @param footprintHeight 占地高度（格），必须为正
     * @return 屏幕 X 偏移（像素）
     * @throws IllegalArgumentException 若占地尺寸不是正数
     */
    public static int foundationScreenOffsetX(int footprintWidth, int footprintHeight) {
        requirePositiveFootprint(footprintWidth, footprintHeight);
        return -(footprintWidth - footprintHeight) * 15;
    }

    /**
     * 计算多格建筑 SHP 画布中心相对占地中心格菱形顶点的屏幕 Y 偏移（经典 60×30 图块、缩放 1 像素），推导见 {@link
     * #foundationScreenOffsetX(int, int)}。
     *
     * @param footprintWidth 占地宽度（格），必须为正
     * @param footprintHeight 占地高度（格），必须为正
     * @return 屏幕 Y 偏移（像素，半像素向零取整）
     * @throws IllegalArgumentException 若占地尺寸不是正数
     */
    public static int foundationScreenOffsetY(int footprintWidth, int footprintHeight) {
        requirePositiveFootprint(footprintWidth, footprintHeight);
        return (60 - 15 * (footprintWidth + footprintHeight)) / 2;
    }

    /** 校验占地尺寸为正。 */
    private static void requirePositiveFootprint(int footprintWidth, int footprintHeight) {
        if (footprintWidth <= 0 || footprintHeight <= 0) {
            throw new IllegalArgumentException(
                    "占地尺寸必须为正: " + footprintWidth + "x" + footprintHeight);
        }
    }

    /** 绑定的构建器。 */
    public static final class Builder {

        private AssetId tileset;
        private AssetId terrainPalette;
        private int maxTileColumn = Integer.MAX_VALUE;
        private SpriteChoice defaultSprite;
        private SpriteChoice[] byType = new SpriteChoice[0];
        private boolean singleSpriteBuildings = true;

        /** 构造空构建器。 */
        public Builder() {}

        /**
         * 设置地形模板。
         *
         * @param tileset 标识，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若 {@code tileset} 为 {@code null}
         */
        public Builder tileset(AssetId tileset) {
            this.tileset = Objects.requireNonNull(tileset, "tileset");
            return this;
        }

        /**
         * 设置地形调色盘。
         *
         * @param terrainPalette 标识，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若 {@code terrainPalette} 为 {@code null}
         */
        public Builder terrainPalette(AssetId terrainPalette) {
            this.terrainPalette = Objects.requireNonNull(terrainPalette, "terrainPalette");
            return this;
        }

        /**
         * 设置地形列下标上限，超出的标识会被钳制到该列。
         *
         * @param maxTileColumn 上限，必须为非负
         * @return 本构建器，永不为 {@code null}
         * @throws IllegalArgumentException 若上限为负
         */
        public Builder maxTileColumn(int maxTileColumn) {
            if (maxTileColumn < 0) {
                throw new IllegalArgumentException("地形列上限不能为负: " + maxTileColumn);
            }
            this.maxTileColumn = maxTileColumn;
            return this;
        }

        /**
         * 设置未单独注册类型时使用的精灵。
         *
         * @param sprite 精灵标识，不得为 {@code null}
         * @param frame 帧下标，必须为非负
         * @param palette 调色盘标识，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若标识为 {@code null}
         * @throws IllegalArgumentException 若帧下标为负
         */
        public Builder defaultSprite(AssetId sprite, int frame, AssetId palette) {
            this.defaultSprite = new SpriteChoice(sprite, frame, palette);
            return this;
        }

        /**
         * 为指定单位类型注册精灵。
         *
         * @param typeId 类型标识，必须为非负
         * @param sprite 精灵标识，不得为 {@code null}
         * @param frame 帧下标，必须为非负
         * @param palette 调色盘标识，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若标识为 {@code null}
         * @throws IllegalArgumentException 若类型或帧为负
         */
        public Builder mapType(int typeId, AssetId sprite, int frame, AssetId palette) {
            return mapType(typeId, sprite, frame, palette, null, 0);
        }

        /**
         * 为指定单位类型注册主体精灵和可选叠加层。
         *
         * @param typeId 类型标识，必须为非负
         * @param sprite 精灵标识，不得为 {@code null}
         * @param frame 帧下标，必须为非负
         * @param palette 调色盘标识，不得为 {@code null}
         * @param overlay 叠加精灵；没有时为 {@code null}
         * @param overlayFrame 叠加帧下标，必须为非负
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若主体或调色盘为 {@code null}
         * @throws IllegalArgumentException 若类型或帧为负
         */
        public Builder mapType(
                int typeId,
                AssetId sprite,
                int frame,
                AssetId palette,
                AssetId overlay,
                int overlayFrame) {
            return mapType(typeId, sprite, frame, palette, overlay, overlayFrame, null);
        }

        /**
         * 为指定单位类型注册主体精灵、可选叠加层以及叠加层时钟动画规格。
         *
         * @param typeId 类型标识，必须为非负
         * @param sprite 精灵标识，不得为 {@code null}
         * @param frame 帧下标，必须为非负
         * @param palette 调色盘标识，不得为 {@code null}
         * @param overlay 叠加精灵；没有时为 {@code null}
         * @param overlayFrame 叠加帧下标，必须为非负
         * @param overlayAnimation 可选的叠加动画时钟步进规格；静态叠加或无叠加时为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若主体或调色盘为 {@code null}
         * @throws IllegalArgumentException 若类型或帧为负
         */
        public Builder mapType(
                int typeId,
                AssetId sprite,
                int frame,
                AssetId palette,
                AssetId overlay,
                int overlayFrame,
                SpriteAnimation overlayAnimation) {
            if (typeId < 0) {
                throw new IllegalArgumentException("类型标识不能为负: " + typeId);
            }
            if (typeId >= byType.length) {
                byType = Arrays.copyOf(byType, typeId + 1);
            }
            byType[typeId] =
                    new SpriteChoice(
                            sprite, frame, palette, overlay, overlayFrame, overlayAnimation, 0);
            return this;
        }

        /**
         * 为指定可转向单位类型注册按离散朝向桶映射的多方向精灵。
         *
         * @param typeId 类型标识，必须为非负
         * @param sprite 精灵标识，不得为 {@code null}
         * @param facingCount 朝向帧数，必须为正且不超过 256
         * @param palette 调色盘标识，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若精灵或调色盘为 {@code null}
         * @throws IllegalArgumentException 若类型或朝向数量不合法
         */
        public Builder mapTypeWithFacings(
                int typeId, AssetId sprite, int facingCount, AssetId palette) {
            return mapTypeWithFacings(typeId, sprite, facingCount, palette, 0);
        }

        /**
         * 为指定可转向单位类型注册按离散朝向桶映射的多方向精灵，并可选附加阴影帧偏移。
         *
         * @param typeId 类型标识，必须为非负
         * @param sprite 精灵标识，不得为 {@code null}
         * @param facingCount 朝向帧数，必须为正且不超过 256
         * @param palette 调色盘标识，不得为 {@code null}
         * @param shadowFrameOffset 阴影帧相对主体帧的偏移（{@code 0} 表示无阴影）
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若精灵或调色盘为 {@code null}
         * @throws IllegalArgumentException 若类型、朝向数量或阴影偏移不合法
         */
        public Builder mapTypeWithFacings(
                int typeId,
                AssetId sprite,
                int facingCount,
                AssetId palette,
                int shadowFrameOffset) {
            if (typeId < 0) {
                throw new IllegalArgumentException("类型标识不能为负: " + typeId);
            }
            if (facingCount <= 0 || facingCount > 256) {
                throw new IllegalArgumentException("朝向帧数必须位于 [1, 256]: " + facingCount);
            }
            if (shadowFrameOffset < 0) {
                throw new IllegalArgumentException("阴影帧偏移不能为负: " + shadowFrameOffset);
            }
            if (typeId >= byType.length) {
                byType = Arrays.copyOf(byType, typeId + 1);
            }
            byType[typeId] =
                    new SpriteChoice(
                            sprite,
                            0,
                            palette,
                            null,
                            0,
                            null,
                            facingCount,
                            null,
                            null,
                            shadowFrameOffset);
            return this;
        }

        /**
         * 为步兵类型注册带 8 方向待机与行走动画序列的精灵绑定。
         *
         * @param typeId 类型标识，必须为非负
         * @param sprite 步兵 SHP 精灵标识，不得为 {@code null}
         * @param palette 调色盘标识，不得为 {@code null}
         * @param infantryAnim 步兵序列动作规格，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若任一引用参数为 {@code null}
         * @throws IllegalArgumentException 若类型标识为负
         */
        public Builder mapInfantryType(
                int typeId, AssetId sprite, AssetId palette, InfantryAnimSpec infantryAnim) {
            if (typeId < 0) {
                throw new IllegalArgumentException("类型标识不能为负: " + typeId);
            }
            Objects.requireNonNull(infantryAnim, "infantryAnim");
            if (typeId >= byType.length) {
                byType = Arrays.copyOf(byType, typeId + 1);
            }
            byType[typeId] =
                    new SpriteChoice(
                            sprite,
                            Math.min(infantryAnim.readyStart(), infantryAnim.bodyFrameCount() - 1),
                            palette,
                            null,
                            0,
                            null,
                            0,
                            infantryAnim,
                            null,
                            0);
            return this;
        }

        /**
         * 为建筑类型注册完整可视化绑定，包括常态帧、活动叠加动画、部署建造序列与主体阴影偏移。
         *
         * @param typeId 类型标识，必须为非负
         * @param sprite 建筑常态精灵标识，不得为 {@code null}
         * @param frame 常态帧下标，必须为非负
         * @param palette 调色盘标识，不得为 {@code null}
         * @param overlay 可选活动动画精灵标识，可为 {@code null}
         * @param overlayFrame 活动动画初始帧下标，必须为非负
         * @param overlayAnimation 可选活动动画时钟步进规格，可为 {@code null}
         * @param buildupAnim 可选建造展开动画规格，可为 {@code null}
         * @param shadowFrameOffset 常态主体阴影帧偏移（{@code 0} 表示无阴影）
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若主体或调色盘为 {@code null}
         * @throws IllegalArgumentException 若类型、帧下标或偏移为负
         */
        public Builder mapStructureType(
                int typeId,
                AssetId sprite,
                int frame,
                AssetId palette,
                AssetId overlay,
                int overlayFrame,
                SpriteAnimation overlayAnimation,
                BuildupAnimSpec buildupAnim,
                int shadowFrameOffset) {
            if (typeId < 0) {
                throw new IllegalArgumentException("类型标识不能为负: " + typeId);
            }
            if (typeId >= byType.length) {
                byType = Arrays.copyOf(byType, typeId + 1);
            }
            byType[typeId] =
                    new SpriteChoice(
                            sprite,
                            frame,
                            palette,
                            overlay,
                            overlayFrame,
                            overlayAnimation,
                            0,
                            null,
                            buildupAnim,
                            shadowFrameOffset);
            return this;
        }

        /**
         * 为原版建筑类型注册完整多图层可视化绑定：常态主体、地基与全部活动动画图层、部署建造序列、主体阴影偏移以及使地基菱形对齐占地区域的画布屏幕偏移。
         *
         * @param typeId 类型标识，必须为非负
         * @param sprite 建筑常态精灵标识，不得为 {@code null}
         * @param frame 常态帧下标，必须为非负
         * @param palette 调色盘标识，不得为 {@code null}
         * @param layers 附加图层（地基与活动动画），不得为 {@code null}
         * @param buildupAnim 可选建造展开动画规格，可为 {@code null}
         * @param shadowFrameOffset 常态主体阴影帧偏移（{@code 0} 表示无阴影）
         * @param screenOffsetX 画布中心相对占地中心格顶点的屏幕 X 偏移（缩放 1 像素）
         * @param screenOffsetY 画布中心相对占地中心格顶点的屏幕 Y 偏移（缩放 1 像素）
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若主体、调色盘或图层列表为 {@code null}
         * @throws IllegalArgumentException 若类型、帧下标或偏移为负
         */
        public Builder mapLayeredStructureType(
                int typeId,
                AssetId sprite,
                int frame,
                AssetId palette,
                List<StructureLayer> layers,
                BuildupAnimSpec buildupAnim,
                int shadowFrameOffset,
                int screenOffsetX,
                int screenOffsetY) {
            if (typeId < 0) {
                throw new IllegalArgumentException("类型标识不能为负: " + typeId);
            }
            if (typeId >= byType.length) {
                byType = Arrays.copyOf(byType, typeId + 1);
            }
            byType[typeId] =
                    new SpriteChoice(
                            sprite,
                            frame,
                            palette,
                            null,
                            0,
                            null,
                            0,
                            null,
                            buildupAnim,
                            shadowFrameOffset,
                            layers,
                            screenOffsetX,
                            screenOffsetY);
            return this;
        }

        /**
         * 设置多格建筑是否只在占地中心放一个精灵。
         *
         * @param singleSpriteBuildings 若是则为 {@code true}
         * @return 本构建器，永不为 {@code null}
         */
        public Builder singleSpriteBuildings(boolean singleSpriteBuildings) {
            this.singleSpriteBuildings = singleSpriteBuildings;
            return this;
        }

        /**
         * 生成不可变绑定。
         *
         * @return 绑定，永不为 {@code null}
         * @throws IllegalStateException 若必填字段尚未设置
         */
        public IsoSceneBinding build() {
            if (tileset == null) {
                throw new IllegalStateException("必须设置地形模板");
            }
            if (terrainPalette == null) {
                throw new IllegalStateException("必须设置地形调色盘");
            }
            if (defaultSprite == null) {
                throw new IllegalStateException("必须设置默认精灵");
            }
            return new IsoSceneBinding(
                    tileset,
                    terrainPalette,
                    maxTileColumn,
                    defaultSprite,
                    Arrays.copyOf(byType, byType.length),
                    singleSpriteBuildings);
        }
    }
}
