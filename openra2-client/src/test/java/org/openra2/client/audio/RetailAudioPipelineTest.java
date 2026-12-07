package org.openra2.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openra2.assets.aud.AudioSample;
import org.openra2.assets.aud.WavFile;
import org.openra2.client.app.CameraController;
import org.openra2.client.app.ControlScheme;
import org.openra2.client.app.InputContext;
import org.openra2.client.app.KeyCodes;
import org.openra2.client.app.RealtimeGameSession;
import org.openra2.client.app.SelectionManager;
import org.openra2.client.app.TacticalInputController;
import org.openra2.client.app.WindowInputEvent;
import org.openra2.client.scenario.PlayableScenario;
import org.openra2.client.scenario.RetailScenarioLoader;
import org.openra2.client.scenario.SyntheticRetailFixture;
import org.openra2.client.ui.RetailSidebarSkin;
import org.openra2.client.ui.SidebarController;
import org.openra2.client.ui.SidebarState;
import org.openra2.client.ui.SnapshotUserInterface;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.EntityView;
import org.openra2.core.api.WorldView;
import org.openra2.mod.retail.RetailAudioCatalog;
import org.openra2.renderer.api.Camera;
import org.openra2.renderer.api.FixedConversions;
import org.openra2.renderer.api.ScreenPoint;
import org.openra2.sim.DeterministicSimulation;
import org.openra2.sim.campaign.EliminatePlayerObjective;
import org.openra2.sim.campaign.SyntheticMission;
import org.openra2.sim.scenario.ScenarioCommands;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.openra2.sim.world.BuildingPlacement;

final class RetailAudioPipelineTest {

    @Test
    void retailScenarioLoaderLoadsSoundBankAndDecodesBagAndLooseAudio(@TempDir Path root)
            throws IOException {
        SyntheticRetailFixture.writeTo(root);
        PlayableScenario scenario = RetailScenarioLoader.load(root, "TestMap");
        SoundBank bank = scenario.soundBank();
        RetailAudioCatalog.SoundSpec weapon = bank.catalog().sound("GIWeapon").orElseThrow();
        assertEquals(List.of("gishot"), weapon.sampleStems());
        assertEquals(80, weapon.volume());
        assertEquals(20, weapon.priority());
        assertEquals(2, weapon.limit());

        AudioSample bagIma = bank.loadSample("gishot").orElseThrow();
        assertEquals(22050, bagIma.sampleRate());
        assertTrue(bagIma.frameCount() >= 240);

        AudioSample bagPcm = bank.loadSample("ceva001").orElseThrow();
        assertEquals(4, bagPcm.frameCount());

        AudioSample looseWav = bank.loadSample("CEVA005.WAV").orElseThrow();
        assertEquals(4, looseWav.frameCount());

        AudioSample looseAud = bank.loadSample("ceva006").orElseThrow();
        assertEquals(4, looseAud.frameCount());

        assertTrue(bank.loadSample("nonexistent_stem").isEmpty());
    }

