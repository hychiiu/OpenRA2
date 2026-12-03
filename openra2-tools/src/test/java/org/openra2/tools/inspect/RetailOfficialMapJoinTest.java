package org.openra2.tools.inspect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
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
    void riverRamKeepsOfficialCliffTilesWithTheirExtras() throws IOException {
        RetailOfficialMapSupport.Session session = load("RiverRam");
        int width = session.map().width();
        int height = session.map().height();
        int cliffs = 0;
        List<CellPlacement> all = new java.util.ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                session.appearance().placement(x, y).ifPresent(all::add);
            }
        }
        all.addAll(session.appearance().extraPlacements());
        for (int i = 0; i < all.size(); i++) {
            CellPlacement cell = all.get(i);
            String lower = cell.tileset().name().toLowerCase(Locale.ROOT);
            if (lower.startsWith("cliff")
                    || lower.startsWith("wcliff")
                    || lower.startsWith("slope")
                    || lower.startsWith("ramp")
                    || lower.startsWith("w-")) {
                cliffs++;
            }
            if (cell.z() == OfficialTerrainJoins.FACE_Z) {
                assertTrue(cell.elevation() >= 0, "补全的立面子图块应带有所在格高度");
            }
        }
        assertTrue(cliffs > 0, "RiverRam 应当画出官方悬崖或坡道图块（含图块自带的附加图形），实际 " + cliffs);
    }

    @Test
    void isleLandKeepsSandAndGreenWithOnlyANarrowTransition() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        int width = session.map().width();
        int height = session.map().height();
        int sand = 0;
        int green = 0;
        int glat = 0;
        int dlat = 0;
        int shore = 0;
        int clear = 0;
        List<CellPlacement> all = new java.util.ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                session.appearance().placement(x, y).ifPresent(all::add);
            }
        }
        all.addAll(session.appearance().extraPlacements());
        for (int i = 0; i < all.size(); i++) {
            String name = all.get(i).tileset().name();
            if (name.startsWith("sand")) {
                sand++;
            } else if (name.startsWith("green")) {
                green++;
            } else if (name.startsWith("glat")) {
                glat++;
            } else if (name.startsWith("dlat")) {
                dlat++;
            } else if (name.startsWith("shore")) {
                shore++;
            } else if (name.startsWith("clear")) {
                clear++;
            }
        }
        int beach = sand + shore;

        assertTrue(beach > 0, "IsleLand 应当保留成片沙滩或岸滩，实际 sand=" + sand + " shore=" + shore);
        assertTrue(green > 0, "IsleLand 应当保留成片 Green（剧场 LAT 沙地）底图，实际 " + green);
        assertEquals(0, clear, "IsleLand 没有空地草皮底图，空洞不应再填上 clear 色块");
        int transition = glat + dlat;
        assertTrue(glat > 100, "IsleLand 岛上地图写下的 glat 黄绿斑应保留，实际 glat=" + glat);
        assertTrue(
                transition < green + beach,
                "glat 斑块不应淹没整张地图，实际 beach="
                        + beach
                        + " green="
                        + green
                        + " glat="
                        + glat
                        + " dlat="
                        + dlat);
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
        int midSpan = visibleBridges - visibleLobrdg26;
        assertTrue(midSpan > 20, "IsleLand 低桥应画出覆层数据指向的非空白桥面，实际中段 " + midSpan);
        assertTrue(visibleBridges < 250, "低桥空白帧、越界掩码和阴影空帧不应回退成桥面叠画，实际画出 " + visibleBridges);
        assertEquals(
                0, visibleLobrdg26, "编号 102 的覆层应按矿石池绘制，不得再画 LOBRDG26 着陆块，实际画出 " + visibleLobrdg26);
    }

    @Test
    void isleLandDrawsOreTreesWithUnitPalette() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        int trees = 0;
        for (int i = 0; i < session.mapObjects().size(); i++) {
            SpritePlacement sprite = session.mapObjects().get(i);
            String name = sprite.sprite().name();
            if (!name.contains("tibtre") || sprite.z() != RetailOfficialMapSupport.OBJECT_Z) {
                continue;
            }
            trees++;
            assertEquals(
                    RetailSceneAssets.UNIT_PALETTE_ID,
                    sprite.palette(),
                    "矿树应使用单位调色盘，实际 " + sprite.palette());
            assertEquals(
                    RetailOfficialMapSupport.SPAWNS_TIBERIUM_SCREEN_OFFSET_Y,
                    sprite.screenOffsetY(),
                    "矿树应上移 16 像素，实际 " + sprite.screenOffsetY());
        }
        assertEquals(12, trees, "IsleLand 的 12 棵 TIBTRE 矿树都应画出，实际 " + trees);
    }

    @Test
    void isleLandDrawsPooledOreOnGoldFields() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        int ore = 0;
        for (int i = 0; i < session.mapObjects().size(); i++) {
            SpritePlacement sprite = session.mapObjects().get(i);
            if (sprite.z() != RetailOfficialMapSupport.OBJECT_Z) {
                continue;
            }
            String name = sprite.sprite().name();
            if (name.startsWith("tib")
                    && !name.startsWith("tibtre")
                    && !name.startsWith("tiberian")) {
                ore++;
            }
        }
        assertTrue(ore > 500, "IsleLand 金黄矿区应按引擎矿石编号区间用 TIB 池图绘制，实际可见 " + ore);
    }

    @Test
    void isleLandDrawsCivilianHutsFromStructures() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        int huts = countSprites(session, "cabhut", "ctbhut");
        assertTrue(huts > 0, "IsleLand 的 [Structures] 平民小屋应当按建筑 SHP 画出，实际可见 " + huts);
    }

    @Test
    void officialMapDrawsOilDerricksFromStructures() throws IOException {
        String[] candidates = {
            "Unrepent", "amazon", "invasion", "MojoSprt", "SinkSwim", "DeepFrze"
        };
        RetailOfficialMapSupport.Session session = null;
        String used = "";
        for (int i = 0; i < candidates.length; i++) {
            Optional<RetailOfficialMapSupport.Session> loaded = tryLoad(candidates[i]);
            if (loaded.isEmpty()) {
                continue;
            }
            if (structureTypePresent(loaded.get(), "CAOILD")) {
                session = loaded.get();
                used = candidates[i];
                break;
            }
        }
        assumeTrue(session != null, "本机游戏目录里暂未找到带 CAOILD 的官方图");
        int derricks = countSprites(session, "caoild", "ctoild", "cuoild");
        assertTrue(derricks > 0, used + " 的 [Structures] 油井应当按建筑 SHP 画出，实际可见 " + derricks);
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

    /**
     * 统计物件精灵中文件名包含任一关键字的数量。
     *
     * @param session 会话
     * @param needles 小写关键字
     * @return 命中次数
     */
    private static int countSprites(RetailOfficialMapSupport.Session session, String... needles) {
        int count = 0;
        List<SpritePlacement> objects = session.mapObjects();
        for (int i = 0; i < objects.size(); i++) {
            SpritePlacement sprite = objects.get(i);
            if (sprite.z() != RetailOfficialMapSupport.OBJECT_Z) {
                continue;
            }
            String name = sprite.sprite().name().toLowerCase(Locale.ROOT);
            for (int n = 0; n < needles.length; n++) {
                if (name.contains(needles[n])) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }

    /**
     * 判断地图 [Structures] 是否包含指定类型。
     *
     * @param session 会话
     * @param typeName 类型名
     * @return 若存在返回 {@code true}
     */
    private static boolean structureTypePresent(
            RetailOfficialMapSupport.Session session, String typeName) {
        Optional<org.openra2.mod.yr.ini.IniSection> section =
                session.document().section("Structures");
        if (section.isEmpty()) {
            return false;
        }
        List<String> keys = section.get().keyNames();
        for (int i = 0; i < keys.size(); i++) {
            String line = section.get().get(keys.get(i)).orElse("");
            String[] fields = line.split(",", -1);
            if (fields.length >= 2 && typeName.equalsIgnoreCase(fields[1].strip())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 尝试加载一张官方图；缺失时返回空。
     *
     * @param map 逻辑名
     * @return 会话
     */
    private static Optional<RetailOfficialMapSupport.Session> tryLoad(String map)
            throws IOException {
        try {
            return Optional.of(load(map));
        } catch (RuntimeException | IOException ex) {
            return Optional.empty();
        }
    }
}
