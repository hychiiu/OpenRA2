package org.openra2.client.ui;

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
     * 绘制全屏菜单背景与标题。
     *
     * @param builder 绘制计划构建器，不得为 {@code null}
     * @param width 画面宽度
     * @param height 画面高度
     * @throws NullPointerException 若构建器为 {@code null}
     */
    void paintMenu(DrawPlan.Builder builder, int width, int height);
}