    @Test
    void playbackPlannerEnforcesDedupLimitPreemptionEvaQueueAndFallback() {
        RetailAudioCatalog catalog =
                new RetailAudioCatalog(
                        Map.of(
                                "GIWeapon",
                                        new RetailAudioCatalog.SoundSpec(
                                                "GIWeapon",
                                                List.of("gishot"),
                                                80,
                                                20,
                                                2,
                                                false,
                                                false,
                                                false,
                                                6),
                                "LowTone",
                                        new RetailAudioCatalog.SoundSpec(
                                                "LowTone",
                                                List.of("longsfx"),
                                                70,
                                                5,
                                                0,
                                                false,
                                                false,
                                                false,
                                                4),
                                "HighTone",
                                        new RetailAudioCatalog.SoundSpec(
                                                "HighTone",
                                                List.of("longsfx"),
                                                100,
                                                90,
                                                0,
                                                false,
                                                false,
                                                true,
                                                0),
                                "VoiceSel",
                                        new RetailAudioCatalog.SoundSpec(
                                                "VoiceSel",
                                                List.of("voicesel"),
                                                90,
                                                60,
                                                0,
                                                false,
                                                false,
                                                true,
                                                0)),
                        Map.of(
                                "EVA_UnitReady",
                                        new RetailAudioCatalog.EvaDialogSpec(
                                                "EVA_UnitReady", "eva1", "seva1", null, 60),
                                "EVA_LowPower",
                                        new RetailAudioCatalog.EvaDialogSpec(
                                                "EVA_LowPower", "eva2", "seva2", null, 70)),
                        Map.of(),
                        Map.of(),
                        Map.of());

        short[] longPcm = new short[4410]; // 200 ms @ 22050 Hz
        AudioSample longSample =
                WavFile.ofPcm(AssetId.of(AssetKind.AUD, "long"), 22050, 1, longPcm);
        SoundBank memoryBank =
                new SoundBank() {
                    @Override
                    public RetailAudioCatalog catalog() {
                        return catalog;
                    }

                    @Override
                    public Optional<AudioSample> loadSample(String sampleStem) {
                        return switch (sampleStem) {
                            case "gishot", "longsfx", "voicesel", "eva1", "eva2" ->
                                    Optional.of(longSample);
                            default -> Optional.empty();
                        };
                    }
                };

        AudioPlaybackPlanner planner = new AudioPlaybackPlanner(memoryBank, "allied");

        // 40 ms dedup + Limit=2 enforcement
        Optional<AudioPlaybackPlanner.PlaybackCommand> first =
                planner.plan(AudioCue.ofSound(AudioCueKind.FIRE, 1, 10, "GIWeapon"), 0L);
        assertTrue(first.isPresent());
        assertEquals(0, first.get().channelIndex());
        assertTrue(
                planner.plan(AudioCue.ofSound(AudioCueKind.FIRE, 1, 11, "GIWeapon"), 10_000_000L)
                        .isEmpty());
        Optional<AudioPlaybackPlanner.PlaybackCommand> second =
                planner.plan(AudioCue.ofSound(AudioCueKind.FIRE, 2, 12, "GIWeapon"), 50_000_000L);
        assertTrue(second.isPresent());
        assertEquals(1, second.get().channelIndex());
        assertTrue(
                planner.plan(AudioCue.ofSound(AudioCueKind.FIRE, 3, 13, "GIWeapon"), 95_000_000L)
                        .isEmpty());

        // Fill remaining 20 SFX channels (indices 2..21) while channels 0 and 1 are still active
        // (<200ms)
        long t = 100_000_000L;
        for (int i = 2; i < AudioPlaybackPlanner.SFX_CHANNELS; i++) {
            t += 2_000_000L;
            Optional<AudioPlaybackPlanner.PlaybackCommand> filled =
                    planner.plan(
                            AudioCue.ofSound(AudioCueKind.FIRE, i, i, "LowToneChannel_" + i), t);
            assertTrue(filled.isPresent());
            assertEquals(i, filled.get().channelIndex());
        }
        // Reset GIWeapon/LowTone durations with fresh planner focused on channel saturation
        AudioPlaybackPlanner satPlanner = new AudioPlaybackPlanner(memoryBank, "allied");
        for (int i = 0; i < AudioPlaybackPlanner.SFX_CHANNELS; i++) {
            Optional<AudioPlaybackPlanner.PlaybackCommand> cmd =
                    satPlanner.plan(
                            AudioCue.ofSound(AudioCueKind.FIRE, i, i, "LowChannel_" + i),
                            i * 1_000_000L);
            // Unmapped falls back to synthetic 120ms PCM at default priority 15
            assertTrue(cmd.isPresent());
        }
        // Priority 15 cannot preempt 22 busy channels at priority 15
        assertTrue(
                satPlanner
                        .plan(
                                AudioCue.ofSound(AudioCueKind.FIRE, 30, 30, "SamePrioMissing"),
                                25_000_000L)
                        .isEmpty());
        // Priority 90 (HighTone) preempts an SFX channel
        Optional<AudioPlaybackPlanner.PlaybackCommand> preempted =
                satPlanner.plan(
                        AudioCue.ofSound(AudioCueKind.UI_CLICK, 31, 31, "HighTone"), 26_000_000L);
        assertTrue(preempted.isPresent());
        assertTrue(preempted.get().channelIndex() < AudioPlaybackPlanner.SFX_CHANNELS);
        assertNotNull(preempted.get().sample());

        // EVA serialization (channel 22) + duplicate skip + unit voice interruption (channel 23)
        Optional<AudioPlaybackPlanner.PlaybackCommand> eva1 =
                planner.plan(
                        AudioCue.ofEva(AudioCueKind.EVA_UNIT_READY, 10, 1, "EVA_UnitReady"),
                        10_000_000_000L);
        assertTrue(eva1.isPresent());
        assertEquals(AudioPlaybackPlanner.SFX_CHANNELS, eva1.get().channelIndex());
        assertTrue(eva1.get().speech());

        assertTrue(
                planner.plan(
                                AudioCue.ofEva(AudioCueKind.EVA_LOW_POWER, 11, 0, "EVA_LowPower"),
                                10_050_000_000L)
                        .isEmpty());
        assertTrue(
                planner.plan(
                                AudioCue.ofEva(AudioCueKind.EVA_LOW_POWER, 12, 0, "EVA_LowPower"),
                                10_100_000_000L)
                        .isEmpty());
        assertEquals(1, planner.pendingEvaCount());
        assertTrue(planner.pollPendingSpeech(10_150_000_000L).isEmpty());

        Optional<AudioPlaybackPlanner.PlaybackCommand> voice =
                planner.plan(
                        AudioCue.ofSound(AudioCueKind.VOICE_SELECT, 12, 5, "VoiceSel"),
                        10_150_000_000L);
        assertTrue(voice.isPresent());
        assertEquals(AudioPlaybackPlanner.SFX_CHANNELS + 1, voice.get().channelIndex());

        Optional<AudioPlaybackPlanner.PlaybackCommand> drainedEva =
                planner.pollPendingSpeech(10_250_000_000L);
        assertTrue(drainedEva.isPresent());
        assertEquals(AudioPlaybackPlanner.SFX_CHANNELS, drainedEva.get().channelIndex());

        // Synthetic fallback when sample stem is absent
        Optional<AudioPlaybackPlanner.PlaybackCommand> fallback =
                planner.plan(
                        AudioCue.ofSound(AudioCueKind.UI_SELL, 20, 1, "MissingKey"),
                        11_000_000_000L);
        assertTrue(fallback.isPresent());
        assertNull(fallback.get().sample());
        assertTrue(fallback.get().cacheKey().startsWith("tone:"));
    }

