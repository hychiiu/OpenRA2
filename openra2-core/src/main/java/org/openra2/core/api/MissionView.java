package org.openra2.core.api;

/**
 * 当前对局绑定的任务在快照中的只读状态。
 *
 * <p>没有任务时 {@link #present()} 为 {@code false}，{@link #status()} 为 {@link MissionStatus#NONE}。
 */
public interface MissionView {

    /**
     * 判断是否绑定了任务。
     *
     * @return 若已绑定返回 {@code true}
     */
    boolean present();

    /**
     * 返回任务标识；未绑定任务时为空字符串。
     *
     * @return 标识，永不为 {@code null}
     */
    String id();

    /**
     * 返回任务标题；未绑定任务时为空字符串。
     *
     * @return 标题，永不为 {@code null}
     */
    String title();

    /**
     * 返回胜负状态。
     *
     * @return 状态，永不为 {@code null}
     */
    MissionStatus status();

    /**
     * 返回目标数量。
     *
     * @return 数量，恒为非负
     */
    int objectiveCount();

    /**
     * 返回指定下标的目标。
     *
     * @param index 下标
     * @return 目标，永不为 {@code null}
     * @throws IllegalArgumentException 若下标越界
     */
    ObjectiveView objective(int index);
}
