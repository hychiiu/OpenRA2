# OpenRA2 架构（锁定版）

OpenRA2 是面向现代多核硬件的**《红色警戒 2》与《尤里的复仇》（RA2 / YR）原生级还原与扩展引擎**。架构核心锁定为五大支柱：**模拟与渲染严格分离、定点确定性逻辑、RA2/YR 一等公民数据建模、面向万级单位的高性能数据布局，以及持久化 GPU 渲染**。

> 所有协作者与 AI 代理必须同时遵守 [AGENTS.md](AGENTS.md)、[docs/ROADMAP.md](docs/ROADMAP.md) 与 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md)。

## 分层

```mermaid
graph TD
    subgraph 内容层
        YR[mods/yr]
        CUSTOM[mods/...]
    end

    subgraph 客户端层
        CLIENT[openra2-client]
        MOD[openra2-mod]
    end

    subgraph 逻辑与渲染
        SIM[openra2-simulation]
        REND[openra2-renderer]
    end

    subgraph 基础层
        CORE[openra2-core]
        ASSETS[openra2-assets]
        TOOLS[openra2-tools]
    end

    YR --> MOD
    CUSTOM --> MOD
    CLIENT --> MOD
    CLIENT --> SIM
    CLIENT --> REND
    SIM --> CORE
    SIM --> ASSETS
    REND --> CORE
    REND --> ASSETS
    MOD --> CORE
    ASSETS --> CORE
    TOOLS --> ASSETS
    TOOLS --> REND
    TOOLS --> SIM
    TOOLS --> YR
```

## 模块职责

| 模块 | 职责 | 依赖 |
|------|------|------|
| `openra2-core` | 定点数学、RNG、逻辑时钟（默认 30 tick/s）、`Command` / `WorldView` / `Simulation` / `Rules` / `AssetIndex`、快照缓冲、校验和。不含具体玩法 | 无原生库 |
| `openra2-assets` | MIX、SHP、PAL、TMP、CSF、VXL、HVA、AUD、WAV、BAG/IDX（及后续 BIK）的解析与写出，统一 `AssetIndex` | core |
| `openra2-simulation` | RA2/YR 一等公民模拟核心：高度/桥梁地形、占格与步兵子格、确定性寻路（A* → HPA*/流场）、攻击与弹道、生产与经济、原生触发器虚拟机、固定逻辑帧调度、存档契约、锁步接口 | core, assets |
| `openra2-renderer` | 渲染接口、绘制计划、多页调色盘图集、VXL 方向缓存、深度缓冲、软件离屏黄金渲染与持久化 Vulkan 实现（唯一允许出现 `vk*` 的地方） | core, assets |
| `openra2-client` | 跨平台桌面入口、GLFW 窗口、键鼠输入到 Command、实时侧边栏/大厅 UI、OpenAL 音频 | core, mod, simulation, renderer |
| `openra2-mod` | 内容包契约、无上限扩展规则接口、MOD 发现与一致性校验 | core |
| `openra2-tools` | **仅限离线辅助工具**：资源查看、回放校验、黄金帧生成与诊断。不得承载主运行时渲染或模拟核心 | assets, renderer, simulation, mods/yr |
| `mods/yr` | 默认内容包；原版 `rules(md).ini` / `art(md).ini` / `sound(md).ini` 及 Ares/Phobos 风格扩展在此转为引擎 `Rules` | 只依赖 `openra2-mod` |

## 依赖规则（红线）

- 禁止循环依赖。
- 渲染只读 `WorldView`，不得依赖 `openra2-simulation` 的实现。
- 内容包只能依赖 `openra2-mod`。
- 模拟使用定点；`float` / `double` 只允许出现在渲染插值和屏幕坐标（由 `config/checkstyle/checkstyle-logic.xml` 强制拦截）。
- 系统更新顺序由 `org.openra2.sim.systems.SystemOrder` 写死：命令应用 → 移动 → 攻击 → 弹道 → 生产 → 触发器 → 结算。不得用不可控顺序的事件总线驱动逻辑。
- `vk*` 和 LWJGL Vulkan 只能出现在 `org.openra2.renderer.vulkan`。
- 原版 INI 解析只能出现在 `mods/yr`。
- `openra2-core` 不得依赖 LWJGL 或其他原生库。
- **主路径回迁约束**：M8–M10 阶段暂存于 `openra2-tools` 的官方体素光栅化、VPL 光照、环境光、阵营色重映射与悬崖接缝逻辑必须在 M12 回迁至 `openra2-renderer` 与 `mods/yr`，此后禁止再向 `openra2-tools` 添加主运行时逻辑。

