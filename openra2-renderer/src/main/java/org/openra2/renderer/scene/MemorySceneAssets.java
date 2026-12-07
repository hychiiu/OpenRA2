package org.openra2.renderer.scene;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.openra2.assets.pal.Palette;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.core.api.AssetId;
import org.openra2.renderer.api.RenderException;

/**
 * 把已经解析好的调色盘、精灵和地形模板放在内存中的资源表。
 *
 * <p>内部使用按插入顺序的映射，查找结果与注册顺序无关，但遍历顺序稳定。
 */
public final class MemorySceneAssets implements SceneAssets {

    private final Map<AssetId, Palette> palettes;
    private final Map<AssetId, ShpSprite> sprites;
    private final Map<AssetId, TmpFile> tilesets;

    /**
     * 用已经复制过的映射构造资源表。
     *
     * @param palettes 调色盘
     * @param sprites 精灵
     * @param tilesets 地形模板
     */
    private MemorySceneAssets(
            Map<AssetId, Palette> palettes,
            Map<AssetId, ShpSprite> sprites,
            Map<AssetId, TmpFile> tilesets) {
        this.palettes = palettes;
        this.sprites = sprites;
        this.tilesets = tilesets;
    }

    /**
     * 创建一个空的构建器。
     *
     * @return 构建器，永不为 {@code null}
     */
    public static Builder builder() {
        return new Builder();
    }

    @Override
    public Palette palette(AssetId id) {
        Objects.requireNonNull(id, "id");
        Palette palette = palettes.get(id);
        if (palette == null) {
            throw new RenderException("找不到调色盘: " + id);
        }
        return palette;
    }

    @Override
    public ShpSprite sprite(AssetId id) {
        Objects.requireNonNull(id, "id");
        ShpSprite sprite = sprites.get(id);
        if (sprite == null) {
            throw new RenderException("找不到精灵: " + id);
        }
        return sprite;
    }

    @Override
    public TmpFile tileset(AssetId id) {
        Objects.requireNonNull(id, "id");
        TmpFile tileset = tilesets.get(id);
        if (tileset == null) {
            throw new RenderException("找不到地形模板: " + id);
        }
        return tileset;
    }

    /**
     * 返回已填入当前全部资源的构建器，便于在副本上继续注册。
     *
     * @return 构建器，永不为 {@code null}
     */
    public Builder toBuilder() {
        Builder builder = builder();
        for (Palette palette : palettes.values()) {
            builder.addPalette(palette);
        }
        for (ShpSprite sprite : sprites.values()) {
            builder.addSprite(sprite);
        }
        for (TmpFile tileset : tilesets.values()) {
            builder.addTileset(tileset);
        }
        return builder;
    }

    /** 内存资源表的构建器。 */
    public static final class Builder {

        private final Map<AssetId, Palette> palettes = new LinkedHashMap<>();
        private final Map<AssetId, ShpSprite> sprites = new LinkedHashMap<>();
        private final Map<AssetId, TmpFile> tilesets = new LinkedHashMap<>();

        /** 构造空构建器。 */
        public Builder() {}

        /**
         * 注册一个调色盘，以其自身标识为键。
         *
         * @param palette 调色盘，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若 {@code palette} 为 {@code null}
         * @throws IllegalArgumentException 若同一标识已被注册
         */
        public Builder addPalette(Palette palette) {
            Objects.requireNonNull(palette, "palette");
            putUnique(palettes, palette.id(), palette, "调色盘");
            return this;
        }

        /**
         * 判断该标识是否已经登记为调色盘。
         *
         * @param id 调色盘标识，不得为 {@code null}
         * @return 若已登记返回 {@code true}
         * @throws NullPointerException 若 {@code id} 为 {@code null}
         */
        public boolean hasPalette(AssetId id) {
            Objects.requireNonNull(id, "id");
            return palettes.containsKey(id);
        }

        /**
         * 注册一个精灵，以其自身标识为键。
         *
         * @param sprite 精灵，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若 {@code sprite} 为 {@code null}
         * @throws IllegalArgumentException 若同一标识已被注册
         */
        public Builder addSprite(ShpSprite sprite) {
            Objects.requireNonNull(sprite, "sprite");
            putUnique(sprites, sprite.id(), sprite, "精灵");
            return this;
        }

        /**
         * 判断该标识是否已经登记为精灵。官方地图物件可能与预览包里已经装入的通用建筑图重名，登记前要先查询。
         *
         * @param id 精灵标识，不得为 {@code null}
         * @return 若已登记返回 {@code true}
         * @throws NullPointerException 若 {@code id} 为 {@code null}
         */
        public boolean hasSprite(AssetId id) {
            Objects.requireNonNull(id, "id");
            return sprites.containsKey(id);
        }

        /**
         * 注册一个地形模板，以其自身标识为键。
         *
         * @param tileset 模板，不得为 {@code null}
         * @return 本构建器，永不为 {@code null}
         * @throws NullPointerException 若 {@code tileset} 为 {@code null}
         * @throws IllegalArgumentException 若同一标识已被注册
         */
        public Builder addTileset(TmpFile tileset) {
            Objects.requireNonNull(tileset, "tileset");
            putUnique(tilesets, tileset.id(), tileset, "地形模板");
            return this;
        }

        /**
         * 生成不可变的资源表。
         *
         * @return 资源表，永不为 {@code null}
         */
        public MemorySceneAssets build() {
            return new MemorySceneAssets(
                    Map.copyOf(palettes), Map.copyOf(sprites), Map.copyOf(tilesets));
        }

        /**
         * 按标识放入映射，拒绝重复键。
         *
         * @param target 目标映射
         * @param id 标识
         * @param value 值
         * @param label 资源种类，用于异常信息
         * @param <T> 值类型
         */
        private static <T> void putUnique(
                Map<AssetId, T> target, AssetId id, T value, String label) {
            if (target.containsKey(id)) {
                throw new IllegalArgumentException("重复注册" + label + ": " + id);
            }
            target.put(id, value);
        }
    }
}
