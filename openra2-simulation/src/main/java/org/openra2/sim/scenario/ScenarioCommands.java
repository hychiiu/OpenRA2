package org.openra2.sim.scenario;

import org.openra2.core.api.Command;
import org.openra2.core.api.CommandType;

/**
 * 构造本节点所支持指令的辅助方法。
 *
 * <p>这些方法只是把目标单元格或单位填入已有的 {@link Command} 字段，不引入新的指令契约。
 */
public final class ScenarioCommands {

    /** 禁止实例化。 */
    private ScenarioCommands() {}

    /**
     * 构造一条把指定单位移动到目标单元格的指令。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param entityId 单位标识，必须非负
     * @param cellX 目标单元格 X
     * @param cellY 目标单元格 Y
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号、玩家或单位标识为负
     */
    public static Command move(int tick, int playerId, int entityId, int cellX, int cellY) {
        if (entityId < 0) {
            throw new IllegalArgumentException("单位标识必须非负: " + entityId);
        }
        return new Command(
                tick,
                playerId,
                CommandType.MOVE,
                entityId,
                Command.NO_TARGET,
                cellX,
                cellY,
                Command.NO_TYPE,
                0);
    }

    /**
     * 构造一条让指定单位立即停止的指令。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param entityId 单位标识，必须非负
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号、玩家或单位标识为负
     */
    public static Command stop(int tick, int playerId, int entityId) {
        if (entityId < 0) {
            throw new IllegalArgumentException("单位标识必须非负: " + entityId);
        }
        return new Command(
                tick,
                playerId,
                CommandType.STOP,
                entityId,
                Command.NO_TARGET,
                Command.NO_CELL,
                Command.NO_CELL,
                Command.NO_TYPE,
                0);
    }
}
