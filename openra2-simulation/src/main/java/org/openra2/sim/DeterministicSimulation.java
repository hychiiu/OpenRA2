package org.openra2.sim;

import java.util.Objects;
import org.openra2.core.api.CommandBatch;
import org.openra2.core.api.Rules;
import org.openra2.core.api.Simulation;
import org.openra2.core.api.WorldSpec;
import org.openra2.core.api.WorldView;
import org.openra2.core.save.GameSave;
import org.openra2.core.snapshot.SnapshotBuffer;
import org.openra2.sim.campaign.Mission;
import org.openra2.sim.save.BinaryGameSave;
import org.openra2.sim.scenario.SyntheticWorldSpec;
import org.openra2.sim.state.PublishedWorldView;
import org.openra2.sim.state.SnapshotSlot;
import org.openra2.sim.state.WorldState;
import org.openra2.sim.systems.ApplyCommandsSystem;
import org.openra2.sim.systems.AttackSystem;
import org.openra2.sim.systems.MovementSystem;
import org.openra2.sim.systems.ProductionSystem;
import org.openra2.sim.systems.ProjectileSystem;
import org.openra2.sim.systems.SettlementSystem;
import org.openra2.sim.systems.SimulationSystem;
import org.openra2.sim.systems.SystemOrder;
import org.openra2.sim.systems.SystemPhase;
import org.openra2.sim.systems.TriggerSystem;
import org.openra2.sim.world.GridGameMap;

/**
 * 本节点的确定性模拟实现。
 *
 * <p>加载后立即发布第 0 帧快照，其中包含起始格上已经占格的单位。{@link #step(CommandBatch)} 要求批次帧号等于当前时钟，然后按 {@link
 * SystemOrder} 跑完所有阶段，把时钟推进恰好一帧并发布新的只读 {@link WorldView}。超时不会跳帧，因为本实现没有追帧逻辑。
 *
 * <p>快照通过 {@link SnapshotBuffer} 的三缓冲协议发布。{@link #view()}
 * 返回的是每次捕获的不可变副本，因此在后续步进之后，先前拿到的快照仍然稳定。本节点支持沿路径的 {@code MOVE}、{@code STOP}、{@code ATTACK}、{@code
 * ATTACK_MOVE}、预扣费用的 {@code PRODUCE} 与 {@code CANCEL_PRODUCTION}，以及建筑 {@code
 * PLACE}。绑定任务时，触发器阶段会判定胜负。
 *
 * <p>本实现加载 {@link SyntheticWorldSpec}。原版地图文件不在本模块解析；调用方可以把已经解码的 {@link GridGameMap} 一并传入 {@link
 * #load(SyntheticWorldSpec, Rules, GridGameMap)}。
 */
public final class DeterministicSimulation implements Simulation {

    private WorldState world;
    private SimulationSystem[] systems;
    private SnapshotBuffer<SnapshotSlot> snapshots;
    private WorldView latest;

    /** 构造一个尚未加载对局的模拟器。 */
    public DeterministicSimulation() {}

    @Override
    public void load(WorldSpec spec, Rules rules) {
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(rules, "rules");
        if (!(spec instanceof SyntheticWorldSpec synthetic)) {
            throw new IllegalArgumentException(
                    "本节点只加载 SyntheticWorldSpec，收到: " + spec.getClass().getName());
        }
        bindWorld(new WorldState(synthetic, rules));
    }

    /**
     * 加载合成规格，并使用调用方提供的网格地图作为地形与通行性来源。
     *
     * @param spec 合成世界规格，不得为 {@code null}
     * @param rules 规则表，不得为 {@code null}
     * @param map 网格地图，不得为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     * @throws IllegalArgumentException 若规格、地图与规则无法组成合法对局
     */
    public void load(SyntheticWorldSpec spec, Rules rules, GridGameMap map) {
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(map, "map");
        bindWorld(new WorldState(spec, rules, map));
    }

    /**
     * 绑定世界并发布第 0 帧快照。
     *
     * @param world 世界状态
     */
    private void bindWorld(WorldState world) {
        this.world = world;
        this.systems = createSystems(world);
        this.snapshots =
                new SnapshotBuffer<>(new SnapshotSlot(), new SnapshotSlot(), new SnapshotSlot());
        publishLatest();
    }

