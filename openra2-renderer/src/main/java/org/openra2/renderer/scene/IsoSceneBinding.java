package org.openra2.renderer.scene;

import java.util.Arrays;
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
     * 1} 时由实体朝向映射对应离散朝向帧。
     *
     * @param sprite 精灵标识，不得为 {@code null}
     * @param frame 帧下标，必须为非负
     * @param palette 调色盘标识，不得为 {@code null}
     * @param overlay 叠加精灵标识；没有叠加时为 {@code null}
     * @param overlayFrame 叠加帧下标，必须为非负
     * @param overlayAnimation 可选的叠加动画时钟步进规格；静态叠加或无叠加时为 {@code null}
     * @param facingCount 多朝向精灵帧数；小于等于 1 时始终使用固定 {@code frame}
     */
    public record SpriteChoice(
            AssetId sprite,
            int frame,
            AssetId palette,
            AssetId overlay,
            int overlayFrame,
            SpriteAnimation overlayAnimation,
            int facingCount) {

        /**
         * 校验精灵与调色盘不得为 {@code null}，且帧下标非负。
         *
         * @throws NullPointerException 若精灵或调色盘为 {@code null}
         * @throws IllegalArgumentException 若帧下标为负
         */
        public SpriteChoice {
            Objects.requireNonNull(sprite, "sprite");
            Objects.requireNonNull(palette, "palette");
            if (frame < 0) {
                throw new IllegalArgumentException("帧下标不能为负: " + frame);
            }
            if (overlayFrame < 0) {
                throw new IllegalArgumentException("叠加帧下标不能为负: " + overlayFrame);
            }
            if (facingCount < 0) {
                throw new IllegalArgumentException("朝向帧数不能为负: " + facingCount);
            }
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
            this(sprite, frame, palette, overlay, overlayFrame, null, 0);
        }

        /**
         * 构造没有叠加层的选择。
         *
         * @param sprite 精灵标识，不得为 {@code null}
         * @param frame 帧下标，必须为非负
         * @param palette 调色盘标识，不得为 {@code null}
         */
        public SpriteChoice(AssetId sprite, int frame, AssetId palette) {
            this(sprite, frame, palette, null, 0, null, 0);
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
            if (typeId < 0) {
                throw new IllegalArgumentException("类型标识不能为负: " + typeId);
            }
            if (facingCount <= 0 || facingCount > 256) {
                throw new IllegalArgumentException("朝向帧数必须位于 [1, 256]: " + facingCount);
            }
            if (typeId >= byType.length) {
                byType = Arrays.copyOf(byType, typeId + 1);
            }
            byType[typeId] = new SpriteChoice(sprite, 0, palette, null, 0, null, facingCount);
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
