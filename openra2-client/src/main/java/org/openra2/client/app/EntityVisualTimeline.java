package org.openra2.client.app;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.scene.EntityAnimContext;

/** 维护客户端视觉时间线的轻量追踪器：记录新建造建筑的出现时刻（用于播完一次性建造动画），以及机动单位当前连续行进的起止时间。 */
public final class EntityVisualTimeline implements EntityAnimContext {

    private final Set<Integer> knownEntities = new HashSet<>();
    private final Map<Integer, Double> buildupStartSeconds = new HashMap<>();
    private final Map<Integer, Double> moveStartSeconds = new HashMap<>();
    private final Set<Integer> scratchLiveIds = new HashSet<>();
    private double currentElapsedSeconds;

    /** 构造空白视觉时间线。 */
    public EntityVisualTimeline() {}

    /**
     * 用开局首帧快照初始化已知实体集合，使地图预置基地车/起始建筑直接呈现完工姿态而不再重播建造展开动画。
     *
     * @param initialView 初始世界快照，不得为 {@code null}
     * @throws NullPointerException 若 {@code initialView} 为 {@code null}
     */
    public void seed(WorldView initialView) {
        Objects.requireNonNull(initialView, "initialView");
        int[] ids = initialView.entityIds();
        for (int i = 0; i < ids.length; i++) {
            EntityView entity = initialView.entity(ids[i]);
            if (entity.isAlive()) {
                knownEntities.add(ids[i]);
            }
        }
    }

    /**
     * 每帧按最新逻辑快照与客户端运行秒数刷新实体出现时间表与行进态状态。
     *
     * @param current 当前世界快照，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @param elapsedSeconds 客户端渲染累计经过秒数
     * @throws NullPointerException 若 {@code current} 或 {@code rules} 为 {@code null}
     */
    public void sync(WorldView current, Rules rules, double elapsedSeconds) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(rules, "rules");
        this.currentElapsedSeconds = Math.max(0.0, elapsedSeconds);
        scratchLiveIds.clear();
        int[] ids = current.entityIds();
        for (int i = 0; i < ids.length; i++) {
            int id = ids[i];
            EntityView entity = current.entity(id);
            if (!entity.isAlive()) {
                continue;
            }
            scratchLiveIds.add(id);
            if (knownEntities.add(id)) {
                int typeId = entity.typeId();
                if (rules.hasUnit(typeId) && rules.unit(typeId).isStructure()) {
                    buildupStartSeconds.put(id, this.currentElapsedSeconds);
                }
            }
        }
        pruneDead(knownEntities, scratchLiveIds);
        pruneDead(buildupStartSeconds.keySet(), scratchLiveIds);
        pruneDead(moveStartSeconds.keySet(), scratchLiveIds);
    }

    @Override
    public double buildupElapsedSeconds(int entityId, double durationSeconds) {
        Double startedAt = buildupStartSeconds.get(entityId);
        if (startedAt == null) {
            return -1.0;
        }
        double elapsed = currentElapsedSeconds - startedAt;
        if (elapsed < 0.0 || elapsed >= durationSeconds) {
            buildupStartSeconds.remove(entityId);
            return -1.0;
        }
        return elapsed;
    }

    @Override
    public double unitAnimSeconds(int entityId, boolean moving) {
        if (!moving) {
            moveStartSeconds.remove(entityId);
            return 0.0;
        }
        Double startedAt = moveStartSeconds.get(entityId);
        if (startedAt == null) {
            moveStartSeconds.put(entityId, currentElapsedSeconds);
            return 0.0;
        }
        return Math.max(0.0, currentElapsedSeconds - startedAt);
    }

    /** 从集合中移除已死亡或消失的实体键。 */
    private static void pruneDead(Set<Integer> tracked, Set<Integer> liveIds) {
        Iterator<Integer> iterator = tracked.iterator();
        while (iterator.hasNext()) {
            if (!liveIds.contains(iterator.next())) {
                iterator.remove();
            }
        }
    }
}
