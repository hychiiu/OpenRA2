package org.openra2.client.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldView;
import org.openra2.renderer.api.FixedConversions;
import org.openra2.renderer.scene.FogVisibility;
import org.openra2.renderer.scene.IsoScenePicker;

/**
 * 客户端本地单位选择与 {@code 1..9} 数字编队状态管理器。
 *
 * <p>选择与编队纯属客户端本地上下文，绝不写入确定性模拟 {@link WorldView}，也不触发任何网络或模拟命令。
 */
public final class SelectionManager {

    /** 最小编队号。 */
    public static final int MIN_GROUP = 1;

    /** 最大编队号。 */
    public static final int MAX_GROUP = 9;

    /** 双击数字编队触发镜头回中的时间窗口（350 毫秒）。 */
    public static final long DOUBLE_TAP_NANOS = 350_000_000L;

    private final Set<Integer> selected = new LinkedHashSet<>();
    private final Map<Integer, Set<Integer>> groups = new LinkedHashMap<>();

    private int lastRecalledGroup = -1;
    private long lastRecallNanos = Long.MIN_VALUE;

    /** 构造空白选择与编队管理器。 */
    public SelectionManager() {
        for (int group = MIN_GROUP; group <= MAX_GROUP; group++) {
            groups.put(group, new LinkedHashSet<>());
        }
    }

    /**
     * 召回数字编队后的结果。
     *
     * @param selectedIds 当前激活的选中实体标识快照，永不为 {@code null}
     * @param doubleTapCenter 若在双击时间窗口内连按两次同一编队则为 {@code true}
     * @param centerCellX 若需要回中，表示编队存活实体矩形网格平均 X
     * @param centerCellY 若需要回中，表示编队存活实体矩形网格平均 Y
     */
    public record RecallResult(
            List<Integer> selectedIds,
            boolean doubleTapCenter,
            float centerCellX,
            float centerCellY) {

        /**
         * 固化只读快照列表。
         *
         * @throws NullPointerException 若 {@code selectedIds} 为 {@code null}
         */
        public RecallResult {
            selectedIds = List.copyOf(Objects.requireNonNull(selectedIds, "selectedIds"));
        }
    }

    /**
     * 清理当前选集与所有编队中已经销毁或死亡的实体标识。
     *
     * @param view 最新世界快照，不得为 {@code null}
     * @throws NullPointerException 若 {@code view} 为 {@code null}
     */
    public void pruneDead(WorldView view) {
        Objects.requireNonNull(view, "view");
        pruneSet(selected, view);
        for (Set<Integer> groupSet : groups.values()) {
            pruneSet(groupSet, view);
        }
    }

