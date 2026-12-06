package org.openra2.renderer.voxel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.HvaTransform;
import org.openra2.assets.vxl.VplFile;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.assets.vxl.VxlSection;
import org.openra2.assets.vxl.VxlVoxel;
import org.openra2.core.api.AssetBytes;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;
import org.openra2.renderer.scene.PagedIndexAtlas;

/** 验证 {@link VoxelAtlasCache} 的 32/64 朝向量化、图集写入与按需缓存命中边界。 */
final class VoxelAtlasCacheTest {

    @Test
    void quantizesDirectionsAndAnglesWithFullTurnWrapAround() {
        assertEquals(0, VoxelAtlasCache.quantizeFacing(0, VoxelAtlasCache.FACINGS_32));
        assertEquals(0, VoxelAtlasCache.quantizeFacing(255, VoxelAtlasCache.FACINGS_32));
        assertEquals(1, VoxelAtlasCache.quantizeFacing(8, VoxelAtlasCache.FACINGS_32));
        assertEquals(16, VoxelAtlasCache.quantizeFacing(128, VoxelAtlasCache.FACINGS_32));

        assertEquals(0, VoxelAtlasCache.quantizeFacing(255, VoxelAtlasCache.FACINGS_64));
        assertEquals(1, VoxelAtlasCache.quantizeFacing(4, VoxelAtlasCache.FACINGS_64));
        assertEquals(32, VoxelAtlasCache.quantizeFacing(128, VoxelAtlasCache.FACINGS_64));

        assertEquals(0, VoxelAtlasCache.quantizeAngle(Angle.ZERO, VoxelAtlasCache.FACINGS_32));
        assertEquals(
                0,
                VoxelAtlasCache.quantizeAngle(
                        Angle.fromBrads(Angle.FULL_TURN - 1), VoxelAtlasCache.FACINGS_32));
        assertEquals(8, VoxelAtlasCache.quantizeAngle(Angle.QUARTER, VoxelAtlasCache.FACINGS_32));
        assertEquals(16, VoxelAtlasCache.quantizeAngle(Angle.QUARTER, VoxelAtlasCache.FACINGS_64));
        assertEquals(64, VoxelAtlasCache.quantizedDirection(8, VoxelAtlasCache.FACINGS_32));

        assertThrows(IllegalArgumentException.class, () -> VoxelAtlasCache.quantizeFacing(0, 0));
        assertThrows(IllegalArgumentException.class, () -> VoxelAtlasCache.quantizeFacing(0, 257));
    }

    @Test
    void capsRasterizationsAcrossAll256DirectionsAndMatchesAtlasPixels() {
        VxlFile model = asymmetricVehicle();
        Optional<HvaFile> hva = Optional.of(identityHva("body", "turret"));
        Optional<VplFile> vpl = Optional.of(VplFile.parse(shiftingVpl()));

        PagedIndexAtlas atlas32 = new PagedIndexAtlas(512, 512);
        VoxelAtlasCache cache32 = new VoxelAtlasCache(atlas32);
        for (int dir = 0; dir < 256; dir++) {
            cache32.getOrRasterize(model, hva, dir, VoxelAtlasCache.FACINGS_32, vpl, 0);
        }
        assertEquals(VoxelAtlasCache.FACINGS_32, cache32.rasterizationCount());
        assertEquals(VoxelAtlasCache.FACINGS_32, cache32.cachedEntryCount());
        assertEquals(VoxelAtlasCache.FACINGS_32, cache32.cacheMisses());
        assertEquals(256 - VoxelAtlasCache.FACINGS_32, cache32.cacheHits());

        PagedIndexAtlas atlas64 = new PagedIndexAtlas(1024, 1024);
        VoxelAtlasCache cache64 = new VoxelAtlasCache(atlas64);
        for (int dir = 0; dir < 256; dir++) {
            cache64.getOrRasterize(model, hva, dir, VoxelAtlasCache.FACINGS_64, vpl, 0);
        }
        assertEquals(VoxelAtlasCache.FACINGS_64, cache64.rasterizationCount());
        assertEquals(VoxelAtlasCache.FACINGS_64, cache64.cachedEntryCount());
        assertEquals(256 - VoxelAtlasCache.FACINGS_64, cache64.cacheHits());

        // 校验图集中的主体和阴影像素与 VoxelRasterizer 原版输出逐像素一致
        VoxelAtlasCache.Entry sample =
                cache32.find(model.id(), 64, VoxelAtlasCache.FACINGS_32, 0).orElseThrow();
        VoxelRaster expected =
                VoxelRasterizer.render(model, hva, sample.quantizedDirection(), vpl, 0);
        assertEquals(expected.width(), sample.width());
        assertEquals(expected.height(), sample.height());
        assertTrue(sample.hasBody());
        assertTrue(sample.hasShadow());
        for (int y = 0; y < expected.height(); y++) {
            for (int x = 0; x < expected.width(); x++) {
                int bodyPx = expected.body()[y * expected.width() + x] & 0xFF;
                int shadowPx = expected.shadow()[y * expected.width() + x] & 0xFF;
                assertEquals(
                        bodyPx,
                        atlas32.colorIndex(
                                sample.bodyRegion().pageIndex(),
                                sample.bodyRegion().atlasX() + x,
                                sample.bodyRegion().atlasY() + y));
                assertEquals(
                        shadowPx,
                        atlas32.colorIndex(
                                sample.shadowRegion().pageIndex(),
                                sample.shadowRegion().atlasX() + x,
                                sample.shadowRegion().atlasY() + y));
            }
        }
    }

