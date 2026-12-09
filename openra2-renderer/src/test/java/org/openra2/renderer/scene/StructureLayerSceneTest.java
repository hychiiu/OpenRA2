package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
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
import org.openra2.renderer.api.DrawPlan;
import org.openra2.renderer.api.SpriteDraw;

/** 回归：多格建筑必须绘制地基与全部活动动画图层，并以占地最前格作为深度脚点，避免被占地内物件切掉下半部。 */
final class StructureLayerSceneTest {

    private static final AssetId BODY = AssetId.of(AssetKind.SHP, "test-body.shp");
    private static final AssetId BIB = AssetId.of(AssetKind.SHP, "test-bib.shp");
    private static final AssetId ANIM_A = AssetId.of(AssetKind.SHP, "test-anim-a.shp");
    private static final AssetId ANIM_B = AssetId.of(AssetKind.SHP, "test-anim-b.shp");
    private static final AssetId DECAL = AssetId.of(AssetKind.SHP, "test-decal.shp");
    private static final int STRUCTURE_TYPE = 1;

    @Test
    void foundationOffsetsCentreRetailArtOnTheFootprint() {
        assertEquals(0, IsoSceneBinding.foundationScreenOffsetX(2, 2));
        assertEquals(0, IsoSceneBinding.foundationScreenOffsetY(2, 2));
        assertEquals(0, IsoSceneBinding.foundationScreenOffsetX(4, 4));
        assertEquals(-30, IsoSceneBinding.foundationScreenOffsetY(4, 4));
        assertEquals(-30, IsoSceneBinding.foundationScreenOffsetX(5, 3));
        assertEquals(-30, IsoSceneBinding.foundationScreenOffsetY(5, 3));
        assertEquals(-15, IsoSceneBinding.foundationScreenOffsetX(3, 2));
        assertEquals(-7, IsoSceneBinding.foundationScreenOffsetY(3, 2));
        // 1×1 退化为格中心（顶点下方半格），与单格实体的半格中心约定一致。
        assertEquals(0, IsoSceneBinding.foundationScreenOffsetX(1, 1));
        assertEquals(15, IsoSceneBinding.foundationScreenOffsetY(1, 1));
    }

    @Test
    void emitsBibBodyAndEveryAnimationLayerWithSharedAnchorAndOffsets() {
        IsoScene scene = WorldViewIsoScene.from(world(), layeredBinding());

        List<SpritePlacement> sprites = scene.sprites();
        assertEquals(4, sprites.size());
        SpritePlacement bib = sprites.get(0);
        SpritePlacement body = sprites.get(1);
        SpritePlacement animA = sprites.get(2);
        SpritePlacement animB = sprites.get(3);
        assertEquals(BIB, bib.sprite());
        assertEquals(BODY, body.sprite());
        assertEquals(ANIM_A, animA.sprite());
        assertEquals(ANIM_B, animB.sprite());
        for (SpritePlacement sprite : sprites) {
            assertEquals(3.5f, sprite.worldX());
            assertEquals(3.5f, sprite.worldY());
            assertEquals(0, sprite.screenOffsetX());
            assertEquals(-30, sprite.screenOffsetY());
        }
        // 主体深度脚点移到占地最前格 (5,5)：相对中心格 (3.5,3.5) 下移 (10-7)×15 = 45 像素。
        assertEquals(-45, body.zAdjust());
        assertEquals(1, body.z());
        // 地基压在阴影与主体之下。
        assertEquals(0, bib.z());
        assertEquals(-44, bib.zAdjust());
        // 无 ZAdjust 的动画至少比主体靠前一像素；ZAdjust=-130 相对后缘格 (2,2)（中心格上方 45 像素）计算。
        assertEquals(-46, animA.zAdjust());
        assertEquals(45 - 130, animB.zAdjust());
    }

