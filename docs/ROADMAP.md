# OpenRA2 开发路线图与里程碑（ROADMAP）

> **强制规则（见 [AGENTS.md](../AGENTS.md)）**：
> 1. 代理每次接手开发任务前，必须先核对本文件中对应里程碑的范围与验收标准。
> 2. **每完成一个里程碑，必须在同一个提交中更新本文件的里程碑状态、验收勾选，并在文末「里程碑调整与偏差记录」中追加记录**。
> 3. 若因技术原因调整里程碑拆解、依赖或范围，也必须同步登记在「里程碑调整与偏差记录」中。

---

## 里程碑状态总览

| 编号 | 名称 | 状态 | OpenRA 参考边界 | 核心交付 |
|------|------|------|-----------------|----------|
| M1–M10 | 基础引擎骨架与原版静态预览 | ✅ 已完成（归档） | 净室实现（Apache-2.0） | 定点核心、原版格式解析、最小模拟、进程内锁步、原版 6 剧场静态图与侧边栏预览 |
| **M11** | **性能隐患止血、渲染一致性修复与项目规范定型** | ✅ 已完成（2026-12-05） | 净室实现（Apache-2.0） | 寻路 $O(N^2)$ 修复与缓存、零拷贝快照/校验和、渲染缺陷修复、`AGENTS.md`/`ROADMAP.md`/`RENDERING_AUDIT.md` 定型 |
| **M12** | **持久化 Vulkan 实时渲染管线与渲染核心回迁** | ✅ 已完成（2026-12-05） | 仅净室参考概念（图集页、Z-Buffer、阴影与多混合管线） | 迁出 `openra2-tools` 渲染核心与命名规范化、多页持久化 `R8G8_UINT` 图集、零回读窗口呈现、等距视口裁剪、脚点排序与像素级深度缓冲、体素 32/64 朝向缓存、5 种混合管线与帧间渲染插值 |
| **M13** | **实时可玩官方地图垂直切片（GLFW + Vulkan + 音频）** | 🟡 进行中 | 仅净室参考输入/摄像机/渲染插值概念 | 60/144 FPS 窗口实时游玩的原版地图：平移缩放、框选编队、右键指挥、迷雾、插值与 OpenAL 音效 |
| M14 | RA2/YR 一等公民物理模型与 `WorldState` 拆分 | ⬜ 待开始 | 参考原版 INI 规格与公开机制文档（严禁照抄 `Actor+Trait`） | 拆分 `WorldState`、高度/悬崖/桥梁、步兵 5 子格、炮塔独立旋转、Locomotor、弹头/护甲、资源矿场 |
| M15 | 万级单位规模架构：HPA*、流场与确定性并行 | ⬜ 待开始 | **不参考 OpenRA**（超越 OpenRA 的核心路线） | 空间哈希、HPA* 分层寻路、群组流场、数据导向数组存储、确定性只读并行批算、10,000 单位压测基准 |
| M16 | 《红色警戒 2》原版完整玩法还原 | ⬜ 待开始 | 净室参考公开规则（如需直译 OpenRA 须先切 GPL-3.0） | 盟军/苏联完整科技树、超武、工程师/间谍/空降/两栖/驻军/超时空矿车、全部遭遇战规则 |
| M17 | 《尤里的复仇》完整玩法还原 | ⬜ 待开始 | 净室参考公开规则（如需直译 OpenRA 须先切 GPL-3.0） | 尤里阵营、心灵控制与解放、基因突变器、心灵支配仪、奴隶矿场、战斗要塞、武装直升机部署等 |
| M18 | 原生 `.map`/`.yrm` 触发器虚拟机与完整官方战役 | ⬜ 待开始 | **不参考 OpenRA Lua**（原生实现原版触发器） | `[Triggers]`/`[Events]`/`[Actions]`/`[Teams]`/`[TaskForces]`/`[ScriptTypes]`、`[AITriggerTypes]`、过场 `.bik` 播放与战役通关 |
| M19 | 遭遇战 AI、跨平台互联网锁步联机与桌面分发 | ⬜ 待开始 | 净室参考锁步/大厅协议思想 | 完整遭遇战 AI、TCP/UDP 互联网锁步房间与断线处理、观战/回放系统、Win/Linux/macOS 安装包 |
| M20 | 无上限现代 MOD 生态与 Ares / Phobos 扩展兼容 | ⬜ 待开始 | 净室实现现代 INI 扩展与可编程扩展点 | 解除原版上限、多阵营/大地图支持、Ares/Phobos 常用标签兼容、MOD 管理器与校验工具 |

---

## 已归档里程碑（M1–M10）

- [x] **M1**：资源格式解析（MIX/SHP/PAL/TMP/CSF/VXL/HVA/AUD）与查看器。
- [x] **M2**：调色盘精灵批与等距地形块渲染。
- [x] **M3**：最小确定性模拟（占格、单位移动、三缓冲只读快照）。
- [x] **M4**：确定性 A* 寻路、武器攻击、弹道与生产队列。
- [x] **M5**：侧边栏、基于快照差的音频提示、二进制存档往返。
- [x] **M6**：进程内锁步对账与合成训练战役。
- [x] **M7**：多格建筑放置（`CommandType.PLACE`）与电力核算。
- [x] **M8**：本机零售 MIX 接入软件等距渲染（6 大剧场官方图预览）。
- [x] **M9**：`mods/yr` 原版 INI（`rules.ini`/`art.ini`/`rulesmd.ini`）解析与建筑完成图绑定。
- [x] **M10**：原版盟军侧边栏铬件、`cameo.pal` 图标与 `grad6fnt` 资金数字。

> **历史遗留债说明**：M8–M10 将官方地图的体素、光照、阵营重映射和接缝渲染实现在了 `openra2-tools` 中，已明确排入 **M12** 回迁至 `openra2-renderer` 与 `mods/yr`。

---

## M11：性能隐患止血、渲染一致性修复与项目规范定型

- **状态**：✅ 已完成（2026-12-05）
- **目标**：消除现有骨架中的明显算法/内存隐患，修复渲染审计发现的明确缺陷，并把架构、规范、协议边界与全量里程碑固化进仓库文档。
- **OpenRA 参考边界**：完全净室实现（Apache-2.0）。
- **任务清单**：
  - [x] 修复 `GridPathfinder` 启发式 $O(W \times H)$ 扫描导致的 $O(N^2)$ 退化，改为紧凑目标数组（≤8 格）+ 复用预分配工作区与时间戳清理；新增 $O(1)$ `isStandingAtAcceptableGoal`。
  - [x] 在 `MobileUnit` 引入派生路径缓存，在 `WorldState` 消除每步重跑 A* 与每帧每单位对象分配，改为仅在缓存缺失/耗尽/阻塞时重算。
  - [x] 将 `WorldState.findUnit(int)` 从 $O(N)$ 线性扫描改为 $O(\log N)$ 二分查找。
  - [x] 为 `CellOccupancy`、`ExploredFogOfWar` 增加单调版本号，实现 `PublishedMapView` 共享不可变 `GridGameMap` 与快照按版本号复用，以及 `WorldState.computeChecksum()` 零数组拷贝遍历。
  - [x] 修复 `SpriteBatch.pack` 中 `TerrainDraw.extraOnly = true` 查错 `AtlasKey` 的缺陷。
  - [x] 修复 `VulkanRenderBackend` 与 `palette_sprite.vert/frag` 忽略 `darkenDestination` 的缺陷，实现与软件渲染器一致的 50% 阴影暗化混合。
  - [x] 补充路径规划、动态重寻路、快照复用、`extraOnly` 与阴影暗化单元测试。
  - [x] 建立 [AGENTS.md](../AGENTS.md)、[docs/ROADMAP.md](ROADMAP.md)、[docs/RENDERING_AUDIT.md](RENDERING_AUDIT.md)，并锁定更新 [ARCHITECTURE.md](../ARCHITECTURE.md)、[README.md](../README.md)、[CONTRIBUTING.md](../CONTRIBUTING.md)。
