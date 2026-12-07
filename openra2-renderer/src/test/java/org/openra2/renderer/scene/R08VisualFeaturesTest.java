package org.openra2.renderer.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.assets.pal.PalFile;
import org.openra2.assets.shp.ShpFile;
import org.openra2.assets.tmp.TmpFile;
import org.openra2.assets.tmp.TmpTile;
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
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.renderer.api.SpriteDraw;
import org.openra2.renderer.software.SoftwareIsoSceneRenderer;
import org.openra2.renderer.vulkan.GlslShaderCompiler;
import org.openra2.renderer.vulkan.ShaderKind;

final class R08VisualFeaturesTest {

    @Test
    void rgbTintAndCellLightingMapModulateRenderedPixelsAndCompileShaders() {
        AssetId tileId = AssetId.of(AssetKind.TMP, "light-tile.tmp");
        AssetId palId = AssetId.of(AssetKind.PAL, "light.pal");
        AssetId unitId = AssetId.of(AssetKind.SHP, "light-unit.shp");

        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = 100;
        greens[1] = 100;
        blues[1] = 100;
        byte[] tilePixels = new byte[Camera.CLASSIC_TILE_WIDTH * Camera.CLASSIC_TILE_HEIGHT];
        for (int i = 0; i < tilePixels.length; i++) {
            tilePixels[i] = 1;
        }
        TmpTile tile =
                new TmpTile(
                        tileId,
                        0,
                        0,
                        Camera.CLASSIC_TILE_WIDTH,
                        Camera.CLASSIC_TILE_HEIGHT,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        tilePixels,
                        null,
                        null);
        byte[] spritePixels = new byte[64];
        java.util.Arrays.fill(spritePixels, (byte) 1);
        MemorySceneAssets assets =
                MemorySceneAssets.builder()
                        .addPalette(PalFile.ofRgb(palId, reds, greens, blues))
                        .addTileset(
                                TmpFile.ofTiles(
                                        tileId,
                                        1,
                                        1,
                                        Camera.CLASSIC_TILE_WIDTH,
                                        Camera.CLASSIC_TILE_HEIGHT,
                                        List.of(tile)))
                        .addSprite(ShpFile.ofFrames(unitId, 8, 8, List.of(spritePixels)))
                        .build();

        CellLightingMap lighting =
                new CellLightingMap(
                        0.8f,
                        0.0f,
                        0.05f,
                        1.0f,
                        1.0f,
                        1.0f,
                        List.of(
                                new CellLightingMap.LightSource(
                                        3.0f, 3.0f, 3.0f, 0.5f, 1.0f, 0.0f, 0.0f),
                                new CellLightingMap.LightSource(
                                        0.0f, 0.0f, 1.5f, -0.4f, 1.0f, 1.0f, 1.0f)));
        RgbTint lit = lighting.tintAt(3.0f, 3.0f, 0);
        assertEquals(1.3f, lit.red(), 0.001f);
        assertEquals(0.8f, lit.green(), 0.001f);
        assertEquals(0.8f, lit.blue(), 0.001f);

        RgbTint dark = lighting.tintAt(0.0f, 0.0f, 0);
        assertEquals(0.4f, dark.red(), 0.001f);

        IsoScene scene =
                IsoScene.builder()
                        .addSprite(
                                new SpritePlacement(0.0f, 0.0f, unitId, 0, 1, palId).withTint(lit))
                        .build();
        Camera camera = Camera.classicRa2(64, 64);
        camera.lookAt(0.0f, 0.0f, 0);
        DrawPlan plan = IsoSceneBuilder.build(camera, scene, assets);
        try (SoftwareIsoSceneRenderer renderer = new SoftwareIsoSceneRenderer()) {
            ArgbImage rendered =
                    renderer.render(new IsoRenderRequest(plan, assets, 64, 64, 0xFF000000, 1.0f));
            ScreenPoint pt = camera.worldToScreen(0.0f, 0.0f, 0);
            int argb = rendered.pixel(Math.round(pt.x()), Math.round(pt.y()));
            int r = (argb >>> 16) & 0xFF;
            int g = (argb >>> 8) & 0xFF;
            int b = argb & 0xFF;
            assertEquals(130, r);
            assertEquals(80, g);
            assertEquals(80, b);
        }

        GlslShaderCompiler.NativeProbe probe = GlslShaderCompiler.probeNatives();
        assertTrue(probe.available(), probe.summary());
        try (GlslShaderCompiler compiler = new GlslShaderCompiler()) {
            byte[] vert = compiler.compileResource("palette_sprite.vert", ShaderKind.VERTEX);
            byte[] frag = compiler.compileResource("palette_sprite.frag", ShaderKind.FRAGMENT);
            assertTrue(vert.length > 0 && frag.length > 0);
        }
    }

