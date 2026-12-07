package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import org.openra2.renderer.api.Camera;

/** 验证 {@link WorldViewInterpolator} 与 {@link WorldViewIsoScene} 帧间视觉插值行为。 */
final class WorldViewInterpolatorTest {

    @Test
    void interpolatesEntitiesWrapAroundHeadingsAndSpecialCases() {
        // 实体 1: (1, 2) -> (3, 6)，heading 65000 -> 536（跨越 65536 最短弧长 +1072，中点恰好为 0）
        // 实体 2: 超时空瞬移 (2, 2) -> (10, 2)（> 4 格，应直接落位 (10, 2)）
        // 实体 3: 死亡实体（应跳过）
        // 实体 4: 2x2 建筑（多格占地保持原位，不随质心插值拉扯）
        StubWorld prev =
                new StubWorld(
                        10,
                        10,
                        List.of(
                                entity(1, 1, 2, 1, 1, Angle.fromBrads(65000), true),
                                entity(2, 2, 2, 1, 1, Angle.ZERO, true),
                                entity(3, 5, 5, 1, 1, Angle.ZERO, true),
                                entity(4, 6, 6, 2, 2, Angle.ZERO, true)),
                        List.of(projectile(100, 1, 1)));

        // 实体 5: 当前帧新生成（prev 中不存在，应直接落位 (7, 8)）
        StubWorld curr =
                new StubWorld(
                        10,
                        10,
                        List.of(
                                entity(1, 3, 6, 1, 1, Angle.fromBrads(536), true),
                                entity(2, 10, 2, 1, 1, Angle.QUARTER, true),
                                entity(3, 5, 5, 1, 1, Angle.ZERO, false),
                                entity(4, 6, 6, 2, 2, Angle.ZERO, true),
                                entity(5, 7, 8, 1, 1, Angle.HALF, true)),
                        List.of(projectile(100, 3, 5), projectile(101, 4, 4)));

        List<WorldViewInterpolator.InterpolatedEntity> mid =
                WorldViewInterpolator.interpolateEntities(prev, curr, 0.5f);
        assertEquals(4, mid.size(), "死亡实体 3 应跳过");
        assertEquals(1, mid.get(0).entity().id());
        assertEquals(2.0f, mid.get(0).x(), 1e-4f);
        assertEquals(4.0f, mid.get(0).y(), 1e-4f);
        assertEquals(0.0f, mid.get(0).headingBrads(), 1e-4f);
        assertEquals(0, mid.get(0).direction256());

        assertEquals(2, mid.get(1).entity().id());
        assertEquals(10.0f, mid.get(1).x(), 1e-4f, "跨距 > 4 格瞬移应直接落位");

        assertEquals(4, mid.get(2).entity().id());
        assertEquals(6.0f, mid.get(2).x(), 1e-4f);

        assertEquals(5, mid.get(3).entity().id());
        assertEquals(7.0f, mid.get(3).x(), 1e-4f, "新生成实体应直接落位");
        assertEquals(128, mid.get(3).direction256());

        List<WorldViewInterpolator.InterpolatedEntity> start =
                WorldViewInterpolator.interpolateEntities(prev, curr, 0.0f);
        assertEquals(1.0f, start.get(0).x(), 1e-4f);
        assertEquals(65000.0f, start.get(0).headingBrads(), 1e-3f);

        List<WorldViewInterpolator.InterpolatedEntity> end =
                WorldViewInterpolator.interpolateEntities(prev, curr, 1.0f);
        assertEquals(3.0f, end.get(0).x(), 1e-4f);
        assertEquals(536.0f, end.get(0).headingBrads(), 1e-3f);

        List<WorldViewInterpolator.InterpolatedProjectile> projectiles =
                WorldViewInterpolator.interpolateProjectiles(prev, curr, 0.5f);
        assertEquals(2, projectiles.size());
        assertEquals(2.0f, projectiles.get(0).x(), 1e-4f);
        assertEquals(3.0f, projectiles.get(0).y(), 1e-4f);
        assertEquals(4.0f, projectiles.get(1).x(), 1e-4f, "新弹道直接落位");

        List<WorldViewInterpolator.InterpolatedEntity> fallback =
                WorldViewInterpolator.interpolateEntities(null, curr, 0.5f);
        assertEquals(3.0f, fallback.get(0).x(), 1e-4f);
    }