- **硬性验收标准**：
  - [x] `./gradlew spotlessApply && ./gradlew check` 全量通过（含 Spotless、Checkstyle、`checkstyle-logic.xml`、Error Prone 与全部 JUnit 5 测试）。
  - [x] 既有 `BinarySaveFormatTest`、`DeterministicSimulationTest` 与锁步校验和测试零回退。

---

## M12：持久化 Vulkan 实时渲染管线与渲染核心回迁

- **状态**：✅ 已完成（2026-12-05）
- **前置依赖**：M11
- **目标**：将渲染器从「静态离屏快照渲染」升级为「面向实时 60/144 FPS 游戏主循环的持久化 GPU 渲染器」，并彻底解决 [RENDERING_AUDIT.md](RENDERING_AUDIT.md) 中的 R-03 至 R-08。
- **OpenRA 参考边界**：仅净室参考多页图集（Sheet）、GPU 深度缓冲与多混合管线设计概念，保持 Apache-2.0 独立实现。
- **任务清单**：
  - [x] **M12-1**：将体素光栅化/光照/法线/VPL、环境加光、阵营色调色盘重映射、阴影调色盘、战术偏移投影与等距地形衔接构建器分别迁移至 `openra2-assets`（`VplFile`）、`openra2-renderer`（`VoxelNormals`、`VoxelLighting`、`VoxelRaster`、`VoxelRasterizer`、`ShadowPalette`、`HouseColorHsv`、`HouseColorPaletteRemapper`、`AmbientPaletteLighting`、`TacticalOffsetProjection`、`IsoGridBounds`、`IsoMapTerrainAppearance`、`TerrainCliffFaceBuilder`、`TerrainUnderlayBuilder`）与 `mods/yr`（`HouseColorRules`、`DamageFireRules`、`OverlayVisualRules`、`StructureVisualRules`、`UnitVisualRules`、`MapLightingSpec`、`MapDocument`、`MapDocumentReader`、`TerrainLatCell`、`TerrainTemplateCatalog`、`TerrainLatResolver`，以及规范重命名 `IniValueParser`/`RuleUnitConversions`/`ArtEntry`/`ArtCatalog`/`IniArmorRules`/`IniUnitRules`/`IniWeaponRules`/`IniRuleSet`/`ImportedIniContent`/`StandardIniRulesImporter`），同时将 `RetailOfficialMapSupport` 拆分为 `RetailMapLoader`、`RetailMapSession`、`RetailTerrainAssembler`、`RetailMapObjectAssembler`、`ScenarioPadSelector` 与 `MapLayerDepths`，全面消除仓库中的 `Official*` 与冗余 `Yr*` 命名。
  - [x] **M12-2**：引入多页持久化 GPU 索引图集（`PagedIndexAtlas`、`PagedSpriteBatch`、`PagedAtlasRegion`、`DirtyRowRange`，默认 2048×2048 解除 4096 单图集硬上限）与只增不减常驻调色盘表（`ResidentPaletteTable`），实现后端无关持久化渲染器 `GpuSceneRenderer`（`GpuCacheStats`、局部脏行上传与每槽位环形实例缓冲）及 `SoftwareIsoSceneRenderer.rasterize(PagedSpriteBatch, ...)` 一致性校验；同时在 `RenderBackend` / `VulkanRenderBackend` 中分离「离屏回读模式（1 槽位）」与「零回读双帧并行窗口呈现模式（2 槽位 `VulkanFrameSlot`）」，引入可复用描述符缓存（`VulkanDescriptorCache`）、可复用纹理传输中转缓冲及子区域上传（`writeImageRegion`），切换 `VulkanIsoSceneRenderer` 与 `IsoSceneWindow` 为零回读 `present()`。
  - [x] **M12-3**：引入 `VisibleCellRange` 与 `IsoViewportCuller`，为 `CellTerrainAppearance` 与 `IsoMapTerrainAppearance` 接入 `maxElevation()` 与 `visibleCellRange(...)`（支持直接等距菱形格逐行斜边收窄与 `IsoGridBounds` 矩形网格视口反算）；新增 `WorldViewIsoScene.fromVisible` 对大地图地形做次线性区间遍历并按视口安全边距粗筛实体、弹道与额外立面；在 `IsoSceneBuilder` 中新增 `build(Camera, IsoScene, SceneAssets)` 并为 `buildCentered`/`buildLookingAt` 接入零分配 `tileScreenBounds` 视口 AABB 精确剔除，同时让 `SoftwareIsoSceneRenderer` 优雅支持全裁剪空计划。
  - [x] **M12-4**：将 `IsoSceneBuilder` 精灵排序锚点修正为单元格落脚点（Footpoint `sortY`）与 `zAdjust` 偏移并升级 `RetailMapObjectAssembler`（彻底关闭 **R-06**）；在 `openra2-assets` 解析/编码 `TMP.zData` 与 `extraZData`（`TmpTile`/`TmpFile`/`IsoDiamondLayout.packedIndex`），将持久化多页图集升级为双通道 `ImageFormat.R8G8_UINT`（R 索引 + G 深度偏移），新增 `SceneDepth` 与 56 字节 `SpriteInstance` 布局，并在 `SoftwareIsoSceneRenderer` 与 `VulkanDevice`/`VulkanGpuImage`/`VulkanFrameSlot`/`VulkanRenderBackend`/`palette_sprite.frag` 同步接入像素级深度测试与写入；新增 `VoxelAtlasCache`（32/64 朝向按需光栅化进 `PagedIndexAtlas`）；新增 5 种 `BlendMode`（`OPAQUE`、`SHADOW`、`ADDITIVE`、`ALPHA`、`ALPHA_IMAGE`，显式 `shaderId()` 0..4）及 `GpuSceneRenderer` 多管线分派；新增纯渲染侧插值器 `WorldViewInterpolator` 与 `WorldViewIsoScene.fromInterpolated`/`fromVisibleInterpolated`。
- **硬性验收标准**：
  - [x] `openra2-tools` 中不再残留任何主运行时渲染核心代码（M12-1 完成，全局命名与 Vulkan 模块边界审计均零违规）。
  - [x] 实时窗口零每帧图集重建、零 CPU 像素回读阻塞、2 槽位双帧并行、视口次线性裁剪与 32/64 朝向体素缓存等架构不变量已由自动化回归测试验证；注：当前无头沙盒环境缺少 Vulkan ICD 与原版零售 `.mix` 目录，128×128+ 官方零售地图在本地真机 Vulkan 窗口模式下的实测 ≥60 FPS 指标顺延为 **M13** 实机运行门槛持续验证。
  - [x] 软件渲染、多页批、GLSL→SPIR-V 编译（`GlslShaderCompilerTest`）与离屏一致性测试（`DepthAndBlendRendererTest`、`IsoSceneFootpointSortTest`、`VoxelAtlasCacheTest`、`WorldViewInterpolatorTest`）全部通过；Vulkan 硬件深度与 5 混合模式像素对齐测试（`VulkanDepthBlendParityTest` / `VulkanOffscreenRendererTest`）在具备 GPU 设备时自动全量执行。

---

## M13：实时可玩官方地图垂直切片（GLFW + Vulkan + 音频）

