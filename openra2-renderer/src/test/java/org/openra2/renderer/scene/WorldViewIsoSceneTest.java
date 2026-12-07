package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;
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
import org.openra2.renderer.api.FixedConversions;

final class WorldViewIsoSceneTest {

    @Test
    void copiesTerrainAndPlacesAliveEntitiesAtFixedPointPositions() {
        IsoScene scene =
                WorldViewIsoScene.from(
                        new StubWorld(),
                        SyntheticIsoScenes.TILESET_ID,
                        SyntheticIsoScenes.PALETTE_ID,
                        SyntheticIsoScenes.SPRITE_ID);
        assertEquals(4, scene.cells().size());
        assertEquals(0, scene.cells().get(0).cellX());
        assertEquals(0, scene.cells().get(0).cellY());
        assertEquals(0, scene.cells().get(0).tileColumn());
        assertEquals(1, scene.cells().get(1).tileColumn());
        assertEquals(1, scene.sprites().size());
        SpritePlacement unit = scene.sprites().get(0);
        // 单格实体绘制在所占 TMP 菱形中心：矩形格坐标再加半格中心偏移。
        assertEquals(
                FixedConversions.toFloat(Fixed16.fromRatio(3, 2))
                        + WorldViewIsoScene.UNIT_DISPLAY_CENTRE_OFFSET,
                unit.worldX());
        assertEquals(1.0f + WorldViewIsoScene.UNIT_DISPLAY_CENTRE_OFFSET, unit.worldY());
        assertEquals(SyntheticIsoScenes.SPRITE_ID, unit.sprite());
    }

    @Test
    void placesASpriteOnEveryCellOfAMultiCellFootprint() {
        IsoScene scene =
                WorldViewIsoScene.from(
                        new StubWorld(true),
                        SyntheticIsoScenes.TILESET_ID,
                        SyntheticIsoScenes.PALETTE_ID,
                        SyntheticIsoScenes.SPRITE_ID);
        assertEquals(4, scene.sprites().size());
        assertEquals(0.0f, scene.sprites().get(0).worldX());
        assertEquals(0.0f, scene.sprites().get(0).worldY());
        assertEquals(1.0f, scene.sprites().get(1).worldX());
        assertEquals(0.0f, scene.sprites().get(1).worldY());
        assertEquals(0.0f, scene.sprites().get(2).worldX());
        assertEquals(1.0f, scene.sprites().get(2).worldY());
        assertEquals(1.0f, scene.sprites().get(3).worldX());
        assertEquals(1.0f, scene.sprites().get(3).worldY());
    }

    @Test
    void placesASingleSpriteAtTheCenterOfAMultiCellFootprintWhenBound() {
        IsoSceneBinding binding =
                IsoSceneBinding.builder()
                        .tileset(SyntheticIsoScenes.TILESET_ID)
                        .terrainPalette(SyntheticIsoScenes.PALETTE_ID)
                        .maxTileColumn(1)
                        .defaultSprite(
                                SyntheticIsoScenes.SPRITE_ID, 0, SyntheticIsoScenes.PALETTE_ID)
                        .singleSpriteBuildings(true)
                        .build();
        IsoScene scene = WorldViewIsoScene.from(new StubWorld(true), binding);
        assertEquals(1, scene.sprites().size());
        assertEquals(0.5f, scene.sprites().get(0).worldX());
        assertEquals(0.5f, scene.sprites().get(0).worldY());
        assertEquals(SyntheticIsoScenes.SPRITE_ID, scene.sprites().get(0).sprite());
    }

    @Test
    void liftsUnitsAndBuildingsWithTheElevationOfTheCellTheyOccupy() {
        CellTerrainAppearance terrain =
                (cellX, cellY) ->
                        Optional.of(
                                new CellPlacement(
                                        cellX,
                                        cellY,
                                        SyntheticIsoScenes.TILESET_ID,
                                        0,
                                        0,
                                        0,
                                        SyntheticIsoScenes.PALETTE_ID,
                                        6));
        IsoScene scene =
                WorldViewIsoScene.from(
                        new StubWorld(),
                        IsoSceneBinding.uniform(
                                SyntheticIsoScenes.TILESET_ID,
                                SyntheticIsoScenes.PALETTE_ID,
                                SyntheticIsoScenes.SPRITE_ID),
                        terrain);
        assertEquals(1, scene.sprites().size());
        assertEquals(6, scene.sprites().get(0).elevation());
        assertEquals(6, scene.cells().get(0).elevation());
    }

    private static final class StubWorld implements WorldView {

        private final boolean multiCellBuilding;

        private StubWorld() {
            this(false);
        }

        private StubWorld(boolean multiCellBuilding) {
            this.multiCellBuilding = multiCellBuilding;
        }

        @Override
        public long tick() {
            return 4L;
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
            return new StubMap();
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
            if (multiCellBuilding) {
                return new int[] {1};
            }
            return new int[] {1, 2};
        }

        @Override
        public EntityView entity(int entityId) {
            if (multiCellBuilding && entityId == 1) {
                return new StubEntity(1, Fixed16.ZERO, Fixed16.ZERO, true, 0, 0, 2, 2);
            }
            if (entityId == 1) {
                return new StubEntity(1, Fixed16.fromRatio(3, 2), Fixed16.ONE, true);
            }
            if (entityId == 2) {
                return new StubEntity(2, Fixed16.fromInt(1), Fixed16.ZERO, false);
            }
            throw new IllegalArgumentException("未知实体: " + entityId);
        }

        @Override
        public int[] projectileIds() {
            return new int[0];
        }

        @Override
        public ProjectileView projectile(int projectileId) {
            throw new IllegalArgumentException("未知弹道: " + projectileId);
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
                    throw new IllegalArgumentException("目标下标越界: " + index);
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
                    throw new IllegalArgumentException("待放置项下标越界: " + index);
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
                    throw new IllegalArgumentException("生产任务下标越界: " + index);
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

    private static final class StubMap implements MapView {

        @Override
        public int width() {
            return 2;
        }

        @Override
        public int height() {
            return 2;
        }

        @Override
        public boolean inBounds(int cellX, int cellY) {
            return cellX >= 0 && cellX < 2 && cellY >= 0 && cellY < 2;
        }

        @Override
        public int terrainId(int cellX, int cellY) {
            return (cellX + cellY) & 1;
        }

        @Override
        public boolean isOccupied(int cellX, int cellY) {
            return cellX == 0 && cellY == 0;
        }

        @Override
        public int occupantId(int cellX, int cellY) {
            return isOccupied(cellX, cellY) ? 1 : NO_ENTITY;
        }
    }

    private record StubEntity(
            int id,
            Fixed16 x,
            Fixed16 y,
            boolean alive,
            int occupiedCellX,
            int occupiedCellY,
            int footprintWidth,
            int footprintHeight)
            implements EntityView {

        private StubEntity(int id, Fixed16 x, Fixed16 y, boolean alive) {
            this(id, x, y, alive, 0, 0, 1, 1);
        }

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
            return alive ? 10 : 0;
        }

        @Override
        public int maxHealth() {
            return 10;
        }

        @Override
        public boolean isAlive() {
            return alive;
        }

        @Override
        public int occupiedCellX() {
            return occupiedCellX;
        }

        @Override
        public int occupiedCellY() {
            return occupiedCellY;
        }

        @Override
        public int footprintWidth() {
            return footprintWidth;
        }

        @Override
        public int footprintHeight() {
            return footprintHeight;
        }
    }
}
