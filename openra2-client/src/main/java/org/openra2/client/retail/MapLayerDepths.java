package org.openra2.client.retail;

import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.palette.ShadowPalette;

/** 定义运行时地图加载与场景装配使用的渲染深度、屏幕像素偏移、默认阈值与全局调色盘标识常量。 */
public final class MapLayerDepths {

    /** 覆层对象的场景渲染深度。 */
    public static final int OBJECT_Z = 1;

    /** 地形物件（树木、灯塔等）的场景渲染深度。 */
    public static final int TERRAIN_OBJECT_Z = 2;

    /** 建筑主体的场景渲染深度。 */
    public static final int STRUCTURE_Z = TERRAIN_OBJECT_Z;

    /** 精灵投影阴影帧的场景渲染深度（最先叠画于地面之上）。 */
    public static final int SHADOW_Z = 0;

    /** 载具与飞机的场景渲染深度。 */
    public static final int UNIT_Z = STRUCTURE_Z;

    /** 受损建筑火焰动画的场景渲染深度。 */
    public static final int DAMAGE_FIRE_Z = STRUCTURE_Z + 1;

    /** 带负 {@code ZAdjust} 的建筑附加动画渲染深度。 */
    public static final int STRUCTURE_ANIM_Z = STRUCTURE_Z + 1;

    /** 动画调色盘逻辑标识。 */
    public static final AssetId ANIM_PALETTE_ID = AssetId.of(AssetKind.PAL, "anim.pal");

    /** 阴影调色盘逻辑标识。 */
    public static final AssetId SHADOW_PALETTE_ID = ShadowPalette.ID;

    /** 矿石/宝石覆层相对菱形顶点的垂直像素偏移。 */
    public static final int TIBERIUM_SCREEN_OFFSET_Y = 3;

    /** 矿树相对菱形顶点的垂直像素偏移（16 lepton 对应 RA2 尺度 -1 像素）。 */
    public static final int SPAWNS_TIBERIUM_SCREEN_OFFSET_Y = -1;

    /** {@code Land=Road} 覆层（低桥等）相对菱形顶点的垂直像素偏移。 */
    public static final int ROAD_OVERLAY_SCREEN_OFFSET_Y = Camera.CLASSIC_TILE_HEIGHT / 2;

    /** {@code Wall=yes} 围墙覆层相对菱形顶点的垂直像素偏移。 */
    public static final int WALL_SCREEN_OFFSET_Y = 3;

    /** 地面载具相对单元格顶点的默认垂直像素偏移。 */
    public static final int UNIT_SCREEN_OFFSET_Y = Camera.CLASSIC_TILE_HEIGHT / 2;

    /** 位于高架桥上的载具额外垂直上移像素偏移（4 级高度）。 */
    public static final int UNIT_ON_BRIDGE_SCREEN_OFFSET_Y = -4 * (Camera.CLASSIC_TILE_HEIGHT / 2);

    /** 禁止实例化。 */
    private MapLayerDepths() {}
}
