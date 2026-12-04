package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.vxl.HvaFile;
import org.openra2.assets.vxl.HvaTransform;
import org.openra2.assets.vxl.VxlFile;
import org.openra2.assets.vxl.VxlSection;
import org.openra2.assets.vxl.VxlVoxel;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.math.Fixed16;

/** 校验官方体素投影会写出非空主体，且不同朝向不会共用同一幅画面。 */
final class OfficialVoxelRasterizerTest {

    @Test
    void rendersNonEmptyBodyAndShadowAndChangesWithFacing() {
        VxlFile model = model();
        Optional<HvaFile> animation = Optional.of(animation());
        OfficialVoxelRasterizer.Raster east = OfficialVoxelRasterizer.render(model, animation, 0);
        OfficialVoxelRasterizer.Raster south = OfficialVoxelRasterizer.render(model, animation, 64);
        assertTrue(east.hasBody(), "朝向 0 应画出主体像素");
        assertTrue(south.hasBody(), "朝向 64 应画出主体像素");
        assertNotEquals(
                java.util.Arrays.hashCode(east.body()),
                java.util.Arrays.hashCode(south.body()),
                "不同 Direction 不得投影成同一帧");
        boolean hasShadow = false;
        for (byte pixel : east.shadow()) {
            if (pixel != 0) {
                hasShadow = true;
                break;
            }
        }
        assertTrue(hasShadow, "有体素的载具应带落地阴影");
        ShpFile sprite = east.toSprite(OfficialVoxelRasterizer.spriteId("car", 0));
        assertEquals(2, sprite.frameCount(), "应打包成主体+阴影两帧");
        assertFalse(sprite.isBlank(0));
    }

    @Test
    void matchesHvaSectionByNameWhenVoxelHasExtraLimbs() {
        VxlSection gun =
                VxlSection.of(
                        "GUN01",
                        0,
                        2,
                        2,
                        2,
                        Fixed16.ONE,
                        HvaTransform.identity(),
                        new Fixed16[] {Fixed16.ZERO, Fixed16.ZERO, Fixed16.ZERO},
                        new Fixed16[] {Fixed16.fromInt(2), Fixed16.fromInt(2), Fixed16.fromInt(2)},
                        VxlFile.DEFAULT_NORMALS_MODE,
                        List.of(new VxlVoxel(0, 0, 0, 4, 0)));
        VxlSection body =
                VxlSection.of(
                        "BODY",
                        1,
                        4,
                        3,
                        3,
                        Fixed16.ONE,
                        HvaTransform.identity(),
                        new Fixed16[] {Fixed16.ZERO, Fixed16.ZERO, Fixed16.ZERO},
                        new Fixed16[] {Fixed16.fromInt(4), Fixed16.fromInt(3), Fixed16.fromInt(3)},
                        VxlFile.DEFAULT_NORMALS_MODE,
                        List.of(new VxlVoxel(0, 0, 0, 5, 0), new VxlVoxel(3, 2, 2, 5, 0)));
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[4] = 200;
        greens[5] = 200;
        PalFile colors =
                PalFile.ofRgb(AssetId.of(AssetKind.PAL, "unittem.pal"), reds, greens, blues);
        VxlFile model =
                VxlFile.of(AssetId.of(AssetKind.VXL, "jeep.vxl"), colors, List.of(gun, body));
        HvaFile animation =
                HvaFile.of(
                        AssetId.of(AssetKind.HVA, "jeep.hva"),
                        "jeep",
                        List.of("BODY"),
                        new HvaTransform[][] {{HvaTransform.identity()}});
        assertEquals(-1, OfficialVoxelRasterizer.hvaSectionIndex(model, Optional.of(animation), 0));
        assertEquals(0, OfficialVoxelRasterizer.hvaSectionIndex(model, Optional.of(animation), 1));
        OfficialVoxelRasterizer.Raster raster =
                OfficialVoxelRasterizer.render(model, Optional.of(animation), 0);
        assertTrue(raster.hasBody(), "JEEP 这类多出 GUN 部件的模型仍应画出 BODY");
    }

