package org.openra2.core.snapshot;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 单写单采的三缓冲快照交换器。
 *
 * <p>模拟线程通过 {@link #writable()} 取得可原地更新的槽位，写完后调用 {@link #publish()} 将其发布为最新快照。消费线程（通常是客户端主线程）调用
 * {@link #acquireLatest()} 切换到最新已发布槽位。若连续两次发布之间没有采集，较旧的未读快照会被覆盖，这是三缓冲的既定行为。
 *
 * <p>契约：
 *
 * <ul>
 *   <li>同一时间只允许一个发布线程调用 {@link #writable()} 与 {@link #publish()}。
 *   <li>同一时间只允许一个采集线程调用 {@link #acquireLatest()}。
 *   <li>采集得到的快照在下一次 {@link #acquireLatest()} 之前保持稳定，采集方可以在同一帧内把该引用交给渲染、界面和音频，但这些使用者必须在下一次采集前结束读取。
 *   <li>只有持有 {@link #writable()} 的发布线程可以修改对应槽位；已发布和正在被采集的槽位不得被写入。
 * </ul>
 *
 * @param <T> 快照槽位类型
 */
public final class SnapshotBuffer<T> {

    /** 槽位下标掩码，槽位数量固定为 3，下标用低 2 位表示。 */
    private static final int INDEX_MASK = 0b11;

    /** 标记 pending 中包含尚未采集的新快照。 */
    private static final int NEW_DATA = 1 << 2;

    private final T slot0;
    private final T slot1;
    private final T slot2;

    /**
     * 发布线程私有的当前写入下标。
     *
     * <p>仅由发布线程访问。
     */
    private int writeIndex;

    /**
     * 采集线程私有的当前读取下标。
     *
     * <p>仅由采集线程访问。负值表示尚未成功采集过。
     */
    private int readIndex;

    /** 共享的 pending 槽位：低 2 位为下标，{@link #NEW_DATA} 表示其中含有新快照。 */
    private final AtomicInteger pending;

    /**
     * 用三个互不相同的非空槽位构造三缓冲。
     *
     * @param first 第一个槽位，不得为 {@code null}
     * @param second 第二个槽位，不得为 {@code null}
     * @param third 第三个槽位，不得为 {@code null}
     * @throws NullPointerException 若任一槽位为 {@code null}
     * @throws IllegalArgumentException 若三个槽位不是两两不同的实例
     */
    public SnapshotBuffer(T first, T second, T third) {
        this.slot0 = Objects.requireNonNull(first, "first");
        this.slot1 = Objects.requireNonNull(second, "second");
        this.slot2 = Objects.requireNonNull(third, "third");
        if (first == second || first == third || second == third) {
            throw new IllegalArgumentException("三缓冲的三个槽位必须是不同实例");
        }
        this.writeIndex = 0;
        this.readIndex = -1;
        this.pending = new AtomicInteger(1);
    }

    /**
     * 返回当前可供发布线程写入的槽位。
     *
     * <p>在下一次 {@link #publish()} 之前，发布线程必须只使用本次返回的实例，且不得再次调用本方法来“另取”槽位。
     *
     * @return 可写入槽位，永不为 {@code null}
     */
    public T writable() {
        return slot(writeIndex);
    }

    /**
     * 将当前写入槽位发布为最新快照，并切换到下一个可写槽位。
     *
     * <p>若上一份已发布快照尚未被采集，它会被本份快照取代，采集方将只会看到最新一份。
     */
    public void publish() {
        writeIndex = pending.getAndSet(writeIndex | NEW_DATA) & INDEX_MASK;
    }

    /**
     * 采集最新已发布的快照。
     *
     * <p>若自上次采集以来没有新的发布，则继续返回上一次采集到的快照。若从未成功发布过，则返回空。
     *
     * @return 当前可读取的快照；若尚未发布过任何快照则为空
     */
    public Optional<T> acquireLatest() {
        int current = pending.get();
        if ((current & NEW_DATA) != 0) {
            readIndex = pending.getAndSet(readIndex < 0 ? 2 : readIndex) & INDEX_MASK;
        }
        if (readIndex < 0) {
            return Optional.empty();
        }
        return Optional.of(slot(readIndex));
    }

    /**
     * 按当前持有的发布/采集约定，判断是否已经有可供采集的快照。该查询不会切换槽位。
     *
     * @return 若至少成功发布过一次则返回 {@code true}
     */
    public boolean hasPublished() {
        return readIndex >= 0 || (pending.get() & NEW_DATA) != 0;
    }

    /**
     * 按下标返回槽位。
     *
     * @param index 槽位下标，必须为 0、1 或 2
     * @return 对应槽位
     */
    private T slot(int index) {
        if (index == 0) {
            return slot0;
        }
        if (index == 1) {
            return slot1;
        }
        return slot2;
    }
}
