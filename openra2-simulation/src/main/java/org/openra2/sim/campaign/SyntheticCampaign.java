package org.openra2.sim.campaign;

import java.util.List;
import java.util.Objects;

/** 一组不可变的合成任务。 */
public final class SyntheticCampaign implements Campaign {

    private final String id;
    private final String title;
    private final Mission[] missions;

    /**
     * 构造战役。
     *
     * @param id 标识，不得为空白
     * @param title 标题，不得为空白
     * @param missions 任务列表，不得为空
     * @throws NullPointerException 若必选参数为 {@code null}
     * @throws IllegalArgumentException 若标识或标题为空白，或没有任务
     */
    public SyntheticCampaign(String id, String title, List<Mission> missions) {
        this.id = EliminatePlayerObjective.requireText(id, "id");
        this.title = EliminatePlayerObjective.requireText(title, "title");
        Objects.requireNonNull(missions, "missions");
        if (missions.isEmpty()) {
            throw new IllegalArgumentException("战役至少要有一条任务");
        }
        Mission[] copy = new Mission[missions.size()];
        for (int i = 0; i < missions.size(); i++) {
            copy[i] = Objects.requireNonNull(missions.get(i), "mission");
        }
        this.missions = copy;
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
    public int missionCount() {
        return missions.length;
    }

    @Override
    public Mission mission(int index) {
        if (index < 0 || index >= missions.length) {
            throw new IllegalArgumentException("任务下标越界: " + index);
        }
        return missions[index];
    }
}