    /**
     * 加载一条合成任务，绑定目标并立即发布包含任务状态的第 0 帧快照。
     *
     * @param mission 任务，不得为 {@code null}
     * @throws NullPointerException 若 {@code mission} 为 {@code null}
     * @throws IllegalArgumentException 若任务的世界规格无法被本实现加载
     */
    public void loadMission(Mission mission) {
        Objects.requireNonNull(mission, "mission");
        load(mission.worldSpec(), mission.rules());
        this.world.attachMission(mission);
        publishLatest();
    }

    /**
     * 为当前已加载的世界绑定一条任务并立即刷新对外快照。
     *
     * @param mission 任务，不得为 {@code null}
     * @throws NullPointerException 若 {@code mission} 为 {@code null}
     * @throws IllegalStateException 若当前未加载世界或已绑定任务
     */
    public void attachMission(Mission mission) {
        Objects.requireNonNull(mission, "mission");
        ensureLoaded();
        this.world.attachMission(mission);
        publishLatest();
    }

    @Override
    public void step(CommandBatch commands) {
        Objects.requireNonNull(commands, "commands");
        ensureLoaded();
        long current = world.clock().tick();
        if (current > Integer.MAX_VALUE || commands.tick() != (int) current) {
            throw new IllegalArgumentException(
                    "批次帧号 " + commands.tick() + " 与当前逻辑帧 " + current + " 不一致");
        }
        // 结算之前先把时钟推进到即将发布的帧号，这样快照的 tick 与校验和写入的是同一帧。
        for (int i = 0; i < systems.length; i++) {
            if (systems[i].phase() != SystemPhase.SETTLEMENT) {
                systems[i].step(world, commands);
            }
        }
        world.clock().advance();
        for (int i = 0; i < systems.length; i++) {
            if (systems[i].phase() == SystemPhase.SETTLEMENT) {
                systems[i].step(world, commands);
            }
        }
        publishLatest();
    }

    @Override
    public WorldView view() {
        ensureLoaded();
        return latest;
    }

    @Override
    public long checksum() {
        ensureLoaded();
        return latest.checksum();
    }

    /**
     * 按写死的阶段顺序构造本帧系统表。
     *
     * @param world 世界状态
     * @return 与 {@link SystemOrder#phases()} 一一对应的系统
     */
    private static SimulationSystem[] createSystems(WorldState world) {
        SimulationSystem[] systems = new SimulationSystem[SystemOrder.phases().size()];
        int index = 0;
        for (SystemPhase phase : SystemOrder.phases()) {
            systems[index++] =
                    switch (phase) {
                        case APPLY_COMMANDS -> new ApplyCommandsSystem(world);
                        case MOVEMENT -> new MovementSystem(world);
                        case ATTACK -> new AttackSystem(world);
                        case PROJECTILES -> new ProjectileSystem(world);
                        case PRODUCTION -> new ProductionSystem(world);
                        case TRIGGERS -> new TriggerSystem(world);
                        case SETTLEMENT -> new SettlementSystem(world);
                    };
        }
        return systems;
    }

    /** 捕获当前状态并发布到三缓冲，同时保留不可变引用给 {@link #view()}。 */
    private void publishLatest() {
        PublishedWorldView snapshot = PublishedWorldView.capture(world);
        snapshots.writable().set(snapshot);
        snapshots.publish();
        this.latest = snapshot;
    }

    /**
     * 确认已经加载对局。
     *
     * @throws IllegalStateException 若尚未加载
     */
    @Override
    public GameSave save() {
        ensureLoaded();
        return world.toSave();
    }

    @Override
    public void loadSave(GameSave save, Rules rules) {
        Objects.requireNonNull(save, "save");
        Objects.requireNonNull(rules, "rules");
        if (!(save instanceof BinaryGameSave binary)) {
            throw new IllegalArgumentException(
                    "本实现只加载 BinaryGameSave，收到: " + save.getClass().getName());
        }
        this.world = new WorldState(binary, rules);
        this.systems = createSystems(world);
        this.snapshots =
                new SnapshotBuffer<>(new SnapshotSlot(), new SnapshotSlot(), new SnapshotSlot());
        publishLatest();
    }

    private void ensureLoaded() {
        if (world == null || latest == null) {
            throw new IllegalStateException("尚未加载对局");
        }
    }
}
