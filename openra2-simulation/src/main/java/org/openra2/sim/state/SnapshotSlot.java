package org.openra2.sim.state;

import java.util.Objects;
import org.openra2.core.api.WorldView;

/**
 * 三缓冲中的一个槽位，保存最近写入的不可变快照引用。
 *
 * <p>槽位对象本身会被复用，但其中的 {@link WorldView} 是每次发布时捕获的新实例，因此 {@link
 * org.openra2.sim.DeterministicSimulation#view()} 返回的快照在被丢弃前保持稳定。
 */
public final class SnapshotSlot {

    private WorldView view;

    /** 构造一个尚未写入的槽位。 */
    public SnapshotSlot() {}

    /**
     * 写入一份新的快照引用。
     *
     * @param view 快照，不得为 {@code null}
     * @throws NullPointerException 若 {@code view} 为 {@code null}
     */
    public void set(WorldView view) {
        this.view = Objects.requireNonNull(view, "view");
    }

    /**
     * 返回当前保存的快照。
     *
     * @return 快照；若尚未写入则为 {@code null}
     */
    public WorldView view() {
        return view;
    }
}