    @Test
    void retailAudioCuesDiffAndLegacyTwoArgDiffRemainDistinct(@TempDir Path root)
            throws IOException {
        SyntheticRetailFixture.writeTo(root);
        PlayableScenario scenario = RetailScenarioLoader.load(root, "TestMap");
        RetailAudioCatalog catalog = scenario.soundBank().catalog();

        DeterministicSimulation sim = new DeterministicSimulation();
        SyntheticWorldSpec spec =
                new SyntheticWorldSpec(
                        SyntheticWorldSpec.MAP_ID,
                        16,
                        16,
                        new int[] {0, 1},
                        new int[] {2, 4},
                        new int[] {2, 2},
                        SyntheticWorldSpec.DEFAULT_SEED,
                        8_000,
                        new int[0],
                        new int[0]);
        sim.load(spec, scenario.rules());
        sim.attachMission(
                new SyntheticMission(
                        "audio-mission",
                        "Audio Diff Mission",
                        spec,
                        scenario.rules(),
                        0,
                        List.of(new EliminatePlayerObjective("elim-p1", "Eliminate P1", 0, 1))));
        WorldView initial = sim.view();
        int p0Attacker = firstOwnedId(initial, scenario.rules(), 0, false);
        int p1Target = firstOwnedId(initial, scenario.rules(), 1, false);
        assertTrue(p0Attacker >= 0);
        assertTrue(p1Target >= 0);
        int e1Type = findTypeId(scenario.rules(), "E1");
        int barracksType = findTypeId(scenario.rules(), "GAPILE");

        // Trigger weapon fire and unit production at frame 0
        sim.step(
                CommandBatch.of(
                        0,
                        List.of(
                                ScenarioCommands.attack(0, 0, p0Attacker, p1Target),
                                ScenarioCommands.produce(0, 0, e1Type, 1))));
        WorldView afterFire = sim.view();
        List<AudioCue> legacy = AudioCues.diff(initial, afterFire);
        for (AudioCue cue : legacy) {
            assertTrue(
                    cue.kind() == AudioCueKind.FIRE
                            || cue.kind() == AudioCueKind.DEATH
                            || cue.kind() == AudioCueKind.PRODUCED);
            assertNull(cue.soundId());
            assertNull(cue.evaDialogId());
        }

        List<AudioCue> collectedRetail = new java.util.ArrayList<>();
        collectedRetail.addAll(
                AudioCues.diff(initial, afterFire, scenario.rules(), catalog, 0, "allied"));
        WorldView prev = afterFire;
        boolean queuedBarracks = false;
        boolean placedBarracks = false;
        for (int frame = 1; frame <= 1200; frame++) {
            if (!queuedBarracks && prev.production(0).size() == 0) {
                queuedBarracks = true;
                sim.step(
                        CommandBatch.of(
                                frame,
                                List.of(ScenarioCommands.produce(frame, 0, barracksType, 1))));
            } else if (!placedBarracks && prev.placement(0).size() > 0) {
                placedBarracks = true;
                int readyType = prev.placement(0).typeId(0);
                int[] spot = findValidPlacement(prev, scenario.rules(), 0, readyType);
                assertNotNull(spot);
                sim.step(
                        CommandBatch.of(
                                frame,
                                List.of(
                                        ScenarioCommands.place(
                                                frame, 0, readyType, spot[0], spot[1]))));
            } else {
                sim.step(CommandBatch.empty(frame));
            }
            WorldView curr = sim.view();
            collectedRetail.addAll(
                    AudioCues.diff(prev, curr, scenario.rules(), catalog, 0, "allied"));
            prev = curr;
        }
        assertTrue(
                collectedRetail.stream()
                        .anyMatch(
                                c ->
                                        c.kind() == AudioCueKind.FIRE
                                                && "GIWeapon".equals(c.soundId())));
        assertTrue(
                collectedRetail.stream()
                        .anyMatch(
                                c ->
                                        c.kind() == AudioCueKind.DEATH
                                                && "GIDie".equals(c.soundId())));
        assertTrue(
                collectedRetail.stream()
                        .anyMatch(
                                c ->
                                        c.kind() == AudioCueKind.PRODUCED
                                                && "GICreate".equals(c.soundId())));
        assertTrue(
                collectedRetail.stream()
                        .anyMatch(
                                c ->
                                        c.kind() == AudioCueKind.EVA_UNIT_READY
                                                && "EVA_UnitReady".equals(c.evaDialogId())));
        assertTrue(
                collectedRetail.stream()
                        .anyMatch(
                                c ->
                                        c.kind() == AudioCueKind.EVA_CONSTRUCTION_COMPLETE
                                                && "EVA_ConstructionComplete"
                                                        .equals(c.evaDialogId())));
        assertTrue(
                collectedRetail.stream()
                        .anyMatch(
                                c ->
                                        c.kind() == AudioCueKind.EVA_LOW_POWER
                                                && "EVA_LowPower".equals(c.evaDialogId())));
        assertTrue(
                collectedRetail.stream()
                        .anyMatch(
                                c ->
                                        c.kind() == AudioCueKind.EVA_VICTORY
                                                && "EVA_MissionAccomplished"
                                                        .equals(c.evaDialogId())));
    }