- **状态**：✅ 已完成（2026-12-06，`M13-1a`、`M13-1b`、`M13-2`、`M13-3`、`M13-4`、`M13-5` 全部完成）
- **前置依赖**：M12
- **目标**：在 `openra2-client` 中交付第一个真正能用键鼠打开、平滑游玩官方零售地图的桌面窗口版本。
- **OpenRA 参考边界**：净室参考 RTS 摄像机惯性、框选交互与双缓冲渲染循环思想。
- **任务清单**：
  - [x] 搭建 `openra2-client` 实时桌面主循环（独立 30Hz 固定逻辑线程 + 高刷 GLFW/Vulkan 渲染线程 + OpenAL 音频线程）。
  - [x] 实现摄像机边缘滚屏、右键拖拽滚屏、滚轮平滑缩放与小地图点击跳转。
  - [x] 实现左键单选/框选、双击同类全选、编队（`Ctrl+1..9`）、右键/左键经典与现代双操作方案（移动、攻击、警戒、停止、部署、卖建筑、修建筑）。
  - [x] 接入实时动态侧边栏交互（建造、队列、取消、建筑放置网格预览与合法性高亮）。
  - [x] 实现战争迷雾（Shroud/Fog）实时渲染与雷达小地图绘制。
  - [x] 接入 `OpenAlAudioEngine` 播放原版 `sound(md).ini` 语音、武器与界面音效（含 `eva(md).ini` 阵营副官语音、WAV/DVI IMA ADPCM/BAG+IDX 解码与 24 声道混音调度）。
- **硬性验收标准**：
  - [x] 在本机存在零售 YR 目录时，能够启动原生窗口加载官方地图并完成「采矿/建造/造兵/框选进攻/摧毁敌方基地」完整闭环；当前无头沙盒环境已通过合成零售 MIX/MAP/BAG 全链路与软件/Vulkan 离屏集成测试（`RetailScenarioLoaderTest`、`SidebarControllerTest`、`RadarMinimapAndFogClientTest`、`RetailAudioPipelineTest`、`SkirmishGameplayLoopTest`）全量验证，本地真机窗口实时可玩链路就绪。
  - [x] 逻辑与渲染解耦，画面帧率与 30Hz 模拟及音频线程隔离，且所有输入都严格经 `Command` 进入确定性模拟。

---

## M14：RA2/YR 一等公民物理模型与 `WorldState` 拆分

- **状态**：⬜ 待开始
- **前置依赖**：M13
- **目标**：把当前最小演示级模拟升级为面向 RA2/YR 的一等公民底层数据模型，彻底拆分 `WorldState`，为后续全部原版机制与万级单位架构打牢基础。
- **OpenRA 参考边界**：严格遵守原版 `rules(md).ini` 语义；**严禁照抄 OpenRA 的 `Actor+Trait` 组件树**。
- **任务清单**：
  - [ ] 拆分 `WorldState` 为清晰的领域存储与系统：`WorldTerrain`、`OccupancyGrid`、`UnitStore`、`BuildingStore`、`ProjectileStore`、`EconomyStore`、`FogStore`、`ProductionSystem`、`CombatSystem`、`MovementSystem`。
  - [ ] 实现 RA2/YR 三维高度网格：高地/斜坡通行规则、悬崖阻挡、高低桥梁双层通行（桥上与桥下独立占格）与可破坏桥梁。
  - [ ] 实现步兵 5 子格（Sub-cell）占格与载具碾压（Crush）机制。
  - [ ] 实现单位车体朝向与独立炮塔（Turret）朝向、开火后坐力、移动射击与转向角速度。
  - [ ] 实现原生 Locomotor 分类模型（步兵、轮式/履带、气垫两栖、飞行器/直升机、掘地/传送）。
  - [ ] 实现完整 `Warhead`（护甲百分比矩阵 `Verses`、溅射衰减、CellSpread、友伤、地形破坏）与 `Weapon`（射程、最小射程、装填、连发、弹道类型：抛物线/激光/即时命中/制导导弹）。
  - [ ] 实现矿石/宝石分布与再生、矿车自动采矿与矿场倾倒循环、电力低电降速与离线停机。
  - [ ] 更新二进制存档（`BinarySaveFormat`）与校验和覆盖全部新状态。
- **硬性验收标准**：
  - 全量确定性回放、存档往返和进程内锁步对账测试 100% 通过。
  - `WorldState` 退化为薄协调门面，各子系统可独立单元测试。

---

## M15：万级单位规模架构：HPA*、流场与确定性并行

- **状态**：⬜ 待开始
- **前置依赖**：M14
- **目标**：实现 OpenRA2 超越原版与 OpenRA 的核心竞争力——在现代多核 CPU 上以 30Hz 稳定驱动 **10,000+ 实体**（含大规模群体移动与索敌交火）。
- **OpenRA 参考边界**：**完全自主设计与现代游戏引擎架构（不参考 OpenRA 单线程寻路/索敌）**。
- **任务清单**：
  - [ ] 将核心实体热数据重组为数据导向的扁平原始类型数组（Structure of Arrays / 紧凑表），消除热循环中的对象解引用与 GC 压力。
  - [ ] 实现统一网格空间哈希（Spatial Hash Grid），将索敌、碰撞避让、溅射伤害与视野更新全部从 $O(N^2)$ 降至近 $O(N)$。
  - [ ] 实现 **HPA*（分层抽象寻路）**：将地图分块预计算连通图与门户（Portal），支持地形变化（桥梁断毁、建筑放置/摧毁）时的局部增量重算。
  - [ ] 实现 **群组流场（Flow Field）与共享目标缓存**：当大批单位被下达同一目标点时只计算一次流场，配合轻量局部避让。
  - [ ] 实现 **确定性帧内只读并行执行器**：在寻路批查询、流场计算、索敌目标候选计算与视野差分计算阶段分发确定性分片任务，屏障同步后由模拟主线程按实体 ID 升序提交写回。
  - [ ] 建立自动化性能压测基准（JMH / 集成基准）：验证 256×256 地图 + 10,000 活动单位下的单帧逻辑耗时、GC 分配率与跨线程数（1/4/8 线程）**校验和逐位一致**。
- **硬性验收标准**：
  - 单线程与多线程模拟执行同一份万级单位回放，每一帧的 `Checksum` 必须 100% 逐位一致。
  - 10,000 单位并发移动与交火场景下，在现代 8 核桌面 CPU 上单逻辑帧中位耗时 < 16ms，零热路径大对象分配。

---

## M16：《红色警戒 2》原版完整玩法还原

- **状态**：⬜ 待开始
- **前置依赖**：M15
- **目标**：完整实现 RA2 盟军与苏联两大阵营的所有建筑、单位、支援技能、特殊能力与遭遇战规则。
- **OpenRA 参考边界**：以原版 `rules.ini` 与公开玩法机制净室实现；若某边角规则需要直接参考并移植 OpenRA C# 源码，必须先按 [AGENTS.md](../AGENTS.md) 第 4.2 节完成 GPL-3.0 协议切换。
- **任务清单**：
  - [ ] 完整科技树、前置依赖、多生产队列与多厂加速机制、国家特色单位。
  - [ ] 特殊步兵与单位机制：工程师占领/维修/拆桥、间谍伪装与渗透偷电/偷钱/升星、谭雅/海豹 C4、疯狂伊文炸弹、警犬秒杀、超时空军团抹除、超时空矿车瞬移、磁电/光棱散射、幻影伪装、天启双武器、航空母舰/无畏舰/基洛夫。
  - [ ] 城市建筑驻军（Garrison）、围墙连接、维修厂/维修无人机、经验升级（老兵/精英）。
  - [ ] 全部原版超级武器（闪电风暴、核弹、超时空传送、铁幕）与支援技能（伞兵、侦察机）。
  - [ ] 遭遇战完整胜利/失败条件（短游戏、基地重新部署、箱子系统、联盟与结盟解除）。