    /**
     * 清理当前选集中因脱离当前视野而被战争迷雾或黑幕隐藏的非己方目标。
     *
     * @param view 最新世界快照，不得为 {@code null}
     * @param localPlayerId 本地观察玩家标识
     * @param rules 游戏规则表，不得为 {@code null}
     * @throws NullPointerException 若 {@code view} 或 {@code rules} 为 {@code null}
     */
    public void pruneHidden(WorldView view, int localPlayerId, Rules rules) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(rules, "rules");
        Iterator<Integer> it = selected.iterator();
        while (it.hasNext()) {
            int id = it.next();
            if (!containsEntity(view, id)) {
                it.remove();
                continue;
            }
            EntityView entity = view.entity(id);
            boolean isStructure =
                    rules.hasUnit(entity.typeId()) && rules.unit(entity.typeId()).isStructure();
            if (!FogVisibility.isEntityVisible(view, localPlayerId, entity, isStructure)) {
                it.remove();
            }
        }
    }

    /**
     * 返回当前已选中的所有实体标识（保持插入顺序）。
     *
     * @return 只读列表，永不为 {@code null}
     */
    public List<Integer> selectedIds() {
        return List.copyOf(selected);
    }

    /**
     * 判断指定实体当前是否被选中。
     *
     * @param entityId 实体标识
     * @return 若处于选中状态返回 {@code true}
     */
    public boolean isSelected(int entityId) {
        return selected.contains(entityId);
    }

    /**
     * 判断当前选集是否为空。
     *
     * @return 若未选中任何实体返回 {@code true}
     */
    public boolean isEmpty() {
        return selected.isEmpty();
    }

    /**
     * 返回当前选中的实体数量。
     *
     * @return 选中数量，非负
     */
    public int size() {
        return selected.size();
    }

    /**
     * 返回供侧边栏展示的单一代表实体标识；未选中任何实体时返回 {@link InputContext#NO_TARGET}。
     *
     * @return 首选实体标识或 {@link InputContext#NO_TARGET}
     */
    public int primarySelectedId() {
        return selected.isEmpty() ? InputContext.NO_TARGET : selected.iterator().next();
    }

    /**
     * 过滤并返回当前选集中仍存活且归属于本地玩家的实体标识列表。
     *
     * @param view 当前世界快照，不得为 {@code null}
     * @param localPlayerId 本地玩家标识
     * @return 归属于本地玩家的存活已选实体标识，永不为 {@code null}
     * @throws NullPointerException 若 {@code view} 为 {@code null}
     */
    public List<Integer> selectedOwnedIds(WorldView view, int localPlayerId) {
        Objects.requireNonNull(view, "view");
        List<Integer> owned = new ArrayList<>();
        for (Integer id : selected) {
            if (isAliveOwned(view, id, localPlayerId)) {
                owned.add(id);
            }
        }
        return List.copyOf(owned);
    }

    /** 清空全部选中状态。 */
    public void clear() {
        selected.clear();
    }

    /**
     * 单击选择单个实体；{@code additive} 为真时切换该实体的选中状态，否则替换为只选该实体。
     *
     * @param entityId 实体标识，必须非负
     * @param additive 是否按住加选/反选修饰键（如 Shift）
     * @throws IllegalArgumentException 若 {@code entityId} 为负
     */
    public void selectSingle(int entityId, boolean additive) {
        if (entityId < 0) {
            throw new IllegalArgumentException("实体标识必须非负: " + entityId);
        }
        if (additive) {
            if (!selected.remove(entityId)) {
                selected.add(entityId);
            }
        } else {
            selected.clear();
            selected.add(entityId);
        }
    }

    /**
     * 双击某一单位后，将当前世界视口内同玩家、同类型的所有存活实体一并选中。
     *
     * @param view 当前世界快照，不得为 {@code null}
     * @param projected 已投影实体屏幕包围盒列表，不得为 {@code null}
     * @param ownerId 所属玩家标识
     * @param typeId 单位类型标识
     * @param worldViewportWidth 世界视口宽度（像素）
     * @param viewportHeight 视口高度（像素）
     * @param additive 是否累加至现有选集
     * @throws NullPointerException 若 {@code view} 或 {@code projected} 为 {@code null}
     */
    public void selectAllVisibleOfType(
            WorldView view,
            List<IsoScenePicker.EntityScreenBounds> projected,
            int ownerId,
            int typeId,
            int worldViewportWidth,
            int viewportHeight,
            boolean additive) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(projected, "projected");
        if (!additive) {
            selected.clear();
        }
        for (int i = 0; i < projected.size(); i++) {
            IsoScenePicker.EntityScreenBounds candidate = projected.get(i);
            if (candidate.ownerId() != ownerId || candidate.typeId() != typeId) {
                continue;
            }
            if (!isAliveOwned(view, candidate.entityId(), ownerId)) {
                continue;
            }
            if (candidate.box().intersects(0.0f, 0.0f, worldViewportWidth, viewportHeight)) {
                selected.add(candidate.entityId());
            }
        }
    }

    /**
     * 按屏幕拖拽框选本地玩家所属单位；框内同时存在可移动单位与建筑时，优先只选中可移动单位。
     *
     * @param view 当前世界快照，不得为 {@code null}
     * @param rules 游戏规则，不得为 {@code null}
     * @param projected 已投影实体屏幕包围盒列表，不得为 {@code null}
     * @param localPlayerId 本地玩家标识
     * @param x1 框选起点屏幕 X
     * @param y1 框选起点屏幕 Y
     * @param x2 框选终点屏幕 X
     * @param y2 框选终点屏幕 Y
     * @param additive 是否累加至现有选集
     * @throws NullPointerException 若任一必选对象为 {@code null}
     */
    public void selectMarquee(
            WorldView view,
            Rules rules,
            List<IsoScenePicker.EntityScreenBounds> projected,
            int localPlayerId,
            float x1,
            float y1,
            float x2,
            float y2,
            boolean additive) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(projected, "projected");
        float minX = Math.min(x1, x2);
        float maxX = Math.max(x1, x2);
        float minY = Math.min(y1, y2);
        float maxY = Math.max(y1, y2);

        List<Integer> mobileHits = new ArrayList<>();
        List<Integer> structureHits = new ArrayList<>();
        for (int i = 0; i < projected.size(); i++) {
            IsoScenePicker.EntityScreenBounds candidate = projected.get(i);
            if (!isAliveOwned(view, candidate.entityId(), localPlayerId)) {
                continue;
            }
            if (!candidate.box().intersects(minX, minY, maxX, maxY)) {
                continue;
            }
            boolean isStructure =
                    rules.hasUnit(candidate.typeId())
                            && rules.unit(candidate.typeId()).isStructure();
            if (isStructure) {
                structureHits.add(candidate.entityId());
            } else {
                mobileHits.add(candidate.entityId());
            }
        }
        List<Integer> chosen = mobileHits.isEmpty() ? structureHits : mobileHits;
        if (!additive) {
            selected.clear();
        }
        selected.addAll(chosen);
    }

    /**
     * 将当前已选中的本地玩家存活实体保存至指定数字编队（覆盖原有成员）。
     *
     * @param group 编队号，位于 {@code [1, 9]}
     * @param view 当前世界快照，不得为 {@code null}
     * @param localPlayerId 本地玩家标识
     * @throws NullPointerException 若 {@code view} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code group} 超出 {@code [1, 9]}
     */
    public void assignGroup(int group, WorldView view, int localPlayerId) {
        validateGroup(group);
        Objects.requireNonNull(view, "view");
        Set<Integer> slot = groups.get(group);
        slot.clear();
        slot.addAll(selectedOwnedIds(view, localPlayerId));
    }

    /**
     * 选中指定数字编队的全部存活成员，并判断双击回中条件（350 毫秒内非加选连按同组）。
     *
     * @param group 编队号，位于 {@code [1, 9]}
     * @param view 当前世界快照，不得为 {@code null}
     * @param additive 是否按住加选修饰键（Shift）
     * @param nowNanos 当前单调纳秒时间戳
     * @return 召回结果与双击重心坐标，永不为 {@code null}
     * @throws NullPointerException 若 {@code view} 为 {@code null}
     * @throws IllegalArgumentException 若 {@code group} 超出 {@code [1, 9]}
     */
    public RecallResult recallGroup(int group, WorldView view, boolean additive, long nowNanos) {
        validateGroup(group);
        Objects.requireNonNull(view, "view");
        Set<Integer> slot = groups.get(group);
        pruneSet(slot, view);
        List<Integer> liveIds = List.copyOf(slot);
        if (!liveIds.isEmpty()) {
            if (!additive) {
                selected.clear();
            }
            selected.addAll(liveIds);
        }
        boolean doubleTap =
                !additive
                        && !liveIds.isEmpty()
                        && lastRecalledGroup == group
                        && lastRecallNanos != Long.MIN_VALUE
                        && (nowNanos - lastRecallNanos) <= DOUBLE_TAP_NANOS
                        && nowNanos >= lastRecallNanos;
        lastRecalledGroup = group;
        lastRecallNanos = nowNanos;
        if (!doubleTap) {
            return new RecallResult(selectedIds(), false, 0.0f, 0.0f);
        }
        float sumX = 0.0f;
        float sumY = 0.0f;
        for (int i = 0; i < liveIds.size(); i++) {
            EntityView entity = view.entity(liveIds.get(i));
            sumX += FixedConversions.toFloat(entity.x());
            sumY += FixedConversions.toFloat(entity.y());
        }
        return new RecallResult(selectedIds(), true, sumX / liveIds.size(), sumY / liveIds.size());
    }

    /**
     * 返回指定数字编队当前保存的实体标识只读副本。
     *
     * @param group 编队号，位于 {@code [1, 9]}
     * @return 实体标识列表，永不为 {@code null}
     * @throws IllegalArgumentException 若 {@code group} 超出 {@code [1, 9]}
     */
    public List<Integer> groupIds(int group) {
        validateGroup(group);
        return List.copyOf(groups.get(group));
    }

    /** 校验编队号范围。 */
    private static void validateGroup(int group) {
        if (group < MIN_GROUP || group > MAX_GROUP) {
            throw new IllegalArgumentException("编队号必须位于 1..9: " + group);
        }
    }

    /** 移除集合中已不存在或死亡的实体。 */
    private static void pruneSet(Set<Integer> set, WorldView view) {
        Iterator<Integer> it = set.iterator();
        while (it.hasNext()) {
            int id = it.next();
            if (!containsEntity(view, id) || !view.entity(id).isAlive()) {
                it.remove();
            }
        }
    }

    /** 判断实体存在、存活且归属指定玩家。 */
    private static boolean isAliveOwned(WorldView view, int entityId, int ownerId) {
        if (!containsEntity(view, entityId)) {
            return false;
        }
        EntityView entity = view.entity(entityId);
        return entity.isAlive() && entity.ownerId() == ownerId;
    }

    /** 用有序标识数组二分查找实体是否存在于当前快照。 */
    private static boolean containsEntity(WorldView view, int entityId) {
        return Arrays.binarySearch(view.entityIds(), entityId) >= 0;
    }
}