    @Test
    void spriteAnimationStepsWithElapsedSecondsAndPreservesZeroMomentFrame() {
        SpriteAnimation anim = new SpriteAnimation(2, 4, 1, 10.0f);
        assertEquals(3, anim.frameAt(0.0));
        assertEquals(4, anim.frameAt(0.11));
        assertEquals(5, anim.frameAt(0.21));
        assertEquals(2, anim.frameAt(0.31));

        AssetId tileId = AssetId.of(AssetKind.TMP, "anim-tile.tmp");
        AssetId palId = AssetId.of(AssetKind.PAL, "anim.pal");
        AssetId animSpriteId = AssetId.of(AssetKind.SHP, "anim.shp");
        MemorySceneAssets assets = buildBasicAssets(tileId, palId, animSpriteId, 6);
        IsoScene scene =
                IsoScene.builder()
                        .addSprite(
                                new SpritePlacement(1.0f, 1.0f, animSpriteId, 0, 1, palId)
                                        .withAnimation(anim))
                        .build();
        Camera camera = Camera.classicRa2(128, 128);
        camera.lookAt(1.0f, 1.0f, 0);
        DrawPlan planT0 = IsoSceneBuilder.build(camera, scene, assets, 0.0);
        DrawPlan planT2 = IsoSceneBuilder.build(camera, scene, assets, 0.25);
        assertEquals(3, planT0.sprites().get(0).frame());
        assertEquals(5, planT2.sprites().get(0).frame());
    }

