package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.openra2.assets.shp.ShpFile;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.FogView;
import org.openra2.core.api.MapView;
import org.openra2.core.api.MissionView;
import org.openra2.core.api.PlacementQueueView;
import org.openra2.core.api.PlayerEconomyView;
import org.openra2.core.api.ProductionQueueView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.WorldView;
import org.openra2.core.math.Angle;
import org.openra2.core.math.Fixed16;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.WorldPoint;
import org.openra2.renderer.terrain.IsoGridBounds;
import org.openra2.renderer.terrain.IsoMapTerrainAppearance;

final class IsoScenePickerTest {

    @Test
    void cameraScreenToWorldIsExactInverseAcrossElevationsAndZooms() {
        float[] zooms = {0.5f, 1.0f, 2.0f};
        int[] elevations = {0, 2, 6};
        for (float zoom : zooms) {
            Camera camera = Camera.classicRa2(800, 600);
            camera.setZoom(zoom);
            camera.lookAt(7.25f, 4.75f, 2);
            for (int elevation : elevations) {
                ScreenPoint screen = camera.worldToScreen(8.5f, 5.5f, elevation);
                WorldPoint restored = camera.screenToWorld(screen, elevation);
                assertEquals(8.5f, restored.x(), 0.001f);
                assertEquals(5.5f, restored.y(), 0.001f);
            }
        }
        IsoGridBounds bounds = new IsoGridBounds(0, 0, 16, 16);
        float wx = bounds.worldXFromRect(7.0f, 9.0f);
        float wy = bounds.worldYFromRect(7.0f, 9.0f);
        assertEquals(7.0f, bounds.rectXFromWorld(wx, wy), 0.0001f);
        assertEquals(9.0f, bounds.rectYFromWorld(wx, wy), 0.0001f);
    }

    @Test
    void cursorCellKeepsFractionalPositionAtDiamondCenterAndSharedCorner() {
        Camera camera = Camera.classicRa2(800, 600);
        camera.lookAt(5.0f, 5.0f, 0);
        MapView map = new FlatMapView(12, 12, MapView.NO_ENTITY);
        ScreenPoint center = camera.worldToScreen(5.5f, 5.5f, 0);
        IsoScenePicker.CursorCell atCenter =
                IsoScenePicker.cursorCell(camera, map, null, center.x(), center.y()).orElseThrow();
        assertEquals(5.0f, atCenter.cellX(), 0.001f);
        assertEquals(5.0f, atCenter.cellY(), 0.001f);
        ScreenPoint corner = camera.worldToScreen(5.0f, 5.0f, 0);
        IsoScenePicker.CursorCell atCorner =
                IsoScenePicker.cursorCell(camera, map, null, corner.x(), corner.y()).orElseThrow();
        assertEquals(4.5f, atCorner.cellX(), 0.001f);
        assertEquals(4.5f, atCorner.cellY(), 0.001f);
    }

    @Test
    void pickCellPicksElevatedPlateauOverOccludedLowerCellBehindCliff() {
        Camera camera = Camera.classicRa2(800, 600);
        camera.lookAt(5.0f, 5.0f, 4);

        MapView map = new FlatMapView(12, 12, MapView.NO_ENTITY);
        AssetId tileId = SyntheticIsoScenes.TILESET_ID;
        AssetId palId = SyntheticIsoScenes.PALETTE_ID;

        // Direct coordinate elevated terrain: plateau at (5,5) has elevation 4, occluded behind at
        // (3,3) has 0
        CellTerrainAppearance directElevated =
                new CellTerrainAppearance() {
                    @Override
                    public Optional<CellPlacement> placement(int cellX, int cellY) {
                        int elev = (cellX >= 5 && cellX <= 7 && cellY >= 5 && cellY <= 7) ? 4 : 0;
                        return Optional.of(
                                new CellPlacement(cellX, cellY, tileId, 0, 0, 0, palId, elev));
                    }

                    @Override
                    public int maxElevation() {
                        return 4;
                    }
                };
        // Diamond center of (5,5) at elevation 4 projects to screen coords that would correspond to
        // (3,3) at elevation 0
        ScreenPoint top = camera.worldToScreen(5.0f, 5.0f, 4);
        float centerScreenX = top.x();
        float centerScreenY = top.y() + camera.tileHeight() * 0.5f * camera.zoom();
        Optional<IsoScenePicker.PickedCell> hit =
                IsoScenePicker.pickCell(camera, map, directElevated, centerScreenX, centerScreenY);
        assertTrue(hit.isPresent());
        assertEquals(5, hit.get().cellX());
        assertEquals(5, hit.get().cellY());
        assertEquals(4, hit.get().elevation());

        // Retail IsoMapTerrainAppearance rotated grid round-trip picking at plateau (6,7)
        IsoGridBounds bounds = new IsoGridBounds(0, 0, 12, 12);
        CellPlacement[][] placements = new CellPlacement[12][12];
        for (int y = 0; y < 12; y++) {
            for (int x = 0; x < 12; x++) {
                int elev = (x >= 5 && y >= 5) ? 4 : 0;
                placements[y][x] =
                        new CellPlacement(
                                bounds.worldXFromRect(x, y),
                                bounds.worldYFromRect(x, y),
                                tileId,
                                0,
                                0,
                                0,
                                palId,
                                elev);
            }
        }
        IsoMapTerrainAppearance rotated =
                new IsoMapTerrainAppearance(placements, List.of(), bounds);
        camera.lookAt(rotated.displayX(6, 7), rotated.displayY(6, 7), 4);
        ScreenPoint rotTop =
                camera.worldToScreen(rotated.displayX(6, 7), rotated.displayY(6, 7), 4);
        Optional<IsoScenePicker.PickedCell> rotHit =
                IsoScenePicker.pickCell(
                        camera,
                        map,
                        rotated,
                        rotTop.x(),
                        rotTop.y() + camera.tileHeight() * 0.5f * camera.zoom());
        assertTrue(rotHit.isPresent());
        assertEquals(6, rotHit.get().cellX());
        assertEquals(7, rotHit.get().cellY());
        assertEquals(4, rotHit.get().elevation());
    }

