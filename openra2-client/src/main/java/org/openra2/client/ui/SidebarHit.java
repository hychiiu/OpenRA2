package org.openra2.client.ui;

import java.util.Objects;

/** 侧边栏屏幕坐标命中的交互控件结果。 */
public sealed interface SidebarHit
        permits SidebarHit.Tab,
                SidebarHit.RepairButton,
                SidebarHit.SellButton,
                SidebarHit.ScrollUp,
                SidebarHit.ScrollDown,
                SidebarHit.Cameo {

    /**
     * 命中四个生产分类页签之一。
     *
     * @param tab 命中的页签，不得为 {@code null}
     */
    record Tab(SidebarTab tab) implements SidebarHit {

        /** 校验页签非空。 */
        public Tab {
            Objects.requireNonNull(tab, "tab");
        }
    }

    /** 命中修理切换按钮。 */
    record RepairButton() implements SidebarHit {}

    /** 命中出售建筑切换按钮。 */
    record SellButton() implements SidebarHit {}

    /** 命中图标列表向上滚动按钮。 */
    record ScrollUp() implements SidebarHit {}

    /** 命中图标列表向下滚动按钮。 */
    record ScrollDown() implements SidebarHit {}

    /**
     * 命中一个单位或建筑生产图标槽位。
     *
     * @param typeId 对应的规则单位/建筑类型标识
     */
    record Cameo(int typeId) implements SidebarHit {}
}
