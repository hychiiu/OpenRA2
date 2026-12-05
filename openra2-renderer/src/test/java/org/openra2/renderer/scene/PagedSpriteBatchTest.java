package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.pal.Palette;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;

final class PagedSpriteBatchTest {

    @Test
    void coalescesDrawRunsAndPreservesPaintersOrderAcrossPageSwitches() {
        AssetId palId = AssetId.of(AssetKind.PAL, "runs.pal");
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = 255;
        greens[1] = 128;
        AssetId idA = AssetId.of(AssetKind.SHP, "run-a.shp");
        AssetId idB = AssetId.of(AssetKind.SHP, "run-b.shp");
        AssetId idC = AssetId.of(AssetKind.SHP, "run-c.shp");
        byte[] fill = new byte[50 * 50];
        Arrays.fill(fill, (byte) 1);
        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(PalFile.ofRgb(palId, reds, greens, blues))
                        .addSprite(ShpFile.ofFrames(idA, 50, 50, List.of(fill)))
                        .addSprite(ShpFile.ofFrames(idB, 50, 50, List.of(fill)))
                        .addSprite(ShpFile.ofFrames(idC, 50, 50, List.of(fill)))
                        .build();
        PagedIndexAtlas atlas = new PagedIndexAtlas(64, 64);
        ResidentPaletteTable palettes = new ResidentPaletteTable();

        // 50×50 的位图在 64×64 页上每页只能放 1 张；按 A、B、B、A、C 提交必须切成 4 段且合并中间连续的两个 B。
        DrawPlan plan =
                DrawPlan.builder()
                        .addSprite(
                                new SpriteDraw(
                                        idA,
                                        0,
                                        10.0f,
                                        10.0f,
                                        0,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR))
                        .addSprite(
                                new SpriteDraw(
                                        idB,
                                        0,
                                        20.0f,
                                        20.0f,
                                        1,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR))
                        .addSprite(
                                new SpriteDraw(
                                        idB,
                                        0,
                                        24.0f,
                                        24.0f,
                                        2,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR))
                        .addSprite(
                                new SpriteDraw(
                                        idA,
                                        0,
                                        30.0f,
                                        30.0f,
                                        3,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR))
                        .addSprite(
                                new SpriteDraw(
                                        idC,
                                        0,
                                        40.0f,
                                        40.0f,
                                        4,
                                        palId,
                                        SpriteDraw.NO_FACTION_COLOR))
                        .build();

        PagedSpriteBatch batch = PagedSpriteBatch.pack(plan, assets, 1.0f, atlas, palettes);
        assertEquals(3, atlas.pageCount());
        assertEquals(5, batch.instanceCount());
        assertEquals(
                List.of(
                        new PagedSpriteBatch.DrawRun(0, 0, 1),
                        new PagedSpriteBatch.DrawRun(1, 1, 2),
                        new PagedSpriteBatch.DrawRun(0, 3, 1),
                        new PagedSpriteBatch.DrawRun(2, 4, 1)),
                batch.drawRuns());
    }

    @Test
    void skipsAssetDecodingOnSubsequentFramesWhenCached() {
        IsoSceneFrames.PreparedScene prepared =
                IsoSceneFrames.prepareDefault(
                        SyntheticIsoScenes.DEFAULT_WIDTH, SyntheticIsoScenes.DEFAULT_HEIGHT, 1.0f);
        CountingSceneAssets countingAssets = new CountingSceneAssets(prepared.assets());
        PagedIndexAtlas atlas = new PagedIndexAtlas();
        ResidentPaletteTable palettes = new ResidentPaletteTable();

        PagedSpriteBatch first =
                PagedSpriteBatch.pack(prepared.plan(), countingAssets, 1.0f, atlas, palettes);
        assertEquals(
                prepared.plan().terrainCount() + prepared.plan().spriteCount(),
                first.instanceCount());
        int firstPaletteLookups = countingAssets.paletteLookups.get();
        int firstSpriteLookups = countingAssets.spriteLookups.get();
        int firstTilesetLookups = countingAssets.tilesetLookups.get();
        assertTrue(firstPaletteLookups > 0);
        assertTrue(firstSpriteLookups > 0);
        assertTrue(firstTilesetLookups > 0);

        PagedSpriteBatch second =
                PagedSpriteBatch.pack(prepared.plan(), countingAssets, 1.0f, atlas, palettes);
        assertEquals(first.instanceCount(), second.instanceCount());
        assertEquals(firstPaletteLookups, countingAssets.paletteLookups.get());
        assertEquals(firstSpriteLookups, countingAssets.spriteLookups.get());
        assertEquals(firstTilesetLookups, countingAssets.tilesetLookups.get());
    }

    @Test
    void handlesEmptyDrawPlanGracefully() {
        PagedSpriteBatch batch =
                PagedSpriteBatch.pack(
                        DrawPlan.builder().build(),
                        SyntheticIsoScenes.assets(),
                        1.0f,
                        new PagedIndexAtlas(),
                        new ResidentPaletteTable());
        assertTrue(batch.isEmpty());
        assertEquals(0, batch.instanceCount());
        assertTrue(batch.drawRuns().isEmpty());
    }

    @Test
    void softwareRasterizeMatchesSinglePageRenderAcrossMultiplePages() {
        IsoSceneFrames.PreparedScene prepared =
                IsoSceneFrames.prepareDefault(
                        SyntheticIsoScenes.DEFAULT_WIDTH, SyntheticIsoScenes.DEFAULT_HEIGHT, 1.0f);
        PagedIndexAtlas smallAtlas = new PagedIndexAtlas(64, 64);
        ResidentPaletteTable palettes = new ResidentPaletteTable();
        PagedSpriteBatch pagedBatch =
                PagedSpriteBatch.pack(
                        prepared.plan(), prepared.assets(), 1.0f, smallAtlas, palettes);
        assertEquals(2, smallAtlas.pageCount());

        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage singlePage = renderer.render(prepared.request());
            ArgbImage multiPage =
                    renderer.rasterize(
                            pagedBatch,
                            smallAtlas,
                            palettes,
                            prepared.request().width(),
                            prepared.request().height(),
                            prepared.request().backgroundArgb());
            assertEquals(singlePage.checksum(), multiPage.checksum());
        }
    }

    private static final class CountingSceneAssets implements SceneAssets {

        private final SceneAssets delegate;
        private final AtomicInteger paletteLookups = new AtomicInteger();
        private final AtomicInteger spriteLookups = new AtomicInteger();
        private final AtomicInteger tilesetLookups = new AtomicInteger();

        private CountingSceneAssets(SceneAssets delegate) {
            this.delegate = delegate;
        }

        @Override
        public Palette palette(AssetId id) {
            paletteLookups.incrementAndGet();
            return delegate.palette(id);
        }

        @Override
        public ShpSprite sprite(AssetId id) {
            spriteLookups.incrementAndGet();
            return delegate.sprite(id);
        }

        @Override
        public TmpFile tileset(AssetId id) {
            tilesetLookups.incrementAndGet();
            return delegate.tileset(id);
        }
    }
}
