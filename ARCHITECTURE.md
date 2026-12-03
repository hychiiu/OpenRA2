# OpenRA2 架构

OpenRA2 是通用 RTS 引擎。核心思路是：模拟与渲染分离、逻辑使用定点以保证确定性、锁步联机后置。YR 只是默认内容包。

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
| `openra2-assets` | MIX、SHP、PAL、TMP、CSF、VXL、HVA、AUD 的解析与写出，统一 `AssetIndex` | core |
| `openra2-simulation` | 地图、占格、确定性寻路、攻击与弹道、生产队列、固定逻辑帧调度、指令队列、系统更新、存档契约、锁步接口 | core, assets |
| `openra2-renderer` | 渲染接口、绘制计划、调色盘精灵批与软件离屏渲染；Vulkan 实现（唯一允许出现 `vk*` 的地方） | core, assets |
| `openra2-client` | 桌面入口、GLFW 窗口、输入到 Command、UI、音频 | core, mod, simulation, renderer |
| `openra2-mod` | 内容包契约、发现与加载 | core |
| `openra2-tools` | 资源查看、回放、黄金帧、合成模拟演示；运行时把零售 INI 交给 `mods/yr` 导入 | assets, renderer, simulation, mods/yr |
| `mods/yr` | 默认内容包；原版 INI 在这里转成引擎 `Rules` | 只依赖 `openra2-mod` |

## 依赖规则

- 禁止循环依赖。
- 渲染只读 `WorldView`，不得依赖 `openra2-simulation` 的实现。
- 内容包只能依赖 `openra2-mod`。
- 模拟使用定点；`float` / `double` 只允许出现在渲染插值和屏幕坐标。
- 系统更新顺序由 `org.openra2.sim.systems.SystemOrder` 写死：命令应用 → 移动 → 攻击 → 弹道 → 生产 → 触发器 → 结算。不得用事件总线驱动逻辑。
- `vk*` 和 LWJGL Vulkan 只能出现在 `org.openra2.renderer.vulkan`。
- 原版 INI 解析只能出现在 `mods/yr`。
- `openra2-core` 不得依赖 LWJGL 或其他原生库。

## 运行时线程

- 模拟线程按固定逻辑帧推进，默认 30Hz。超时不得跳帧或追帧，锁步下应让整局变慢。
- 客户端主线程负责窗口、输入、采集快照、提交绘制和呈现。画面帧率与逻辑帧率独立，可以对快照做视觉插值，但插值结果不得写回模拟。
- 音频线程只消费已发布快照中可观察的事件。

输入先变成带玩家标识和逻辑帧号的 `Command`，由主线程入队，模拟线程按帧取出后经 `CommandBatch` 的确定性顺序执行。每帧结束发布一份只读 `WorldView`。`SnapshotBuffer` 使用单写单采的三缓冲协议：采集方可以在同一帧内把快照引用交给渲染、界面和音频，但这些使用者必须在下一次采集前结束读取。

## 当前骨架已经完整实现的部分

下列类型已经实现、测试，并且不是占位：

