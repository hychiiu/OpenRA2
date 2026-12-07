package org.openra2.client.ui;

import java.util.Objects;
import org.openra2.core.api.Command;
import org.openra2.core.api.PlacementQueueView;
import org.openra2.core.api.WorldView;

/**
 * 侧边栏在客户端本地的可变交互状态，包含当前激活页签、各页签滚动偏移以及出售/修理/建筑放置交互模式。
 *
 * <p>本类纯粹属于本地表现与交互状态，不写入确定性模拟快照。
 */
public final class SidebarState {

    private SidebarTab activeTab = SidebarTab.STRUCTURES;
    private final int[] scrollRows = new int[SidebarTab.values().length];
    private boolean sellMode;
    private boolean repairMode;
    private int placingTypeId = Command.NO_TYPE;

    /** 构造默认侧边栏状态（激活建筑页签、无模式）。 */
    public SidebarState() {}

    /**
     * 返回当前激活页签。
     *
     * @return 激活页签，永不为 {@code null}
     */
    public SidebarTab activeTab() {
        return activeTab;
    }

    /**
     * 切换当前激活页签，并清除跨页签不再适用时的滚动边界假设。
     *
     * @param activeTab 新页签，不得为 {@code null}
     * @throws NullPointerException 若 {@code activeTab} 为 {@code null}
     */
    public void setActiveTab(SidebarTab activeTab) {
        this.activeTab = Objects.requireNonNull(activeTab, "activeTab");
    }

    /**
     * 返回当前激活页签的行滚动偏移（从 0 起）。
     *
     * @return 滚动行偏移
     */
    public int scrollRow() {
        return scrollRows[activeTab.index()];
    }

    /**
     * 按增量滚动当前页签并钳制到 {@code [0, maxScrollRow]}。
     *
     * @param deltaRows 滚动行数增量（负为上滚、正为下滚）
     * @param maxScrollRow 最大允许滚动行
     */
    public void scrollBy(int deltaRows, int maxScrollRow) {
        int next = scrollRows[activeTab.index()] + deltaRows;
        scrollRows[activeTab.index()] = clampScroll(next, maxScrollRow);
    }

    /**
     * 将当前页签的滚动偏移钳制到允许上限之内。
     *
     * @param maxScrollRow 最大允许滚动行
     */
    public void clampScroll(int maxScrollRow) {
        scrollRows[activeTab.index()] = clampScroll(scrollRows[activeTab.index()], maxScrollRow);
    }

    /**
     * 判断当前是否处于出售建筑光标模式。
     *
     * @return 若处于出售模式返回 {@code true}
     */
    public boolean isSellMode() {
        return sellMode;
    }

    /** 切换出售建筑模式；开启时会互斥地关闭修理与放置模式。 */
    public void toggleSellMode() {
        boolean next = !sellMode;
        clearActionModes();
        sellMode = next;
    }

    /**
     * 判断当前是否处于维修建筑光标模式。
     *
     * @return 若处于维修模式返回 {@code true}
     */
    public boolean isRepairMode() {
        return repairMode;
    }

    /** 切换维修建筑模式；开启时会互斥地关闭出售与放置模式。 */
    public void toggleRepairMode() {
        boolean next = !repairMode;
        clearActionModes();
        repairMode = next;
    }

    /**
     * 返回当前待放置到地图上的建筑类型标识；未处于放置模式时为 {@link Command#NO_TYPE}。
     *
     * @return 类型标识或 {@link Command#NO_TYPE}
     */
    public int placingTypeId() {
        return placingTypeId;
    }

    /**
     * 判断当前是否正处于建筑放置预览模式。
     *
     * @return 若有待放置建筑返回 {@code true}
     */
    public boolean isPlacing() {
        return placingTypeId != Command.NO_TYPE;
    }

    /**
     * 进入指定建筑类型的地图放置预览模式，并互斥地关闭修理与出售模式。
     *
     * @param typeId 建筑类型标识（或 {@link Command#NO_TYPE} 清空）
     */
    public void startPlacing(int typeId) {
        clearActionModes();
        this.placingTypeId = typeId < 0 ? Command.NO_TYPE : typeId;
    }

    /**
     * 判断当前是否处于出售、修理或放置任意交互模式之一。
     *
     * @return 若任一模式激活返回 {@code true}
     */
    public boolean hasActionMode() {
        return sellMode || repairMode || placingTypeId != Command.NO_TYPE;
    }

    /** 清除出售、修理与待放置建筑模式。 */
    public void clearActionModes() {
        this.sellMode = false;
        this.repairMode = false;
        this.placingTypeId = Command.NO_TYPE;
    }

    /**
     * 根据最新只读模拟快照同步待放置状态；若该建筑已落成或被消耗则自动退出放置模式。
     *
     * @param view 世界只读快照，不得为 {@code null}
     * @param localPlayerId 本地玩家标识
     * @throws NullPointerException 若 {@code view} 为 {@code null}
     */
    public void syncWithSnapshot(WorldView view, int localPlayerId) {
        Objects.requireNonNull(view, "view");
        if (placingTypeId == Command.NO_TYPE) {
            return;
        }
        if (localPlayerId < 0 || localPlayerId >= view.playerCount()) {
            placingTypeId = Command.NO_TYPE;
            return;
        }
        PlacementQueueView ready = view.placement(localPlayerId);
        for (int i = 0; i < ready.size(); i++) {
            if (ready.typeId(i) == placingTypeId) {
                return;
            }
        }
        placingTypeId = Command.NO_TYPE;
    }

    /** 把行下标钳制到非负最大上限以内。 */
    private static int clampScroll(int value, int maxScrollRow) {
        int upper = maxScrollRow < 0 ? 0 : maxScrollRow;
        if (value < 0) {
            return 0;
        }
        if (value > upper) {
            return upper;
        }
        return value;
    }
}