    @Test
    void shroudFogVisibilityAndEdgeTransitionsHideMobileEnemiesAndDimFoggedCells() {
        AssetId tileId = AssetId.of(AssetKind.TMP, "fog-tile.tmp");
        AssetId palId = AssetId.of(AssetKind.PAL, "fog.pal");
        AssetId unitId = AssetId.of(AssetKind.SHP, "fog-unit.shp");
        AssetId structId = AssetId.of(AssetKind.SHP, "fog-struct.shp");
        MemorySceneAssets.Builder builder =
                buildBasicAssets(tileId, palId, unitId, 1).toBuilder()
                        .addSprite(solidSprite(structId, 16, 16, 1));
        ShroudOverlayAssets.register(builder);
        MemorySceneAssets assets = builder.build();

        IsoSceneBinding binding =
                IsoSceneBinding.builder()
                        .tileset(tileId)
                        .terrainPalette(palId)
                        .defaultSprite(unitId, 0, palId)
                        .mapType(0, unitId, 0, palId)
                        .mapType(1, structId, 0, palId)
                        .build();

        // 4x4 地图：(0,0),(1,0) 当前可见；(2,0) 已探索迷雾；其余全部未探索黑幕。
        boolean[][] explored = new boolean[4][4];
        boolean[][] visible = new boolean[4][4];
        explored[0][0] = true;
        visible[0][0] = true;
        explored[0][1] = true;
        visible[0][1] = true;
        explored[0][2] = true;

        EntityView ownUnit = entity(1, 0, 0, 0, 0);
        EntityView visibleEnemy = entity(2, 1, 0, 1, 0);
        EntityView foggedEnemyUnit = entity(3, 1, 0, 2, 0);
        EntityView foggedEnemyStruct = entity(4, 1, 1, 2, 0);
        EntityView shroudedEnemyStruct = entity(5, 1, 1, 3, 3);
        ProjectileView visibleProj = projectile(10, 0, 1, 1.0f, 0.0f);
        ProjectileView hiddenProj = projectile(11, 0, 1, 2.0f, 0.0f);

        WorldView world =
                stubWorld(
                        4,
                        4,
                        explored,
                        visible,
                        List.of(
                                ownUnit,
                                visibleEnemy,
                                foggedEnemyUnit,
                                foggedEnemyStruct,
                                shroudedEnemyStruct),
                        List.of(visibleProj, hiddenProj));

        FogRenderOptions fogOpts = FogRenderOptions.forPlayer(0, typeId -> typeId == 1);
        IsoScene scene =
                WorldViewIsoScene.from(world, binding, null, fogOpts, CellLightingMap.NEUTRAL);

        // 仅 3 个已探索地形块（(0,0), (1,0), (2,0)），(2,0) 须应用 0.5x FOG_DIM。
        assertEquals(3, scene.cells().size());
        for (CellPlacement cell : scene.cells()) {
            if (Math.round(cell.cellX()) == 2 && Math.round(cell.cellY()) == 0) {
                assertEquals(RgbTint.FOG_DIM, cell.tint());
            } else {
                assertEquals(RgbTint.NEUTRAL, cell.tint());
            }
        }

        // 13 个未探索格发射 SHROUD_SPRITE_ID，且存在黑幕边缘与迷雾边缘过渡精灵。
        long shroudTiles =
                scene.sprites().stream()
                        .filter(s -> ShroudOverlayAssets.SHROUD_SPRITE_ID.equals(s.sprite()))
                        .count();
        long edgeSprites =
                scene.sprites().stream()
                        .filter(s -> ShroudOverlayAssets.SHROUD_EDGE_SPRITE_ID.equals(s.sprite()))
                        .count();
        assertEquals(13L, shroudTiles);
        assertTrue(edgeSprites >= 2L);

        // 敌方被遮盖的建筑须变暗保留，被遮盖的可移动敌军与黑幕建筑及迷雾弹道全部隐藏。
        List<SpritePlacement> structPlacements =
                scene.sprites().stream().filter(s -> structId.equals(s.sprite())).toList();
        assertEquals(1, structPlacements.size());
        assertEquals(RgbTint.FOG_DIM, structPlacements.get(0).tint());

        // 实体 1、2 + 1 条可见弹道（共用 unitId）。
        List<SpritePlacement> unitPlacements =
                scene.sprites().stream().filter(s -> unitId.equals(s.sprite())).toList();
        assertEquals(3, unitPlacements.size());

        Camera pickCamera = Camera.classicRa2(400, 300);
        pickCamera.lookAt(1.5f, 1.5f, 0);
        List<IsoScenePicker.EntityScreenBounds> pickedBounds =
                IsoScenePicker.projectEntities(
                        null, world, 1.0f, pickCamera, binding, assets, null, fogOpts);
        List<Integer> pickedIds =
                pickedBounds.stream().map(IsoScenePicker.EntityScreenBounds::entityId).toList();
        assertEquals(List.of(1, 2, 4), pickedIds);

        ScreenPoint hiddenStructScreen = pickCamera.worldToScreen(3.0f, 3.0f, 0);
        assertEquals(
                java.util.OptionalInt.empty(),
                IsoScenePicker.pickEntity(
                        null,
                        world,
                        1.0f,
                        pickCamera,
                        binding,
                        assets,
                        null,
                        fogOpts,
                        hiddenStructScreen.x(),
                        hiddenStructScreen.y()));
        ScreenPoint exploredStructScreen = pickCamera.worldToScreen(2.0f, 0.0f, 0);
        assertEquals(
                java.util.OptionalInt.of(4),
                IsoScenePicker.pickEntity(
                        null,
                        world,
                        1.0f,
                        pickCamera,
                        binding,
                        assets,
                        null,
                        fogOpts,
                        exploredStructScreen.x(),
                        exploredStructScreen.y()));
    }

