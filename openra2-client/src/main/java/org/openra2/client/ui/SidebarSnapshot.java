package org.openra2.client.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.MissionView;
import org.openra2.core.api.PlacementQueueView;
import org.openra2.core.api.PlayerEconomyView;
import org.openra2.core.api.ProductionJobView;
import org.openra2.core.api.ProductionQueueView;
import org.openra2.core.api.WorldView;

/**
 * 从一份只读快照提取的侧边栏状态，供合成或原版皮肤绘制。
 *
 * <p>本对象在构造时复制队列和图标表，之后不再回读 {@link WorldView}。
 */
public final class SidebarSnapshot {

    private final boolean economyPresent;
    private final int credits;
    private final int powerSupplied;
    private final int powerConsumed;
    private final List<QueueItem> queue;
    private final List<Integer> readyTypeIds;
    private final List<Integer> displayedTypeIds;
    private final Optional<SelectedUnit> selected;
    private final Optional<MissionSummary> mission;
    private final Map<Integer, AssetId> cameosByType;

    /**
     * 从快照构造侧边栏状态。
     *
     * @param view 世界快照，不得为 {@code null}
     * @param localPlayerId 本地玩家标识
     * @param selectedEntityId 选中实体标识；未选中时为负
     * @param cameosByType 类型到生产图标精灵的映射，不得为 {@code null}
     * @return 状态，永不为 {@code null}
     * @throws NullPointerException 若快照或图标表为 {@code null}
     */
    public static SidebarSnapshot from(
            WorldView view,
            int localPlayerId,
            int selectedEntityId,
            Map<Integer, AssetId> cameosByType) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(cameosByType, "cameosByType");
        LinkedHashMap<Integer, AssetId> cameos = new LinkedHashMap<>();
        for (Map.Entry<Integer, AssetId> entry : cameosByType.entrySet()) {
            cameos.put(entry.getKey(), Objects.requireNonNull(entry.getValue(), "cameo"));
        }
        boolean economyPresent = localPlayerId >= 0 && localPlayerId < view.playerCount();
        int credits = 0;
        int supplied = 0;
        int consumed = 0;
        List<QueueItem> queue = new ArrayList<>();
        List<Integer> ready = new ArrayList<>();
        List<Integer> displayed = new ArrayList<>();
        if (economyPresent) {
            PlayerEconomyView economy = view.economy(localPlayerId);
            credits = economy.resources();
            supplied = economy.powerSupplied();
            consumed = economy.powerConsumed();
            ProductionQueueView production = view.production(localPlayerId);
            for (int i = 0; i < production.size(); i++) {
                ProductionJobView job = production.job(i);
                queue.add(new QueueItem(job.typeId(), job.remainingTicks()));
                appendUnique(displayed, job.typeId());
            }
            PlacementQueueView placement = view.placement(localPlayerId);
            for (int i = 0; i < placement.size(); i++) {
                int typeId = placement.typeId(i);
                ready.add(typeId);
                appendUnique(displayed, typeId);
            }
        }
        int[] entityIds = view.entityIds();
        for (int i = 0; i < entityIds.length; i++) {
            EntityView entity = view.entity(entityIds[i]);
            if (economyPresent && entity.ownerId() != localPlayerId) {
                continue;
            }
            appendUnique(displayed, entity.typeId());
        }
        Optional<SelectedUnit> selected = Optional.empty();
        if (selectedEntityId >= 0) {
            for (int i = 0; i < entityIds.length; i++) {
                if (entityIds[i] != selectedEntityId) {
                    continue;
                }
                EntityView entity = view.entity(selectedEntityId);
                selected =
                        Optional.of(
                                new SelectedUnit(
                                        entity.id(),
                                        entity.typeId(),
                                        entity.health(),
                                        entity.maxHealth(),
                                        entity.footprintWidth(),
                                        entity.footprintHeight()));
                break;
            }
        }
        Optional<MissionSummary> mission = Optional.empty();
        MissionView missionView = view.mission();
        if (missionView.present()) {
            boolean done = false;
            if (missionView.objectiveCount() > 0) {
                done = missionView.objective(0).satisfied();
            }
            mission = Optional.of(new MissionSummary(missionView.status().name(), done));
        }
        return new SidebarSnapshot(
                economyPresent,
                credits,
                supplied,
                consumed,
                List.copyOf(queue),
                List.copyOf(ready),
                List.copyOf(displayed),
                selected,
                mission,
                Map.copyOf(cameos));
    }

    private SidebarSnapshot(
            boolean economyPresent,
            int credits,
            int powerSupplied,
            int powerConsumed,
            List<QueueItem> queue,
            List<Integer> readyTypeIds,
            List<Integer> displayedTypeIds,
            Optional<SelectedUnit> selected,
            Optional<MissionSummary> mission,
            Map<Integer, AssetId> cameosByType) {
        this.economyPresent = economyPresent;
        this.credits = credits;
        this.powerSupplied = powerSupplied;
        this.powerConsumed = powerConsumed;
        this.queue = queue;
        this.readyTypeIds = readyTypeIds;
        this.displayedTypeIds = displayedTypeIds;
        this.selected = selected;
        this.mission = mission;
        this.cameosByType = cameosByType;
    }

    /**
     * 判断快照是否包含本地玩家的经济数据。
     *
     * @return 若存在返回 {@code true}
     */
    public boolean economyPresent() {
        return economyPresent;
    }

    /**
     * 返回当前资源数。
     *
     * @return 资源，没有经济数据时为 0
     */
    public int credits() {
        return credits;
    }

    /**
     * 返回供电量。
     *
     * @return 供电
     */
    public int powerSupplied() {
        return powerSupplied;
    }

    /**
     * 返回耗电量。
     *
     * @return 耗电
     */
    public int powerConsumed() {
        return powerConsumed;
    }

    /**
     * 返回生产队列副本。
     *
     * @return 队列，永不为 {@code null}
     */
    public List<QueueItem> queue() {
        return queue;
    }

    /**
     * 返回待放置类型标识。
     *
     * @return 类型列表，永不为 {@code null}
     */
    public List<Integer> readyTypeIds() {
        return readyTypeIds;
    }

    /**
     * 返回侧边栏应展示图标的类型，顺序为队列、待放置、再为本玩家已有单位。
     *
     * @return 类型列表，永不为 {@code null}
     */
    public List<Integer> displayedTypeIds() {
        return displayedTypeIds;
    }

    /**
     * 返回当前选中单位。
     *
     * @return 选中单位；未选中时为空
     */
    public Optional<SelectedUnit> selected() {
        return selected;
    }

    /**
     * 返回任务摘要。
     *
     * @return 摘要；没有任务时为空
     */
    public Optional<MissionSummary> mission() {
        return mission;
    }

    /**
     * 查找类型对应的生产图标精灵。
     *
     * @param typeId 类型标识
     * @return 精灵标识；没有时为空
     */
    public Optional<AssetId> cameoFor(int typeId) {
        return Optional.ofNullable(cameosByType.get(typeId));
    }

    /**
     * 生产队列中的一项。
     *
     * @param typeId 类型标识
     * @param remainingTicks 剩余逻辑帧
     */
    public record QueueItem(int typeId, int remainingTicks) {}

    /**
     * 选中单位的简要状态。
     *
     * @param entityId 实体标识
     * @param typeId 类型标识
     * @param health 当前生命值
     * @param maxHealth 生命上限
     * @param footprintWidth 占地宽
     * @param footprintHeight 占地高
     */
    public record SelectedUnit(
            int entityId,
            int typeId,
            int health,
            int maxHealth,
            int footprintWidth,
            int footprintHeight) {}

    /**
     * 任务状态摘要。
     *
     * @param statusName 状态枚举名
     * @param firstObjectiveDone 首个目标是否已完成
     */
    public record MissionSummary(String statusName, boolean firstObjectiveDone) {

        /**
         * 校验状态名。
         *
         * @throws NullPointerException 若状态名为 {@code null}
         */
        public MissionSummary {
            Objects.requireNonNull(statusName, "statusName");
        }
    }

    /**
     * 按出现顺序追加尚未收录的类型。
     *
     * @param ids 列表
     * @param typeId 类型
     */
    private static void appendUnique(List<Integer> ids, int typeId) {
        if (!ids.contains(typeId)) {
            ids.add(typeId);
        }
    }
}
