package org.openra2.core.snapshot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

final class SnapshotBufferTest {

    private static final class Slot {
        private int value;

        private Slot() {}
    }

    @Test
    void acquireBeforePublishIsEmpty() {
        SnapshotBuffer<Slot> buffer = newBuffer();
        assertFalse(buffer.hasPublished());
        assertTrue(buffer.acquireLatest().isEmpty());
    }

    @Test
    void publishMakesWritableSlotVisibleToAcquire() {
        SnapshotBuffer<Slot> buffer = newBuffer();
        Slot writable = buffer.writable();
        writable.value = 7;
        buffer.publish();
        assertTrue(buffer.hasPublished());
        Slot latest = buffer.acquireLatest().orElseThrow();
        assertSame(writable, latest);
        assertEquals(7, latest.value);
    }

    @Test
    void acquireWithoutNewPublishReturnsTheSameSlot() {
        SnapshotBuffer<Slot> buffer = newBuffer();
        buffer.writable().value = 1;
        buffer.publish();
        Slot first = buffer.acquireLatest().orElseThrow();
        Slot second = buffer.acquireLatest().orElseThrow();
        assertSame(first, second);
    }

    @Test
    void heldSnapshotIsNotOverwrittenBySubsequentPublishes() {
        SnapshotBuffer<Slot> buffer = newBuffer();
        buffer.writable().value = 1;
        buffer.publish();
        Slot held = buffer.acquireLatest().orElseThrow();
        assertEquals(1, held.value);
        for (int i = 2; i <= 8; i++) {
            Slot writable = buffer.writable();
            assertFalse(writable == held, "发布线程不得写入正在被采集的槽位");
            writable.value = i;
            buffer.publish();
        }
        assertEquals(1, held.value);
        assertEquals(8, buffer.acquireLatest().orElseThrow().value);
    }

    @Test
    void unreadPendingSnapshotCanBeOverwritten() {
        SnapshotBuffer<Slot> buffer = newBuffer();
        buffer.writable().value = 10;
        buffer.publish();
        buffer.writable().value = 20;
        buffer.publish();
        buffer.writable().value = 30;
        buffer.publish();
        assertEquals(30, buffer.acquireLatest().orElseThrow().value);
    }

    @Test
    void constructorRejectsNullOrAliasSlots() {
        Slot first = new Slot();
        Slot second = new Slot();
        assertThrows(NullPointerException.class, () -> new SnapshotBuffer<>(first, second, null));
        assertThrows(
                IllegalArgumentException.class, () -> new SnapshotBuffer<>(first, second, first));
    }

    @Test
    void concurrentPublishAndAcquireNeverExposeATornWrite() throws Exception {
        SnapshotBuffer<Slot> buffer = newBuffer();
        CyclicBarrier start = new CyclicBarrier(2);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger mismatches = new AtomicInteger();
        int frames = 20_000;
        Thread publisher =
                new Thread(
                        () -> {
                            try {
                                start.await(5, TimeUnit.SECONDS);
                                for (int i = 1; i <= frames; i++) {
                                    buffer.writable().value = i;
                                    buffer.publish();
                                }
                            } catch (Exception exception) {
                                mismatches.incrementAndGet();
                            } finally {
                                done.countDown();
                            }
                        },
                        "snapshot-publisher");
        Thread consumer =
                new Thread(
                        () -> {
                            try {
                                start.await(5, TimeUnit.SECONDS);
                                int last = 0;
                                for (int i = 0; i < frames; i++) {
                                    var latest = buffer.acquireLatest();
                                    if (latest.isPresent()) {
                                        int value = latest.get().value;
                                        if (value < last || value < 1 || value > frames) {
                                            mismatches.incrementAndGet();
                                        }
                                        last = value;
                                    }
                                }
                            } catch (Exception exception) {
                                mismatches.incrementAndGet();
                            } finally {
                                done.countDown();
                            }
                        },
                        "snapshot-consumer");
        publisher.start();
        consumer.start();
        assertTrue(done.await(20, TimeUnit.SECONDS));
        assertEquals(0, mismatches.get());
        assertEquals(frames, buffer.acquireLatest().orElseThrow().value);
    }

    private static SnapshotBuffer<Slot> newBuffer() {
        return new SnapshotBuffer<>(new Slot(), new Slot(), new Slot());
    }
}