    @Test
    void dynamicSceneAssetsAndPagedIndexAtlasOverwriteInPlaceWithoutLeakingAtlasSpace() {
        AssetId palId = AssetId.of(AssetKind.PAL, "dyn.pal");
        AssetId dynId = AssetId.of(AssetKind.SHP, "dyn-radar.shp");
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = 255;
        greens[2] = 255;

        MemorySceneAssets base =
                MemorySceneAssets.builder()
                        .addPalette(PalFile.ofRgb(palId, reds, greens, blues))
                        .addSprite(solidSprite(dynId, 16, 16, 1))
                        .build();
        DynamicSceneAssets dynamic = new DynamicSceneAssets(base);
        PagedIndexAtlas atlas = new PagedIndexAtlas(64, 64);
        ResidentPaletteTable palettes = new ResidentPaletteTable(8);

        DrawPlan plan =
                DrawPlan.builder()
                        .addSprite(new SpriteDraw(dynId, 0, 0.0f, 0.0f, 0, palId, -1))
                        .build();
        PagedSpriteBatch batch0 = PagedSpriteBatch.pack(plan, dynamic, 1.0f, atlas, palettes);
        assertEquals(1, atlas.pageCount());
        assertEquals(1, atlas.regionCount());
        PagedAtlasRegion firstRegion = atlas.region(AtlasKey.sprite(dynId, 0));
        assertTrue(atlas.dirtyRows(0).isPresent());
        atlas.clearDirty(0);

        // 同修订再次打包：不得产生脏行也不得新开图集槽位。
        PagedSpriteBatch batchIdle = PagedSpriteBatch.pack(plan, dynamic, 1.0f, atlas, palettes);
        assertSame(batch0.instances().get(0).atlasX(), batchIdle.instances().get(0).atlasX());
        assertFalse(atlas.dirtyRows(0).isPresent());

        // 连续原位覆写 100 次：图集始终保持 1 页 1 区域，且颜色从 1 变更为 2。
        for (int i = 0; i < 100; i++) {
            int colorIndex = (i % 2) + 1;
            dynamic.putDynamicSprite(solidSprite(dynId, 16, 16, colorIndex));
            PagedSpriteBatch.pack(plan, dynamic, 1.0f, atlas, palettes);
            assertEquals(1, atlas.pageCount());
            assertEquals(1, atlas.regionCount());
            assertTrue(atlas.dirtyRows(0).isPresent());
            assertEquals(
                    colorIndex, atlas.colorIndex(0, firstRegion.atlasX(), firstRegion.atlasY()));
            atlas.clearDirty(0);
        }
    }

    private static MemorySceneAssets buildBasicAssets(
            AssetId tileId, AssetId palId, AssetId spriteId, int frameCount) {
        int[] reds = new int[256];
        int[] greens = new int[256];
        int[] blues = new int[256];
        reds[1] = 200;
        greens[1] = 200;
        blues[1] = 200;
        byte[] tilePixels = new byte[Camera.CLASSIC_TILE_WIDTH * Camera.CLASSIC_TILE_HEIGHT];
        java.util.Arrays.fill(tilePixels, (byte) 1);
        TmpTile tile =
                new TmpTile(
                        tileId,
                        0,
                        0,
                        Camera.CLASSIC_TILE_WIDTH,
                        Camera.CLASSIC_TILE_HEIGHT,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        tilePixels,
                        null,
                        null);
        List<byte[]> frames = new java.util.ArrayList<>(frameCount);
        for (int i = 0; i < frameCount; i++) {
            byte[] px = new byte[8 * 8];
            java.util.Arrays.fill(px, (byte) 1);
            frames.add(px);
        }
        return MemorySceneAssets.builder()
                .addPalette(PalFile.ofRgb(palId, reds, greens, blues))
                .addTileset(
                        TmpFile.ofTiles(
                                tileId,
                                1,
                                1,
                                Camera.CLASSIC_TILE_WIDTH,
                                Camera.CLASSIC_TILE_HEIGHT,
                                List.of(tile)))
                .addSprite(ShpFile.ofFrames(spriteId, 8, 8, frames))
                .build();
    }

