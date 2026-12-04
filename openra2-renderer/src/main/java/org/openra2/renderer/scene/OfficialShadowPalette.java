package org.openra2.renderer.scene;

import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

/**
 * 官方地图阴影所用的调色盘标识。
 *
 * <p>ccmaps-net 把体素和 SHP 阴影都做成遮罩，叠画时把目标像素的 R、G、B 各整除 2（{@code
 * VoxelDrawable.BlitVoxelToSurface}、{@code
 * ShpRenderer.DrawShadow}），不是盖一层不透明的深色。软件渲染器见到这个标识就走同一条变暗路径。
 */
public final class OfficialShadowPalette {

    /** 官方地图阴影调色盘标识，供放置和批打包共用。 */
    public static final AssetId ID = AssetId.of(AssetKind.PAL, "openra2-shadow.pal");

    /** 禁止实例化。 */
    private OfficialShadowPalette() {}
}
