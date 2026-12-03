package org.openra2.client.app;

import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.Command;
import org.openra2.sim.scenario.ScenarioCommands;

/**
 * 把键盘与指针事件映射为模拟指令。
 *
 * <p>选中本身不是指令，只作为上下文使用。{@code S} 发出停止，{@code P} 发出生产；普通点击发出移动，按住攻击修饰键时点击实体发出攻击，点击单元格发出攻击移动。
 */
public final class DefaultInputMapper implements InputMapper {

    /** 构造映射器。 */
    public DefaultInputMapper() {}

    @Override
    public Optional<Command> map(InputEvent event, InputContext context) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(context, "context");
        if (!event.pressed()) {
            return Optional.empty();
        }
        if (event.kind() == InputEventKind.KEY) {
            return mapKey(event, context);
        }
        if (event.kind() == InputEventKind.POINTER_BUTTON) {
            return mapPointer(context);
        }
        return Optional.empty();
    }

    /**
     * 映射键盘按下。
     *
     * @param event 事件
     * @param context 上下文
     * @return 指令
     */
    private static Optional<Command> mapKey(InputEvent event, InputContext context) {
        int key = event.keyCode();
        if (key == KeyCodes.S && context.selectedEntityId() != InputContext.NO_TARGET) {
            return Optional.of(
                    ScenarioCommands.stop(
                            context.tick(), context.localPlayerId(), context.selectedEntityId()));
        }
        if (key == KeyCodes.P && context.produceTypeId() != InputContext.NO_TYPE) {
            return Optional.of(
                    ScenarioCommands.produce(
                            context.tick(), context.localPlayerId(), context.produceTypeId(), 1));
        }
        return Optional.empty();
    }

    /**
     * 映射指针按下。
     *
     * @param context 上下文
     * @return 指令
     */
    private static Optional<Command> mapPointer(InputContext context) {
        int selected = context.selectedEntityId();
        if (selected == InputContext.NO_TARGET) {
            return Optional.empty();
        }
        if (context.attackModifier()) {
            if (context.hoveredEntityId() != InputContext.NO_TARGET
                    && context.hoveredEntityId() != selected) {
                return Optional.of(
                        ScenarioCommands.attack(
                                context.tick(),
                                context.localPlayerId(),
                                selected,
                                context.hoveredEntityId()));
            }
            if (context.hoveredCellX() != InputContext.NO_CELL
                    && context.hoveredCellY() != InputContext.NO_CELL) {
                return Optional.of(
                        ScenarioCommands.attackMove(
                                context.tick(),
                                context.localPlayerId(),
                                selected,
                                context.hoveredCellX(),
                                context.hoveredCellY()));
            }
            return Optional.empty();
        }
        if (context.hoveredCellX() != InputContext.NO_CELL
                && context.hoveredCellY() != InputContext.NO_CELL) {
            return Optional.of(
                    ScenarioCommands.move(
                            context.tick(),
                            context.localPlayerId(),
                            selected,
                            context.hoveredCellX(),
                            context.hoveredCellY()));
        }
        return Optional.empty();
    }
}
