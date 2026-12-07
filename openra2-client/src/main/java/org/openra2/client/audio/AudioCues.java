package org.openra2.client.audio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.MissionStatus;
import org.openra2.core.api.PlacementQueueView;
import org.openra2.core.api.PlayerEconomyView;
import org.openra2.core.api.ProjectileView;
import org.openra2.core.api.Rules;
import org.openra2.core.api.WorldView;
import org.openra2.mod.retail.RetailAudioCatalog;

/**
 * 根据连续两份已发布快照的可观察差异，列出应当播放的声音与 EVA 语音提示。
 *
 * <p>本类型只读取 {@link WorldView}，不接触模拟内部可变状态。
 */
public final class AudioCues {

    private AudioCues() {}

    /**
     * 比较两份快照并返回按种类、标识排序的基础声音提示列表（仅产出 {@code FIRE} / {@code DEATH} / {@code PRODUCED}）。
     *
     * @param previous 上一份快照；若为 {@code null} 表示这是引擎收到的第一份快照，不发出提示
     * @param current 最新快照，不得为 {@code null}
     * @return 提示列表，永不为 {@code null}，可能为空
     * @throws NullPointerException 若 {@code current} 为 {@code null}
     */
    public static List<AudioCue> diff(WorldView previous, WorldView current) {
        Objects.requireNonNull(current, "current");
        if (previous == null) {
            return List.of();
        }
        List<AudioCue> cues = new ArrayList<>();
        int[] previousProjectiles = previous.projectileIds();
        int[] currentProjectiles = current.projectileIds();
        for (int i = 0; i < currentProjectiles.length; i++) {
            int id = currentProjectiles[i];
            if (!contains(previousProjectiles, id)) {
                cues.add(new AudioCue(AudioCueKind.FIRE, current.tick(), id));
            }
        }
        int[] previousEntities = previous.entityIds();
        int[] currentEntities = current.entityIds();
        for (int i = 0; i < previousEntities.length; i++) {
            int id = previousEntities[i];
            if (!previous.entity(id).isAlive()) {
                continue;
            }
            boolean stillAlive = contains(currentEntities, id) && current.entity(id).isAlive();
            if (!stillAlive) {
                cues.add(new AudioCue(AudioCueKind.DEATH, current.tick(), id));
            }
        }
        for (int i = 0; i < currentEntities.length; i++) {
            int id = currentEntities[i];
            if (current.entity(id).isAlive() && !contains(previousEntities, id)) {
                cues.add(new AudioCue(AudioCueKind.PRODUCED, current.tick(), id));
            }
        }
        sortDeterministically(cues);
        return Collections.unmodifiableList(cues);
    }

