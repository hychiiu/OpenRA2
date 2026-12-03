package org.openra2.sim.campaign;

import java.util.Objects;
import org.openra2.sim.state.MobileUnit;
import org.openra2.sim.state.WorldState;

/**
 * 让指定玩家的任一存活单位到达并占用目标单元格。
 *
 * <p>若该玩家已经没有存活单位，则本目标失败。
 */
public final class ReachCellObjective implements MissionObjective {

    private final String id;
    private final String title;
    private final int playerId;
    private final int cellX;
    private final int cellY;

    /**
     * 构造目标。
     *
     * @param id 标识，不得为空白
     * @param title 标题，不得为空白
     * @param playerId 玩家标识，必须非负
     * @param cellX 目标单元格 X
     * @param cellY 目标单元格 Y
     * @throws NullPointerException 若标识或标题为 {@code null}
     * @throws IllegalArgumentException 若标识或标题为空白，或玩家标识为负
     */
    public ReachCellObjective(String id, String title, int playerId, int cellX, int cellY) {
        this.id = EliminatePlayerObjective.requireText(id, "id");
        this.title = EliminatePlayerObjective.requireText(title, "title");
        if (playerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + playerId);
        }
        this.playerId = playerId;
        this.cellX = cellX;
        this.cellY = cellY;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String title() {
        return title;
    }

    /**
     * 返回目标单元格 X。
     *
     * @return X
     */
    public int cellX() {
        return cellX;
    }

    /**
     * 返回目标单元格 Y。
     *
     * @return Y
     */
    public int cellY() {
        return cellY;
    }

    @Override
    public boolean isSatisfied(WorldState world) {
        Objects.requireNonNull(world, "world");
        for (int i = 0; i < world.units().size(); i++) {
            MobileUnit unit = world.units().get(i);
            if (unit.ownerId() == playerId
                    && unit.isAlive()
                    && unit.occupiedX() == cellX
                    && unit.occupiedY() == cellY) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isFailed(WorldState world) {
        Objects.requireNonNull(world, "world");
        return !EliminatePlayerObjective.hasLivingUnit(world, playerId);
    }
}
