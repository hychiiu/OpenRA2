package org.openra2.core.api;

/** 单个任务目标在快照中的只读状态。 */
public interface ObjectiveView {

    /**
     * 返回目标标识。
     *
     * @return 标识，永不为 {@code null}
     */
    String id();

    /**
     * 返回目标标题。
     *
     * @return 标题，永不为 {@code null}
     */
    String title();

    /**
     * 判断目标是否已经达成。
     *
     * @return 若已达成返回 {@code true}
     */
    boolean satisfied();

    /**
     * 判断目标是否已经失败。
     *
     * @return 若已失败返回 {@code true}
     */
    boolean failed();
}