    @Test
    void pickEntityHandlesInterpolatedUnitsBuildingsAndFrontMostDepthOrder() {
        Camera camera = Camera.classicRa2(800, 600);
        camera.lookAt(5.0f, 5.0f, 0);

        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(SyntheticIsoScenes.palette())
                        .addTileset(SyntheticIsoScenes.tileset())
                        .addSprite(SyntheticIsoScenes.marker())
                        .addSprite(
                                ShpFile.ofFrames(
                                        AssetId.of(AssetKind.SHP, "tall-building.shp"),
                                        64,
                                        64,
                                        List.of(filledPixels(64, 64, (byte) 1))))
                        .build();
        AssetId buildingSprite = AssetId.of(AssetKind.SHP, "tall-building.shp");
        IsoSceneBinding binding =
                IsoSceneBinding.builder()
                        .tileset(SyntheticIsoScenes.TILESET_ID)
                        .terrainPalette(SyntheticIsoScenes.PALETTE_ID)
                        .defaultSprite(
                                SyntheticIsoScenes.SPRITE_ID, 0, SyntheticIsoScenes.PALETTE_ID)
                        .mapType(2, buildingSprite, 0, SyntheticIsoScenes.PALETTE_ID)
                        .singleSpriteBuildings(true)
                        .build();

        // Back unit at (4,4), Front unit slightly overlapping at (4,4.4), Building at (7,7) 2x2
        EntityView backPrev = entity(1, 0, 1, 4, 4, 1, 1);
        EntityView backCurr = entity(1, 0, 1, 4, 4, 1, 1);
        EntityView frontPrev = entity(2, 1, 1, 4, 4.0f, 1, 1);
        EntityView frontCurr = entity(2, 1, 1, 4, 4.8f, 1, 1);
        EntityView building = entity(3, 0, 2, 7.0f, 7.0f, 2, 2);

        WorldView prev = world(16, 16, List.of(backPrev, frontPrev, building));
        WorldView curr = world(16, 16, List.of(backCurr, frontCurr, building));

        // Interpolated front unit sits at (4, 4.4) when alpha = 0.5, strictly in front of back unit
        // at (4, 4)
        ScreenPoint frontCenter = camera.worldToScreen(4.5f, 4.9f, 0);
        OptionalInt hit =
                IsoScenePicker.pickEntity(
                        prev,
                        curr,
                        0.5f,
                        camera,
                        binding,
                        assets,
                        null,
                        frontCenter.x(),
                        frontCenter.y());
        assertEquals(OptionalInt.of(2), hit);

        // Building 2x2 centered around (7.5, 7.5)
        ScreenPoint bldgCenter = camera.worldToScreen(7.5f, 7.5f, 0);
        OptionalInt bldgHit =
                IsoScenePicker.pickEntity(
                        prev,
                        curr,
                        0.5f,
                        camera,
                        binding,
                        assets,
                        null,
                        bldgCenter.x(),
                        bldgCenter.y());
        assertEquals(OptionalInt.of(3), bldgHit);

        // Regression: unit at (4, 4) immediately adjacent to a 2x2 building at (5, 4) with
        // smaller/diamond sprite must be picked at (4, 4) rather than stolen by building AABB
        MemorySceneAssets diamondAssets =
                MemorySceneAssets.builder()
                        .addPalette(SyntheticIsoScenes.palette())
                        .addTileset(SyntheticIsoScenes.tileset())
                        .addSprite(SyntheticIsoScenes.marker())
                        .addSprite(
                                ShpFile.ofFrames(
                                        buildingSprite,
                                        32,
                                        24,
                                        List.of(filledPixels(32, 24, (byte) 1))))
                        .build();
        EntityView adjUnit = entity(10, 0, 1, 4, 4, 1, 1);
        EntityView adjBldg = entity(11, 0, 2, 5, 4, 2, 2);
        WorldView adjWorld = world(16, 16, List.of(adjUnit, adjBldg));
        ScreenPoint adjUnitScr = camera.worldToScreen(4.5f, 4.5f, 0);
        OptionalInt adjHit =
                IsoScenePicker.pickEntity(
                        null,
                        adjWorld,
                        1.0f,
                        camera,
                        binding,
                        diamondAssets,
                        null,
                        adjUnitScr.x(),
                        adjUnitScr.y());
        assertEquals(OptionalInt.of(10), adjHit);
    }