    @Test
    void projectMatchesOfficialVxlRendererCamera() {
        float yaw0 = OfficialVoxelRasterizer.objectYawRadians(0);
        float[] origin = OfficialVoxelRasterizer.projectWorld(0.0f, 0.0f, 0.0f, yaw0);
        assertEquals(0.0f, origin[0], 1.0e-5f);
        assertEquals(0.0f, origin[1], 1.0e-5f);
        float invSqrt2 = (float) Math.sqrt(0.5);
        float[] xAxis = OfficialVoxelRasterizer.projectWorld(1.0f, 0.0f, 0.0f, yaw0);
        assertEquals(invSqrt2, xAxis[0], 1.0e-5f);
        assertEquals(-invSqrt2 * 0.5f, xAxis[1], 1.0e-5f);
        float[] up = OfficialVoxelRasterizer.projectWorld(0.0f, 0.0f, 10.0f, yaw0);
        assertEquals(0.0f, up[0], 1.0e-5f);
        assertEquals(-10.0f * (float) Math.sqrt(0.75), up[1], 1.0e-5f, "模型 +Z 应投影到屏幕上方（Y 向下为负）");
        float[] mid = OfficialVoxelRasterizer.projectWorld(5.0f, 3.0f, 2.0f, yaw0);
        assertEquals(2.0f * invSqrt2, mid[0], 1.0e-5f);
        assertEquals(-4.5604777f, mid[1], 1.0e-5f);
        float yaw64 = OfficialVoxelRasterizer.objectYawRadians(64);
        float[] turned = OfficialVoxelRasterizer.projectWorld(10.0f, 0.0f, 0.0f, yaw64);
        assertEquals(10.0f * invSqrt2, turned[0], 1.0e-5f);
        assertEquals(5.0f * invSqrt2, turned[1], 1.0e-5f);
        // 更高的点必须比原点更靠近观察者，叠画时才能盖住车顶下面的体素。
        assertTrue(up[2] > origin[2], "更高体素的 depth 应更大");
    }

    @Test
    void spriteIdIncludesFacing() {
        assertEquals(
                "openra2-unit:bus:d64.shp", OfficialVoxelRasterizer.spriteId("BUS", 64).name());
        assertEquals(
                "openra2-unit:car:d192.shp",
                OfficialVoxelRasterizer.spriteId("CAR", 192 + 256).name());
    }

    @Test
    void remapsBodyColorsThroughOfficialVpl() {
        VxlFile model = model();
        Optional<HvaFile> animation = Optional.of(animation());
        OfficialVoxelRasterizer.Raster unlit = OfficialVoxelRasterizer.render(model, animation, 0);
        OfficialVplFile lighting = OfficialVplFile.parse(OfficialVplFileTest.shiftingVpl(10));
        OfficialVoxelRasterizer.Raster lit =
                OfficialVoxelRasterizer.render(model, animation, 0, Optional.of(lighting));
        assertTrue(lit.hasBody(), "换页后主体仍应有像素");
        assertNotEquals(
                java.util.Arrays.hashCode(unlit.body()),
                java.util.Arrays.hashCode(lit.body()),
                "VPL 换页必须改变主体调色盘索引");
        boolean sawUnlit = false;
        boolean sawLit = false;
        byte[] unlitBody = unlit.body();
        byte[] litBody = lit.body();
        for (int i = 0; i < unlitBody.length; i++) {
            int raw = unlitBody[i] & 0xFF;
            int remapped = litBody[i] & 0xFF;
            if (raw != 0) {
                sawUnlit = true;
                // 合成 VPL 每一页都把颜色加上 10，这样即使页号为 0 也能看出换页生效。
                assertEquals((raw + 10) & 0xFF, remapped, "每个主体像素都应经 VPL 换页");
            }
            if (remapped != 0) {
                sawLit = true;
            }
        }
        assertTrue(sawUnlit && sawLit);
    }

