package org.openra2.renderer.scene;

import java.util.Objects;
import org.openra2.core.api.AssetId;

/**
 * 图集中一块索引位图的稳定键。
 *
 * @param kind 位图种类，不得为 {@code null}
 * @param asset 资源标识，不得为 {@code null}
 * @param primary 精灵帧下标，或地形模板的列下标
 * @param secondary 地形模板的行下标；精灵恒为 0
 */
public record AtlasKey(Kind kind, AssetId asset, int primary, int secondary) {

    /** 图集条目的种类。 */
    public enum Kind {
        /** SHP 精灵的一帧。 */
        SPRITE,
        /** TMP 模板中的一个图块。 */
        TILE,
        /** TMP 图块中只含立面附加图形的裁剪。 */
        TILE_EXTRA,
        /** 按朝向缓存的体素主体位图。 */
        VOXEL_BODY,
        /** 按朝向缓存的体素阴影位图。 */
        VOXEL_SHADOW
    }

    /**
     * 校验键。
     *
     * @throws NullPointerException 若种类或标识为 {@code null}
     * @throws IllegalArgumentException 若下标为负
     */
    public AtlasKey {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(asset, "asset");
        if (primary < 0 || secondary < 0) {
            throw new IllegalArgumentException("图集键下标必须非负: " + primary + "," + secondary);
        }
    }

    /**
     * 构造精灵帧键。
     *
     * @param asset 精灵标识，不得为 {@code null}
     * @param frame 帧下标，必须非负
     * @return 键，永不为 {@code null}
     * @throws NullPointerException 若 {@code asset} 为 {@code null}
     * @throws IllegalArgumentException 若帧下标为负
     */
    public static AtlasKey sprite(AssetId asset, int frame) {
        return new AtlasKey(Kind.SPRITE, asset, frame, 0);
    }

    /**
     * 构造地形图块键。
     *
     * @param asset 模板标识，不得为 {@code null}
     * @param column 列下标，必须非负
     * @param row 行下标，必须非负
     * @return 键，永不为 {@code null}
     * @throws NullPointerException 若 {@code asset} 为 {@code null}
     * @throws IllegalArgumentException 若坐标为负
     */
    public static AtlasKey tile(AssetId asset, int column, int row) {
        return new AtlasKey(Kind.TILE, asset, column, row);
    }

    /**
     * 构造只含立面附加图形的地形图块键。
     *
     * @param asset 模板标识，不得为 {@code null}
     * @param column 列下标，必须非负
     * @param row 行下标，必须非负
     * @return 键，永不为 {@code null}
     * @throws NullPointerException 若 {@code asset} 为 {@code null}
     * @throws IllegalArgumentException 若坐标为负
     */
    public static AtlasKey tileExtra(AssetId asset, int column, int row) {
        return new AtlasKey(Kind.TILE_EXTRA, asset, column, row);
    }

    /**
     * 构造体素主体方向缓存键。
     *
     * @param modelId 体素模型标识，不得为 {@code null}
     * @param direction256 量化后的 0–255 地图方向，必须非负
     * @param shadowSection 阴影节下标，必须非负
     * @return 键，永不为 {@code null}
     * @throws NullPointerException 若 {@code modelId} 为 {@code null}
     * @throws IllegalArgumentException 若方向或节下标为负
     */
    public static AtlasKey voxelBody(AssetId modelId, int direction256, int shadowSection) {
        return new AtlasKey(Kind.VOXEL_BODY, modelId, direction256, shadowSection);
    }

    /**
     * 构造体素阴影方向缓存键。
     *
     * @param modelId 体素模型标识，不得为 {@code null}
     * @param direction256 量化后的 0–255 地图方向，必须非负
     * @param shadowSection 阴影节下标，必须非负
     * @return 键，永不为 {@code null}
     * @throws NullPointerException 若 {@code modelId} 为 {@code null}
     * @throws IllegalArgumentException 若方向或节下标为负
     */
    public static AtlasKey voxelShadow(AssetId modelId, int direction256, int shadowSection) {
        return new AtlasKey(Kind.VOXEL_SHADOW, modelId, direction256, shadowSection);
    }
}
