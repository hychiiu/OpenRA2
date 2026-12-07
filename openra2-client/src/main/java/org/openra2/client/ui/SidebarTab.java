package org.openra2.client.ui;

import java.util.Locale;
import java.util.Objects;
import org.openra2.core.api.UnitRules;
import org.openra2.sim.state.SkirmishUnitRoles;

/** 侧边栏四分栏页签分类（建筑、防御、步兵、载具）。 */
public enum SidebarTab {

    /** 生产类与基础设施建筑（{@code tab00}）。 */
    STRUCTURES(0, "BLDG"),

    /** 防御建筑与炮塔（{@code tab01}）。 */
    DEFENSES(1, "DEF"),

    /** 步兵单位（{@code tab02}）。 */
    INFANTRY(2, "INF"),

    /** 地面载具与矿车（{@code tab03}）。 */
    VEHICLES(3, "VEH");

    private final int index;
    private final String label;

    SidebarTab(int index, String label) {
        this.index = index;
        this.label = label;
    }

    /**
     * 返回页签在侧边栏中的顺序下标（{@code 0..3}）。
     *
     * @return 页签下标
     */
    public int index() {
        return index;
    }

    /**
     * 返回简短的合成文字标签。
     *
     * @return 大写标签，永不为 {@code null}
     */
    public String label() {
        return label;
    }

    /**
     * 按顺序下标返回对应页签。
     *
     * @param index 页签下标（{@code 0..3}）
     * @return 对应页签，永不为 {@code null}
     * @throws IllegalArgumentException 若下标不在 {@code [0, 3]}
     */
    public static SidebarTab fromIndex(int index) {
        for (SidebarTab tab : values()) {
            if (tab.index == index) {
                return tab;
            }
        }
        throw new IllegalArgumentException("侧边栏页签下标越界: " + index);
    }

    /**
     * 根据单位规则将其归入所属侧边栏页签。
     *
     * @param unitRules 单位规则，不得为 {@code null}
     * @return 所属页签，永不为 {@code null}
     * @throws NullPointerException 若 {@code unitRules} 为 {@code null}
     */
    public static SidebarTab classify(UnitRules unitRules) {
        Objects.requireNonNull(unitRules, "unitRules");
        if (SkirmishUnitRoles.isDefenseStructure(unitRules)) {
            return DEFENSES;
        }
        if (unitRules.isStructure()) {
            return STRUCTURES;
        }
        if (SkirmishUnitRoles.isHarvester(unitRules) || SkirmishUnitRoles.isMcv(unitRules)) {
            return VEHICLES;
        }
        String id = unitRules.logicalId().toLowerCase(Locale.ROOT);
        if (id.contains("tnk")
                || id.contains("tank")
                || id.contains("apc")
                || id.contains("ifv")
                || id.contains("fv")
                || id.contains("sref")
                || id.contains("bfrt")
                || id.contains("dron")
                || id.contains("truck")
                || id.contains("veh")
                || id.contains("art")) {
            return VEHICLES;
        }
        return INFANTRY;
    }
}