    private static ShpFile solidSprite(AssetId id, int width, int height, int colorIndex) {
        byte[] px = new byte[width * height];
        java.util.Arrays.fill(px, (byte) colorIndex);
        return ShpFile.ofFrames(id, width, height, List.of(px));
    }

    private static EntityView entity(int id, int ownerId, int typeId, int x, int y) {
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
                return Fixed16.fromInt(x);
            }

            @Override
            public Fixed16 y() {
                return Fixed16.fromInt(y);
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
                return x;
            }

            @Override
            public int occupiedCellY() {
                return y;
            }

            @Override
            public int footprintWidth() {
                return 1;
            }

            @Override
            public int footprintHeight() {
                return 1;
            }
        };
    }

    private static ProjectileView projectile(int id, int ownerId, int weaponId, float x, float y) {
        return new ProjectileView() {
            @Override
            public int id() {
                return id;
            }

            @Override
            public int ownerId() {
                return ownerId;
            }

            @Override
            public int weaponTypeId() {
                return weaponId;
            }

            @Override
            public int targetId() {
                return ProjectileView.NO_TARGET;
            }

            @Override
            public Fixed16 x() {
                return Fixed16.fromRatio(Math.round(x * 100), 100);
            }

            @Override
            public Fixed16 y() {
                return Fixed16.fromRatio(Math.round(y * 100), 100);
            }
        };
    }

    private static WorldView stubWorld(
            int width,
            int height,
            boolean[][] explored,
            boolean[][] visible,
            List<EntityView> entities,
            List<ProjectileView> projectiles) {
        MapView map =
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
                    public int occupantId(int cellX, int cellY) {
                        return -1;
                    }

                    @Override
                    public boolean isOccupied(int cellX, int cellY) {
                        return false;
                    }
                };
        FogView fog =
                new FogView() {
                    @Override
                    public boolean isExplored(int playerId, int cellX, int cellY) {
                        return explored[cellY][cellX];
                    }

                    @Override
                    public boolean isVisible(int playerId, int cellX, int cellY) {
                        return visible[cellY][cellX];
                    }
                };
        int[] entityIds = entities.stream().mapToInt(EntityView::id).toArray();
        int[] projIds = projectiles.stream().mapToInt(ProjectileView::id).toArray();
        return new WorldView() {
            @Override
            public long tick() {
                return 0;
            }

            @Override
            public long checksum() {
                return 0;
            }

            @Override
            public int playerCount() {
                return 2;
            }

            @Override
            public MapView map() {
                return map;
            }

            @Override
            public FogView fog() {
                return fog;
            }

            @Override
            public int[] entityIds() {
                return entityIds.clone();
            }

            @Override
            public EntityView entity(int entityId) {
                return entities.stream().filter(e -> e.id() == entityId).findFirst().orElseThrow();
            }

            @Override
            public int[] projectileIds() {
                return projIds.clone();
            }

            @Override
            public ProjectileView projectile(int projectileId) {
                return projectiles.stream()
                        .filter(p -> p.id() == projectileId)
                        .findFirst()
                        .orElseThrow();
            }

            @Override
            public PlayerEconomyView economy(int playerId) {
                throw new UnsupportedOperationException();
            }

            @Override
            public ProductionQueueView production(int playerId) {
                throw new UnsupportedOperationException();
            }

            @Override
            public PlacementQueueView placement(int playerId) {
                throw new UnsupportedOperationException();
            }

            @Override
            public MissionView mission() {
                return null;
            }
        };
    }
}
