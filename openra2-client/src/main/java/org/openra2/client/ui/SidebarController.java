package org.openra2.client.ui;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.openra2.client.app.KeyCodes;
import org.openra2.client.app.RealtimeGameSession;
import org.openra2.client.app.WindowInputEvent;
import org.openra2.core.api.PlacementQueueView;
import org.openra2.core.api.WorldView;
import org.openra2.sim.scenario.ScenarioCommands;

/**
 * 侧边栏交互控制器：把发生在右侧栏区域内的鼠标点击分派给页签切换、滚动条、修理/出售切换以及 {@link ScenarioCommands} 建造/取消命令。
 *
 * <p>位于侧边栏边界之外的事件将直接返回 {@code false} 交由世界战术输入控制器处理。
 */
public final class SidebarController {

    private final SnapshotUserInterface ui;

    /**
     * 构造侧边栏交互控制器。
     *
     * @param ui 持有皮肤、规则表与共享本地状态的用户界面，不得为 {@code null}
     * @throws NullPointerException 若 {@code ui} 为 {@code null}
     */
    public SidebarController(SnapshotUserInterface ui) {
        this.ui = Objects.requireNonNull(ui, "ui");
    }

    /**
     * 处理一条桌面输入事件；若事件坐标落在侧边栏矩形内，则由侧边栏消费。
     *
     * @param event 输入事件，不得为 {@code null}
     * @param current 当前世界只读快照，不得为 {@code null}
     * @param commandSink 模拟指令接收端，不得为 {@code null}
     * @return 若事件属于侧边栏区域返回 {@code true}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public boolean handle(
            WindowInputEvent event,
            WorldView current,
            Consumer<RealtimeGameSession.CommandFactory> commandSink) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(commandSink, "commandSink");
        if (!(event instanceof WindowInputEvent.MouseButton button)) {
            return false;
        }
        int sidebarLeft = ui.sidebarLeft();
        if (button.x() < sidebarLeft
                || button.x() >= ui.width()
                || button.y() < 0.0f
                || button.y() >= ui.height()) {
            return false;
        }
        if (!button.pressed()) {
            return true;
        }
        int localPlayerId = ui.localPlayerId();
        SidebarState state = ui.sidebarState();
        Optional<SidebarHit> maybeHit = ui.hitTest(current, button.x(), button.y());
        if (button.button() == KeyCodes.MOUSE_LEFT) {
            if (maybeHit.isEmpty()) {
                return true;
            }
            handleLeftHit(maybeHit.get(), current, state, localPlayerId, commandSink);
            return true;
        }
        if (button.button() == KeyCodes.MOUSE_RIGHT) {
            handleRightHit(maybeHit, state, localPlayerId, commandSink);
            return true;
        }
        return true;
    }

    /** 分派左键命中的页签、按钮、滚动条或建造图标。 */
    private void handleLeftHit(
            SidebarHit hit,
            WorldView current,
            SidebarState state,
            int localPlayerId,
            Consumer<RealtimeGameSession.CommandFactory> commandSink) {
        switch (hit) {
            case SidebarHit.Tab tab -> state.setActiveTab(tab.tab());
            case SidebarHit.RepairButton ignored -> state.toggleRepairMode();
            case SidebarHit.SellButton ignored -> state.toggleSellMode();
            case SidebarHit.ScrollUp ignored -> state.scrollBy(-1, ui.maxScrollRow(current));
            case SidebarHit.ScrollDown ignored -> state.scrollBy(1, ui.maxScrollRow(current));
            case SidebarHit.Cameo cameo -> {
                int typeId = cameo.typeId();
                if (hasReadyPlacement(current, localPlayerId, typeId)) {
                    state.startPlacing(typeId);
                } else if (ui.rules() == null || ui.rules().hasUnit(typeId)) {
                    commandSink.accept(
                            tick -> ScenarioCommands.produce(tick, localPlayerId, typeId, 1));
                }
            }
        }
    }

    /** 分派右键点击：取消待放置预览或退订队列中的对应生产项。 */
    private static void handleRightHit(
            Optional<SidebarHit> maybeHit,
            SidebarState state,
            int localPlayerId,
            Consumer<RealtimeGameSession.CommandFactory> commandSink) {
        if (maybeHit.isPresent() && maybeHit.get() instanceof SidebarHit.Cameo cameo) {
            int typeId = cameo.typeId();
            if (state.placingTypeId() == typeId) {
                state.clearActionModes();
                return;
            }
            commandSink.accept(
                    tick -> ScenarioCommands.cancelProduction(tick, localPlayerId, typeId));
            return;
        }
        state.clearActionModes();
    }

    /** 判断本地玩家待放置队列中是否存在已完成等待落成的指定建筑类型。 */
    private static boolean hasReadyPlacement(WorldView current, int localPlayerId, int typeId) {
        if (localPlayerId < 0 || localPlayerId >= current.playerCount()) {
            return false;
        }
        PlacementQueueView ready = current.placement(localPlayerId);
        for (int i = 0; i < ready.size(); i++) {
            if (ready.typeId(i) == typeId) {
                return true;
            }
        }
        return false;
    }
}
