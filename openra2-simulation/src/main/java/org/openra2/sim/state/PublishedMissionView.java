package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.api.MissionStatus;
import org.openra2.core.api.MissionView;
import org.openra2.core.api.ObjectiveView;

/** 一份发布后不再改变的任务快照。 */
public final class PublishedMissionView implements MissionView {

    private static final PublishedMissionView ABSENT =
            new PublishedMissionView(
                    false, "", "", MissionStatus.NONE, new PublishedObjectiveView[0]);

    private final boolean present;
    private final String id;
    private final String title;
    private final MissionStatus status;
    private final PublishedObjectiveView[] objectives;

    /**
     * 返回未绑定任务的空视图。
     *
     * @return 空视图，永不为 {@code null}
     */
    public static PublishedMissionView absent() {
        return ABSENT;
    }

    /**
     * 构造任务快照。
     *
     * @param present 是否绑定了任务
     * @param id 标识，不得为 {@code null}
     * @param title 标题，不得为 {@code null}
     * @param status 状态，不得为 {@code null}
     * @param objectives 目标，不得为 {@code null}
     * @throws NullPointerException 若标识、标题、状态或目标数组为 {@code null}
     */
    public PublishedMissionView(
            boolean present,
            String id,
            String title,
            MissionStatus status,
            PublishedObjectiveView[] objectives) {
        this.present = present;
        this.id = Objects.requireNonNull(id, "id");
        this.title = Objects.requireNonNull(title, "title");
        this.status = Objects.requireNonNull(status, "status");
        Objects.requireNonNull(objectives, "objectives");
        this.objectives = new PublishedObjectiveView[objectives.length];
        for (int i = 0; i < objectives.length; i++) {
            this.objectives[i] = Objects.requireNonNull(objectives[i], "objective");
        }
    }

    @Override
    public boolean present() {
        return present;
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
    public MissionStatus status() {
        return status;
    }

    @Override
    public int objectiveCount() {
        return objectives.length;
    }

    @Override
    public ObjectiveView objective(int index) {
        if (index < 0 || index >= objectives.length) {
            throw new IllegalArgumentException("目标下标越界: " + index);
        }
        return objectives[index];
    }
}
