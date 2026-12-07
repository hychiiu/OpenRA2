package org.openra2.client.scenario;

import java.util.List;
import java.util.Map;
import org.openra2.client.ui.HudOverlayAssets;
import org.openra2.client.ui.RadarMinimapAssets;
import org.openra2.client.ui.SyntheticSidebarSkin;
import org.openra2.client.ui.SyntheticUiAssets;
import org.openra2.renderer.scene.IsoSceneBinding;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.ShroudOverlayAssets;
import org.openra2.renderer.scene.SyntheticIsoScenes;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/** 构造不依赖任何零售资源文件即可启动实时窗口的默认合成可玩场景。 */
public final class SyntheticScenarioLoader {

    /** 禁止实例化。 */
    private SyntheticScenarioLoader() {}

    /**
     * 构造使用内置 12×12 棋盘地形、合成单位与合成侧边栏皮肤的默认场景。
     *
     * @return 可玩场景，永不为 {@code null}
     */
    public static PlayableScenario defaultScenario() {
        SyntheticWorldSpec spec = SyntheticWorldSpec.placement();
        MemorySceneAssets.Builder assetsBuilder = SyntheticUiAssets.worldAndUiAssets().toBuilder();
        HudOverlayAssets.register(assetsBuilder);
        ShroudOverlayAssets.register(assetsBuilder);
        RadarMinimapAssets.register(assetsBuilder);
        MemorySceneAssets assets = assetsBuilder.build();
        IsoSceneBinding binding =
                IsoSceneBinding.builder()
                        .tileset(SyntheticIsoScenes.TILESET_ID)
                        .terrainPalette(SyntheticIsoScenes.PALETTE_ID)
                        .maxTileColumn(1)
                        .defaultSprite(
                                SyntheticIsoScenes.SPRITE_ID, 0, SyntheticIsoScenes.PALETTE_ID)
                        .build();
        return new PlayableScenario(
                "OpenRA2 - Synthetic Sandbox",
                "synthetic-placement",
                "SYNTHETIC",
                spec,
                SyntheticRules.placement(),
                null,
                null,
                assets,
                assets,
                binding,
                List.of(),
                SyntheticSidebarSkin.INSTANCE,
                Map.of(
                        SyntheticRules.UNIT_TYPE_ID,
                        SyntheticUiAssets.ICON_ID,
                        SyntheticRules.POWER_PLANT_TYPE_ID,
                        SyntheticUiAssets.ICON_ID,
                        SyntheticRules.BARRACKS_TYPE_ID,
                        SyntheticUiAssets.ICON_ID,
                        SyntheticRules.PLACEMENT_SOLDIER_TYPE_ID,
                        SyntheticUiAssets.ICON_ID),
                (float) spec.startingCellX(0),
                (float) spec.startingCellY(0),
                0,
                SyntheticIsoScenes.DEFAULT_BACKGROUND,
                0);
    }
}