    @Test
    void rejectsInvalidAlphaAndThresholdAndIntegratesWithWorldViewIsoScene() {
        StubWorld prev =
                new StubWorld(64, 64, List.of(entity(1, 2, 2, 1, 1, Angle.ZERO, true)), List.of());
        StubWorld curr =
                new StubWorld(
                        64,
                        64,
                        List.of(
                                entity(1, 3, 2, 1, 1, Angle.ZERO, true),
                                entity(2, 50, 50, 1, 1, Angle.ZERO, true)),
                        List.of());

        assertThrows(
                IllegalArgumentException.class,
                () -> WorldViewInterpolator.interpolateEntities(prev, curr, -0.1f));
        assertThrows(
                IllegalArgumentException.class,
                () -> WorldViewInterpolator.interpolateEntities(prev, curr, 1.1f));
        assertThrows(
                IllegalArgumentException.class,
                () -> WorldViewInterpolator.interpolateEntities(prev, curr, Float.NaN));
        assertThrows(
                IllegalArgumentException.class,
                () -> WorldViewInterpolator.interpolateEntities(prev, curr, 0.5f, 0.0f));

        IsoSceneBinding binding =
                IsoSceneBinding.builder()
                        .tileset(SyntheticIsoScenes.TILESET_ID)
                        .terrainPalette(SyntheticIsoScenes.PALETTE_ID)
                        .maxTileColumn(1)
                        .defaultSprite(
                                SyntheticIsoScenes.SPRITE_ID, 0, SyntheticIsoScenes.PALETTE_ID)
                        .build();

        IsoScene full = WorldViewIsoScene.fromInterpolated(prev, curr, 0.5f, binding);
        assertEquals(2, full.sprites().size());
        assertEquals(3.0f, full.sprites().get(0).worldX(), 1e-4f);
        assertEquals(2.5f, full.sprites().get(0).worldY(), 1e-4f);

        Camera camera = Camera.classicRa2(160, 120);
        camera.lookAt(2.5f, 2.0f);
        IsoScene visible =
                WorldViewIsoScene.fromVisibleInterpolated(prev, curr, 0.5f, camera, binding);
        assertTrue(visible.sprites().stream().anyMatch(s -> Math.abs(s.worldX() - 3.0f) < 1e-4f));
        assertTrue(
                visible.sprites().stream().noneMatch(s -> Math.abs(s.worldX() - 50.5f) < 1e-4f),
                "视口外实体应被 fromVisibleInterpolated 裁剪");
    }

    private static EntityView entity(
            int id, int cellX, int cellY, int w, int h, Angle heading, boolean alive) {
        Fixed16 fx = Fixed16.fromInt(cellX);
        Fixed16 fy = Fixed16.fromInt(cellY);
        return new EntityView() {
            @Override
            public int id() {
                return id;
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
            public Fixed16 x() {
                return fx;
            }

            @Override
            public Fixed16 y() {
                return fy;
            }

            @Override
            public Angle heading() {
                return heading;
            }

            @Override
            public int health() {
                return alive ? 100 : 0;
            }

            @Override
            public int maxHealth() {
                return 100;
            }

            @Override
            public boolean isAlive() {
                return alive;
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
                return w;
            }

            @Override
            public int footprintHeight() {
                return h;
            }
        };
    }

    private static ProjectileView projectile(int id, int cellX, int cellY) {
        Fixed16 fx = Fixed16.fromInt(cellX);
        Fixed16 fy = Fixed16.fromInt(cellY);
        return new ProjectileView() {
            @Override
            public int id() {
                return id;
            }

            @Override
            public int ownerId() {
                return 0;
            }

            @Override
            public int weaponTypeId() {
                return 0;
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
            public int targetId() {
                return ProjectileView.NO_TARGET;
            }
        };
    }

    private static final class StubWorld implements WorldView {

        private final MapView map;
        private final Map<Integer, EntityView> entities = new LinkedHashMap<>();
        private final Map<Integer, ProjectileView> projectiles = new LinkedHashMap<>();

        private StubWorld(
                int width,
                int height,
                List<EntityView> entityList,
                List<ProjectileView> projectileList) {
            this.map =
                    new MapView() {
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
                            return 0;
                        }

                        @Override
                        public boolean isOccupied(int cellX, int cellY) {
                            return false;
                        }

                        @Override
                        public int occupantId(int cellX, int cellY) {
                            return NO_ENTITY;
                        }
                    };
            for (EntityView entity : entityList) {
                entities.put(entity.id(), entity);
            }
            for (ProjectileView projectile : projectileList) {
                projectiles.put(projectile.id(), projectile);
            }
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
            return entities.keySet().stream().mapToInt(Integer::intValue).sorted().toArray();
        }

        @Override
        public EntityView entity(int entityId) {
            return entities.get(entityId);
        }

        @Override
        public int[] projectileIds() {
            return projectiles.keySet().stream().mapToInt(Integer::intValue).sorted().toArray();
        }

        @Override
        public ProjectileView projectile(int projectileId) {
            return projectiles.get(projectileId);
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
}