    @Test
    void sharedAtlasAvoidsKeyCollisionsBetween32And64FacingsAndBuildsCachedSprite() {
        VxlFile model = asymmetricVehicle();
        Optional<HvaFile> hva = Optional.of(identityHva("body", "turret"));
        Optional<VplFile> vpl = Optional.of(VplFile.parse(shiftingVpl()));

        PagedIndexAtlas sharedAtlas = new PagedIndexAtlas(512, 512);
        VoxelAtlasCache cache = new VoxelAtlasCache(sharedAtlas);

        // bucket 2 on FACINGS_32 => dir 16; bucket 2 on FACINGS_64 => dir 8 (绝不可冲突)
        VoxelAtlasCache.Entry entry32 =
                cache.getOrRasterize(model, hva, 16, VoxelAtlasCache.FACINGS_32, vpl, 0);
        VoxelAtlasCache.Entry entry64 =
                cache.getOrRasterize(model, hva, 8, VoxelAtlasCache.FACINGS_64, vpl, 0);
        assertEquals(16, entry32.quantizedDirection());
        assertEquals(8, entry64.quantizedDirection());
        assertFalse(entry32.bodyKey().equals(entry64.bodyKey()));
        assertFalse(entry32.bodyRegion().equals(entry64.bodyRegion()));

        long prevRasterizations = cache.rasterizationCount();
        ShpFile cachedSprite =
                cache.getOrBuildSprite(model, hva, 16, VoxelAtlasCache.FACINGS_32, vpl, 0);
        assertEquals(2, cachedSprite.frameCount());
        assertEquals(
                prevRasterizations, cache.rasterizationCount(), "getOrBuildSprite 命中同一量化朝向不应重跑光栅化");

        cache.clear();
        assertEquals(0, cache.cachedEntryCount());
        assertTrue(cache.find(model.id(), 16, VoxelAtlasCache.FACINGS_32, 0).isEmpty());
    }

    private static VxlFile asymmetricVehicle() {
        List<VxlVoxel> voxels = new ArrayList<>();
        for (int z = 0; z < 2; z++) {
            for (int y = 0; y < 2; y++) {
                for (int x = 0; x < 4; x++) {
                    voxels.add(new VxlVoxel(x, y, z, 24, 0));
                }
            }
        }
        VxlSection body =
                VxlSection.of(
                        "body",
                        0,
                        4,
                        2,
                        2,
                        Fixed16.ONE,
                        HvaTransform.identity(),
                        new Fixed16[] {Fixed16.fromInt(-2), Fixed16.fromInt(-1), Fixed16.ZERO},
                        new Fixed16[] {Fixed16.fromInt(2), Fixed16.ONE, Fixed16.fromInt(2)},
                        VxlFile.DEFAULT_NORMALS_MODE,
                        voxels);
        PalFile pal =
                PalFile.ofRgb(
                        AssetId.of(AssetKind.PAL, "vxl.pal"),
                        new int[256],
                        new int[256],
                        new int[256]);
        return VxlFile.of(AssetId.of(AssetKind.VXL, "tank.vxl"), pal, List.of(body));
    }

    private static HvaFile identityHva(String... sectionNames) {
        HvaTransform[][] transforms = new HvaTransform[1][sectionNames.length];
        for (int i = 0; i < sectionNames.length; i++) {
            transforms[0][i] = HvaTransform.identity();
        }
        return HvaFile.of(
                AssetId.of(AssetKind.HVA, "tank.hva"), "tank", List.of(sectionNames), transforms);
    }

    private static AssetBytes shiftingVpl() {
        int pages = 32;
        byte[] data = new byte[16 + 768 + pages * 256];
        ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(0);
        buffer.putInt(255);
        buffer.putInt(pages);
        buffer.putInt(0);
        buffer.position(16 + 768);
        for (int page = 0; page < pages; page++) {
            for (int color = 0; color < 256; color++) {
                buffer.put((byte) Math.min(255, Math.max(1, color + page)));
            }
        }
        return new AssetBytes(data);
    }
}
