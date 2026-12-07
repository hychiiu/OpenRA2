package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.api.Command;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.world.BuildingPlacement;

/**
 * 战术与建筑交互指令协作者，负责执行警戒（GUARD）、出售建筑（SELL）、部署展开（DEPLOY）与建筑维修（ABILITY_REPAIR）。
 *
 * <p>通过包内契约与 {@link WorldState} 协作，避免指令分支不断膨胀到核心世界类中。
 */
final class TacticalOrderCollaborator {

    /** 每次维修指令最多恢复的生命值。 */
    static final int REPAIR_STEP_HP = 50;

    /** 禁止实例化。 */
    private TacticalOrderCollaborator() {}

    /**
     * 应用 GUARD 指令：保留自动反击状态并清空移动目的地。
     *
     * @param world 世界状态，不得为 {@code null}
     * @param command 指令，不得为 {@code null}
     */
    static void applyGuard(WorldState world, Command command) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(command, "command");
        MobileUnit unit = world.findOwnedUnit(command);
        if (unit == null) {
            return;
        }
        world.cancelReservation(unit);
        unit.clearDestination();
        unit.clearAttackTarget();
        unit.setAttackMove(true);
    }

    /**
     * 应用 SELL 指令：拆除己方存活建筑并退还建造花费的 50%。
     *
     * @param world 世界状态，不得为 {@code null}
     * @param command 指令，不得为 {@code null}
     */
    static void applySell(WorldState world, Command command) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(command, "command");
        MobileUnit unit = world.findOwnedUnit(command);
        if (unit == null) {
            return;
        }
        UnitRules unitRules = world.rules().unit(unit.typeId());
        if (!unitRules.isStructure() || unit.health() <= 0) {
            return;
        }
        world.cancelReservation(unit);
        BuildingPlacement.releaseFootprint(
                world.occupancy(), unit.occupiedX(), unit.occupiedY(), unitRules, unit.id());
        unit.clearDestination();
        unit.clearAttack();
        unit.markDead();
        int refund = unitRules.cost() / 2;
        if (refund > 0) {
            world.economy().credit(unit.ownerId(), refund);
        }
    }

    /**
     * 应用 DEPLOY 指令：在可展开单位当前占地附近将其替换为目标建筑（例如 MCV 展开为建造场）。
     *
     * @param world 世界状态，不得为 {@code null}
     * @param command 指令，不得为 {@code null}
     */
    static void applyDeploy(WorldState world, Command command) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(command, "command");
        MobileUnit unit = world.findOwnedUnit(command);
        if (unit == null || unit.health() <= 0) {
            return;
        }
        Rules rules = world.rules();
        UnitRules sourceRules = rules.unit(unit.typeId());
        int targetTypeId = SkirmishUnitRoles.deployTargetTypeId(sourceRules, rules);
        if (targetTypeId == Command.NO_TYPE) {
            return;
        }
        UnitRules targetRules = rules.unit(targetTypeId);
        if (!targetRules.isStructure()) {
            return;
        }
        int unitX = unit.occupiedX();
        int unitY = unit.occupiedY();
        world.cancelReservation(unit);
        BuildingPlacement.releaseFootprint(world.occupancy(), unitX, unitY, sourceRules, unit.id());
        int[] origin =
                findDeployOrigin(
                        world,
                        unitX,
                        unitY,
                        targetRules.footprintWidth(),
                        targetRules.footprintHeight());
        if (origin == null) {
            BuildingPlacement.occupyFootprint(
                    world.occupancy(), unitX, unitY, sourceRules, unit.id());
            return;
        }
        unit.clearDestination();
        unit.clearAttack();
        unit.markDead();
        world.spawnStructure(unit.ownerId(), targetTypeId, origin[0], origin[1]);
    }

    /**
     * 应用 ABILITY 指令：目前支持 {@link ScenarioCommands#ABILITY_REPAIR} 维修己方受损建筑。
     *
     * @param world 世界状态，不得为 {@code null}
     * @param command 指令，不得为 {@code null}
     */
    static void applyAbility(WorldState world, Command command) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(command, "command");
        if (command.typeId() != ScenarioCommands.ABILITY_REPAIR) {
            return;
        }
        MobileUnit unit = world.findOwnedUnit(command);
        if (unit == null || unit.health() <= 0) {
            return;
        }
        UnitRules unitRules = world.rules().unit(unit.typeId());
        if (!unitRules.isStructure()) {
            return;
        }
        int missing = unit.maxHealth() - unit.health();
        if (missing <= 0) {
            return;
        }
        int healAmount = missing < REPAIR_STEP_HP ? missing : REPAIR_STEP_HP;
        int cost = (healAmount + 1) / 2;
        if (cost <= 0) {
            unit.heal(healAmount);
            return;
        }
        if (world.economy().trySpend(unit.ownerId(), cost)) {
            unit.heal(healAmount);
            return;
        }
        int available = world.economy().resources(unit.ownerId());
        if (available <= 0) {
            return;
        }
        int affordableHeal = available * 2;
        if (affordableHeal > missing) {
            affordableHeal = missing;
        }
        if (world.economy().trySpend(unit.ownerId(), available)) {
            unit.heal(affordableHeal);
        }
    }

    /**
     * 在部署源单元格附近寻找可落下的建筑西北角。
     *
     * @param world 世界状态
     * @param anchorX 源单元格 X
     * @param anchorY 源单元格 Y
     * @param width 建筑宽
     * @param height 建筑高
     * @return 西北角 {@code {originX, originY}}；无合法位置时为 {@code null}
     */
    private static int[] findDeployOrigin(
            WorldState world, int anchorX, int anchorY, int width, int height) {
        if (BuildingPlacement.footprintClearAndBuildable(
                world.map(), world.occupancy(), anchorX, anchorY, width, height)) {
            return new int[] {anchorX, anchorY};
        }
        int bestX = 0;
        int bestY = 0;
        int bestScore = Integer.MAX_VALUE;
        boolean found = false;
        for (int dy = -(height - 1); dy <= 1; dy++) {
            for (int dx = -(width - 1); dx <= 1; dx++) {
                int ox = anchorX + dx;
                int oy = anchorY + dy;
                if (!BuildingPlacement.footprintClearAndBuildable(
                        world.map(), world.occupancy(), ox, oy, width, height)) {
                    continue;
                }
                int score = abs(dx) + abs(dy);
                if (!found || score < bestScore) {
                    bestX = ox;
                    bestY = oy;
                    bestScore = score;
                    found = true;
                }
            }
        }
        return found ? new int[] {bestX, bestY} : null;
    }

    /**
     * 计算非负整数绝对值。
     *
     * @param value 输入整数
     * @return 绝对值
     */
    private static int abs(int value) {
        return value < 0 ? -value : value;
    }
}