- `Fixed16`（I16F16，半分远离零的乘除法，溢出即失败）
- `Angle`（65536 等分的确定性角度）
- `DeterministicRng`（xoroshiro128++）
- `Checksum` / `Checksums`（FNV-1a 64，小端）
- `GameClock`
- `SnapshotBuffer`
- `Command`、`CommandType`、`CommandBatch`
- `AssetId`、`AssetKind`、`AssetBytes`
- `SystemOrder` / `SystemPhase`
- `Path`、`PathQuery`、`CellRef`
- `DrawPlan`、`Camera` 以及相关绘制描述
- 调色盘精灵批、索引图集打包、软件等距离屏渲染，以及可选的 Vulkan 离屏/窗口路径
- `ModDescriptor`、`ReplayRecord`
- `MixFile` / `ShpFile` / `PalFile` / `TmpFile` / `CsfFile` / `VxlFile` / `HvaFile` / `AudFile`（自有或合成夹具上的解析与写出；SHP 的 RLE-Zero 解码会钳制原版编码器多写的行尾透明像素）
- `RetailPaths` / `RetailMixLibrary` / `RetailSceneAssets`（在本机定位零售目录，按文件名哈希读取内嵌 MIX，把原版 TMP/SHP/PAL 装配进软件等距场景；不把零售文件写入仓库）
- `InspectApplication`（列出与提取 MIX 条目，把 SHP/TMP/PAL/VXL 写成 PNG，把 AUD 写成 WAV，把合成或原版等距场景、模拟快照写成 PNG，叠画侧边栏，做存档往返，或列出声音提示）
- `DeterministicSimulation`（合成地图占格、沿路径的 MOVE/STOP、ATTACK/ATTACK_MOVE、预扣费用的 PRODUCE/CANCEL_PRODUCTION、建筑 PLACE 与多格占地、弹道与死亡结算、完整二进制存档恢复、三缓冲只读快照；TRIGGERS 阶段会为绑定的合成任务判定胜负）
- `SnapshotUserInterface`、`RecordingAudioEngine`、`SoftwareGameApplication`（只读快照上的侧边栏，有零售资源时用原版铬件与图标，否则用合成皮肤；由快照差决定的声音提示；无窗口软件入口）
- `BinarySaveFormat`（显式小端 `OR2S`/`OR2E` 第 2 版布局，见 [docs/SAVE_FORMAT.md](docs/SAVE_FORMAT.md)）
- 合成建筑放置规则（见 [docs/PLACEMENT.md](docs/PLACEMENT.md)）
- `InProcessLockstepSession` 与 `LockstepMatch`（进程内锁步：同一帧交换指令并以校验和对账，不回滚、不跳帧；帧布局见 [docs/LOCKSTEP_FORMAT.md](docs/LOCKSTEP_FORMAT.md)）
- 合成训练战役（歼灭敌军、到达单元格），目标在触发器阶段求值并发布到 `WorldView.mission()`
- 软件等距渲染可以根据 `WorldView` 把实体画到对应单元格上；`IsoSceneBinding` 可按单位类型选择 SHP，并让多格建筑只在占地中心放置一个精灵

其余能力以完整契约（接口与不可变数据类型）落下。凡是还不能正确写完的部分，都不会提供会返回空值或抛出“未实现”的假实现。

## 实施顺序

1. 资源解析与查看器，使用自有或合成夹具。
2. 调色盘精灵批和地形块，画出一小块等距场景。
3. 最小模拟：占格、一个单位按命令移动，快照能被画出来。
4. 寻路、攻击、生产。（本步已实现确定性 A*、沿路径占格、武器射程开火、弹道命中、结算死亡，以及预扣费用的生产队列。）
5. 侧边栏、音频和存档。（本步已实现：只读快照上的合成侧边栏、由连续两份 WorldView 之差决定的声音提示、无窗口 SoftwareGameApplication，以及可完整恢复时钟、RNG、世界状态与校验和的显式二进制存档。）
6. 锁步联机与战役。（本步已实现进程内锁步对账与一条可运行的合成训练战役。原版 INI 与互联网传输栈仍属于后续工作。）
7. 建筑放置。（本步已实现 `CommandType.PLACE`：建筑生产完成后进入待放置队列，按多格占地检查边界、地形、空闲与邻接后落成；电力由存活单位规则合计。互联网锁步传输与原版 INI 仍不属于本步。）
8. 原版资源预览。（本步已把本机尤里的复仇 MIX 接到软件等距渲染：里程碑预览与相关验证在检测到零售目录时必须使用原版 TMP/SHP/PAL，没有目录时用 `assumeTrue` 跳过。查找约定见 [docs/RETAIL.md](docs/RETAIL.md)。）
9. 运行时导入原版规则并绑定建筑完成图。（本步已实现 `mods/yr` 的 INI 解析与绑定：从零售 MIX 读取 `rules.ini` / `art.ini` / `rulesmd.ini`，用于图像名、占地、电力和造价；温带完成态优先 `gt*`，本 Incomplete 包回退到 `generic.mix` 的 `ggpowr.shp` / `ggpile.shp` 并叠画 `ActiveAnim`，不用雪地 `ga*` 冒充温带图。互联网锁步传输仍不属于本步。）
10. 原版侧边栏与生产图标。（本步已实现：从 `sidec01.mix`、`language.mix`/`cameo.mix` 和 `cache.mix` 运行时加载盟军侧边栏铬件、`cameo.pal` 生产图标、`sidebar.pal` 与 `grad6fnt` 资金数字；`SnapshotUserInterface` 委托 `RetailSidebarSkin`。没有零售目录或界面条目时命令失败或测试跳过，不会把合成黄字当作原版验收。互联网锁步传输仍不属于本步。）