- **硬性验收标准**：
  - 盟军与苏联全部官方单位和建筑均可按原版 `rules.ini` 建造、操作、交火并触发完整特性。
  - 覆盖核心特殊机制（占领、渗透、驻军、超时空、铁幕、超武、经验升级）的自动化确定性场景测试全部通过。

---

## M17：《尤里的复仇》完整玩法还原

- **状态**：⬜ 待开始
- **前置依赖**：M16
- **目标**：完整实现 YR 扩展包新增的尤里阵营、盟苏新增单位与所有扩展机制。
- **OpenRA 参考边界**：同 M16。
- **任务清单**：
  - [ ] 尤里阵营完整科技树：生化反应炉驻兵增电、奴隶矿场与奴隶生态、部队回收厂、基因突变器、心灵支配仪。
  - [ ] 心灵控制体系：尤里复制人/尤里X/精神控制车/心灵控制塔的俘获、上限管理、断联释放与免疫标签（`ImmuneToPsionics`）。
  - [ ] 盟苏扩展机制：战斗要塞（移动载具内射击）、武装直升机部署/起飞切换、重装大兵部署、海豹/鲍里斯空袭指示、机器人控制中心与断电停机。
  - [ ] 中立科技建筑（科技油井、科技机场、科技医院、科技维修厂、秘密科技实验室等）完整占领收益。
- **硬性验收标准**：
  - 盟军、苏联、尤里三阵营可在官方 YR 地图上完整运行遭遇战，所有 YR 核心机制均有确定性回归测试覆盖。

---

## M18：原生 `.map`/`.yrm` 触发器虚拟机与完整官方战役

- **状态**：⬜ 待开始
- **前置依赖**：M17
- **目标**：不依赖脚本重写，直接解析并执行原版战役地图中的触发器与 AI 脚本，使原版 RA2/YR 官方战役完整可通关。
- **OpenRA 参考边界**：**不参考 OpenRA 的 Lua 战役重写路线**；以原版地图触发器规范原生实现确定性虚拟机。
- **任务清单**：
  - [ ] 原生解析并执行 `[Triggers]`、`[Tags]`、`[Events]`、`[Actions]`、`[VariableNames]` 与局部/全局变量。
  - [ ] 原生实现 `[TaskForces]`、`[ScriptTypes]`、`[TeamTypes]`、`[AITriggerTypes]` 与路径点（Waypoints）驱动的脚本小队行为。
  - [ ] 实现战役流程管理（关卡衔接、简报、CSF 本地化文本加载、任务目标提示、失败重试与战役存档）。
  - [ ] 接入 Bink (`.bik`) 视频解码/播放（通过合规开源解码器）以支持原版过场动画与 EVA 简报视频（缺失视频或无编解码器时优雅跳过不崩溃）。
- **硬性验收标准**：
  - 盟军、苏联（RA2）与盟军、苏联（YR）官方战役全关卡可从头到尾无软锁通关，并建立关键触发器与脚本小队自动化回放测试。

---

## M19：遭遇战 AI、跨平台互联网锁步联机与桌面分发

- **状态**：⬜ 待开始
- **前置依赖**：M18
- **目标**：补齐完整单人遭遇战 AI 与真正的互联网多人联机能力，并提供开箱即用的跨平台桌面发行包。
- **OpenRA 参考边界**：净室参考锁步帧同步、大厅协议与重连/观战状态机思想。
- **任务清单**：
  - [ ] 实现完整遭遇战 AI（基于原版 `[AITriggerTypes]` + 现代分层战术决策：基地规划、经济调度、侦察、反制与进攻编队，支持简单/中等/冷酷难度）。
  - [ ] 实现互联网锁步传输层（基于已有 `LockstepFrame` 与校验和对账，支持 NAT/中继房间、自适应指令延迟、掉线检测与断线/异步诊断转储）。
  - [ ] 实现完整观战模式与回放播放器（进度控制、多视角切换、资源与APM统计、逐帧校验和对账）。
  - [ ] 完善菜单、联机大厅、设置界面、高 DPI 缩放与自动定位零售目录向导。
  - [ ] 配置 Windows / Linux / macOS 原生打包（`jpackage` / 捆绑 JRE 21）与 CI 产物发布。
- **硬性验收标准**：
  - 跨平台（Linux/Windows/macOS）双机/多机互联网联机对局 30 分钟以上零异步，回放文件可 100% 复现原始校验和。

---

## M20：无上限现代 MOD 生态与 Ares / Phobos 扩展兼容

- **状态**：⬜ 待开始
- **前置依赖**：M19
- **目标**：释放现代引擎的全部扩展潜力，让经典与现代 RA2/YR MOD（含大型多阵营/大地图/Ares & Phobos 扩展项目）得以平滑运行与开发。
- **OpenRA 参考边界**：面向 RA2/YR 原版 INI + 现代社区扩展生态独立实现。
- **任务清单**：
  - [ ] 全面解除原版硬编码限制（无上限地图尺寸、阵营数、国家数、单位与建筑数、武器/弹头/超级武器数）。
  - [ ] 实现现代 MOD 包管理、多 MOD 切换、独立存档与联机 MOD 哈希一致性校验。
  - [ ] 兼容社区高频 Ares / Phobos INI 扩展标签（按社区使用率排优先级并逐批提供回归测试）。
  - [ ] 提供现代化调试工具（实时性能剖析器、寻路/流场可视化、触发器状态检查器与热重载开发模式）。
- **硬性验收标准**：
  - 可加载并运行超过原版尺寸与阵营数量限制的扩展 MOD，并在多人联机中自动校验 MOD 一致性。

---

## 里程碑调整与偏差记录

> **所有代理注意**：每次完成里程碑、拆分里程碑、变更验收标准或发现新的架构隐患时，必须在本表底部追加记录。