    @Test
    void onlyStampsShadowForOfficialShadowIndexSection() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[4] = 200;
        greens[5] = 200;
        PalFile colors =
                PalFile.ofRgb(AssetId.of(AssetKind.PAL, "unittem.pal"), reds, greens, blues);
        VxlSection body =
                VxlSection.of(
                        "BODY",
                        0,
                        2,
                        2,
                        2,
                        Fixed16.ONE,
                        HvaTransform.identity(),
                        new Fixed16[] {Fixed16.ZERO, Fixed16.ZERO, Fixed16.ZERO},
                        new Fixed16[] {Fixed16.fromInt(2), Fixed16.fromInt(2), Fixed16.fromInt(2)},
                        VxlFile.DEFAULT_NORMALS_MODE,
                        List.of(new VxlVoxel(0, 0, 0, 4, 0)));
        VxlSection gun =
                VxlSection.of(
                        "GUN01",
                        1,
                        12,
                        2,
                        2,
                        Fixed16.ONE,
                        HvaTransform.identity(),
                        new Fixed16[] {Fixed16.ZERO, Fixed16.ZERO, Fixed16.ZERO},
                        new Fixed16[] {Fixed16.fromInt(12), Fixed16.fromInt(2), Fixed16.fromInt(2)},
                        VxlFile.DEFAULT_NORMALS_MODE,
                        List.of(new VxlVoxel(10, 0, 0, 5, 0)));
        VxlFile model =
                VxlFile.of(AssetId.of(AssetKind.VXL, "jeep.vxl"), colors, List.of(body, gun));
        Optional<HvaFile> animation = Optional.empty();
        OfficialVoxelRasterizer.Raster first =
                OfficialVoxelRasterizer.render(model, animation, 0, Optional.empty(), 0);
        OfficialVoxelRasterizer.Raster second =
                OfficialVoxelRasterizer.render(model, animation, 0, Optional.empty(), 1);
        assertTrue(hasShadow(first), "ShadowIndex 0 应给 BODY 盖阴影");
        assertTrue(hasShadow(second), "ShadowIndex 1 应给 GUN 盖阴影");
        assertNotEquals(
                java.util.Arrays.hashCode(first.shadow()),
                java.util.Arrays.hashCode(second.shadow()),
                "不同 ShadowIndex 不得盖出同一幅阴影");
        OfficialVoxelRasterizer.Raster defaulted =
                OfficialVoxelRasterizer.render(model, animation, 0);
        assertEquals(
                java.util.Arrays.hashCode(first.shadow()),
                java.util.Arrays.hashCode(defaulted.shadow()),
                "缺省 ShadowIndex 应为 0");
    }

    @Test
    void eightEightSteppingFillsProjectedBoxWithoutHoles() {
        VxlFile model = solidBox(16, 10, 8);
        Optional<HvaFile> animation = Optional.empty();
        int[] facings = {0, 32, 64, 96, 128, 160, 192, 224};
        for (int i = 0; i < facings.length; i++) {
            int facing = facings[i];
            OfficialVoxelRasterizer.Raster raster =
                    OfficialVoxelRasterizer.render(model, animation, facing);
            assertTrue(raster.hasBody(), "朝向 " + facing + " 应画出主体");
            // 投影面积随朝向变化；这里只锁定 8.8 步进不会在实心盒子内部留下透明空洞。
            assertFalse(hasInteriorHoles(raster), "朝向 " + facing + " 的主体不应有内部空洞");
        }
    }

    @Test
    void civpFacingNinetySixKeepsCompleteBody() {
        Assumptions.assumeTrue(RetailPaths.find().isPresent(), "未找到原版游戏目录，跳过 CIVP 朝向 96 覆盖校验");
        try {
            RetailMixLibrary library = RetailMixLibrary.open(RetailPaths.require());
            var vxlEntry = library.find("civp.vxl");
            Assumptions.assumeTrue(vxlEntry.isPresent(), "原版库中没有 civp.vxl");
            VxlFile model =
                    VxlFile.parse(AssetId.of(AssetKind.VXL, "civp.vxl"), vxlEntry.get().bytes());
            Optional<HvaFile> animation = Optional.empty();
            var hvaEntry = library.find("civp.hva");
            if (hvaEntry.isPresent()) {
                animation =
                        Optional.of(
                                HvaFile.parse(
                                        AssetId.of(AssetKind.HVA, "civp.hva"),
                                        hvaEntry.get().bytes()));
            }
            Optional<OfficialVplFile> lighting = Optional.empty();
            var vplEntry = library.find("voxels.vpl");
            if (vplEntry.isPresent()) {
                lighting = Optional.of(OfficialVplFile.parse(vplEntry.get().bytes()));
            }
            OfficialVoxelRasterizer.Raster at32 =
                    OfficialVoxelRasterizer.render(model, animation, 32, lighting, 0);
            OfficialVoxelRasterizer.Raster at96 =
                    OfficialVoxelRasterizer.render(model, animation, 96, lighting, 0);
            OfficialVoxelRasterizer.Raster at128 =
                    OfficialVoxelRasterizer.render(model, animation, 128, lighting, 0);
            assertTrue(at96.hasBody(), "CIVP 朝向 96 应画出主体");
            assertFalse(hasInteriorHoles(at96), "CIVP 朝向 96 不应再有内部空洞");
            int body32 = countBody(at32);
            int body96 = countBody(at96);
            int body128 = countBody(at128);
            int reference = Math.max(body32, body128);
            assertTrue(
                    body96 * 100 >= reference * 75,
                    "CIVP 朝向 96 的主体像素应接近相邻朝向（修复前约 1369 vs 1800+）: 32="
                            + body32
                            + " 96="
                            + body96
                            + " 128="
                            + body128);
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private static VxlFile solidBox(int sizeX, int sizeY, int sizeZ) {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[4] = 200;
        PalFile colors =
                PalFile.ofRgb(AssetId.of(AssetKind.PAL, "unittem.pal"), reds, greens, blues);
        List<VxlVoxel> voxels = new ArrayList<>();
        for (int y = 0; y < sizeY; y++) {
            for (int x = 0; x < sizeX; x++) {
                for (int z = 0; z < sizeZ; z++) {
                    voxels.add(new VxlVoxel(x, y, z, 4, 0));
                }
            }
        }
        VxlSection section =
                VxlSection.of(
                        "body",
                        0,
                        sizeX,
                        sizeY,
                        sizeZ,
                        Fixed16.ONE,
                        HvaTransform.identity(),
                        new Fixed16[] {Fixed16.ZERO, Fixed16.ZERO, Fixed16.ZERO},
                        new Fixed16[] {
                            Fixed16.fromInt(sizeX), Fixed16.fromInt(sizeY), Fixed16.fromInt(sizeZ)
                        },
                        VxlFile.DEFAULT_NORMALS_MODE,
                        voxels);
        return VxlFile.of(AssetId.of(AssetKind.VXL, "box.vxl"), colors, List.of(section));
    }

    private static int countBody(OfficialVoxelRasterizer.Raster raster) {
        int count = 0;
        byte[] body = raster.body();
        for (int i = 0; i < body.length; i++) {
            if (body[i] != 0) {
                count++;
            }
        }
        return count;
    }

    /** 从画布边缘淹没透明像素后，若仍剩被主体包围的透明点，则视为内部空洞。 */
    private static boolean hasInteriorHoles(OfficialVoxelRasterizer.Raster raster) {
        int width = raster.width();
        int height = raster.height();
        byte[] body = raster.body();
        boolean[] seen = new boolean[body.length];
        int[] queue = new int[body.length];
        int head = 0;
        int tail = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (x > 0 && x < width - 1 && y > 0 && y < height - 1) {
                    continue;
                }
                int index = y * width + x;
                if (body[index] == 0 && !seen[index]) {
                    seen[index] = true;
                    queue[tail++] = index;
                }
            }
        }
        int[] dx = {-1, 1, 0, 0};
        int[] dy = {0, 0, -1, 1};
        while (head < tail) {
            int index = queue[head++];
            int x = index % width;
            int y = index / width;
            for (int i = 0; i < 4; i++) {
                int nx = x + dx[i];
                int ny = y + dy[i];
                if (nx < 0 || ny < 0 || nx >= width || ny >= height) {
                    continue;
                }
                int next = ny * width + nx;
                if (body[next] == 0 && !seen[next]) {
                    seen[next] = true;
                    queue[tail++] = next;
                }
            }
        }
        for (int i = 0; i < body.length; i++) {
            if (body[i] == 0 && !seen[i]) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasShadow(OfficialVoxelRasterizer.Raster raster) {
        byte[] shadow = raster.shadow();
        for (int i = 0; i < shadow.length; i++) {
            if (shadow[i] != 0) {
                return true;
            }
        }
        return false;
    }

    private static VxlFile model() {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[4] = 200;
        greens[5] = 200;
        PalFile colors =
                PalFile.ofRgb(AssetId.of(AssetKind.PAL, "unittem.pal"), reds, greens, blues);
        VxlSection section =
                VxlSection.of(
                        "body",
                        0,
                        6,
                        3,
                        3,
                        Fixed16.ONE,
                        HvaTransform.identity(),
                        new Fixed16[] {Fixed16.ZERO, Fixed16.ZERO, Fixed16.ZERO},
                        new Fixed16[] {Fixed16.fromInt(6), Fixed16.fromInt(3), Fixed16.fromInt(3)},
                        VxlFile.DEFAULT_NORMALS_MODE,
                        List.of(
                                new VxlVoxel(0, 0, 0, 4, 0),
                                new VxlVoxel(5, 0, 0, 4, 0),
                                new VxlVoxel(0, 2, 0, 5, 0),
                                new VxlVoxel(5, 2, 2, 5, 0)));
        return VxlFile.of(AssetId.of(AssetKind.VXL, "car.vxl"), colors, List.of(section));
    }

    private static HvaFile animation() {
        return HvaFile.of(
                AssetId.of(AssetKind.HVA, "car.hva"),
                "car",
                List.of("body"),
                new HvaTransform[][] {{HvaTransform.identity()}});
    }
}
