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
 * 在本机有游戏目录时，真正加载官方图并断言缺格还原、高度衔接、岸线过渡和低桥帧选择会参与绘制。
 *
 * <p>不把原版像素或地图文件当作测试向量入库。
 */
final class RetailOfficialMapJoinTest {

    @Test
    void riverRamCliffFacesDoNotStackWrongHeightOnHalfCells() throws IOException {
        RetailOfficialMapSupport.Session session = load("RiverRam");
        java.util.Map<String, java.util.TreeSet<Integer>> elevs = new java.util.HashMap<>();
        for (CellPlacement cell : session.appearance().extraPlacements()) {
            if (cell.z() != OfficialTerrainJoins.FACE_Z) {
                continue;
            }
            String key =
                    String.format(
                            java.util.Locale.ROOT,
                            "%.3f,%.3f/%s/%d,%d",
                            cell.cellX(),
                            cell.cellY(),
                            cell.tileset().name(),
                            cell.tileColumn(),
                            cell.tileRow());
            elevs.computeIfAbsent(key, ignored -> new java.util.TreeSet<>()).add(cell.elevation());
        }
        int stacked = 0;
        for (java.util.Map.Entry<String, java.util.TreeSet<Integer>> entry : elevs.entrySet()) {
            java.util.TreeSet<Integer> set = entry.getValue();
            if (set.size() < 2) {
                continue;
            }
            Integer[] values = set.toArray(Integer[]::new);
            for (int i = 0; i < values.length; i++) {
                for (int j = i + 1; j < values.length; j++) {
                    if (Math.abs(values[i] - values[j]) == 4) {
                        stacked++;
                    }
                }
            }
        }
        assertEquals(0, stacked, "半格立面不得在同一显示槽再叠一张高度差 4 的错位副本，实际 " + stacked);
    }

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
        assertTrue(clear > 0, "IsleLand 被省略的高度 0 空地应还原成 Clear 草皮，实际 clear=" + clear);
        int transition = glat + dlat;
        assertTrue(glat > 0, "IsleLand 的 Clear 草皮与 Green 沙地邻接处应画出 glat 过渡，实际 glat=" + glat);
        // 过渡画在沙地一侧及显示网格半格上，数量可以多于 Clear 草皮格，但不能淹没成片沙地底图。
        assertTrue(
                transition < green,
                "glat 应为邻接过渡而非成片方块填充，实际 clear="
                        + clear
                        + " green="
                        + green
                        + " glat="
                        + glat
                        + " dlat="
                        + dlat);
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
    void isleLandRestoresOmittedPackCellsAsClearGrass() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        int width = session.map().width();
        int height = session.map().height();
        String[][] names = new String[height][width];
        int clearOnMap = 0;
        int greenOnMap = 0;
        int inlandClear = 0;
        int inlandWaterPits = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                Optional<CellPlacement> placement = session.appearance().placement(x, y);
                if (placement.isEmpty()) {
                    continue;
                }
                names[y][x] = placement.get().tileset().name();
            }
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                String name = names[y][x];
                if (name == null) {
                    continue;
                }
                if (name.startsWith("clear")) {
                    clearOnMap++;
                    if (inlandAmongLand(names, x, y)) {
                        inlandClear++;
                    }
                } else if (name.startsWith("green") || name.startsWith("glat")) {
                    greenOnMap++;
                } else if (isWaterName(name) && inlandAmongLand(names, x, y)) {
                    inlandWaterPits++;
                }
            }
        }
        assertTrue(greenOnMap > 0, "IsleLand 应当保留成片 Green（剧场 LAT 沙地）底图");
        assertTrue(clearOnMap > 0, "被压缩省略的高度 0 空地应还原成 Clear 草皮，实际 " + clearOnMap);
        assertTrue(inlandClear > 0, "岛上内陆应出现 Clear 草皮斑，而不是只出现在外缘，实际 " + inlandClear);
        assertEquals(0, inlandWaterPits, "四周都是陆地的格子不应再被填成水面，实际内陆水坑 " + inlandWaterPits);
    }

    /**
     * 判断格子是否被陆地邻格包围，从而属于岛上内陆而不是外缘或岸线。
     *
     * @param names 条目名栅格
     * @param cellX 单元格 X
     * @param cellY 单元格 Y
     * @return 若八邻中陆地不少于 6 格、且没有水面，返回 {@code true}
     */
    private static boolean inlandAmongLand(String[][] names, int cellX, int cellY) {
        int land = 0;
        int water = 0;
        int seen = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                int nx = cellX + dx;
                int ny = cellY + dy;
                if (ny < 0 || nx < 0 || ny >= names.length || nx >= names[ny].length) {
                    continue;
                }
                String name = names[ny][nx];
                if (name == null) {
                    continue;
                }
                seen++;
                if (isWaterName(name)) {
                    water++;
                } else if (isLandName(name)) {
                    land++;
                }
            }
        }
        return seen >= 6 && water == 0 && land >= 6;
    }

    /**
     * 判断条目是否为水面图块（不含岸线）。
     *
     * @param name 条目名
     * @return 若是水面返回 {@code true}
     */
    private static boolean isWaterName(String name) {
        return name.startsWith("water");
    }

    /**
     * 判断条目是否为陆地底图或过渡图块。
     *
     * @param name 条目名
     * @return 若是陆地返回 {@code true}
     */
    private static boolean isLandName(String name) {
        return name.startsWith("clear")
                || name.startsWith("green")
                || name.startsWith("glat")
                || name.startsWith("sand")
                || name.startsWith("dlat")
                || name.startsWith("ruff")
                || name.startsWith("pave");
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
    void isleLandLowBridgeOverlaysUseOverlayTypesListIndex() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        int palet = 0;
        int lobrdg01 = 0;
        int lobrdg04 = 0;
        int lobrdg10 = 0;
        for (int i = 0; i < session.mapObjects().size(); i++) {
            SpritePlacement sprite = session.mapObjects().get(i);
            if (sprite.z() != RetailOfficialMapSupport.OBJECT_Z) {
                continue;
            }
            String name = sprite.sprite().name();
            if (name.startsWith("palet")) {
                palet++;
            }
            if (name.startsWith("lobrdg01")) {
                lobrdg01++;
            }
            if (name.startsWith("lobrdg04")) {
                lobrdg04++;
            }
            if (name.startsWith("lobrdg10")) {
                lobrdg10++;
            }
        }
        assertEquals(0, palet, "IsleLand 没有货盘覆层，下标 74 不得再按键画成 PALET02，实际画出 " + palet);
        assertTrue(lobrdg01 > 0, "下标 74 是 OverlayTypes 有序表上的 LOBRDG01，应画出对应桥段，实际 " + lobrdg01);
        assertTrue(lobrdg04 > 0, "下标 77 是 LOBRDG04，应画出对应桥段，实际 " + lobrdg04);
        assertTrue(lobrdg10 > 0, "下标 83 是 LOBRDG10，应画出对应桥段，实际 " + lobrdg10);
    }

    @Test
    void isleLandLowBridgeOverlaysUseRoadLandScreenOffset() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        int bridges = 0;
        for (int i = 0; i < session.mapObjects().size(); i++) {
            SpritePlacement sprite = session.mapObjects().get(i);
            if (sprite.z() != RetailOfficialMapSupport.OBJECT_Z) {
                continue;
            }
            String name = sprite.sprite().name();
            if (!name.startsWith("lobrdg")) {
                continue;
            }
            bridges++;
            assertEquals(
                    RetailOfficialMapSupport.ROAD_OVERLAY_SCREEN_OFFSET_Y,
                    sprite.screenOffsetY(),
                    "Land=Road 的低桥应下移半格（15 像素），实际 " + name + " 为 " + sprite.screenOffsetY());
        }
        assertTrue(bridges > 20, "IsleLand 低桥应画出可见桥面以便断言路面偏移，实际 " + bridges);
    }

    @Test
    void isleLandBridgeHeadHutsDrawInFrontOfLowBridgeDecks() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        int huts = 0;
        for (int i = 0; i < session.mapObjects().size(); i++) {
            SpritePlacement sprite = session.mapObjects().get(i);
            String name = sprite.sprite().name();
            if (!name.contains("ctbhut") || sprite.z() == RetailOfficialMapSupport.SHADOW_Z) {
                continue;
            }
            huts++;
            assertEquals(
                    RetailOfficialMapSupport.STRUCTURE_Z,
                    sprite.z(),
                    "桥头 CABHUT（ctbhut）应在覆层之后绘制，实际深度 " + sprite.z());
        }
        assertEquals(12, huts, "IsleLand 的 12 座 CABHUT 沙箱都应作为建筑画出，实际 " + huts);
    }

    @Test
    void isleLandDrawsOreTreesWithUnitPalette() throws IOException {
        RetailOfficialMapSupport.Session session = load("IsleLand");
        int trees = 0;
        for (int i = 0; i < session.mapObjects().size(); i++) {
            SpritePlacement sprite = session.mapObjects().get(i);
            String name = sprite.sprite().name();
            if (!name.contains("tibtre")
                    || sprite.z() != RetailOfficialMapSupport.TERRAIN_OBJECT_Z) {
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
                    "矿树应按 16 lepton（RA2 为 1 像素）上移，实际 " + sprite.screenOffsetY());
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
    void riverRamDrawsPooledGemsForOverlayId27() throws IOException {
        RetailOfficialMapSupport.Session session = load("RiverRam");
        int gems = 0;
        int nawall = 0;
        for (int i = 0; i < session.mapObjects().size(); i++) {
            SpritePlacement sprite = session.mapObjects().get(i);
            if (sprite.z() != RetailOfficialMapSupport.OBJECT_Z) {
                continue;
            }
            String name = sprite.sprite().name();
            if (name.startsWith("gem")) {
                gems++;
            }
            if (name.contains("nawall")) {
                nawall++;
            }
        }
        assertTrue(
                gems > 50,
                "RiverRam 覆层编号 27 是 OverlayTypes 有序表下标上的 GEM01，应按 Cruentus 27–38 用 GEM 池绘制，实际可见 "
                        + gems);
        assertEquals(0, nawall, "编号 27 不得再按 INI 键 NAWALL 画墙，实际画出 " + nawall);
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

    @Test
    void irvineCaDrawsNewUrbanWallsWithUnitPalette() throws IOException {
        RetailOfficialMapSupport.Session session = load("IrvineCa");
        int nnwall = countAnySprites(session, "nnwall");
        int ntwall = countAnySprites(session, "ntwall");
        int nuwall = countAnySprites(session, "nuwall");
        assertTrue(nnwall > 0, "IrvineCa 的 NAWALL 在新城市剧场应使用 nnwall.shp，实际 " + nnwall);
        assertEquals(0, ntwall, "不得再把温带 ntwall.shp 画到新城市墙上，实际 " + ntwall);
        assertEquals(0, nuwall, "新城市墙不得回退到城市 nuwall.shp，实际 " + nuwall);
        assertEquals(
                RetailSceneAssets.UNIT_PALETTE_ID,
                firstPalette(session, "nnwall.shp"),
                "Wall=yes 覆层应使用单位调色盘");
    }

    @Test
    void eb1DrawsUrbanFencesAndDamagedBuildingFrames() throws IOException {
        RetailOfficialMapSupport.Session session = load("EB1");
        int urbanFence = countAnySprites(session, "cufncp", "cufncb", "cukrmw");
        int temperateFence = countAnySprites(session, "ctfncp", "ctfncb", "ctkrmw");
        assertTrue(urbanFence > 0, "EB1 的城市栅栏/铁丝网应使用 cu* 剧院图，实际 " + urbanFence);
        assertEquals(0, temperateFence, "不得再把温带 ctfncp/ctfncb/ctkrmw 画到城市图上，实际 " + temperateFence);
        assertEquals(
                RetailSceneAssets.UNIT_PALETTE_ID,
                firstPalette(session, "cufncp.shp", "cufncb.shp", "cukrmw.shp"),
                "城市栅栏作为 Wall 覆层应使用单位调色盘");
        // CATEXS06 Health=0：废墟走 (frameCount/2-1) 和剧场地表调色盘。
        SpritePlacement rubble = firstBodySprite(session, "cutexs06.shp");
        assertTrue(rubble != null, "EB1 的 CATEXS06 废墟应画出 cutexs06.shp");
        assertTrue(rubble.frame() > 0, "Health=0 的废墟不得再画完好帧 0，实际帧 " + rubble.frame());
        assertEquals(
                "isourb.pal",
                rubble.palette().name(),
                "废墟应改用剧场地表调色盘，实际 " + rubble.palette().name());
        // 至少有一座 Health<=128 的城市建筑主体使用损坏帧 1。
        int damagedBodies = 0;
        List<SpritePlacement> objects = session.mapObjects();
        for (int i = 0; i < objects.size(); i++) {
            SpritePlacement sprite = objects.get(i);
            if (sprite.z() != RetailOfficialMapSupport.STRUCTURE_Z) {
                continue;
            }
            if (sprite.frame() == 1
                    && (sprite.palette().equals(RetailSceneAssets.UNIT_PALETTE_ID)
                            || sprite.palette().name().startsWith("openra2-house:"))) {
                damagedBodies++;
            }
        }
        assertTrue(
                damagedBodies > 0,
                "EB1 中 Health 低于 ConditionYellow 的建筑应画出损坏帧 1，实际 " + damagedBodies);
    }

    @Test
    void transylvLoadsNewUrbanCivilianBuildingsNotTemperateVariants() throws IOException {
        RetailOfficialMapSupport.Session session = load("Transylv");
        int newUrban = countAnySprites(session, "cntran", "cnfncb", "cnfncp", "cnwash");
        int temperate = countAnySprites(session, "cttran", "ctfncb", "ctfncp", "ctwash");
        assertTrue(newUrban > 0, "Transylv 的新城市建筑/栅栏应使用 cn* 图像，实际 " + newUrban);
        assertEquals(0, temperate, "不得再把温带 cttran/ctfncb 画到新城市图上，实际 " + temperate);
    }

    @Test
    void crctBrdDrawsGenericTheaterPyramidsFromIsogenmd() throws IOException {
        RetailOfficialMapSupport.Session session = load("CrctBrd");
        assertTrue(
                session.loadedSprites().contains("cgegyp01.shp"),
                "CAEGYP01 在城市图上应回退到 isogenmd 的 cgegyp01.shp，已加载 " + session.loadedSprites());
        assertTrue(
                session.loadedSprites().contains("cgegyp04.shp"),
                "CAEGYP04 应加载通用剧院图 cgegyp04.shp，已加载 " + session.loadedSprites());
        assertFalse(
                session.loadedSprites().contains("caegyp01.shp"),
                "不得再回退到 isosnomd 里带 Front 占位网格的 caegyp01.shp");
        assertTrue(countAnySprites(session, "cgegyp01") > 0, "公园第一座金字塔主体应画出");
        assertTrue(countAnySprites(session, "cgegyp04") > 0, "公园第二座金字塔主体应画出");
    }

    @Test
    void officialMapStructuresUseNeutralHouseRemapPalette() throws IOException {
        RetailOfficialMapSupport.Session session = load("Transylv");
        int remapped = 0;
        List<SpritePlacement> objects = session.mapObjects();
        for (int i = 0; i < objects.size(); i++) {
            SpritePlacement sprite = objects.get(i);
            if (sprite.z() != RetailOfficialMapSupport.STRUCTURE_Z) {
                continue;
            }
            if (sprite.palette().name().equals("openra2-house:neutral.pal")) {
                remapped++;
            }
        }
        assertTrue(remapped > 0, "Transylv 的中立建筑应使用 LightGrey 阵营盘，实际 " + remapped);
    }

    @Test
    void eb1PlacesDamageFireAnimsOnDamagedBuildings() throws IOException {
        RetailOfficialMapSupport.Session session = load("EB1");
        int fires = 0;
        List<SpritePlacement> objects = session.mapObjects();
        for (int i = 0; i < objects.size(); i++) {
            SpritePlacement sprite = objects.get(i);
            if (sprite.z() != RetailOfficialMapSupport.DAMAGE_FIRE_Z) {
                continue;
            }
            String name = sprite.sprite().name().toLowerCase(Locale.ROOT);
            if (name.contains("fire01") || name.contains("fire02") || name.contains("fire03")) {
                fires++;
                assertEquals(
                        RetailOfficialMapSupport.ANIM_PALETTE_ID,
                        sprite.palette(),
                        "火焰默认应使用 anim.pal，实际 " + sprite.palette().name());
            }
        }
        assertTrue(fires > 0, "EB1 的损坏建筑应按 DamageFireOffset 叠画 FIRE0x，实际 " + fires);
    }

    @Test
    void structureHealthHelpersMatchOfficialYellowRedAndRubbleRules() {

        assertEquals(
                256, RetailOfficialMapSupport.parseStructureHealth(new String[] {"N", "CAHSE01"}));
        assertEquals(
                64,
                RetailOfficialMapSupport.parseStructureHealth(
                        new String[] {"Neutral", "CAIND01", "64", "1", "2"}));
        assertFalse(RetailOfficialMapSupport.isStructureDamaged(256, 128, 64, false, 1));
        assertTrue(RetailOfficialMapSupport.isStructureDamaged(128, 128, 64, false, 1));
        assertTrue(RetailOfficialMapSupport.isStructureDamaged(64, 128, 64, false, 1));
        // 可占领且 TechLevel<1 的建筑在黄线和红线之间保持完好外观。
        assertFalse(RetailOfficialMapSupport.isStructureDamaged(100, 128, 64, true, 0));
        assertTrue(RetailOfficialMapSupport.isStructureDamaged(64, 128, 64, true, 0));
        assertTrue(RetailOfficialMapSupport.isStructureRubble(0));
        assertEquals(0, RetailOfficialMapSupport.structureBodyFrame(8, false));
        assertEquals(1, RetailOfficialMapSupport.structureBodyFrame(8, true));
        assertEquals(3, RetailOfficialMapSupport.structureRubbleFrame(8));
        assertEquals(7, RetailOfficialMapSupport.structureRubbleFrame(16));
    }

    /**
     * 统计任意深度中文件名包含关键字的精灵数。
     *
     * @param session 会话
     * @param needles 小写关键字
     * @return 命中次数
     */
    private static int countAnySprites(
            RetailOfficialMapSupport.Session session, String... needles) {
        int count = 0;
        List<SpritePlacement> objects = session.mapObjects();
        for (int i = 0; i < objects.size(); i++) {
            String name = objects.get(i).sprite().name().toLowerCase(Locale.ROOT);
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
     * 返回第一个匹配文件名的非阴影主体放置，找不到时为 {@code null}。
     *
     * @param session 会话
     * @param names 精确文件名
     * @return 放置
     */
    private static SpritePlacement firstBodySprite(
            RetailOfficialMapSupport.Session session, String... names) {
        List<SpritePlacement> objects = session.mapObjects();
        for (int i = 0; i < objects.size(); i++) {
            SpritePlacement sprite = objects.get(i);
            if (sprite.z() == RetailOfficialMapSupport.SHADOW_Z) {
                continue;
            }
            String name = sprite.sprite().name().toLowerCase(Locale.ROOT);
            for (int n = 0; n < names.length; n++) {
                if (name.equals(names[n].toLowerCase(Locale.ROOT))) {
                    return sprite;
                }
            }
        }
        return null;
    }

    /**
     * 返回第一个匹配精灵的调色盘；找不到时抛错。
     *
     * @param session 会话
     * @param names 精确文件名
     * @return 调色盘
     */
    private static org.openra2.core.api.AssetId firstPalette(
            RetailOfficialMapSupport.Session session, String... names) {
        SpritePlacement sprite = firstBodySprite(session, names);
        org.junit.jupiter.api.Assertions.assertNotNull(
                sprite, "找不到用于校验调色盘的精灵 " + java.util.Arrays.toString(names));
        return sprite.palette();
    }

    @Test
    void irvineCaDrawsMapPlacedCivilianVehiclesFromUnits() throws IOException {
        RetailOfficialMapSupport.Session session = load("IrvineCa");
        int cars =
                countAnySprites(
                        session,
                        "openra2-unit:car:",
                        "openra2-unit:bus:",
                        "openra2-unit:euroc:",
                        "openra2-unit:stang:");
        assertTrue(cars > 0, "IrvineCa 的 [Units] 民用车应画出来，实际 " + cars);
        // 地图里有 10 辆 CAR、18 辆 BUS；每辆至少有主体，可能还有阴影帧。
        int carBodies = countUnitBodies(session, "openra2-unit:car:");
        int busBodies = countUnitBodies(session, "openra2-unit:bus:");
        assertEquals(10, carBodies, "IrvineCa 应画出 10 辆 CAR，实际 " + carBodies);
        assertEquals(18, busBodies, "IrvineCa 应画出 18 辆 BUS，实际 " + busBodies);
    }

    @Test
    void unitLineHelpersReadDirectionAndOnBridge() {
        String[] line = "Neutral,BUS,256,33,145,64,Guard,None,0,-1,0,-1,1,1".split(",", -1);
        assertEquals(64, RetailOfficialMapSupport.parseUnitDirection(line));
        assertFalse(RetailOfficialMapSupport.unitOnBridge(line));
        String[] onBridge = "Neutral,CAR,256,1,2,192,Guard,None,0,-1,1,-1,1,1".split(",", -1);
        assertEquals(192, RetailOfficialMapSupport.parseUnitDirection(onBridge));
        assertTrue(RetailOfficialMapSupport.unitOnBridge(onBridge));
        assertEquals(0, RetailOfficialMapSupport.shpVehicleFrame(Optional.empty(), 64, 32));
        assertEquals(15, RetailOfficialMapSupport.UNIT_SCREEN_OFFSET_Y);
    }

    /**
     * 统计体素载具主体帧（第 0 帧、非阴影深度）的数量。
     *
     * @param session 会话
     * @param prefix 精灵名前缀
     * @return 主体数
     */
    private static int countUnitBodies(RetailOfficialMapSupport.Session session, String prefix) {
        int count = 0;
        List<SpritePlacement> objects = session.mapObjects();
        for (int i = 0; i < objects.size(); i++) {
            SpritePlacement sprite = objects.get(i);
            if (sprite.z() == RetailOfficialMapSupport.SHADOW_Z) {
                continue;
            }
            if (sprite.frame() != 0) {
                continue;
            }
            if (sprite.sprite().name().startsWith(prefix)) {
                count++;
            }
        }
        return count;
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
            if (sprite.z() != RetailOfficialMapSupport.STRUCTURE_Z) {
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
