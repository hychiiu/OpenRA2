package org.openra2.renderer.terrain;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.scene.CellPlacement;
import org.openra2.renderer.scene.CellTerrainAppearance;
import org.openra2.renderer.scene.IsoViewportCuller;
import org.openra2.renderer.scene.VisibleCellRange;

/** 基于已解码等距地形栅格、额外衔接放置与地图边界的逐格地形外观实现。 */
public final class IsoMapTerrainAppearance implements CellTerrainAppearance {

    private final CellPlacement[][] placements;
    private final List<CellPlacement> extras;
    private final IsoGridBounds bounds;
    private final int maxElevation;

    /**
     * 构造逐格地形外观。
     *
     * @param placements 主单元格栅格，不得为 {@code null}
     * @param extras 半格、悬崖立面与垫底等额外放置列表，不得为 {@code null}
     * @param bounds 地图矩形边界，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public IsoMapTerrainAppearance(
            CellPlacement[][] placements, List<CellPlacement> extras, IsoGridBounds bounds) {
        Objects.requireNonNull(placements, "placements");
        Objects.requireNonNull(extras, "extras");
        Objects.requireNonNull(bounds, "bounds");
        this.placements = placements;
        this.extras = List.copyOf(extras);
        this.bounds = bounds;
        int highest = 0;
        for (CellPlacement[] row : placements) {
            if (row == null) {
                continue;
            }
            for (CellPlacement cell : row) {
                if (cell != null && cell.elevation() > highest) {
                    highest = cell.elevation();
                }
            }
        }
        for (CellPlacement extra : this.extras) {
            if (extra.elevation() > highest) {
                highest = extra.elevation();
            }
        }
        this.maxElevation = highest;
    }

    @Override
    public Optional<CellPlacement> placement(int cellX, int cellY) {
        if (cellY < 0
                || cellY >= placements.length
                || cellX < 0
                || cellX >= placements[cellY].length) {
            return Optional.empty();
        }
        CellPlacement placement = placements[cellY][cellX];
        return placement == null ? Optional.empty() : Optional.of(placement);
    }

    @Override
    public List<CellPlacement> extraPlacements() {
        return extras;
    }

    @Override
    public float displayX(float cellX, float cellY) {
        return bounds.worldXFromRect(cellX, cellY);
    }

    @Override
    public float displayY(float cellX, float cellY) {
        return bounds.worldYFromRect(cellX, cellY);
    }

    @Override
    public float cellXFromWorld(float worldX, float worldY) {
        return bounds.rectXFromWorld(worldX, worldY);
    }

    @Override
    public float cellYFromWorld(float worldX, float worldY) {
        return bounds.rectYFromWorld(worldX, worldY);
    }

    @Override
    public int maxElevation() {
        return maxElevation;
    }

    @Override
    public VisibleCellRange visibleCellRange(
            Camera camera, int mapWidth, int mapHeight, float unscaledMarginPixels) {
        return IsoViewportCuller.rectGridCellRange(
                camera,
                bounds.originX(),
                bounds.originY(),
                mapWidth,
                mapHeight,
                maxElevation,
                unscaledMarginPixels);
    }
}