    @Test
    void objectsInsideTheFootprintNoLongerCutTheBuildingBody() {
        IsoScene structure = WorldViewIsoScene.from(world(), layeredBinding());
        IsoScene.Builder combined = IsoScene.builder();
        for (SpritePlacement sprite : structure.sprites()) {
            combined.addSprite(sprite);
        }
        // 占地前半部（中心格之前、最前格之后）的一个同层物件：旧实现中它的脚点比建筑中心更靠前，会把建筑下半部遮掉。
        combined.addSprite(new SpritePlacement(4.0f, 4.0f, DECAL, 0, 1, BODY, 0, 0, 0));
        Camera camera = Camera.classicRa2(800, 600);
        camera.lookAt(3.5f, 3.5f, 0);
        DrawPlan plan = IsoSceneBuilder.build(camera, combined.build(), assets());

        SpriteDraw body = find(plan, BODY);
        SpriteDraw decal = find(plan, DECAL);
        SpriteDraw animA = find(plan, ANIM_A);
        SpriteDraw bib = find(plan, BIB);
        assertTrue(body.sortY() > decal.sortY(), "建筑主体必须排在占地内物件之前（更靠近镜头）");
        assertTrue(animA.sortY() > body.sortY(), "活动动画必须叠在主体之上");
        assertTrue(bib.sortY() < body.sortY(), "地基必须压在主体之下");
        assertTrue(
                plan.sprites().indexOf(animA) > plan.sprites().indexOf(body), "同层绘制顺序中活动动画必须晚于主体");
    }

    private static SpriteDraw find(DrawPlan plan, AssetId sprite) {
        for (SpriteDraw draw : plan.sprites()) {
            if (draw.sprite().equals(sprite)) {
                return draw;
            }
        }
        throw new AssertionError("绘制计划缺少精灵: " + sprite);
    }

    private static IsoSceneBinding layeredBinding() {
        return IsoSceneBinding.builder()
                .tileset(SyntheticIsoScenes.TILESET_ID)
                .terrainPalette(SyntheticIsoScenes.PALETTE_ID)
                .maxTileColumn(1)
                .defaultSprite(SyntheticIsoScenes.SPRITE_ID, 0, SyntheticIsoScenes.PALETTE_ID)
                .mapLayeredStructureType(
                        STRUCTURE_TYPE,
                        BODY,
                        0,
                        SyntheticIsoScenes.PALETTE_ID,
                        List.of(
                                new IsoSceneBinding.StructureLayer(ANIM_A, 0, null, 0, false, 0),
                                new IsoSceneBinding.StructureLayer(BIB, 0, null, 0, true, 0),
                                new IsoSceneBinding.StructureLayer(
                                        ANIM_B, 0, null, -130, false, 0)),
                        null,
                        0,
                        IsoSceneBinding.foundationScreenOffsetX(4, 4),
                        IsoSceneBinding.foundationScreenOffsetY(4, 4))
                .singleSpriteBuildings(true)
                .build();
    }

    private static MemorySceneAssets assets() {
        MemorySceneAssets.Builder builder = MemorySceneAssets.builder();
        for (AssetId id : List.of(BODY, BIB, ANIM_A, ANIM_B, DECAL)) {
            byte[] pixels = new byte[8 * 8];
            java.util.Arrays.fill(pixels, (byte) 1);
            builder.addSprite(ShpFile.ofFrames(id, 8, 8, List.of(pixels)));
        }
        return builder.build();
    }

    private static WorldView world() {
        EntityView structure = new StructureEntity();
        MapView map =
                new MapView() {
                    @Override
                    public int width() {
                        return 8;
                    }

                    @Override
                    public int height() {
                        return 8;
                    }

                    @Override
                    public boolean inBounds(int cellX, int cellY) {
                        return cellX >= 0 && cellY >= 0 && cellX < 8 && cellY < 8;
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
        return new WorldView() {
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
                return null;
            }

            @Override
            public int[] entityIds() {
                return new int[] {structure.id()};
            }

            @Override
            public EntityView entity(int entityId) {
                return structure;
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

    /** 占据 (2,2) 起 4×4 的存活建筑。 */
    private static final class StructureEntity implements EntityView {

        @Override
        public int id() {
            return 7;
        }

        @Override
        public int ownerId() {
            return 0;
        }

        @Override
        public int typeId() {
            return STRUCTURE_TYPE;
        }

        @Override
        public Fixed16 x() {
            return Fixed16.fromInt(2);
        }

        @Override
        public Fixed16 y() {
            return Fixed16.fromInt(2);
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
            return 2;
        }

        @Override
        public int occupiedCellY() {
            return 2;
        }

        @Override
        public int footprintWidth() {
            return 4;
        }

        @Override
        public int footprintHeight() {
            return 4;
        }
    }
}