    private static byte[] filledPixels(int width, int height, byte color) {
        byte[] bytes = new byte[width * height];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = color;
        }
        return bytes;
    }

    private static EntityView entity(
            int id, int ownerId, int typeId, float x, float y, int fpW, int fpH) {
        Fixed16 fx = Fixed16.fromRatio(Math.round(x * 1000.0f), 1000);
        Fixed16 fy = Fixed16.fromRatio(Math.round(y * 1000.0f), 1000);
        int cellX = Math.round(x);
        int cellY = Math.round(y);
        return new EntityView() {
            @Override
            public int id() {
                return id;
            }

            @Override
            public int ownerId() {
                return ownerId;
            }

            @Override
            public int typeId() {
                return typeId;
            }

            @Override
            public Fixed16 x() {
                return fx;
            }

            @Override
            public Fixed16 y() {
                return fy;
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
                return cellX;
            }

            @Override
            public int occupiedCellY() {
                return cellY;
            }

            @Override
            public int footprintWidth() {
                return fpW;
            }

            @Override
            public int footprintHeight() {
                return fpH;
            }
        };
    }

    private static WorldView world(int width, int height, List<EntityView> entities) {
        Map<Integer, EntityView> mapById = new LinkedHashMap<>();
        int[] ids = new int[entities.size()];
        for (int i = 0; i < entities.size(); i++) {
            EntityView e = entities.get(i);
            ids[i] = e.id();
            mapById.put(e.id(), e);
        }
        FlatMapView mapView = new FlatMapView(width, height, MapView.NO_ENTITY);
        return new WorldView() {
            @Override
            public int playerCount() {
                return 2;
            }

            @Override
            public long tick() {
                return 1L;
            }

            @Override
            public long checksum() {
                return 1L;
            }

            @Override
            public MapView map() {
                return mapView;
            }

            @Override
            public FogView fog() {
                return null;
            }

            @Override
            public int[] entityIds() {
                return ids.clone();
            }

            @Override
            public EntityView entity(int entityId) {
                return mapById.get(entityId);
            }

            @Override
            public int[] projectileIds() {
                return new int[0];
            }

            @Override
            public ProjectileView projectile(int projectileId) {
                return null;
            }

            @Override
            public PlayerEconomyView economy(int playerId) {
                return null;
            }

            @Override
            public ProductionQueueView production(int playerId) {
                return null;
            }

            @Override
            public PlacementQueueView placement(int playerId) {
                return null;
            }

            @Override
            public MissionView mission() {
                return null;
            }
        };
    }

    private static final class FlatMapView implements MapView {
        private final int width;
        private final int height;
        private final int occupant;

        private FlatMapView(int width, int height, int occupant) {
            this.width = width;
            this.height = height;
            this.occupant = occupant;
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
            return cellX >= 0 && cellY >= 0 && cellX < width && cellY < height;
        }

        @Override
        public int terrainId(int cellX, int cellY) {
            return 0;
        }

        @Override
        public boolean isOccupied(int cellX, int cellY) {
            return occupant != NO_ENTITY;
        }

        @Override
        public int occupantId(int cellX, int cellY) {
            return occupant;
        }
    }
}
