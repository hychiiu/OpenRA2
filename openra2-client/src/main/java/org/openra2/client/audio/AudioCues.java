package org.openra2.client.audio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.openra2.core.api.WorldView;

/**
 * 根据连续两份已发布快照的可观察差异，列出应当播放的声音提示。
 *
 * <p>本类型只读取 {@link WorldView}，不接触模拟内部可变状态。
 */
public final class AudioCues {

    private AudioCues() {}

    /**
     * 比较两份快照并返回按种类、标识排序的提示列表。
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
        cues.sort(
                (left, right) -> {
                    int byKind = left.kind().compareTo(right.kind());
                    if (byKind != 0) {
                        return byKind;
                    }
                    return Integer.compare(left.subjectId(), right.subjectId());
                });
        return Collections.unmodifiableList(cues);
    }

    /**
     * 在已按升序排列的标识数组中查找。
     *
     * @param ids 升序数组
     * @param id 目标
     * @return 若存在返回 {@code true}
     */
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