## 锁定的长期技术方向

### 1. RA2/YR 一等公民建模（拒绝过度抽象）

- 保持清晰的分层与 `mods/*` 扩展能力，但**不以牺牲 RA2/YR 还原度与性能为代价去模拟“任意类型 RTS”**。
- 高度与悬崖、桥梁双层通行、步兵 5 子格、车体/炮塔分离朝向、Locomotor、弹头/护甲矩阵、电力系统、心灵控制与原生 `.map`/`.yrm` 触发器虚拟机，均作为引擎一等公民模型在 `openra2-simulation` 中直接建模。
- 明确不采用 OpenRA 式的深层 OOP `Actor + Trait` 组合树与 MiniYAML 替代原版 INI；模拟层向数据导向的紧凑扁平数组演进，原版 INI 与现代 MOD 扩展保持一等公民地位。

### 2. 性能与万级单位架构红线

- **零热路径全图拷贝**：只读快照（`PublishedMapView`、`ExploredFogOfWar`）必须采用不可变地形共享 + 版本号（revision）复用或增量更新；校验和计算禁止为了遍历而复制整张地图数组。
- **寻路与查找复杂度红线**：
  - 单次寻路必须复用工作区缓冲与 $O(1)$ 启发式计算（M11 已落地）；
  - 单位必须缓存路径，仅在首次寻路、目标变化、路径耗尽或下一格阻塞时触发重算（M11 已落地）；
  - 实体查找必须为 $O(\log N)$ 或 $O(1)$ 直索引，禁止 $O(N)$ 线性扫描（M11 已落地）；
  - M15 起引入空间哈希、HPA* 分层寻路与群组流场，支撑 10,000+ 实体稳定 30Hz。
- **确定性帧内只读并行**：禁止不受控的多线程共享写入或 `parallelStream()`。在 M15 中，只允许模拟主线程对寻路批查询、流场计算、索敌候选集与视野差分做**确定性分片只读并行**，屏障同步后由主线程按实体 ID 升序提交，确保 1 线程与 N 线程逐帧校验和逐位一致。

### 3. 持久化 GPU 渲染方向（详见 [docs/RENDERING_AUDIT.md](docs/RENDERING_AUDIT.md)）

- 保持「GPU 调色盘查找 + 保留 `voxels.vpl` 原版级像素光栅化（按需方向缓存）」的路线，兼顾超越 OpenRA 的原版画面还原度与现代 Vulkan 吞吐。
- M12 必须完成：多页持久化图集（打破 4096 单图集上限）、等距视口裁剪、窗口模式零 CPU 回读与多帧并行飞行、像素级深度缓冲（`TMP.zData` / `ZAdjust`）、多混合管线（不透明/阴影/加法/Alpha）以及 `(prev, curr, alpha)` 渲染插值。

### 4. 与 OpenRA 的参考及协议边界

- 仓库当前以 **Apache License 2.0** 净室独立开发，仅允许参考 OpenRA 的公开规格、架构经验与数学概念，严禁直接复制/直译其 GPL-3.0 源代码。
- 若未来项目维护者决定直接移植 OpenRA 源码，必须先将仓库许可证切换为 **GPL-3.0-or-later**，并在 `LICENSE`、`README.md` 与对应源文件头显式标注版权与来源（详规见 [AGENTS.md](AGENTS.md) 第 4 节）。

## 运行时线程

- **模拟线程**：按固定逻辑帧推进，默认 30Hz。超时不得跳帧或追帧，锁步下应让整局同步降速。
- **客户端主线程**：负责 GLFW 窗口、输入采集、读取只读快照、渲染插值、Vulkan 提交与呈现。画面帧率（60/144Hz+）与逻辑帧率完全解耦，插值结果严禁写回模拟。
- **音频线程**：只消费已发布快照之差产出的可观察事件，经 OpenAL 播放。

输入先变成带玩家标识和逻辑帧号的 `Command`，由主线程入队，模拟线程按帧取出后经 `CommandBatch` 的确定性顺序执行。每帧结束发布一份只读 `WorldView`。`SnapshotBuffer` 使用单写单采的三缓冲协议：采集方可以在同一帧内把快照引用交给渲染、界面和音频，但这些使用者必须在下一次采集前结束读取。

## 当前骨架已经完整实现的部分

下列类型与能力已经实现、测试，并且不是占位：

