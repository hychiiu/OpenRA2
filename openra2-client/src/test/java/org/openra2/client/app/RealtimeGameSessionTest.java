package org.openra2.client.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.openra2.client.audio.AudioCueKind;
import org.openra2.client.audio.RecordingAudioEngine;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.scenario.SyntheticScenarioLoader;
import org.openra2.core.math.Fixed16;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticRules;

final class RealtimeGameSessionTest {

    @Test
    void syncStepRoutesQueuedCommandsWithExactTickAndInterpolatesAlpha() {
        PlayableScenario scenario = SyntheticScenarioLoader.defaultScenario();
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        RecordingAudioEngine audio = new RecordingAudioEngine();
        try (RealtimeGameSession session =
                new RealtimeGameSession(scenario, audio, true, 30, clock::get)) {
            long stepNanos = session.stepNanos();
            RealtimeGameSession.RenderFrameState initial = session.sampleRenderState(clock.get());
            assertEquals(0L, initial.previous().tick());
            assertEquals(0L, initial.current().tick());
            assertEquals(0.0f, initial.alpha(), 0.0001f);

            int entityId = initial.current().entityIds()[0];
            session.submitCommand(tick -> ScenarioCommands.move(tick, 0, entityId, 4, 1));
            session.submitCommand(
                    tick ->
                            ScenarioCommands.produce(
                                    tick, 0, SyntheticRules.PLACEMENT_SOLDIER_TYPE_ID, 1));

            clock.addAndGet(stepNanos);
            session.stepOnceForTesting();

            // 刚刚发布第 1 帧时刻，alpha=0；半帧后 alpha=0.5；超过一帧后钳制在 1.0。
            RealtimeGameSession.RenderFrameState atPublish = session.sampleRenderState(clock.get());
            assertEquals(0L, atPublish.previous().tick());
            assertEquals(1L, atPublish.current().tick());
            assertEquals(0.0f, atPublish.alpha(), 0.0001f);
            assertTrue(atPublish.current().entity(entityId).x().compareTo(Fixed16.fromInt(1)) > 0);
            assertEquals(1, atPublish.current().production(0).size());
            assertEquals(
                    SyntheticRules.PLACEMENT_SOLDIER_TYPE_ID,
                    atPublish.current().production(0).job(0).typeId());

            RealtimeGameSession.RenderFrameState halfStep =
                    session.sampleRenderState(clock.get() + stepNanos / 2L);
            assertEquals(0.5f, halfStep.alpha(), 0.02f);

            RealtimeGameSession.RenderFrameState clamped =
                    session.sampleRenderState(clock.get() + stepNanos * 3L);
            assertEquals(1.0f, clamped.alpha(), 0.0001f);

            // 验证过去时间戳也安全钳制到 0。
            RealtimeGameSession.RenderFrameState beforePublish =
                    session.sampleRenderState(clock.get() - 500L);
            assertEquals(0.0f, beforePublish.alpha(), 0.0001f);

            // 继续步进直到士兵完成生成并触发音频快照差异提示。
            for (int i = 0; i < SyntheticRules.SOLDIER_PRODUCTION_TICKS; i++) {
                clock.addAndGet(stepNanos);
                session.stepOnceForTesting();
            }
            assertTrue(audio.count(AudioCueKind.PRODUCED) >= 1);
        }
        assertTrue(audio.isClosed());
    }

    @Test
    void backgroundThreadsAdvanceFixedSimulationAndCloseCleanly() throws Exception {
        PlayableScenario scenario = SyntheticScenarioLoader.defaultScenario();
        RecordingAudioEngine audio = new RecordingAudioEngine();
        RealtimeGameSession session = new RealtimeGameSession(scenario, audio, true);
        try {
            session.start();
            assertTrue(session.isRunning());
            assertThrows(IllegalStateException.class, session::start);
            assertThrows(IllegalStateException.class, session::stepOnceForTesting);

            long deadline = System.nanoTime() + 3_000_000_000L;
            long observedTick = 0L;
            while (System.nanoTime() < deadline) {
                observedTick = session.sampleRenderState(System.nanoTime()).current().tick();
                if (observedTick >= 3L) {
                    break;
                }
                Thread.sleep(10L);
            }
            assertTrue(observedTick >= 3L, "独立模拟线程应在 3 秒内推进至少 3 帧，实际=" + observedTick);
        } finally {
            session.close();
        }
        assertFalse(session.isRunning());
        assertThrows(
                IllegalStateException.class, () -> session.sampleRenderState(System.nanoTime()));
        assertThrows(
                IllegalStateException.class,
                () -> session.submitCommand(tick -> ScenarioCommands.stop(tick, 0, 1)));
    }
}
