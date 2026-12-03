package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.assets.retail.RetailPaths;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.MemorySceneAssets;
import org.openra2.renderer.scene.RetailSceneAssets;
import org.openra2.renderer.scene.SpritePlacement;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/**
 * 在本机有游戏目录时，真正加载官方图并断言高度衔接、岸线回填和低桥帧选择会参与绘制。
 *
 * <p>不把原版像素或地图文件当作测试向量入库。
 */
final class RetailOfficialMapJoinTest {

    @Test
    void riverRamHeightEdgesReceiveFacePlacements() throws IOException {
        RetailOfficialMapSupport.Session session = load("RiverRam");
        List<CellPlacement> extras = session.appearance().extraPlacements();
        assertTrue(extras.size() > 0, "RiverRam 的悬崖落差应当补上立面衔接");
        int liftedFaces = 0;
        Set<String> names = new HashSet<>();
        for (int i = 0; i < extras.size(); i++) {
            CellPlacement face = extras.get(i);
            assertEquals(OfficialTerrainJoins.FACE_Z, face.z());
            names.add(face.tileset().name());
            if (face.elevation() > 0) {
                liftedFaces++;
            }
        }
        assertTrue(liftedFaces > 0, "立面应当落在低处格子并带上该格高度");
        boolean hasCliff = false;
        for (String name : names) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.startsWith("cliff")
                    || lower.startsWith("wcliff")
                    || lower.startsWith("slope")
                    || lower.startsWith("ramp")
                    || lower.startsWith("w-")) {
                hasCliff = true;
                break;
            }
        }
        assertTrue(hasCliff, "立面应当来自悬崖、坡道或瀑布模板，实际为 " + names);
    }

    @Test
    void isleLandHoleFillDoesNotPaintClearGrassOnSandyGreen() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        int width = session.map().width();
        int height = session.map().height();
        int clearOnMap = 0;
        int greenOnMap = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                Optional<CellPlacement> placement = session.appearance().placement(x, y);
                if (placement.isEmpty()) {
                    continue;
                }
                String name = placement.get().tileset().name();
                if (name.startsWith("clear")) {
                    clearOnMap++;
                } else if (name.startsWith("green") || name.startsWith("glat")) {
                    greenOnMap++;
                }
            }
        }
        assertTrue(greenOnMap > 0, "IsleLand 应当保留沙滩上的绿地或过渡块");
        assertEquals(0, clearOnMap, "IsleLand 没有空地草皮底图，空洞不应再填上 clear 色块");
    }

    @Test
    void isleLandLowBridgeOverlaysDrawAVisibleDeckFrame() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        List<SpritePlacement> objects = session.mapObjects();
        int visibleBridges = 0;
        int visibleLobrdg26 = 0;
        for (int i = 0; i < objects.size(); i++) {
            SpritePlacement sprite = objects.get(i);
            String name = sprite.sprite().name();
            if (!name.startsWith("lobrdg") || sprite.z() != RetailOfficialMapSupport.OBJECT_Z) {
                continue;
            }
            visibleBridges++;
            assertFalse(sprite.frame() < 0, "可见桥面帧不能为负");
            if (name.startsWith("lobrdg26")) {
                visibleLobrdg26++;
            }
        }
        assertTrue(visibleBridges > 0, "IsleLand 的低桥应当画出桥面，而不是因为空帧整段消失");
        assertTrue(visibleLobrdg26 < 50, "LOBRDG26 的高编号连接掩码不应被回退成整段桥面，实际画出 " + visibleLobrdg26);
    }

    private static RetailOfficialMapSupport.Session load(String map) throws IOException {
        assumeTrue(
                RetailPaths.find().isPresent(),
                "未找到原版游戏目录（例如 GitHub CI 无 /workspace/yr-retail），跳过官方图衔接校验");
        Path directory = RetailPaths.require();
        RetailMixLibrary library = RetailMixLibrary.open(directory);
        RetailSceneAssets.Bundle bundle = RetailSceneAssets.load(library);
        MemorySceneAssets.Builder mapAssets = bundle.assets().toBuilder();
        return RetailOfficialMapSupport.load(
                library, directory, map, SyntheticWorldSpec.standard(), mapAssets);
    }
}
