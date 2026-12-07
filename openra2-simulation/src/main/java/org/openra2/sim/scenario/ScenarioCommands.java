package org.openra2.sim.scenario;

import org.openra2.core.api.Command;
import org.openra2.core.api.CommandType;

/**
 * 构造本节点所支持指令的辅助方法。
 *
 * <p>这些方法只是把目标单元格或单位填入已有的 {@link Command} 字段，不引入新的指令契约。
 */
public final class ScenarioCommands {

    /** 维修己方受损建筑的技能类型标识。 */
    public static final int ABILITY_REPAIR = 1;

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

    /**
     * 构造一条让指定单位攻击另一实体的指令。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param attackerId 攻击者标识，必须非负
     * @param targetId 目标标识，必须非负
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号、玩家或实体标识为负
     */
    public static Command attack(int tick, int playerId, int attackerId, int targetId) {
        if (attackerId < 0) {
            throw new IllegalArgumentException("单位标识必须非负: " + attackerId);
        }
        if (targetId < 0) {
            throw new IllegalArgumentException("目标标识必须非负: " + targetId);
        }
        return new Command(
                tick,
                playerId,
                CommandType.ATTACK,
                attackerId,
                targetId,
                Command.NO_CELL,
                Command.NO_CELL,
                Command.NO_TYPE,
                0);
    }

    /**
     * 构造一条攻击移动指令：前往指定单元格，并在射程内攻击敌对单位。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param entityId 单位标识，必须非负
     * @param cellX 目标单元格 X
     * @param cellY 目标单元格 Y
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号、玩家或单位标识为负
     */
    public static Command attackMove(int tick, int playerId, int entityId, int cellX, int cellY) {
        if (entityId < 0) {
            throw new IllegalArgumentException("单位标识必须非负: " + entityId);
        }
        return new Command(
                tick,
                playerId,
                CommandType.ATTACK_MOVE,
                entityId,
                Command.NO_TARGET,
                cellX,
                cellY,
                Command.NO_TYPE,
                0);
    }

    /**
     * 构造一条生产指令：为该玩家预扣费用并排队生产 {@code quantity} 个指定类型的单位。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param unitTypeId 单位类型标识
     * @param quantity 数量，必须为正
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号、玩家为负或数量不是正数
     */
    public static Command produce(int tick, int playerId, int unitTypeId, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("生产数量必须为正: " + quantity);
        }
        return new Command(
                tick,
                playerId,
                CommandType.PRODUCE,
                Command.NO_TARGET,
                Command.NO_TARGET,
                Command.NO_CELL,
                Command.NO_CELL,
                unitTypeId,
                quantity);
    }

    /**
     * 构造一条取消生产指令。
     *
     * <p>{@code unitTypeId} 为 {@link Command#NO_TYPE} 时，取消该玩家队列中最后一项；否则取消该类型最近入队的一项，并退还预扣费用。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param unitTypeId 要取消的单位类型，或 {@link Command#NO_TYPE}
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号或玩家为负
     */
    public static Command cancelProduction(int tick, int playerId, int unitTypeId) {
        return new Command(
                tick,
                playerId,
                CommandType.CANCEL_PRODUCTION,
                Command.NO_TARGET,
                Command.NO_TARGET,
                Command.NO_CELL,
                Command.NO_CELL,
                unitTypeId,
                0);
    }

    /**
     * 构造一条建筑放置指令。
     *
     * <p>单元格是占地矩形的西北角（最小 X、最小 Y）。类型必须是已完成并进入待放置队列的建筑。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param unitTypeId 要放置的建筑类型
     * @param cellX 占地西北角 X
     * @param cellY 占地西北角 Y
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号或玩家为负
     */
    public static Command place(int tick, int playerId, int unitTypeId, int cellX, int cellY) {
        return new Command(
                tick,
                playerId,
                CommandType.PLACE,
                Command.NO_TARGET,
                Command.NO_TARGET,
                cellX,
                cellY,
                unitTypeId,
                0);
    }

    /**
     * 构造一条让指定单位进入警戒（原地自动索敌反击）状态的指令。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param entityId 单位标识，必须非负
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号、玩家或单位标识为负
     */
    public static Command guard(int tick, int playerId, int entityId) {
        if (entityId < 0) {
            throw new IllegalArgumentException("单位标识必须非负: " + entityId);
        }
        return new Command(
                tick,
                playerId,
                CommandType.GUARD,
                entityId,
                Command.NO_TARGET,
                Command.NO_CELL,
                Command.NO_CELL,
                Command.NO_TYPE,
                0);
    }

    /**
     * 构造一条让指定单位执行部署或展开变形的指令（例如基地车展开或步兵卧倒）。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param entityId 单位标识，必须非负
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号、玩家或单位标识为负
     */
    public static Command deploy(int tick, int playerId, int entityId) {
        if (entityId < 0) {
            throw new IllegalArgumentException("单位标识必须非负: " + entityId);
        }
        return new Command(
                tick,
                playerId,
                CommandType.DEPLOY,
                entityId,
                Command.NO_TARGET,
                Command.NO_CELL,
                Command.NO_CELL,
                Command.NO_TYPE,
                0);
    }

    /**
     * 构造一条出售或拆除指定建筑的指令。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param entityId 目标建筑实体标识，必须非负
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号、玩家或实体标识为负
     */
    public static Command sell(int tick, int playerId, int entityId) {
        if (entityId < 0) {
            throw new IllegalArgumentException("实体标识必须非负: " + entityId);
        }
        return new Command(
                tick,
                playerId,
                CommandType.SELL,
                entityId,
                Command.NO_TARGET,
                Command.NO_CELL,
                Command.NO_CELL,
                Command.NO_TYPE,
                0);
    }

    /**
     * 构造一条维修指定己方受损建筑的指令。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param entityId 目标建筑实体标识，必须非负
     * @return 指令，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号、玩家或实体标识为负
     */
    public static Command repair(int tick, int playerId, int entityId) {
        if (entityId < 0) {
            throw new IllegalArgumentException("实体标识必须非负: " + entityId);
        }
        return new Command(
                tick,
                playerId,
                CommandType.ABILITY,
                entityId,
                Command.NO_TARGET,
                Command.NO_CELL,
                Command.NO_CELL,
                ABILITY_REPAIR,
                0);
    }
}