    /**
     * 比较两份快照并结合零售音频目录、规则与本地玩家阵营，产出完整武器开火音、生灭音效与 EVA 战况语音提示。
     *
     * @param previous 上一份快照；为 {@code null} 时不产出提示
     * @param current 最新快照，不得为 {@code null}
     * @param rules 规则表（用于区分建筑与作战单位），可为 {@code null}
     * @param catalog 零售音频绑定目录，为 {@code null} 时视为空目录
     * @param localPlayerId 本地玩家标识
     * @param localFaction 本地玩家阵营标签（如 {@code allied} / {@code soviet} / {@code yuri}），可为 {@code
     *     null}
     * @return 按种类、主体标识排序的只读提示列表，永不为 {@code null}
     * @throws NullPointerException 若 {@code current} 为 {@code null}
     */
    public static List<AudioCue> diff(
            WorldView previous,
            WorldView current,
            Rules rules,
            RetailAudioCatalog catalog,
            int localPlayerId,
            String localFaction) {
        Objects.requireNonNull(current, "current");
        if (previous == null) {
            return List.of();
        }
        RetailAudioCatalog resolvedCatalog = catalog == null ? RetailAudioCatalog.EMPTY : catalog;
        List<AudioCue> cues = new ArrayList<>();
        long tick = current.tick();

        int[] previousProjectiles = previous.projectileIds();
        int[] currentProjectiles = current.projectileIds();
        for (int i = 0; i < currentProjectiles.length; i++) {
            int id = currentProjectiles[i];
            if (!contains(previousProjectiles, id)) {
                ProjectileView proj = current.projectile(id);
                String reportSound =
                        resolvedCatalog
                                .weaponAudio(proj.weaponTypeId())
                                .map(RetailAudioCatalog.WeaponAudioSpec::reportSound)
                                .orElse(null);
                cues.add(AudioCue.ofSound(AudioCueKind.FIRE, tick, id, reportSound));
            }
        }

        int[] previousEntities = previous.entityIds();
        int[] currentEntities = current.entityIds();
        for (int i = 0; i < previousEntities.length; i++) {
            int id = previousEntities[i];
            EntityView prevEntity = previous.entity(id);
            if (!prevEntity.isAlive()) {
                continue;
            }
            boolean stillAlive = contains(currentEntities, id) && current.entity(id).isAlive();
            if (!stillAlive) {
                String dieSound =
                        resolvedCatalog
                                .unitAudio(prevEntity.typeId())
                                .map(RetailAudioCatalog.UnitAudioSpec::dieSound)
                                .orElse(null);
                cues.add(AudioCue.ofSound(AudioCueKind.DEATH, tick, id, dieSound));
            }
        }

        for (int i = 0; i < currentEntities.length; i++) {
            int id = currentEntities[i];
            EntityView currEntity = current.entity(id);
            if (currEntity.isAlive() && !contains(previousEntities, id)) {
                String createSound =
                        resolvedCatalog
                                .unitAudio(currEntity.typeId())
                                .map(RetailAudioCatalog.UnitAudioSpec::createSound)
                                .orElse(null);
                cues.add(AudioCue.ofSound(AudioCueKind.PRODUCED, tick, id, createSound));
                if (currEntity.ownerId() == localPlayerId
                        && rules != null
                        && rules.hasUnit(currEntity.typeId())
                        && !rules.unit(currEntity.typeId()).isStructure()) {
                    cues.add(
                            AudioCue.ofEva(AudioCueKind.EVA_UNIT_READY, tick, id, "EVA_UnitReady"));
                }
            }
        }

        if (localPlayerId >= 0
                && localPlayerId < previous.playerCount()
                && localPlayerId < current.playerCount()) {
            appendReadyPlacementCues(
                    previous.placement(localPlayerId),
                    current.placement(localPlayerId),
                    tick,
                    cues);
            PlayerEconomyView prevEcon = previous.economy(localPlayerId);
            PlayerEconomyView currEcon = current.economy(localPlayerId);
            boolean prevLowPower = prevEcon.powerConsumed() > prevEcon.powerSupplied();
            boolean currLowPower = currEcon.powerConsumed() > currEcon.powerSupplied();
            if (!prevLowPower && currLowPower) {
                cues.add(
                        AudioCue.ofEva(
                                AudioCueKind.EVA_LOW_POWER, tick, localPlayerId, "EVA_LowPower"));
            }
        }

        MissionStatus prevStatus = previous.mission().status();
        MissionStatus currStatus = current.mission().status();
        if (prevStatus != currStatus) {
            if (currStatus == MissionStatus.VICTORY) {
                cues.add(
                        AudioCue.ofEva(
                                AudioCueKind.EVA_VICTORY,
                                tick,
                                localPlayerId,
                                "EVA_MissionAccomplished"));
            } else if (currStatus == MissionStatus.DEFEAT) {
                cues.add(
                        AudioCue.ofEva(
                                AudioCueKind.EVA_DEFEAT, tick, localPlayerId, "EVA_YouHaveLost"));
            }
        }

        sortDeterministically(cues);
        return Collections.unmodifiableList(cues);
    }

    private static void appendReadyPlacementCues(
            PlacementQueueView prevReady,
            PlacementQueueView currReady,
            long tick,
            List<AudioCue> cues) {
        if (currReady.size() == 0) {
            return;
        }
        Map<Integer, Integer> prevCounts = new LinkedHashMap<>();
        for (int i = 0; i < prevReady.size(); i++) {
            prevCounts.merge(prevReady.typeId(i), 1, Integer::sum);
        }
        Map<Integer, Integer> currCounts = new LinkedHashMap<>();
        for (int i = 0; i < currReady.size(); i++) {
            int typeId = currReady.typeId(i);
            int seen = currCounts.merge(typeId, 1, Integer::sum);
            if (seen > prevCounts.getOrDefault(typeId, 0)) {
                cues.add(
                        AudioCue.ofEva(
                                AudioCueKind.EVA_CONSTRUCTION_COMPLETE,
                                tick,
                                typeId,
                                "EVA_ConstructionComplete"));
            }
        }
    }

    private static void sortDeterministically(List<AudioCue> cues) {
        cues.sort(
                (left, right) -> {
                    int byKind = left.kind().compareTo(right.kind());
                    if (byKind != 0) {
                        return byKind;
                    }
                    return Integer.compare(left.subjectId(), right.subjectId());
                });
    }

    /** 在已按升序排列的标识数组中查找。 */
    private static boolean contains(int[] ids, int id) {
        int low = 0;
        int high = ids.length - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            int value = ids[mid];
            if (value == id) {
                return true;
            }
            if (value < id) {
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return false;
    }
}
