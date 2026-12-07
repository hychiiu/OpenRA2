package org.openra2.renderer.scene;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.openra2.assets.pal.Palette;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.core.api.AssetId;

/** 在只读静态 {@link SceneAssets} 之上叠加热更新精灵槽位与递增修订版本号的渲染资源装饰器，供实时雷达小地图等动态纹理按固定图集槽位原位刷新。 */
public final class DynamicSceneAssets implements SceneAssets {

    private final SceneAssets base;
    private final Map<AssetId, ShpSprite> dynamicSprites = new LinkedHashMap<>();
    private final Map<AssetId, Palette> dynamicPalettes = new LinkedHashMap<>();
    private final Map<AssetId, Long> spriteRevisions = new LinkedHashMap<>();
    private long nextRevision = 1L;

    /**
     * 构造包裹指定底层只读资源表的动态资源装饰器。
     *
     * @param base 底层静态资产表，不得为 {@code null}
     * @throws NullPointerException 若 {@code base} 为 {@code null}
     */
    public DynamicSceneAssets(SceneAssets base) {
        this.base = Objects.requireNonNull(base, "base");
    }

    /**
     * 写入或替换一枚动态调色盘，同时保留底层静态资产不变。
     *
     * @param palette 调色盘，不得为 {@code null}
     * @throws NullPointerException 若 {@code palette} 为 {@code null}
     */
    public void putDynamicPalette(Palette palette) {
        Objects.requireNonNull(palette, "palette");
        dynamicPalettes.put(palette.id(), palette);
    }

    /**
     * 写入或替换一枚动态精灵，并为其分配严格递增的新修订版本号以触发 {@link PagedIndexAtlas#getOrUpdate} 就地覆写。
     *
     * @param sprite 精灵，不得为 {@code null}
     * @return 更新后的单调递增修订版本号
     * @throws NullPointerException 若 {@code sprite} 为 {@code null}
     */
    public long putDynamicSprite(ShpSprite sprite) {
        Objects.requireNonNull(sprite, "sprite");
        long revision = nextRevision++;
        dynamicSprites.put(sprite.id(), sprite);
        spriteRevisions.put(sprite.id(), revision);
        return revision;
    }

    @Override
    public Palette palette(AssetId id) {
        Objects.requireNonNull(id, "id");
        Palette dynamic = dynamicPalettes.get(id);
        return dynamic != null ? dynamic : base.palette(id);
    }

    @Override
    public ShpSprite sprite(AssetId id) {
        Objects.requireNonNull(id, "id");
        ShpSprite dynamic = dynamicSprites.get(id);
        return dynamic != null ? dynamic : base.sprite(id);
    }

    @Override
    public long spriteRevision(AssetId id, int frame) {
        Objects.requireNonNull(id, "id");
        Long rev = spriteRevisions.get(id);
        return rev != null ? rev.longValue() : base.spriteRevision(id, frame);
    }

    @Override
    public TmpFile tileset(AssetId id) {
        return base.tileset(id);
    }
}
