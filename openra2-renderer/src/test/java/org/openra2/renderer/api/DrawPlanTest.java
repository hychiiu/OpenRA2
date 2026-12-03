package org.openra2.renderer.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;

final class DrawPlanTest {

    @Test
    void builderSortsByDepthThenScreenPosition() {
        AssetId tile = AssetId.of(AssetKind.TMP, "clear");
        AssetId palette = AssetId.of(AssetKind.PAL, "iso");
        AssetId sprite = AssetId.of(AssetKind.SHP, "unit");
        TerrainDraw back = new TerrainDraw(tile, 20.0f, 20.0f, 0, palette);
        TerrainDraw front = new TerrainDraw(tile, 10.0f, 10.0f, 2, palette);
        SpriteDraw low =
                new SpriteDraw(sprite, 0, 8.0f, 8.0f, 1, palette, SpriteDraw.NO_FACTION_COLOR);
        SpriteDraw high = new SpriteDraw(sprite, 1, 4.0f, 4.0f, 3, palette, 16);
        DrawPlan plan =
                DrawPlan.builder()
                        .addTerrain(front)
                        .addTerrain(back)
                        .addSprite(high)
                        .addSprite(low)
                        .build();
        assertEquals(List.of(back, front), plan.terrain());
        assertEquals(List.of(low, high), plan.sprites());
        assertEquals(2, plan.terrainCount());
        assertEquals(2, plan.spriteCount());
    }

    @Test
    void constructorSortsEvenWhenCallerPassesUnsortedLists() {
        AssetId tile = AssetId.of(AssetKind.TMP, "clear");
        AssetId palette = AssetId.of(AssetKind.PAL, "iso");
        TerrainDraw first = new TerrainDraw(tile, 5.0f, 1.0f, 1, palette);
        TerrainDraw second = new TerrainDraw(tile, 4.0f, 1.0f, 1, palette);
        DrawPlan plan = new DrawPlan(List.of(first, second), List.of());
        assertEquals(List.of(second, first), plan.terrain());
    }

    @Test
    void rejectsNullElementsAndNegativeFrames() {
        assertThrows(NullPointerException.class, () -> DrawPlan.builder().addSprite(null));
        AssetId sprite = AssetId.of(AssetKind.SHP, "unit");
        AssetId palette = AssetId.of(AssetKind.PAL, "iso");
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new SpriteDraw(
                                sprite, -1, 0.0f, 0.0f, 0, palette, SpriteDraw.NO_FACTION_COLOR));
        assertThrows(IllegalArgumentException.class, () -> AssetId.of(AssetKind.SHP, "  "));
    }
}
