package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.openra2.assets.shp.ShpSprite;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.FogView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.MissionStatus;
import org.openra2.core.api.MissionView;
import org.openra2.core.api.ObjectiveView;
import org.openra2.core.api.PlacementQueueView;
import org.openra2.core.api.PlayerEconomyView;
import org.openra2.core.api.ProductionJobView;
import org.openra2.core.api.ProductionQueueView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.WorldView;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.api.TerrainDraw;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;
import org.openra2.renderer.terrain.IsoGridBounds;
import org.openra2.renderer.terrain.IsoMapTerrainAppearance;

final class IsoSceneFrustumCullingTest {

    @Test
    void diamondGridCulledRenderMatchesFullSceneChecksumAcrossPansAndZooms() {
        int mapSize = 24;
        TestWorld world = new TestWorld(mapSize, mapSize);
        MemorySceneAssets assets = SyntheticIsoScenes.assets();
        IsoSceneBinding binding =
                IsoSceneBinding.builder()
                        .tileset(SyntheticIsoScenes.TILESET_ID)
                        .terrainPalette(SyntheticIsoScenes.PALETTE_ID)
                        .maxTileColumn(1)
                        .defaultSprite(
                                SyntheticIsoScenes.SPRITE_ID, 0, SyntheticIsoScenes.PALETTE_ID)
                        .singleSpriteBuildings(true)
                        .build();
        IsoScene fullScene = WorldViewIsoScene.from(world, binding);

        float[] zooms = {0.5f, 1.0f, 2.0f};
        float[][] centers = {{5.0f, 5.0f}, {12.0f, 12.0f}, {19.5f, 17.5f}};
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            for (float zoom : zooms) {
                for (float[] center : centers) {
                    Camera camera = Camera.classicRa2(320, 240);
                    camera.setZoom(zoom);
                    camera.lookAt(center[0], center[1]);

                    IsoScene visibleScene = WorldViewIsoScene.fromVisible(world, camera, binding);
                    DrawPlan culledPlan = IsoSceneBuilder.build(camera, visibleScene, assets);
                    DrawPlan unculledPlan = buildUnculled(camera, fullScene, assets);

                    ArgbImage culledImage =
                            renderer.render(
                                    new IsoRenderRequest(
                                            culledPlan,
                                            assets,
                                            320,
                                            240,
                                            SyntheticIsoScenes.DEFAULT_BACKGROUND,
                                            zoom));
                    ArgbImage unculledImage =
                            renderer.render(
                                    new IsoRenderRequest(
                                            unculledPlan,
                                            assets,
                                            320,
                                            240,
                                            SyntheticIsoScenes.DEFAULT_BACKGROUND,
                                            zoom));

                    assertEquals(
                            unculledImage.checksum(),
                            culledImage.checksum(),
                            "zoom=" + zoom + ", center=(" + center[0] + "," + center[1] + ")");
                    assertTrue(culledPlan.terrainCount() < unculledPlan.terrainCount());
                    assertTrue(culledPlan.spriteCount() < unculledPlan.spriteCount());
                }
            }
        }
    }

    @Test
    void largeMapFromVisibleQueriesSubLinearFractionOfCells() {
        int edge = 128;
        TestWorld world = new TestWorld(edge, edge);
        IsoSceneBinding binding =
                IsoSceneBinding.uniform(
                        SyntheticIsoScenes.TILESET_ID,
                        SyntheticIsoScenes.PALETTE_ID,
                        SyntheticIsoScenes.SPRITE_ID);
        Camera camera = Camera.classicRa2(320, 240);
        camera.setZoom(1.0f);
        camera.lookAt(64.0f, 64.0f);

        IsoScene visible = WorldViewIsoScene.fromVisible(world, camera, binding);
        DrawPlan culled = IsoSceneBuilder.build(camera, visible, SyntheticIsoScenes.assets());
        int lookups = world.map.terrainLookups.get();
        assertTrue(lookups > 0 && lookups < 800, "lookups=" + lookups);
        assertTrue(culled.terrainCount() > 0 && culled.terrainCount() < lookups);
    }

    @Test
    void retailRectGridAppearanceCullsAndMatchesFullChecksum() {
        int size = 64;
        IsoGridBounds bounds = new IsoGridBounds(0, 0, size, size);
        CellPlacement[][] placements = new CellPlacement[size][size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int elevation = (x >= 28 && x <= 36 && y >= 28 && y <= 36) ? 4 : 0;
                int column = (x + y) & 1;
                placements[y][x] =
                        new CellPlacement(
                                bounds.worldXFromRect(x, y),
                                bounds.worldYFromRect(x, y),
                                SyntheticIsoScenes.TILESET_ID,
                                column,
                                0,
                                0,
                                SyntheticIsoScenes.PALETTE_ID,
                                elevation);
            }
        }
        List<CellPlacement> extras =
                List.of(
                        new CellPlacement(
                                bounds.worldXFromRect(1.5f, 1.5f),
                                bounds.worldYFromRect(1.5f, 1.5f),
                                SyntheticIsoScenes.TILESET_ID,
                                1,
                                0,
                                1,
                                SyntheticIsoScenes.PALETTE_ID,
                                0),
                        new CellPlacement(
                                bounds.worldXFromRect(32.5f, 32.5f),
                                bounds.worldYFromRect(32.5f, 32.5f),
                                SyntheticIsoScenes.TILESET_ID,
                                1,
                                0,
                                1,
                                SyntheticIsoScenes.PALETTE_ID,
                                4),
                        new CellPlacement(
                                bounds.worldXFromRect(62.5f, 62.5f),
                                bounds.worldYFromRect(62.5f, 62.5f),
                                SyntheticIsoScenes.TILESET_ID,
                                0,
                                0,
                                1,
                                SyntheticIsoScenes.PALETTE_ID,
                                0));
        CellTerrainAppearance appearance = new IsoMapTerrainAppearance(placements, extras, bounds);
        TestWorld world = new TestWorld(size, size);
        IsoSceneBinding binding =
                IsoSceneBinding.uniform(
                        SyntheticIsoScenes.TILESET_ID,
                        SyntheticIsoScenes.PALETTE_ID,
                        SyntheticIsoScenes.SPRITE_ID);
        MemorySceneAssets assets = SyntheticIsoScenes.assets();

        Camera camera = Camera.classicRa2(320, 240);
        camera.setZoom(1.0f);
        camera.lookAt(bounds.worldXFromRect(32.0f, 32.0f), bounds.worldYFromRect(32.0f, 32.0f), 4);

        IsoScene fullScene = WorldViewIsoScene.from(world, binding, appearance);
        IsoScene visibleScene = WorldViewIsoScene.fromVisible(world, camera, binding, appearance);
        DrawPlan unculledPlan = buildUnculled(camera, fullScene, assets);
        DrawPlan culledPlan = IsoSceneBuilder.build(camera, visibleScene, assets);

        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage unculled =
                    renderer.render(
                            new IsoRenderRequest(
                                    unculledPlan,
                                    assets,
                                    320,
                                    240,
                                    SyntheticIsoScenes.DEFAULT_BACKGROUND,
                                    1.0f));
            ArgbImage culled =
                    renderer.render(
                            new IsoRenderRequest(
                                    culledPlan,
                                    assets,
                                    320,
                                    240,
                                    SyntheticIsoScenes.DEFAULT_BACKGROUND,
                                    1.0f));
            assertEquals(unculled.checksum(), culled.checksum());
        }
        assertTrue(visibleScene.cells().size() < fullScene.cells().size());
        assertTrue(culledPlan.terrainCount() < unculledPlan.terrainCount());
    }

    @Test
    void highElevationCellBelowFlatBottomIsRetainedAndRenderedIdentically() {
        int size = 20;
        IsoGridBounds bounds = new IsoGridBounds(0, 0, size, size);
        CellPlacement[][] placements = new CellPlacement[size][size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int elevation = (x == 14 && y == 14) ? 10 : 0;
                placements[y][x] =
                        new CellPlacement(
                                bounds.worldXFromRect(x, y),
                                bounds.worldYFromRect(x, y),
                                SyntheticIsoScenes.TILESET_ID,
                                elevation > 0 ? 1 : 0,
                                0,
                                0,
                                SyntheticIsoScenes.PALETTE_ID,
                                elevation);
            }
        }
        CellTerrainAppearance appearance =
                new IsoMapTerrainAppearance(placements, List.of(), bounds);
        TestWorld world = new TestWorld(size, size);
        IsoSceneBinding binding =
                IsoSceneBinding.uniform(
                        SyntheticIsoScenes.TILESET_ID,
                        SyntheticIsoScenes.PALETTE_ID,
                        SyntheticIsoScenes.SPRITE_ID);
        MemorySceneAssets assets = SyntheticIsoScenes.assets();

        Camera camera = Camera.classicRa2(240, 120);
        camera.setZoom(1.0f);
        camera.lookAt(bounds.worldXFromRect(10.0f, 10.0f), bounds.worldYFromRect(10.0f, 10.0f), 0);
        ScreenPoint flat14 =
                camera.worldToScreen(
                        bounds.worldXFromRect(14, 14), bounds.worldYFromRect(14, 14), 0);
        ScreenPoint lifted14 =
                camera.worldToScreen(
                        bounds.worldXFromRect(14, 14), bounds.worldYFromRect(14, 14), 10);
        assertTrue(flat14.y() > 120.0f);
        assertTrue(lifted14.y() >= 0.0f && lifted14.y() < 120.0f);

        IsoScene visibleScene = WorldViewIsoScene.fromVisible(world, camera, binding, appearance);
        IsoScene fullScene = WorldViewIsoScene.from(world, binding, appearance);
        DrawPlan culledPlan = IsoSceneBuilder.build(camera, visibleScene, assets);
        DrawPlan unculledPlan = buildUnculled(camera, fullScene, assets);

        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage culled =
                    renderer.render(
                            new IsoRenderRequest(
                                    culledPlan,
                                    assets,
                                    240,
                                    120,
                                    SyntheticIsoScenes.DEFAULT_BACKGROUND,
                                    1.0f));
            ArgbImage unculled =
                    renderer.render(
                            new IsoRenderRequest(
                                    unculledPlan,
                                    assets,
                                    240,
                                    120,
                                    SyntheticIsoScenes.DEFAULT_BACKGROUND,
                                    1.0f));
            assertEquals(unculled.checksum(), culled.checksum());
        }
    }

    @Test
    void farOffMapCameraProducesEmptyDrawPlanAndBackgroundImage() {
        TestWorld world = new TestWorld(16, 16);
        IsoSceneBinding binding =
                IsoSceneBinding.uniform(
                        SyntheticIsoScenes.TILESET_ID,
                        SyntheticIsoScenes.PALETTE_ID,
                        SyntheticIsoScenes.SPRITE_ID);
        Camera camera = Camera.classicRa2(320, 240);
        camera.lookAt(-500.0f, -500.0f);

        IsoScene visible = WorldViewIsoScene.fromVisible(world, camera, binding);
        DrawPlan plan = IsoSceneBuilder.build(camera, visible, SyntheticIsoScenes.assets());
        assertEquals(0, plan.terrainCount());
        assertEquals(0, plan.spriteCount());

        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage image =
                    renderer.render(
                            new IsoRenderRequest(
                                    plan, SyntheticIsoScenes.assets(), 320, 240, 0xFF123456, 1.0f));
            assertEquals(0xFF123456, image.pixel(0, 0));
            assertEquals(0xFF123456, image.pixel(160, 120));
        }
    }

    private static DrawPlan buildUnculled(Camera camera, IsoScene scene, SceneAssets assets) {
        DrawPlan.Builder plan = DrawPlan.builder();
        float zoom = camera.zoom();
        for (CellPlacement cell : scene.cells()) {
            TmpFile tileset = assets.tileset(cell.tileset());
            TmpTile tile = tileset.tileAt(cell.tileColumn(), cell.tileRow()).orElseThrow();
            ScreenPoint top = camera.worldToScreen(cell.cellX(), cell.cellY(), cell.elevation());
            float screenX = top.x() - (tile.width() * zoom) / 2.0f;
            float screenY = top.y();
            float sortY = screenY + camera.elevationOffset(cell.elevation());
            plan.addTerrain(
                    new TerrainDraw(
                            cell.tileset(),
                            cell.tileColumn(),
                            cell.tileRow(),
                            screenX,
                            screenY,
                            cell.z(),
                            cell.palette(),
                            sortY,
                            cell.extraOnly()));
        }
        for (SpritePlacement placement : scene.sprites()) {
            ShpSprite sprite = assets.sprite(placement.sprite());
            float width = sprite.width(placement.frame()) * zoom;
            float height = sprite.height(placement.frame()) * zoom;
            ScreenPoint top =
                    camera.worldToScreen(
                            placement.worldX(), placement.worldY(), placement.elevation());
            float anchorX = top.x() - width / 2.0f + placement.screenOffsetX() * zoom;
            float anchorY = top.y() - height / 2.0f + placement.screenOffsetY() * zoom;
            float sortY =
                    top.y()
                            + camera.elevationOffset(placement.elevation())
                            - placement.zAdjust() * zoom;
            plan.addSprite(
                    new SpriteDraw(
                            placement.sprite(),
                            placement.frame(),
                            anchorX,
                            anchorY,
                            placement.z(),
                            placement.palette(),
                            SpriteDraw.NO_FACTION_COLOR,
                            sortY,
                            placement.blendMode(),
                            placement.opacity()));
        }
        return plan.build();
    }

    private static final class CountingMap implements MapView {

        private final int width;
        private final int height;
        private final AtomicInteger terrainLookups = new AtomicInteger();

        private CountingMap(int width, int height) {
            this.width = width;
            this.height = height;
        }

        @Override
        public int width() {
            return width;
        }

        @Override
        public int height() {
            return height;
        }

        @Override
        public boolean inBounds(int cellX, int cellY) {
            return cellX >= 0 && cellX < width && cellY >= 0 && cellY < height;
        }

        @Override
        public int terrainId(int cellX, int cellY) {
            terrainLookups.incrementAndGet();
            return (cellX + cellY) & 1;
        }

        @Override
        public boolean isOccupied(int cellX, int cellY) {
            return false;
        }

        @Override
        public int occupantId(int cellX, int cellY) {
            return NO_ENTITY;
        }
    }

    private static final class TestWorld implements WorldView {

        private final CountingMap map;
        private final int[] entityIds = {1, 2, 3};
        private final int[] projectileIds = {10, 11};

        private TestWorld(int width, int height) {
            this.map = new CountingMap(width, height);
        }

        @Override
        public long tick() {
            return 1L;
        }

        @Override
        public int playerCount() {
            return 1;
        }

        @Override
        public long checksum() {
            return 1L;
        }

        @Override
        public MapView map() {
            return map;
        }

        @Override
        public FogView fog() {
            return new FogView() {
                @Override
                public boolean isExplored(int playerId, int cellX, int cellY) {
                    return true;
                }

                @Override
                public boolean isVisible(int playerId, int cellX, int cellY) {
                    return true;
                }
            };
        }

        @Override
        public int[] entityIds() {
            return entityIds.clone();
        }

        @Override
        public EntityView entity(int entityId) {
            return switch (entityId) {
                case 1 -> new StubEntity(1, Fixed16.fromInt(3), Fixed16.fromInt(3), 2, 2);
                case 2 -> new StubEntity(2, Fixed16.fromInt(12), Fixed16.fromInt(12), 1, 1);
                case 3 -> new StubEntity(3, Fixed16.fromInt(20), Fixed16.fromInt(18), 1, 1);
                default -> throw new IllegalArgumentException("unknown entity: " + entityId);
            };
        }

        @Override
        public int[] projectileIds() {
            return projectileIds.clone();
        }

        @Override
        public ProjectileView projectile(int projectileId) {
            return switch (projectileId) {
                case 10 -> new StubProjectile(10, Fixed16.fromInt(4), Fixed16.fromInt(5));
                case 11 -> new StubProjectile(11, Fixed16.fromInt(19), Fixed16.fromInt(17));
                default ->
                        throw new IllegalArgumentException("unknown projectile: " + projectileId);
            };
        }

        @Override
        public MissionView mission() {
            return new MissionView() {
                @Override
                public boolean present() {
                    return false;
                }

                @Override
                public String id() {
                    return "";
                }

                @Override
                public String title() {
                    return "";
                }

                @Override
                public MissionStatus status() {
                    return MissionStatus.NONE;
                }

                @Override
                public int objectiveCount() {
                    return 0;
                }

                @Override
                public ObjectiveView objective(int index) {
                    throw new IllegalArgumentException();
                }
            };
        }

        @Override
        public PlacementQueueView placement(int playerId) {
            return new PlacementQueueView() {
                @Override
                public int playerId() {
                    return 0;
                }

                @Override
                public int size() {
                    return 0;
                }

                @Override
                public int typeId(int index) {
                    throw new IllegalArgumentException();
                }
            };
        }

        @Override
        public ProductionQueueView production(int playerId) {
            return new ProductionQueueView() {
                @Override
                public int playerId() {
                    return 0;
                }

                @Override
                public int size() {
                    return 0;
                }

                @Override
                public ProductionJobView job(int index) {
                    throw new IllegalArgumentException();
                }
            };
        }

        @Override
        public PlayerEconomyView economy(int playerId) {
            return new PlayerEconomyView() {
                @Override
                public int playerId() {
                    return 0;
                }

                @Override
                public int resources() {
                    return 0;
                }

                @Override
                public int powerSupplied() {
                    return 0;
                }

                @Override
                public int powerConsumed() {
                    return 0;
                }
            };
        }
    }

    private record StubEntity(int id, Fixed16 x, Fixed16 y, int footprintWidth, int footprintHeight)
            implements EntityView {

        @Override
        public int ownerId() {
            return 0;
        }

        @Override
        public int typeId() {
            return 1;
        }

        @Override
        public Angle heading() {
            return Angle.ZERO;
        }

        @Override
        public int health() {
            return 100;
        }

        @Override
        public int maxHealth() {
            return 100;
        }

        @Override
        public boolean isAlive() {
            return true;
        }

        @Override
        public int occupiedCellX() {
            return x.toInt();
        }

        @Override
        public int occupiedCellY() {
            return y.toInt();
        }
    }

    private record StubProjectile(int id, Fixed16 x, Fixed16 y) implements ProjectileView {

        @Override
        public int ownerId() {
            return 0;
        }

        @Override
        public int weaponTypeId() {
            return 0;
        }

        @Override
        public int targetId() {
            return ProjectileView.NO_TARGET;
        }
    }
}
