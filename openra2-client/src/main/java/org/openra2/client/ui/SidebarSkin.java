package org.openra2.client.ui;

import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.Rules;
import org.openra2.renderer.api.DrawPlan;

/** 侧边栏的绘制皮肤。合成演示与原版界面共用同一份 {@link SidebarSnapshot}，由实现决定图形。 */
public interface SidebarSkin {

    /**
     * 返回侧边栏宽度（像素）。
     *
     * @return 宽度，恒为正
     */
    int width();

    /**
     * 在屏幕右侧绘制侧边栏。
     *
     * @param builder 绘制计划构建器，不得为 {@code null}
     * @param left 侧边栏左边缘
     * @param height 画面高度
     * @param snapshot 状态，不得为 {@code null}
     * @throws NullPointerException 若构建器或状态为 {@code null}
     */
    void paint(DrawPlan.Builder builder, int left, int height, SidebarSnapshot snapshot);

    /**
     * 带本地页签、滚动偏移与可建造规则表的交互式侧边栏绘制入口。
     *
     * @param builder 绘制计划构建器，不得为 {@code null}
     * @param left 侧边栏左边缘
     * @param height 画面高度
     * @param snapshot 状态快照，不得为 {@code null}
     * @param state 本地侧边栏状态，不得为 {@code null}
     * @param rules 可选规则表；为 {@code null} 时按快照条目显示
     * @throws NullPointerException 若构建器、快照或状态为 {@code null}
     */
    default void paint(
            DrawPlan.Builder builder,
            int left,
            int height,
            SidebarSnapshot snapshot,
            SidebarState state,
            Rules rules) {
        Objects.requireNonNull(state, "state");
        paint(builder, left, height, snapshot);
    }

    /**
     * 按当前皮肤布局对指定屏幕坐标执行控件命中测试。
     *
     * @param left 侧边栏左边缘
     * @param height 画面高度
     * @param snapshot 状态快照，不得为 {@code null}
     * @param state 本地侧边栏状态，不得为 {@code null}
     * @param rules 可选规则表
     * @param screenX 指针屏幕 X
     * @param screenY 指针屏幕 Y
     * @return 命中控件；未命中可交互区时为空
     */
    default Optional<SidebarHit> hitTest(
            int left,
            int height,
            SidebarSnapshot snapshot,
            SidebarState state,
            Rules rules,
            float screenX,
            float screenY) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(state, "state");
        return Optional.empty();
    }

    /**
     * 返回当前激活页签在给定视口高度下的最大可滚动行数。
     *
     * @param height 画面高度
     * @param snapshot 状态快照，不得为 {@code null}
     * @param state 本地侧边栏状态，不得为 {@code null}
     * @param rules 可选规则表
     * @return 最大滚动行数，恒为非负
     */
    default int maxScrollRow(
            int height, SidebarSnapshot snapshot, SidebarState state, Rules rules) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(state, "state");
        return 0;
    }

    /**
     * 绘制全屏菜单背景与标题。
     *
     * @param builder 绘制计划构建器，不得为 {@code null}
     * @param width 画面宽度
     * @param height 画面高度
     * @throws NullPointerException 若构建器为 {@code null}
     */
    void paintMenu(DrawPlan.Builder builder, int width, int height);
}