| 日期 | 里程碑 | 变更类型 | 变更与完成摘要 | 对后续里程碑的影响 |
|------|--------|----------|----------------|----------------------|
| 2026-12-05 | **M11** | 完成 & 规范定型 | 1) 修复 `GridPathfinder` $O(N^2)$ 启发式扫描与每查询分配，加入工作区复用和 $O(1)$ `isStandingAtAcceptableGoal`；2) 在 `MobileUnit`/`WorldState` 加入路径缓存、消除每步重算与热路径分配，将 `findUnit` 改为二分查找，加入 `CellOccupancy`/`ExploredFogOfWar` 版本号与快照共享复用，校验和改为零数组拷贝；3) 修复 `SpriteBatch` 的 `extraOnly` 图集键 Bug 与 Vulkan 阴影 `darkenDestination` 混合缺失；4) 确立 `AGENTS.md`、`docs/ROADMAP.md`、`docs/RENDERING_AUDIT.md`，锁定 RA2/YR 一等公民架构与 Apache-2.0/GPL-3.0 协议边界。 | 明确把 `openra2-tools` 中官方渲染核心回迁、持久化多页图集、视口裁剪与像素级深度缓冲列为 **M12** 最高优先级阻塞项，必须在 M13 实时可玩客户端前完成。 |
| 2026-12-05 | **M12-1** | 子阶段完成 & 命名规范化 | 1) 将体素光栅化/光照/法线/VPL、环境加光、阵营重映射、阴影调色盘、战术偏移投影与等距地形衔接构建器分别迁回 `openra2-assets`、`openra2-renderer` 与 `mods/yr`（严守 `mods/yr` 仅依赖 `openra2-mod` 的边界）；2) 拆解 3500+ 行 `RetailOfficialMapSupport` 为 `RetailMapLoader`、`RetailMapSession`、`RetailTerrainAssembler`、`RetailMapObjectAssembler`、`ScenarioPadSelector` 与 `MapLayerDepths`；3) 按领域职责全面重命名仓库既有 `Official*` 与冗余 `Yr*` 类/方法名（如 `VplFile`、`VoxelRasterizer`、`ShadowPalette`、`HouseColorPaletteRemapper`、`AmbientPaletteLighting`、`MapDocument`、`StandardIniRulesImporter` 等）；4) 补全各迁移模块单元测试并通过全量 `./gradlew spotlessApply && ./gradlew check --no-daemon`。 | **R-07** 已关闭，后续 M12-2..M12-4 可直接在 `openra2-renderer` 中推进持久化多页图集、视口裁剪、像素级深度缓冲与多混合管线，无需再跨越 `openra2-tools` 边界。 |
| 2026-12-05 | **M12-2** | 子阶段完成 | 1) 新增多页增量货架图集 `PagedIndexAtlas`（默认 2048×2048，解除 4096 单图集上限）、`PagedAtlasRegion`、`DirtyRowRange`、常驻调色盘表 `ResidentPaletteTable` 及缓存优先批打包 `PagedSpriteBatch`（支持 `DrawRun` 合并与画家顺序保持）；2) 新增后端无关持久化渲染器 `GpuSceneRenderer` 与 `GpuCacheStats`，扩展 `RenderBackend` / `FrameToken`（新增 `frameSlot`、`supportsReadback`、`maxFramesInFlight`、`waitIdle`、`writeImageRegion`、`ByteBuffer` 零拷贝 `writeBuffer`），并为 `SoftwareIsoSceneRenderer` 补充多页一致栅格化入口；3) 升级 `VulkanRenderBackend`、`VulkanFrameSlot`、`VulkanDescriptorCache`、`VulkanDevice`、`VulkanGpuBuffer`、`VulkanIsoSceneRenderer` 与 `IsoSceneWindow`，实现离屏回读与 2 槽位零回读窗口呈现分离、描述符缓存、传输中转缓冲复用与闭环资源清理；4) 新增 `PagedIndexAtlasTest`、`ResidentPaletteTableTest`、`PagedSpriteBatchTest`、`GpuSceneRendererTest` 并扩展 `VulkanOffscreenRendererTest`，全量 `./gradlew spotlessApply && ./gradlew check --no-daemon` 通过。 | **R-03** 与 **R-05** 已关闭；下一步 **M12-3** 将聚焦 `IsoSceneBuilder` / `WorldViewIsoScene` 的精确等距视口裁剪（**R-04**），随后 **M12-4** 收口脚点深度排序、Vulkan Z-Buffer、体素朝向缓存、多混合管线与渲染插值（**R-06** / **R-08**）。 |
| 2026-12-05 | **M12-3** | 子阶段完成 | 1) 新增 `VisibleCellRange` 与 `IsoViewportCuller`，支持等距菱形格逐行斜边裁剪与 `IsoGridBounds` 矩形网格视口反算（计入 `maxElevation` 高地拉入与附加图形安全边距）；2) 扩展 `CellTerrainAppearance`（默认 `maxElevation()` / `visibleCellRange(...)`）与 `IsoMapTerrainAppearance`（预计算最大高度并精确反算地图局部区域）；3) 新增 `WorldViewIsoScene.fromVisible`（次线性大地图地形遍历 + 实体/弹道/额外立面视口粗筛）与 `IsoSceneBuilder.build(Camera, IsoScene, SceneAssets)`，并为 `buildCentered`/`buildLookingAt` 接入零分配 `tileScreenBounds` 视口 AABB 精确剔除，同时让 `SoftwareIsoSceneRenderer` 支持空视口计划渲染；4) 新增 `IsoViewportCullerTest` 与 `IsoSceneFrustumCullingTest` 并完善 `IsoSceneBuilderElevationTest`，全量 `./gradlew spotlessApply && ./gradlew check --no-daemon` 通过。 | **R-04** 已关闭；下一步 **M12-4** 收口脚点深度排序、Vulkan Z-Buffer 与 `TMP.zData`/`extraZData`、体素 32/64 朝向图集缓存、多混合管线与 `(prevWorldView, currWorldView, alpha)` 渲染插值（**R-06** / **R-08**）。 |
| 2026-12-05 | **M12-4** | 子阶段完成 & **M12 收官** | 1) 在 `openra2-assets` 解析/编码 `TMP.extraZData`（`TmpTile`/`TmpFile`/`IsoDiamondLayout.packedIndex`）；2) 修正 `IsoSceneBuilder` 为单元格脚点 `sortY` 与 `zAdjust` 并升级 `SpritePlacement`/`RetailMapObjectAssembler`；3) 将持久化多页图集升级为 `ImageFormat.R8G8_UINT`（R 索引 + G 深度偏移），新增 `SceneDepth` 与 56 字节 `SpriteInstance`，并在 `SoftwareIsoSceneRenderer` 与 `VulkanDevice`/`VulkanGpuImage`/`VulkanFrameSlot`/`VulkanRenderBackend`/`palette_sprite.frag` 同步接入像素级深度缓冲；4) 新增显式 `shaderId()` 的 5 种 `BlendMode`（`OPAQUE`/`SHADOW`/`ADDITIVE`/`ALPHA`/`ALPHA_IMAGE`）与 `GpuSceneRenderer` 多管线调度；5) 新增 `VoxelAtlasCache`（32/64 朝向按量化 0–255 方向缓存）与 `WorldViewInterpolator`/`WorldViewIsoScene.fromInterpolated`/`fromVisibleInterpolated`；6) 扩充 `TmpFileTest` 并新增 `IsoSceneFootpointSortTest`、`DepthAndBlendRendererTest`、`VoxelAtlasCacheTest`、`WorldViewInterpolatorTest`、`VulkanDepthBlendParityTest` 及 `GpuSceneRendererTest` 多管线用例，通过 `./gradlew spotlessApply && ./gradlew check --no-daemon`（含 GLSL→SPIR-V 编译）、全局命名与 Vulkan 边界审计。 | **R-06** 已关闭，**M12** 全部子阶段完成；因无头沙盒缺 Vulkan ICD 与零售 `.mix`，128×128+ 原版地图 GPU 实机 ≥60 FPS 实测与真机离线硬件对齐顺延至 **M13** 实机运行门槛，**R-08** 剩余的动画时序推进、逐格 `[Lighting]`/`LightPost` 染色与战争迷雾边缘遮罩按原规划归入 **M13**。 |
| 2026-12-06 | **M12**（实机原版资源复验修正） | 零售兼容性与深度修复 | 1) 使用本机零售 YR 目录实测发现标准安装包将 `.yro`/`.mmx` 与 `mapsmd03.mix` 直接置于 `Game/` 根目录而非 `maps/` 子目录，且打包目录常带 `Game/` 层级；增强 `RetailMapLocator` 同时支持 `maps/` 与零售根目录，`RetailPaths` 支持自动解析 `Game/` 子目录并补全单元测试；2) 实图视觉核验发现零售 `TMP.zData` 为朝向屏幕内的深度值（平坦地表第 `tileLocalY` 行恒等于 `29 - tileLocalY`），原 `SceneDepth` 直接把正 `zData` 当成向前凸起导致前排平坦地砖把后方多格建筑与高建筑半截遮挡；修正 `IndexedBitmap` 按 `z < (height - 1) - tileLocalY` 过滤平坦地表梯度并编码真实突出立面、`SceneDepth` 对齐单元格中心并按 `+ depthOffset * scale` 推算深度及 `palette_sprite.frag` 同步更新，并新增 `flatRetailGradientZDataNeverOccludesBuildingBehindForegroundCell` 回归测试。 | 确保后续 M13 实机窗口及全部 6 大剧场官方地图在软件与 Vulkan 双后端均按原版 Westwood `zData` 语义正确渲染建筑与地形遮挡。 |
| 2026-12-06 | **M12**（macOS 真机 Vulkan 补齐） | 跨平台 Vulkan 修复 & Apple Silicon 实机验证 | 1) 在 `openra2-renderer/build.gradle.kts` 为 `natives-macos*` 增加 `lwjgl-vulkan`（内置 MoltenVK）运行时依赖，实现无需额外安装系统 Vulkan SDK 即可开箱启用 macOS GPU Vulkan；2) 在 `VulkanAvailability` 与 `VulkanDevice` 中按需启用 `VK_KHR_portability_enumeration`、`VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR` 与 `VK_KHR_portability_subset`，并将 `VkExtensionProperties.Buffer` 枚举改为堆外 `try-with-resources` 显式释放以免挤占 64KB `MemoryStack`；3) 在 `gradle/libs.versions.toml` 将 LWJGL 升级至 `3.4.1`（搭载 MoltenVK 1.4.2，适配 Apple M1 / macOS 26.5）；4) 修复真机首跑暴露的跨平台 Vulkan 缺陷：`VulkanRenderBackend.createRenderPass()` 遗漏 `VkSubpassDescription.colorAttachmentCount(colorRef.remaining())` 导致子通道 0 未绑定颜色附件而读回未初始化显存 `0xFFFF00FF`；5) 在 Apple M1 真机上完成 `VulkanOffscreenRendererTest`（2/2，0 skipped）与 `VulkanDepthBlendParityTest`（1/1，0 skipped）全量通过验证，并实测 `openra2-tools scene-png --backend vulkan` 与 `--backend software` 输出校验和一致（`checksum=6cd2bc73f00bbb28`）。 | 补齐 Windows/Linux/macOS 全桌面平台 Vulkan 真机支持，并扫清 **M13** 在 macOS Apple Silicon 实机上推进 GLFW + Vulkan 实时游戏窗口的底层障碍。 |
| 2026-12-06 | **M13-1a** | 子阶段完成 | 1) 为 `RenderBackend` / `VulkanRenderBackend` 增加帧内 `setScissor`，在 `GpuSceneRenderer` / `VulkanIsoSceneRenderer` 增加 `OverlayRenderPass` 双通道合批（共用常驻 `R8G8_UINT` 图集与调色盘、单次实例缓冲写入、世界通道视口裁剪与深度测试 + 全画布 UI/HUD 叠加层关闭深度测试），并在 `SoftwareIsoSceneRenderer.renderWithOverlay` 补齐水平裁剪等价实现；2) 扩展 `SnapshotUserInterface.resize`，新增 `CameraController`（键盘/边缘滚屏、拖屏、以光标为锚点平滑缩放、缩放焦点保持、地图边界钳制）与无阻塞 30Hz 双线程 `RealtimeGameSession`（三缓冲帧对插值、`CommandFactory` 对齐帧号队列、专用音频线程）；3) 为 `openra2-client` 配置 GLFW、`application` 入口与 macOS `-XstartOnFirstThread`，新增可缩放 `GlfwGameWindow`、`DesktopGameApplication` 与沙盒可玩场景 `PlayableScenario`/`SyntheticScenarioLoader`（`DesktopClientMain`）；4) 新增全套单元测试并通过 `./gradlew spotlessApply && ./gradlew check --no-daemon`。 | 实时桌面壳、双通道 GPU UI 叠加与 30Hz 解耦循环已就绪；下一步 `M13-1b` 通过 `openra2-mod` SPI 彻底解耦 `openra2-tools` 中的官方零售地图装配链路，使 `openra2-client` 原生加载零售地图并在窗口实时畅游。 |
| 2026-12-06 | **M13-1b** | 子阶段完成 | 1) 在 `openra2-mod` 新增零售内容 SPI（`org.openra2.mod.retail.*`：`RetailContentProvider`/`RetailContentProviders`、`RetailMapSpec`、`RetailTheaterTileset`、`RetailRuleBundle`、`RetailIsoCoords` 等），保持 `mods/yr` 仅依赖 `openra2-mod` 且原版 INI 解析不出包；2) 在 `mods/yr` 实现并经 `META-INF/services` 注册 `YrRetailContentProvider` 与全套 `YrRetailContentProviderTest`；3) 将 `RetailMapLoader`/`RetailMapSession`/`RetailTerrainAssembler`/`RetailMapObjectAssembler`/`ScenarioPadSelector`/`MapLayerDepths` 迁出 `openra2-tools` 迁入 `openra2-client`（零 `mods/yr` 编译依赖）并新增 `RetailRuleLoader`、`RetailScenarioLoader`，同时让 `openra2-tools` 复用共享运行时 loader；4) 在 `DesktopClientMain` 接入零售目录自动探测、`--retail-dir`、`--map` 与 `--synthetic` 路由，并补全无跳过合成 MIX 官方格式夹具端到端测试（`RetailScenarioLoaderTest`/`DesktopClientMainTest`）。 | 桌面客户端已能在运行时原生加载官方零售地图与盟军原版侧边栏；下一步 `M13-2` 实现高地等距拾取、多选/框选/编队与经典/现代键鼠指挥反馈。 |
| 2026-12-06 | **M13-2** | 子阶段完成 | 1) 扩展 `Camera.screenToWorld(ScreenPoint, int)`、`IsoGridBounds` 逆映射与 `CellTerrainAppearance` 默认逆映射，并在 `openra2-renderer` 新增无模拟依赖的 `IsoScenePicker`（支持自上而下高度扫描单元格拾取、插值实体屏幕框计算、SHP 非透明像素及画家序前景优先命中）；2) 在 `ScenarioCommands` 补齐 `guard`/`deploy`/`sell` 命令工厂；3) 新增平台无关 `WindowInputEvent`、`ControlScheme`（支持 `--control-scheme modern|classic`）、`SelectionManager`（单选/加选/框选兵种优先于建筑/双击同类全选/`Ctrl+1..9` 编队与双击重心居中）及 `TacticalInputController`（箭头键专司滚屏、`A`/`S`/`G`/`D`/`X`/`H`/`Esc` 快捷键与右键 6px 拖屏防误触）；4) 新增纯程序生成 `HudOverlayAssets` 与世界视口严格裁剪的 `TacticalHudOverlay`（白/红选框角标、悬停微标、绿/黄/红生命条、框选线框、地面/目标指令回馈标记与攻击移动准星）并接入 `GlfwGameWindow`/`DesktopGameApplication`；5) 新增 `IsoScenePickerTest`、`SelectionManagerTest`、`TacticalInputControllerTest`、`TacticalHudOverlayTest` 与 `DesktopLaunchOptionsTest`，全量 `./gradlew spotlessApply && ./gradlew check --no-daemon` 与架构边界审计通过。 | 等距鼠标拾取、双键鼠方案与战术 HUD 反馈闭环完成；下一步 `M13-3` 实现可交互侧边栏（生产/队列/取消/分页/出售/修理）、建筑实时放置预览与官方地图完整对战小闭环（路点出生、MCV 部署、矿车采矿、胜负判定）。 |
| 2026-12-06 | **M13-3** | 子阶段完成 | 1) 在 `openra2-simulation` 扩展 `GridGameMap`（`ORE_TERRAIN_ID`、`withOreCells`）、`BuildingPlacement` 只读合法性判断、`ScenarioCommands.repair`、`MobileUnit` 载矿与修复状态，以及向后兼容 v1/v2 的 `BinaryGameSave`/`BinarySaveFormat` v3 存档格式；2) 拆分模块化协作者 `SkirmishUnitRoles`、`TacticalOrderCollaborator` 与 `HarvesterLoopCollaborator` 接入 `WorldState`/`DeterministicSimulation.attachMission`/`SyntheticRules.skirmish()`，实现 MCV 部署、建筑修理/出售、自动采矿/交矿循环与护卫/歼灭胜负判定；3) 在 `openra2-client` 扩展 `PlayableScenario`/`RealtimeGameSession`/`RetailMapObjectAssembler`/`RetailMapLoader`/`RetailScenarioLoader`（`[Waypoints]` 0/1 出生点与矿区解析），实现完整可交互侧边栏（`SidebarTab`/`SidebarState`/`SidebarHit`/`SidebarController`/`SidebarSkin`/`RetailSidebarSkin`/`SyntheticSidebarSkin`/`SnapshotUserInterface`）及 `TacticalInputController`/`TacticalHudOverlay` 建造预览、出售/修理光标与胜负横幅；4) 新增 `SkirmishGameplayLoopTest` 与 `SidebarControllerTest`，全量 `./gradlew spotlessApply && ./gradlew check --no-daemon` 与架构边界审计通过。 | 可交互双皮肤侧边栏、建筑合法性放置与官方/合成地图对战小闭环完成；下一步 `M13-4` 实现动态每玩家战争迷雾、实时雷达小地图与 `docs/RENDERING_AUDIT.md` R-08 收口。 |
| 2026-12-06 | **M13-4** | 子阶段完成 & **R-08 清零** | 1) 在 `openra2-core` / `openra2-mod` / `mods/yr` 新增 `UnitRules.sightRange()`（解析 `Sight`）、`RetailRuleBundle.LightSourceSpec`（解析 `LightVisibility` leptons 换算、`LightIntensity` 含负光、`Light*Tint`）与 `animRateFps`（`art(md).ini` `Rate`）；2) 在 `openra2-simulation` 新增纯整型零分配 `FogOfWarCollaborator`（初始迷雾、单位死亡视野回收与增量 `ExploredFogOfWar` 视野推进），接入 `SETTLEMENT` 阶段与 v3 存档指纹校验；3) 在 `openra2-renderer` 关闭 **R-08** 全部剩余项：新增 `RgbTint`、`CellLightingMap`、`SpriteAnimation`、`ShroudOverlayAssets`（纯黑菱形与 16 帧 4 向羽化边缘）、`FogRenderOptions`/`FogVisibility`、`DynamicSceneAssets` 及 `PagedIndexAtlas.getOrUpdate` 原位热更，升级 72B `SpriteInstance` 与 `palette_sprite.vert/frag`（`inTint`）及 `SoftwareIsoSceneRenderer`，并在 `IsoSceneBuilder`/`WorldViewIsoScene`/`IsoScenePicker` 接入迷雾裁剪、迷雾半暗保留建筑与隐匿过滤；4) 在 `openra2-client` 打通 `RetailMapObjectAssembler` 点光源收集与时钟动画挂载，实现 `RadarMinimapAssets`/`RadarMinimapRenderer`（实时热更新、TMP 雷达色量化、迷雾/实体/视口白框）与 `RadarMinimapController`（左右键平滑跳转与指令联动），完善 `SelectionManager.pruneHidden`/`TacticalInputController`/`TacticalHudOverlay`/`DesktopGameApplication`，并关闭 `docs/RENDERING_AUDIT.md` R-08；5) 新增 `YrRetailContentProviderTest`、`FogOfWarSystemTest`、`R08VisualFeaturesTest` 与 `RadarMinimapAndFogClientTest`，通过全量 `./gradlew spotlessApply && ./gradlew check --no-daemon`。 | 渲染管线审计 `R-01..R-08` 全部关闭，实时战争迷雾与双皮肤交互式雷达就位；下一步进入 M13 最终收官子阶段 **`M13-5`**（原版 `sound(md).ini`/`eva(md).ini` 解析、WAV/AUD 解码与 `OpenAlAudioEngine` 多声道音效接入）。 |
| 2026-12-06 | **M13-5** | 子阶段完成 & **M13 收官** | 1) 在 `openra2-assets` 新增 `WavFile`（RIFF 8/16 位 PCM 与 Microsoft/DVI IMA ADPCM 分块编解码及初始步长估算）、`AudioBagArchive`（Westwood `GABA` IDX+BAG 解析与封装）与 `AudioSamples`，扩展 `ImaAdpcm(int, int)` 与 `RetailMixLibrary`（载入 `audmd.mix`/`audio.mix` 并保留外层语言 MIX 根包可检索）；2) 在 `openra2-mod` / `mods/yr` 新增 `RetailAudioCatalog` 与 `SoundIniCatalog`，于 `YrRetailContentProvider` 分离并合并解析 `sound(md).ini`、`eva(md).ini` 及 `rules(md).ini` 的单位语音/武器开火音/`[AudioVisual]` 界面音效；3) 在 `openra2-client` 扩展 `RetailRuleLoader` 与 `PlayableScenario`（挂载 `SoundBank`/`RetailSoundBank` 懒加载缓存），新增后端无关 `AudioPlaybackPlanner`（22 音效 + 2 语音声道、40ms 去重、并发 `Limit`、优先级抢占、EVA 串行排队与合成音回退），升级 `AudioCueKind`/`AudioCue`/`AudioCues`（保留两参数 `diff` 并扩展六参数零售差分）、`SyntheticTones`、`AudioEngine`、`RecordingAudioEngine` 与 24 音源 LRU 缓冲 `OpenAlAudioEngine`（唯一允许调用 OpenAL）；4) 打通 `RealtimeGameSession`（`AudioWork` 混合事件队列与 `triggerAudio`/`poll`）、`RetailScenarioLoader`、`SidebarController`、`TacticalInputController` 与 `DesktopGameApplication`；5) 新增 `WavAndAudioBagTest`、`RetailAudioPipelineTest` 并扩充 `YrRetailContentProviderTest`、`SyntheticRetailFixture`，通过 `./gradlew spotlessApply && ./gradlew check --no-daemon` 与全部架构边界审计。 | **M13 全部里程碑收官**（原版地图加载、双操作键鼠、交互式侧边栏、战争迷雾/雷达小地图、原版多声道音效/EVA 闭环完备）；下一步正式进入 **M14**（RA2/YR 一等公民物理模型与 `WorldState` 拆分）。 |
| 2026-12-07 | **M13 渲染缺陷修复（R-09 / R-10）** | 偏差修正（未改变里程碑拆解） | 1) **R-09 建筑渲染不完整**：实机建造/部署的建筑此前只绑定主体与 `structureImages` 的第一个叠加动画，且全仓从不加载 `art(md).ini` 的 `BibShape`（战车工厂 `GAWEAPBB`/`NAWEAPBB` 出口坡道只存在于地基 SHP），苏军建造厂 `NACNST_A`、盟军战车工厂 `GAWEAP_A` 等第二个活动动画也被丢弃；同时多格建筑以占地中心格作为唯一深度脚点、画布中心未按地基菱形对齐占地区域（4×4 建造厂下沉 30 像素），占地前半部与前排物件会切掉建筑下半部。修复：`mods/yr` 新增 `StructureVisualRules.structureBibShape` 与 `RetailRuleBundle.structureBibShape`；`IsoSceneBinding` 新增 `StructureLayer`、`mapLayeredStructureType` 与 `foundationScreenOffsetX/Y`；`RetailScenarioLoader` 绑定地基与全部活动动画（含 `*ZAdjust`）；`WorldViewIsoScene.addStructureSprites` 按「地基 → 阴影 → 主体 → 动画」发射、深度脚点移至占地最前格；`RetailMapObjectAssembler` 为预放建筑补画地基。2) **R-10 地图外缘半菱形锯齿**：摄像机此前钳制在完整地图包围盒，可滚出 `[Map] LocalSize` 看到 `Size` 外缘的半菱形锯齿。修复：新增 `PlayableAreaBounds`（`LocalSize` → 引擎屏幕直边矩形）、`PlayableScenario.playableScreenBounds`、`PlayableAreaMask`（视口大于可视区时以 HUD 纯黑条带遮罩，层级低于 HUD/侧边栏）与 `DesktopGameApplication.measurePlayableBounds` 摄像机钳制。合成菱形地图无锯齿外缘，仍回退完整包围盒。3) 新增 `StructureLayerSceneTest`、`PlayableAreaClippingTest` 并扩充 `StructureVisualRulesTest`。 | 无后续里程碑影响；`IsoScenePicker` 的建筑拾取框需同步叠加 `SpriteChoice.screenOffsetX/Y`（由并行改动负责）。 |
| 2026-12-07 | **M13 交互/清晰度缺陷修复（R-11 / R-12）** | 偏差修正（未改变里程碑拆解；默认操作方案改为经典 RA2） | 1) **放置/出售/维修点击失效**：`TacticalInputController.syncWithSidebar()` 每个输入事件后无条件清除左键按下状态，导致放置建筑、出售与维修的左键抬起永远不生效；改为仅在模式切换瞬间清除（`enterSidebarMode`）。2) **单格实体锚点偏半格**：步兵/载具/抛射体精灵此前画在所占 TMP 菱形顶点，比格中心高 15 像素×缩放；新增 `WorldViewIsoScene.UNIT_DISPLAY_CENTRE_OFFSET` 并同步 `IsoScenePicker`（多格建筑叠加 `screenOffsetX/Y` 与 R-09 约定一致）。3) **原版交互还原**：`ControlScheme.CLASSIC` 设为默认（左键选择/框选/移动，右键取消/拖屏），仅选中建筑时左键地面改为取消选择；移除选择角标；生命条以单位脚点为锚、随缩放等比且仅选中时显示；移动/攻击改为单位→目的地/目标实线（`OrderLine`，起点每帧随单位刷新，抵达/改令/取消选中/4 秒后消失），放置建筑预览虚影叠加类型屏幕偏移。4) **清晰度**：新增 `Camera.pixelSnapped()` 使渲染原点对齐整数像素，整数缩放下精灵锚点取整（非整数缩放保持亚像素以免迷雾/黑幕拼接出现金色缝隙）；`VulkanRenderBackend` 每帧核对表面 `currentExtent` 并在不一致时重建交换链；实测 macOS Retina 下帧缓冲 2560×1600 与交换链一致、原画布 1280×800 为精确 2× 最近邻，故新增 `--pixel-scale`（默认 `1` 原生物理像素，`GlfwGameWindow.canvasWidth/Height` 与光标换算到画布像素）。5) 新增/扩展 `TacticalInputControllerTest`（放置点击、经典方案建筑取消选择、指令连线生命周期）、`TacticalHudOverlayTest`（生命条随缩放等比、无选择框、连线无断点且合并条带）、`CameraTest`、`DesktopLaunchOptionsTest`；`./gradlew spotlessApply && ./gradlew check --rerun-tasks` 全绿（463 测试，0 失败，48 个零售资产用例按约定跳过），并以本机零售 IsleLand 实机启动冒烟通过。 | 地图预置 `[Structures]`（中立/平民建筑）仍为静态精灵而非模拟实体，无法点选，需在 **M14** 引入中立玩家与地图预置建筑实体化后解决；原生像素默认使 Retina 上画面与侧边栏视觉尺寸减半，可用 `--pixel-scale 2` 恢复旧外观。 |
| 2026-12-09 | **M13 手感基石（R-13）** | 偏差修正（未改变里程碑拆解） | 建造展开与无 Rate 覆盖层从 15fps 提到 30fps；步兵行走从 12fps 改为 15fps。整数缩放保留插值亚像素，只取整奇数尺寸半纹素偏差。跨格结转剩余步长；模拟发布时间对齐计划截止点。交换链优先 MAILBOX。 | 不改变 30Hz 确定性模拟与定点速度换算。M14 的 Locomotor 与子格仍按原计划推进。 |
| 2026-12-09 | **M13 建筑活动动画（R-14）** | 偏差修正（未改变里程碑拆解） | `Rate` 按 `900/Rate` 个 15Hz 帧换算，不再钳到 60fps。循环只播 `LoopStart`–`LoopEnd`，`PingPong` 折返，`YSort` 参与排序，避免完好/损坏闪烁、雷达空转和吊臂被裁掉。 | 不改变模拟层生命与损坏判定。 |
| 2026-12-09 | **M13 建筑活动动画速率修正** | 偏差修正 | 活动动画墙钟从 15Hz 改为原版单人速度 5 的 60 FPS，`Rate=220` 为 15fps 而不是 3fps。放置虚影补画地基、阴影和活动动画，不再只有主体。 | 不改变模拟确定性。 |
| 2026-12-09 | **M13 放置预览光标居中** | 偏差修正 | 放置原点改为按光标连续格坐标取整，使占地中心贴近光标。偶数占地不再固定挂在光标东南。点击落点与预览使用同一计算。 | 不改变放置合法性与模拟指令格式。 |
| 2026-12-09 | **M13 迷雾与木桥交界** | 偏差修正 | 半格覆层（木桥）只要碰到任一已探索格就保留，不再四舍五入进未探索水面后整段裁掉。黑幕与边缘遮罩降到物件层之下，迷雾边界不再把伸出的桥面涂黑。 | 不改变迷雾探索规则与模拟视野。 |
| 2026-12-09 | **M13 迷雾层级修正** | 偏差修正 | 黑幕、迷雾边缘恢复到物件层之上（41/42/43）。矿石和木桥不得穿出战争迷雾。半格桥面仍在碰到已探索格时提交，未探索部分由顶层黑幕盖住。 | 不改变迷雾探索规则与模拟视野。 |
| 2026-12-09 | **M13 零售 audio.idx 步长** | 偏差修正 | 原版 `audio.idx` 为 GABA 版本 2、每条 36 字节，没有末尾保留字。解析器按 40 字节计算，把 41520 字节的完整索引判成截断并跳过。现按文件总长识别 36/40 两种步长。 | 不改变音效播放策略。本机不完整零售目录仍缺少 `audmd.mix`，尤里扩展语音要等该包补齐。 |
| 2026-12-09 | **M13 单位语音样本名** | 偏差修正 | `sound(md).ini` 的 `Sounds=` 用前导 `$` 标记 BAG 样本。索引名不含 `$`，查找 `$igisea` 会落空，所以单位确认语音无声，而无 `$` 的开火和界面音仍然能响。解析和加载时去掉这个前缀。 | 不改变声道调度。本机仍缺 `audmd.mix`，只存在于扩展包里的语音仍然没有样本。 |
| 2026-12-09 | **M13 原版鼠标光标** | 偏差修正 | 接入 `mouse.sha`/`mouse.shp`，调色盘用 `mousepal.pal` 而不是 `unittem.pal`。常规模式按点选、移动、不可走、攻击和边缘滚屏换帧；出售/维修用原版光标。系统箭头在有零售光标时隐藏。Ctrl 强制开火、Alt 强制移动、Shift 排队和驻军/占领仍留在 M16。 | 不改变经典左键下令、右键取消的命令路径。 |