- `Fixed16`（I16F16，半分远离零的乘除法，溢出即失败）、`Angle`（65536 等分确定性角度）、`DeterministicRng`（xoroshiro128++）、`Checksum` / `Checksums`（FNV-1a 64，小端）、`GameClock`、`SnapshotBuffer`
- `Command`、`CommandType`、`CommandBatch`、`AssetId`、`AssetKind`、`AssetBytes`、`SystemOrder` / `SystemPhase`、`Path`、`PathQuery`、`CellRef`、`DrawPlan`、`Camera`
- 调色盘精灵批（含 `extraOnly` 附加图块键修复）、索引图集打包、软件等距离屏渲染，以及 Vulkan 离屏/窗口路径（含与软件渲染器一致的 50% 阴影半暗混合）
- `MixFile` / `ShpFile` / `PalFile` / `TmpFile` / `CsfFile` / `VxlFile` / `HvaFile` / `AudFile` / `WavFile` / `AudioBagArchive`（自有或合成夹具上的解析与写出；SHP 的 RLE-Zero 解码会钳制原版编码器多写的行尾透明像素）
- `RetailPaths` / `RetailMixLibrary` / `RetailSceneAssets`（本机零售目录定位与 MIX 读取，不把零售文件写入仓库）
- `InspectApplication`（MIX 列出/提取、SHP/TMP/PAL/VXL 导 PNG、AUD 导 WAV、合成与官方地图等距渲染、侧边栏叠画、存档往返、声音提示）
- `DeterministicSimulation`（工作区复用与 $O(1)$ 启发式确定性 A*、单位路径缓存、$O(\log N)$ 实体查找、版本号缓存只读快照与零拷贝校验和、MOVE/STOP、ATTACK/ATTACK_MOVE、PRODUCE/CANCEL_PRODUCTION、建筑 PLACE 与多格占地、弹道与死亡结算、二进制存档恢复、合成训练战役触发器）
- `SnapshotUserInterface`（支持原版侧边栏皮肤 `RetailSidebarSkin`）、`RecordingAudioEngine`、`SoftwareGameApplication`
- `BinarySaveFormat`（[docs/SAVE_FORMAT.md](docs/SAVE_FORMAT.md)）、合成建筑放置规则（[docs/PLACEMENT.md](docs/PLACEMENT.md)）、`InProcessLockstepSession` 与 `LockstepMatch`（[docs/LOCKSTEP_FORMAT.md](docs/LOCKSTEP_FORMAT.md)）

其余能力以完整契约（接口与不可变数据类型）落下。凡是还不能正确写完的部分，都不会提供返回空值或抛出“未实现”的假实现。

## 实施里程碑

完整的 M1–M20 里程碑规划、当前状态、OpenRA 协议边界、验收标准与偏差记录已统一迁移至 **[docs/ROADMAP.md](docs/ROADMAP.md)** 维护：

- **M1–M10**：✅ 已完成（基础引擎骨架、原版 6 剧场静态预览、INI 导入、原版侧边栏皮肤）。
- **M11**：✅ 已完成（2026-12-05，寻路与快照性能隐患止血、渲染一致性修复、架构与代理规范定型）。
- **M12**：✅ 已完成（2026-12-05，核心渲染自 `openra2-tools` 迁出与命名规范化、多页增量 `R8G8_UINT` 持久化图集与双帧并行零回读 Vulkan 呈现、等距视口精确裁剪、脚点 `sortY` 与硬件/软件深度缓冲、体素 32/64 朝向图集缓存、5 种混合模式管线与帧间插值）。
- **M13**：✅ 已完成（2026-12-06，`M13-1a`–`M13-5` 全量收官：双通道裁剪与全画布叠加、30Hz 模拟/渲染/音频解耦主循环、`openra2-mod` SPI 官方地图与原版侧边栏装配、高地拾取与现代/经典双方案、生产/放置/采矿/胜负闭环、动态战争迷雾与交互式雷达、`R-08` 清零及 WAV/DVI IMA ADPCM/BAG 24 声道 OpenAL 原版音效/EVA 语音）。
- **M14–M20**：⬜ 依次推进 RA2/YR 一等公民物理模型与 `WorldState` 拆分 → 万级单位 HPA*/流场/确定性并行 → RA2 完整玩法 → YR 完整玩法 → 原生 `.map`/`.yrm` 触发器战役与 `.bik` → 遭遇战 AI/互联网锁步/桌面打包 → 无上限现代 MOD 与 Ares/Phobos 兼容。
