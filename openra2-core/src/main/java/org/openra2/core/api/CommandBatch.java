package org.openra2.core.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * 某一逻辑帧上需要一次性交给模拟的指令集合。
 *
 * <p>本类型是不可变的。工厂方法会校验所有指令都属于同一帧，并按确定性全序排序后保存。应用指令时必须使用 {@link #commands()} 返回的顺序，不得再按哈希集合遍历。
 *
 * @param tick 本批次对应的逻辑帧号，必须非负
 * @param commands 已按确定性顺序排列的指令列表，不得为 {@code null}，列表本身不可变
 */
public record CommandBatch(int tick, List<Command> commands) {

    /**
     * 确定性全序：玩家、种类、目标、单元格、类型标识、数量。
     *
     * <p>该比较器必须覆盖所有字段，确保相同集合在任何平台上得到同一顺序。
     */
    public static final Comparator<Command> ORDER =
            Comparator.comparingInt(Command::playerId)
                    .thenComparing(Command::type)
                    .thenComparingInt(Command::primaryTargetId)
                    .thenComparingInt(Command::secondaryTargetId)
                    .thenComparingInt(Command::cellX)
                    .thenComparingInt(Command::cellY)
                    .thenComparingInt(Command::typeId)
                    .thenComparingInt(Command::quantity);

    /**
     * 校验并固化批次。
     *
     * <p>传入列表会被复制并按 {@link #ORDER} 排序，调用方传入时的顺序不会被保留。
     *
     * @throws NullPointerException 若 {@code commands} 或其元素为 {@code null}
     * @throws IllegalArgumentException 若帧号为负，或存在指令不属于本帧
     */
    public CommandBatch {
        Objects.requireNonNull(commands, "commands");
        if (tick < 0) {
            throw new IllegalArgumentException("批次帧号必须非负: " + tick);
        }
        List<Command> copy = new ArrayList<>(commands.size());
        for (Command command : commands) {
            Objects.requireNonNull(command, "command");
            if (command.tick() != tick) {
                throw new IllegalArgumentException(
                        "指令帧号 " + command.tick() + " 与批次帧号 " + tick + " 不一致");
            }
            copy.add(command);
        }
        copy.sort(ORDER);
        commands = Collections.unmodifiableList(copy);
    }

    /**
     * 构造指定帧的空批次。
     *
     * @param tick 逻辑帧号，必须非负
     * @return 空批次，永不为 {@code null}
     * @throws IllegalArgumentException 若帧号为负
     */
    public static CommandBatch empty(int tick) {
        return new CommandBatch(tick, List.of());
    }

    /**
     * 用给定指令构造批次，指令将被复制并按确定性顺序排序。
     *
     * @param tick 逻辑帧号，必须非负
     * @param commands 指令列表，不得为 {@code null}，元素不得为 {@code null}
     * @return 新的批次，永不为 {@code null}
     * @throws NullPointerException 若 {@code commands} 或其元素为 {@code null}
     * @throws IllegalArgumentException 若帧号为负，或存在指令不属于本帧
     */
    public static CommandBatch of(int tick, List<Command> commands) {
        return new CommandBatch(tick, commands);
    }

    /**
     * 返回本批次中的指令数量。
     *
     * @return 指令数量，恒为非负
     */
    public int size() {
        return commands.size();
    }

    /**
     * 判断本批次是否不含指令。
     *
     * @return 若为空返回 {@code true}
     */
    public boolean isEmpty() {
        return commands.isEmpty();
    }
}