    @Test
    void sessionSidebarAndTacticalInputEmitRetailVoiceAndUiCues(@TempDir Path root)
            throws IOException {
        SyntheticRetailFixture.writeTo(root);
        PlayableScenario scenario = RetailScenarioLoader.load(root, "TestMap");
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        RecordingAudioEngine recording =
                new RecordingAudioEngine(
                        scenario.rules(),
                        scenario.soundBank(),
                        scenario.localPlayerId(),
                        "allied",
                        () -> clock.addAndGet(60_000_000L));

        try (RealtimeGameSession session =
                new RealtimeGameSession(scenario, recording, false, 30, clock::get)) {
            WorldView current = session.sampleRenderState(clock.get()).current();
            int width = 1024;
            int height = 768;
            SidebarState sidebarState = new SidebarState();
            SnapshotUserInterface ui =
                    new SnapshotUserInterface(
                            width,
                            height,
                            scenario.localPlayerId(),
                            InputContext.NO_TARGET,
                            scenario.sidebarSkin(),
                            scenario.cameosByType(),
                            scenario.rules(),
                            sidebarState);
            SidebarController sidebarController =
                    new SidebarController(
                            ui, scenario.soundBank().catalog(), session::triggerAudio);

            Camera camera = Camera.classicRa2(width - scenario.sidebarSkin().width(), height);
            CameraController cameraController = new CameraController(camera);
            cameraController.lookAt(
                    scenario.focusWorldX(), scenario.focusWorldY(), scenario.focusElevation());
            TacticalInputController tacticalInput =
                    new TacticalInputController(
                            ControlScheme.MODERN,
                            scenario,
                            cameraController,
                            new SelectionManager(),
                            sidebarState,
                            session::triggerAudio);

            // Switch to Infantry tab, click E1 cameo, then right-click cancel via SidebarController
            int sidebarLeft = ui.sidebarLeft();
            sidebarController.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_LEFT,
                            true,
                            sidebarLeft + 26 + 2 * 29 + 5,
                            RetailSidebarSkin.BODY_Y + 39 + 5,
                            0),
                    current,
                    session::submitCommand);
            sidebarController.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_LEFT,
                            true,
                            sidebarLeft + 22 + 10,
                            RetailSidebarSkin.CAMEOS_Y + 1 + 10,
                            0),
                    current,
                    session::submitCommand);
            sidebarController.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_RIGHT,
                            true,
                            sidebarLeft + 22 + 10,
                            RetailSidebarSkin.CAMEOS_Y + 1 + 10,
                            0),
                    current,
                    session::submitCommand);

            // Find owned mobile unit, click to select, and right-click destination to move
            EntityView unit =
                    findOwnedMobileEntity(current, scenario.rules(), scenario.localPlayerId());
            assertNotNull(unit);
            float cellX = FixedConversions.toFloat(unit.x());
            float cellY = FixedConversions.toFloat(unit.y());
            float worldX = scenario.terrainAppearance().displayX(cellX, cellY);
            float worldY = scenario.terrainAppearance().displayY(cellX, cellY);
            ScreenPoint unitPt = camera.worldToScreen(worldX, worldY, scenario.focusElevation());
            tacticalInput.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_LEFT, true, unitPt.x(), unitPt.y(), 0),
                    current,
                    current,
                    1.0f,
                    camera.viewportWidth(),
                    height,
                    clock.get(),
                    session::submitCommand);
            tacticalInput.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_LEFT, false, unitPt.x(), unitPt.y(), 0),
                    current,
                    current,
                    1.0f,
                    camera.viewportWidth(),
                    height,
                    clock.get(),
                    session::submitCommand);
            ScreenPoint destPt =
                    camera.worldToScreen(worldX + 2.0f, worldY + 1.0f, scenario.focusElevation());
            tacticalInput.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_RIGHT, true, destPt.x(), destPt.y(), 0),
                    current,
                    current,
                    1.0f,
                    camera.viewportWidth(),
                    height,
                    clock.get(),
                    session::submitCommand);
            tacticalInput.handle(
                    new WindowInputEvent.MouseButton(
                            KeyCodes.MOUSE_RIGHT, false, destPt.x(), destPt.y(), 0),
                    current,
                    current,
                    1.0f,
                    camera.viewportWidth(),
                    height,
                    clock.get(),
                    session::submitCommand);

            List<AudioCue> recorded = recording.cues();
            assertFalse(recorded.isEmpty());
            assertTrue(recorded.stream().anyMatch(c -> c.kind() == AudioCueKind.UI_CLICK));
            assertTrue(recorded.stream().anyMatch(c -> c.kind() == AudioCueKind.EVA_BUILDING));
            assertTrue(recorded.stream().anyMatch(c -> c.kind() == AudioCueKind.UI_CANCEL));
            assertTrue(recorded.stream().anyMatch(c -> c.kind() == AudioCueKind.VOICE_SELECT));
            assertTrue(recorded.stream().anyMatch(c -> c.kind() == AudioCueKind.VOICE_MOVE));
            assertTrue(recording.plannedCommands().stream().anyMatch(cmd -> cmd.sample() != null));
        }
        recording.close();
        assertTrue(recording.isClosed());

        // Safe tryCreate check in headless sandbox
        Optional<OpenAlAudioEngine> maybeAl =
                OpenAlAudioEngine.tryCreate(
                        scenario.rules(), scenario.soundBank(), scenario.localPlayerId(), "allied");
        maybeAl.ifPresent(OpenAlAudioEngine::close);
    }

    private static int findTypeId(org.openra2.core.api.Rules rules, String logicalId) {
        for (int typeId : rules.unitTypeIds()) {
            if (rules.unit(typeId).logicalId().equalsIgnoreCase(logicalId)) {
                return typeId;
            }
        }
        throw new IllegalStateException("Missing unit rule: " + logicalId);
    }

    private static int firstOwnedId(
            WorldView view, org.openra2.core.api.Rules rules, int ownerId, boolean structure) {
        for (int id : view.entityIds()) {
            EntityView entity = view.entity(id);
            if (entity.isAlive()
                    && entity.ownerId() == ownerId
                    && rules.unit(entity.typeId()).isStructure() == structure) {
                return id;
            }
        }
        return -1;
    }

    private static EntityView findOwnedMobileEntity(
            WorldView view, org.openra2.core.api.Rules rules, int ownerId) {
        int id = firstOwnedId(view, rules, ownerId, false);
        return id < 0 ? null : view.entity(id);
    }

    private static int[] findValidPlacement(
            WorldView view, org.openra2.core.api.Rules rules, int ownerId, int typeId) {
        int w = view.map().width();
        int h = view.map().height();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (BuildingPlacement.canPlaceStructure(view, rules, ownerId, typeId, x, y)) {
                    return new int[] {x, y};
                }
            }
        }
        return null;
    }
}
