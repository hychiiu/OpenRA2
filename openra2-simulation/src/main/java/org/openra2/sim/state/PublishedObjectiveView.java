package org.openra2.sim.state;

import java.util.Objects;

/** 一份发布后不再改变的任务目标快照。 */
public final class PublishedObjectiveView implements org.openra2.core.api.ObjectiveView {

    private final String id;
    private final String title;
    private final boolean satisfied;
    private final boolean failed;

    /**
     * 构造目标快照。
     *
     * @param id 标识，不得为 {@code null}
     * @param title 标题，不得为 {@code null}
     * @param satisfied 是否达成
     * @param failed 是否失败
     * @throws NullPointerException 若标识或标题为 {@code null}
     */
    public PublishedObjectiveView(String id, String title, boolean satisfied, boolean failed) {
        this.id = Objects.requireNonNull(id, "id");
        this.title = Objects.requireNonNull(title, "title");
        this.satisfied = satisfied;
        this.failed = failed;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String title() {
        return title;
    }

    @Override
    public boolean satisfied() {
        return satisfied;
    }

    @Override
    public boolean failed() {
        return failed;
    }
}
