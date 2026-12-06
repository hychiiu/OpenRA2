package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.IsoDiamondLayout;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;

/** 验证 {@link IsoSceneBuilder} 以单元格落脚点 {@code sortY} 与 {@code zAdjust} 排序（解决 R-06）。 */
final class IsoSceneFootpointSortTest {

    @Test
    void tallForegroundSpriteSortsAfterShortBackgroundSpriteByFootpoint() {
        AssetId shortId = AssetId.of(AssetKind.SHP, "short-unit.shp");
        AssetId tallId = AssetId.of(AssetKind.SHP, "tall-tower.shp");
        MemorySceneAssets assets = assetsWithSizes(shortId, 16, 16, tallId, 16, 120);

        IsoScene scene =
                IsoScene.builder()
                        .addSprite(new SpritePlacement(5.0f, 5.0f, tallId, 0, 1, paletteId()))
                        .addSprite(new SpritePlacement(4.0f, 4.0f, shortId, 0, 1, paletteId()))
                        .build();

        Camera camera = Camera.classicRa2(640, 480);
        DrawPlan plan = IsoSceneBuilder.buildCentered(camera, scene, assets);
        assertEquals(2, plan.spriteCount());
        assertEquals(shortId, plan.sprites().get(0).sprite(), "背景低矮单位应先绘制");
        assertEquals(tallId, plan.sprites().get(1).sprite(), "前景高塔尽管画布顶边更高，脚点更靠前仍应后绘制");
        assertTrue(plan.sprites().get(0).sortY() < plan.sprites().get(1).sortY());
        assertTrue(
                plan.sprites().get(1).screenY() < plan.sprites().get(0).screenY(),
                "确认前景高塔确实拥有更小的顶边 screenY，从而验证排序依据已切换为脚点而非顶边");
    }

    @Test
    void zAdjustOrdersSameCellOverlaysWithoutOvertakingForegroundCells() {
        AssetId baseId = AssetId.of(AssetKind.SHP, "conyard.shp");
        AssetId animId = AssetId.of(AssetKind.SHP, "conyard_a.shp");
        AssetId frontId = AssetId.of(AssetKind.SHP, "front.shp");
        AssetId palId = paletteId();
        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(PalFile.ofRgb(palId, new int[256], new int[256], new int[256]))
                        .addTileset(dummyTileset())
                        .addSprite(ShpFile.ofFrames(baseId, 8, 8, List.of(new byte[64])))
                        .addSprite(ShpFile.ofFrames(animId, 8, 8, List.of(new byte[64])))
                        .addSprite(ShpFile.ofFrames(frontId, 8, 8, List.of(new byte[64])))
                        .build();

        IsoScene scene =
                IsoScene.builder()
                        .addSprite(new SpritePlacement(5.0f, 5.0f, frontId, 0, 1, palId))
                        .addSprite(
                                new SpritePlacement(
                                        4.0f,
                                        4.0f,
                                        animId,
                                        0,
                                        1,
                                        palId,
                                        0,
                                        0,
                                        0,
                                        -12,
                                        org.openra2.renderer.api.BlendMode.OPAQUE,
                                        1.0f))
                        .addSprite(new SpritePlacement(4.0f, 4.0f, baseId, 0, 1, palId))
                        .build();

        Camera camera = Camera.classicRa2(640, 480);
        DrawPlan plan = IsoSceneBuilder.buildCentered(camera, scene, assets);
        assertEquals(3, plan.spriteCount());
        assertEquals(baseId, plan.sprites().get(0).sprite());
        assertEquals(animId, plan.sprites().get(1).sprite(), "同格 ZAdjust=-12 活动动画应压在建筑主体之上");
        assertEquals(frontId, plan.sprites().get(2).sprite(), "同格 ZAdjust=-12 不应越过前景格 (5,5)");
    }

    private static AssetId paletteId() {
        return AssetId.of(AssetKind.PAL, "sort.pal");
    }

    private static TmpFile dummyTileset() {
        byte[] color = new byte[60 * 30];
        int packedLen = IsoDiamondLayout.packedLength(60, 30);
        TmpTile tile =
                new TmpTile(
                        AssetId.of(AssetKind.TMP, "dummy.tmp#0,0"),
                        0,
                        0,
                        60,
                        30,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        color,
                        null,
                        new byte[packedLen]);
        return TmpFile.ofTiles(AssetId.of(AssetKind.TMP, "dummy.tmp"), 1, 1, 60, 30, List.of(tile));
    }

    private static MemorySceneAssets assetsWithSizes(
            AssetId firstId, int firstW, int firstH, AssetId secondId, int secondW, int secondH) {
        return MemorySceneAssets.builder()
                .addPalette(PalFile.ofRgb(paletteId(), new int[256], new int[256], new int[256]))
                .addTileset(dummyTileset())
                .addSprite(
                        ShpFile.ofFrames(
                                firstId, firstW, firstH, List.of(new byte[firstW * firstH])))
                .addSprite(
                        ShpFile.ofFrames(
                                secondId, secondW, secondH, List.of(new byte[secondW * secondH])))
                .build();
    }
}
