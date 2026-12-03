package org.openra2.sim.campaign;

import java.util.Objects;
import org.openra2.sim.state.MobileUnit;
import org.openra2.sim.state.WorldState;

/**
 * 消灭指定玩家全部存活单位的目标。
 *
 * <p>若判定胜负的玩家自己已经没有存活单位，则本目标失败。
 */
public final class EliminatePlayerObjective implements MissionObjective {

    private final String id;
    private final String title;
    private final int playerId;
    private final int targetPlayerId;

    /**
     * 构造目标。
     *
     * @param id 标识，不得为空白
     * @param title 标题，不得为空白
     * @param playerId 判定胜负的玩家，必须非负且不能等于目标玩家
     * @param targetPlayerId 要消灭的玩家，必须非负
     * @throws NullPointerException 若标识或标题为 {@code null}
     * @throws IllegalArgumentException 若标识或标题为空白，玩家标识为负，或两个玩家相同
     */
    public EliminatePlayerObjective(String id, String title, int playerId, int targetPlayerId) {
        this.id = requireText(id, "id");
        this.title = requireText(title, "title");
        if (playerId < 0 || targetPlayerId < 0) {
            throw new IllegalArgumentException(
                    "玩家标识必须非负: player=" + playerId + ", target=" + targetPlayerId);
        }
        if (playerId == targetPlayerId) {
            throw new IllegalArgumentException("不能以消灭自己作为目标: " + playerId);
        }
        this.playerId = playerId;
        this.targetPlayerId = targetPlayerId;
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
    public boolean isSatisfied(WorldState world) {
        Objects.requireNonNull(world, "world");
        return !hasLivingUnit(world, targetPlayerId);
    }

    @Override
    public boolean isFailed(WorldState world) {
        Objects.requireNonNull(world, "world");
        return !hasLivingUnit(world, playerId);
    }

    /**
     * 判断指定玩家是否还有存活单位。
     *
     * @param world 世界
     * @param ownerId 玩家
     * @return 若有存活单位返回 {@code true}
     */
    static boolean hasLivingUnit(WorldState world, int ownerId) {
        for (int i = 0; i < world.units().size(); i++) {
            MobileUnit unit = world.units().get(i);
            if (unit.ownerId() == ownerId && unit.isAlive()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 校验非空白文本。
     *
     * @param value 文本
     * @param name 字段名
     * @return 原文本
     */
    static String requireText(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " 不能为空白");
        }
        return value;
    }
}
