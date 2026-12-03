package org.openra2.renderer.scene;

import org.openra2.assets.pal.Palette;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.core.api.AssetId;

/**
 * 等距绘制所需的 CPU 侧资源查找。
 *
 * <p>渲染只读取这些只读资源，不会改写它们，也不依赖模拟模块。
 */
public interface SceneAssets {

    /**
     * 按标识查找调色盘。
     *
     * @param id 调色盘标识，不得为 {@code null}
     * @return 调色盘，永不为 {@code null}
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     * @throws org.openra2.renderer.api.RenderException 若找不到对应资源
     */
    Palette palette(AssetId id);

    /**
     * 按标识查找精灵。
     *
     * @param id 精灵标识，不得为 {@code null}
     * @return 精灵，永不为 {@code null}
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     * @throws org.openra2.renderer.api.RenderException 若找不到对应资源
     */
    ShpSprite sprite(AssetId id);

    /**
     * 按标识查找地形模板。
     *
     * @param id 模板标识，不得为 {@code null}
     * @return 模板，永不为 {@code null}
     * @throws NullPointerException 若 {@code id} 为 {@code null}
     * @throws org.openra2.renderer.api.RenderException 若找不到对应资源
     */
    TmpFile tileset(AssetId id);
}
