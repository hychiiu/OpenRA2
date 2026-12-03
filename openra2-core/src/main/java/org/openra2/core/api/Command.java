package org.openra2.core.api;

import java.util.Objects;

/**
 * 一条由玩家或 AI 在指定逻辑帧发出的指令。
 *
 * <p>本类型是不可变的。所有目标、单元格和类型都使用显式整数字段，不使用 {@code Object} 载荷。缺省含义由 {@link #NO_TARGET}、{@link #NO_CELL}
 * 与 {@link #NO_TYPE} 表达，不允许无文档的 {@code null}。
 *
 * @param tick 目标逻辑帧号，必须非负
 * @param playerId 发出指令的玩家标识，必须非负
 * @param type 指令种类，不得为 {@code null}
 * @param primaryTargetId 主目标实体标识；无目标时为 {@link #NO_TARGET}
 * @param secondaryTargetId 次目标实体标识；无目标时为 {@link #NO_TARGET}
 * @param cellX 目标单元格 X 坐标；无单元格时为 {@link #NO_CELL}
 * @param cellY 目标单元格 Y 坐标；无单元格时为 {@link #NO_CELL}
 * @param typeId 与生产、放置或技能相关的类型标识；无类型时为 {@link #NO_TYPE}
 * @param quantity 数量或次数；该字段无意义时为 0
 */
public record Command(
        int tick,
        int playerId,
        CommandType type,
        int primaryTargetId,
        int secondaryTargetId,
        int cellX,
        int cellY,
        int typeId,
        int quantity) {

    /** 表示没有实体目标。 */
    public static final int NO_TARGET = -1;

    /** 表示没有单元格目标。 */
    public static final int NO_CELL = Integer.MIN_VALUE;

    /** 表示没有类型标识。 */
    public static final int NO_TYPE = -1;

    /**
     * 校验字段约束。
     *
     * @throws NullPointerException 若 {@code type} 为 {@code null}
     * @throws IllegalArgumentException 若帧号或玩家标识为负
     */
    public Command {
        Objects.requireNonNull(type, "type");
        if (tick < 0) {
            throw new IllegalArgumentException("指令帧号必须非负: " + tick);
        }
        if (playerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + playerId);
        }
    }

    /**
     * 构造一条不带目标、单元格和类型的指令。
     *
     * @param tick 目标逻辑帧号，必须非负
     * @param playerId 玩家标识，必须非负
     * @param type 指令种类，不得为 {@code null}
     * @return 新的指令，永不为 {@code null}
     * @throws NullPointerException 若 {@code type} 为 {@code null}
     * @throws IllegalArgumentException 若帧号或玩家标识为负
     */
    public static Command of(int tick, int playerId, CommandType type) {
        return new Command(
                tick, playerId, type, NO_TARGET, NO_TARGET, NO_CELL, NO_CELL, NO_TYPE, 0);
    }
}
