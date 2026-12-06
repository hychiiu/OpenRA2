package org.openra2.renderer.vulkan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.IsoDiamondLayout;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.BlendMode;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;
import org.openra2.renderer.scene.ArgbImage;
import org.openra2.renderer.scene.IsoRenderRequest;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;

/** 验证 Vulkan 硬件深度附件（{@code TMP.zData}）与全部 5 种 {@link BlendMode} 与软件后端像素等价。 */
final class VulkanDepthBlendParityTest {

    @Test
    void gpuDepthOcclusionAndFiveBlendModesMatchSoftwareRenderer() {
        Optional<VulkanIsoSceneRenderer> maybeGpu =
                VulkanIsoSceneRenderer.tryCreateOffscreen(64, 32);
        assumeTrue(
                maybeGpu.isPresent(),
                () -> "跳过 Vulkan 深度与混合对齐测试：" + VulkanAvailability.probe().summary());

        AssetId tileId = AssetId.of(AssetKind.TMP, "gpu-cliff.tmp");
        AssetId palId = AssetId.of(AssetKind.PAL, "gpu-blend.pal");
        AssetId quadId = AssetId.of(AssetKind.SHP, "gpu-quad.shp");
        AssetId alphaImgId = AssetId.of(AssetKind.SHP, "gpu-alpha.shp");

        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        greens[1] = 200;
        reds[2] = 220;
        blues[3] = 240;
        reds[4] = 80;
        greens[4] = 120;
        blues[4] = 160;
        reds[5] = 100;
        greens[5] = 100;
        blues[5] = 120;

        byte[] tileColors = new byte[60 * 30];
        tileColors[14 * 60 + 30] = 1;
        byte[] zData = new byte[IsoDiamondLayout.packedLength(60, 30)];
        // y=14 平坦地面 z=15，此处设为 0 表示突出悬崖像素
        zData[IsoDiamondLayout.packedIndex(30, 14, 60, 30)] = 0;

        TmpTile tile =
                new TmpTile(
                        AssetId.of(AssetKind.TMP, "gpu-cliff.tmp#0,0"),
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
                        TmpFile.FLAG_HAS_Z_DATA,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        tileColors,
                        null,
                        zData);
        TmpFile tileset = TmpFile.ofTiles(tileId, 1, 1, 60, 30, List.of(tile));

        byte[] alphaImg = new byte[4 * 4];
        Arrays.fill(alphaImg, (byte) 192);

        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(PalFile.ofRgb(palId, reds, greens, blues))
                        .addTileset(tileset)
                        .addSprite(
                                ShpFile.ofFrames(
                                        quadId,
                                        4,
                                        4,
                                        List.of(
                                                fill(16, (byte) 2),
                                                fill(16, (byte) 3),
                                                fill(16, (byte) 4),
                                                fill(16, (byte) 5))))
                        .addSprite(ShpFile.ofFrames(alphaImgId, 4, 4, List.of(alphaImg)))
                        .build();

        DrawPlan plan =
                DrawPlan.builder()
                        .addTerrain(
                                new TerrainDraw(tileId, 0, 0, 0.0f, 0.0f, 0, palId, 20.0f, false))
                        .addSprite(
                                new SpriteDraw(
                                        quadId,
                                        0,
                                        29.0f,
                                        13.0f,
                                        1,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        10.0f,
                                        BlendMode.OPAQUE,
                                        1.0f))
                        .addSprite(
                                new SpriteDraw(
                                        quadId,
                                        2,
                                        4.0f,
                                        4.0f,
                                        1,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        10.0f,
                                        BlendMode.OPAQUE,
                                        1.0f))
                        .addSprite(
                                new SpriteDraw(
                                        quadId,
                                        2,
                                        12.0f,
                                        4.0f,
                                        1,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        10.0f,
                                        BlendMode.OPAQUE,
                                        1.0f))
                        .addSprite(
                                new SpriteDraw(
                                        quadId,
                                        2,
                                        20.0f,
                                        4.0f,
                                        1,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        10.0f,
                                        BlendMode.OPAQUE,
                                        1.0f))
                        .addSprite(
                                new SpriteDraw(
                                        quadId,
                                        2,
                                        40.0f,
                                        4.0f,
                                        1,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        10.0f,
                                        BlendMode.OPAQUE,
                                        1.0f))
                        .addSprite(
                                new SpriteDraw(
                                        quadId,
                                        2,
                                        4.0f,
                                        4.0f,
                                        2,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        10.0f,
                                        BlendMode.SHADOW,
                                        1.0f))
                        .addSprite(
                                new SpriteDraw(
                                        quadId,
                                        3,
                                        12.0f,
                                        4.0f,
                                        2,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        10.0f,
                                        BlendMode.ADDITIVE,
                                        0.5f))
                        .addSprite(
                                new SpriteDraw(
                                        quadId,
                                        0,
                                        20.0f,
                                        4.0f,
                                        2,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        10.0f,
                                        BlendMode.ALPHA,
                                        0.5f))
                        .addSprite(
                                new SpriteDraw(
                                        alphaImgId,
                                        0,
                                        40.0f,
                                        4.0f,
                                        2,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR,
                                        10.0f,
                                        BlendMode.ALPHA_IMAGE,
                                        1.0f))
                        .build();

        try (VulkanIsoSceneRenderer gpu = maybeGpu.get();
                SoftwareIsoSceneRenderer software = new SoftwareIsoSceneRenderer()) {
            IsoRenderRequest request = new IsoRenderRequest(plan, assets, 64, 32, 0xFF000000, 1.0f);
            ArgbImage swImage = software.render(request);
            ArgbImage gpuImage = gpu.render(request);
            assertEquals(swImage.pixel(30, 14), gpuImage.pixel(30, 14), "GPU 悬崖深度测试应与软件一致");
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 64; x++) {
                    int sw = swImage.pixel(x, y);
                    int hw = gpuImage.pixel(x, y);
                    assertTrue(
                            Math.abs(((sw >>> 16) & 0xFF) - ((hw >>> 16) & 0xFF)) <= 1
                                    && Math.abs(((sw >>> 8) & 0xFF) - ((hw >>> 8) & 0xFF)) <= 1
                                    && Math.abs((sw & 0xFF) - (hw & 0xFF)) <= 1,
                            "像素 (" + x + "," + y + ") GPU 与软件差异超过 1 LSB");
                }
            }
        }
    }

    private static byte[] fill(int length, byte value) {
        byte[] data = new byte[length];
        Arrays.fill(data, value);
        return data;
    }
}
