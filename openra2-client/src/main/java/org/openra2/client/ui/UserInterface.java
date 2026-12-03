package org.openra2.client.ui;

import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.DrawPlan;

/**
 * 游戏界面契约。
 *
 * <p>实现把菜单、侧边栏和光标追加到同一份绘制计划中。正式界面必须自行绘制，不得依赖 JavaFX。
 */
public interface UserInterface {

    /**
     * 根据当前只读快照，把界面绘制项追加到构建器。
     *
     * @param view 世界快照，不得为 {@code null}
     * @param builder 绘制计划构建器，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    void contribute(WorldView view, DrawPlan.Builder builder);

    /**
     * 在没有世界快照时（例如主菜单）把界面绘制项追加到构建器。
     *
     * @param builder 绘制计划构建器，不得为 {@code null}
     * @throws NullPointerException 若 {@code builder} 为 {@code null}
     */
    void contributeMenu(DrawPlan.Builder builder);
}
