package org.openra2.sim.campaign;

import java.util.List;
import org.openra2.sim.scenario.SyntheticRules;
import org.openra2.sim.scenario.SyntheticWorldSpec;

/**
 * 本仓库自有的合成战役与任务工厂。
 *
 * <p>地图和规则都是合成数据，不读取原版战役或 INI。
 */
public final class SyntheticCampaigns {

    /** 训练战役标识。 */
    public static final String TRAINING_ID = "synthetic-training";

    /** 歼灭任务标识。 */
    public static final String FIRST_STRIKE_ID = "first-strike";

    /** 到达任务标识。 */
    public static final String RECON_ID = "recon";

    /** 侦察任务的目标单元格 X。 */
    public static final int RECON_CELL_X = 3;

    /** 侦察任务的目标单元格 Y。 */
    public static final int RECON_CELL_Y = 3;

    private SyntheticCampaigns() {}

    /**
     * 返回包含歼灭与到达两条任务的合成训练战役。
     *
     * @return 战役，永不为 {@code null}
     */
    public static Campaign training() {
        return new SyntheticCampaign(
                TRAINING_ID, "SYNTHETIC TRAINING", List.of(firstStrike(), recon()));
    }

    /**
     * 返回「消灭全部敌军」任务，使用即时命中的合成对射规则。
     *
     * @return 任务，永不为 {@code null}
     */
    public static Mission firstStrike() {
        return new SyntheticMission(
                FIRST_STRIKE_ID,
                "FIRST STRIKE",
                SyntheticWorldSpec.twoPlayers(),
                SyntheticRules.instantCombat(),
                0,
                List.of(new EliminatePlayerObjective("eliminate-enemy", "ELIMINATE ENEMY", 0, 1)));
    }

    /**
     * 返回「到达指定单元格」任务。
     *
     * @return 任务，永不为 {@code null}
     */
    public static Mission recon() {
        return new SyntheticMission(
                RECON_ID,
                "RECON",
                SyntheticWorldSpec.standard(),
                SyntheticRules.standard(),
                0,
                List.of(
                        new ReachCellObjective(
                                "reach-waypoint",
                                "REACH WAYPOINT",
                                0,
                                RECON_CELL_X,
                                RECON_CELL_Y)));
    }
}
