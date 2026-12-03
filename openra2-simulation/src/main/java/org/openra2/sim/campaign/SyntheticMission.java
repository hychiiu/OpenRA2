package org.openra2.sim.campaign;

import java.util.List;
import java.util.Objects;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldSpec;

/** 一条不可变的合成任务。 */
public final class SyntheticMission implements Mission {

    private final String id;
    private final String title;
    private final WorldSpec worldSpec;
    private final Rules rules;
    private final int playerId;
    private final MissionObjective[] objectives;

    /**
     * 构造任务。
     *
     * @param id 标识，不得为空白
     * @param title 标题，不得为空白
     * @param worldSpec 世界规格，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @param playerId 判定胜负的玩家，必须非负
     * @param objectives 目标列表，不得为空
     * @throws NullPointerException 若必选参数为 {@code null}
     * @throws IllegalArgumentException 若标识或标题为空白，玩家标识为负，或没有目标
     */
    public SyntheticMission(
            String id,
            String title,
            WorldSpec worldSpec,
            Rules rules,
            int playerId,
            List<MissionObjective> objectives) {
        this.id = EliminatePlayerObjective.requireText(id, "id");
        this.title = EliminatePlayerObjective.requireText(title, "title");
        this.worldSpec = Objects.requireNonNull(worldSpec, "worldSpec");
        this.rules = Objects.requireNonNull(rules, "rules");
        if (playerId < 0) {
            throw new IllegalArgumentException("玩家标识必须非负: " + playerId);
        }
        this.playerId = playerId;
        Objects.requireNonNull(objectives, "objectives");
        if (objectives.isEmpty()) {
            throw new IllegalArgumentException("任务至少要有一个目标");
        }
        MissionObjective[] copy = new MissionObjective[objectives.size()];
        for (int i = 0; i < objectives.size(); i++) {
            copy[i] = Objects.requireNonNull(objectives.get(i), "objective");
        }
        this.objectives = copy;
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
    public WorldSpec worldSpec() {
        return worldSpec;
    }

    @Override
    public Rules rules() {
        return rules;
    }

    @Override
    public int playerId() {
        return playerId;
    }

    @Override
    public int objectiveCount() {
        return objectives.length;
    }

    @Override
    public MissionObjective objective(int index) {
        if (index < 0 || index >= objectives.length) {
            throw new IllegalArgumentException("目标下标越界: " + index);
        }
        return objectives[index];
    }
}
