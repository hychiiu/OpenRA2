# OpenRA2 开发代理规范（AGENTS.md）

本文件是所有 AI 编程代理与人类协作者在 `OpenRA2` 仓库中开展开发时的**强制行为准则**。在修改任何代码或文档前，必须先通读本文件与必读文档清单。

---

## 1. 项目终极目标与锁定方向

OpenRA2 的目标是用 **Java 21 LTS + LWJGL (GLFW/Vulkan/OpenAL)** 构建一款面向现代多核硬件的**《红色警戒 2》与《尤里的复仇》（RA2 / YR）原生级还原引擎**，并彻底超越原版与 OpenRA 的架构上限：

1. **100% 原版玩法与战役还原**：完整支持 RA2 原版与 YR 扩展包的遭遇战、全部官方战役（原版 `.map` / `.yrm` 触发器系统、小队、脚本、任务点、过场 `.bik`）与原版手感。
2. **一等公民 RA2/YR 数据建模**：拒绝用过度泛化的通用 RTS 抽象（如深层 OOP `Actor + Trait` 组合树）牺牲性能与还原精度。高度/悬崖/桥梁、步兵 5 子格、炮塔独立朝向、Locomotor、弹头/护甲、电力/心灵控制/超时空/基因突变器等 RA2/YR 核心概念必须作为**引擎一等公民数据结构**实现。
3. **万级单位高帧率与多核性能**：模拟层采用数据导向扁平存储 + HPA*/流场寻路 + 空间哈希 + **确定性帧内只读并行**；渲染层采用持久化多页 GPU 图集与异步 Vulkan 呈现，支持现代硬件随性能提升持续提帧。
4. **解除原版硬编码限制**：地图尺寸、阵营数、国家数、单位数、建造列表与科技树无原版上限；原生兼容原版 INI（`rules(md).ini` / `art(md).ini` / `sound(md).ini`）并向现代 MOD（含 Ares / Phobos 风格扩展）开放。
5. **跨平台桌面与互联网锁步联机**：支持 Windows / Linux / macOS，具备基于帧指令同步与校验和对账的互联网联机、观战与回放。

> **架构方向锁定声明**：任何代理不得私自将项目改回“通用抽象 RTS 玩具框架”或引入破坏确定性、破坏分层隔离的捷径。如需调整架构边界，必须同步更新 [ARCHITECTURE.md](ARCHITECTURE.md) 并在 [docs/ROADMAP.md](docs/ROADMAP.md) 的「里程碑调整与偏差记录」中说明理由。

---

## 2. 开工前必读文档

每次接手任务前，按顺序阅读以下文档：

1. [AGENTS.md](AGENTS.md)（本文件）
2. [ARCHITECTURE.md](ARCHITECTURE.md)（锁定架构、模块依赖规则、性能与线程红线）
3. [docs/ROADMAP.md](docs/ROADMAP.md)（M1–M20 全部里程碑、当前状态、验收标准与调整记录）
4. [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md)（编码、JavaDoc、Checkstyle、Spotless 与确定性门禁）
5. 若涉及渲染：必读 [docs/RENDERING_AUDIT.md](docs/RENDERING_AUDIT.md)
6. 若涉及原版零售资产：必读 [docs/RETAIL.md](docs/RETAIL.md)

---

## 3. 架构、确定性与性能红线

### 3.1 模块边界（违反即失败）

- **禁止循环依赖**。
- `openra2-core` 不得依赖 LWJGL 或任何原生库。
- `openra2-renderer` 只读 `WorldView`，**严禁**依赖 `openra2-simulation` 的具体实现。
- `vk*` 与 LWJGL Vulkan 调用只能出现在 `org.openra2.renderer.vulkan`。
- `mods/yr` 只能依赖 `openra2-mod`；原版 INI 解析只能出现在 `mods/yr`。
- `openra2-tools` **仅用于离线查看、回放、黄金帧测试与调试**，严禁把主运行时的核心渲染/体素/光照/阵营色逻辑继续堆砌在 `openra2-tools` 中（M12 起必须把已有官方渲染核心迁移回 `openra2-renderer` 与 `mods/yr`）。
- **严禁提交任何原版零售文件**（`.mix`、`.shp`、`.tmp`、`.pal`、`.vxl`、`.hva`、`.aud`、`.csf`、`.ini`、`.bik` 等）进入 Git 仓库。

### 3.2 确定性红线（`openra2-core` 与 `openra2-simulation`）

由 `config/checkstyle/checkstyle-logic.xml` 自动门禁强制执行：

- 禁止 `float`、`double`、`java.lang.Math`、`java.lang.StrictMath`（一律使用 `Fixed16`、`Angle` 与定点整数运算）。
- 禁止 `HashMap`、`HashSet`、`IdentityHashMap`、`java.util.Random`（使用数组、确定性有序集合与 `DeterministicRng`）。
- 禁止 `parallelStream()`、虚拟线程和不受控并发写入；未来的模拟多核加速只允许**主线程分发确定性排序的只读批任务 → 屏障同步 → 主线程按确定性 ID 顺序提交结果**。
- 系统更新顺序由 `org.openra2.sim.systems.SystemOrder` 固化，严禁引入不可控顺序的事件总线驱动模拟逻辑。

### 3.3 性能红线（所有热路径必检）

1. **禁止热路径每帧全图拷贝**：`WorldView` 发布的地形与迷雾等只读结构必须基于**不可变共享 + 版本号（revision）缓存**或增量机制，禁止在每个 tick 拷贝整张地图数组或重建整个迷雾对象。
2. **禁止 $O(N^2)$ 寻路与实体扫描**：
   - 寻路器必须复用预分配工作区（时间戳标记清理），启发式计算必须为 $O(1)$；
   - 单位必须缓存路径，仅在首次寻路、路径耗尽、目标变更或下一格被阻塞时触发重算，禁止每步重跑 A*；
   - 按实体 ID 查找不得做 $O(N)$ 线性扫描（使用二分查找或直索引表）。
3. **禁止渲染主循环每帧重建 GPU 资源**：M12 之后，窗口/游戏主循环严禁每帧重建图集纹理、调色盘纹理、描述符池或强制执行 `copyColorToReadback()` + `waitFence()` 阻塞管线。
4. **禁止把单文件写成上帝类**：禁止继续无节制膨胀 `WorldState` 或 `RetailOfficialMapSupport`；新增子系统必须按职责拆分到独立类型/包中。

---

## 4. OpenRA 参考策略与开源协议红线

`OpenRA2` 当前以 **Apache License 2.0**（净室独立实现）发布，而 OpenRA 采用 **GPL-3.0** 协议。代理在开发时必须严格遵守以下边界：

### 4.1 当前 Apache-2.0 模式下允许做什么（净室参考）

- ✅ 允许阅读 OpenRA 的公开文档、Wiki、文件格式说明（MIX/SHP/TMP/VXL/HVA/CSF/AUD/MAP/INI）、算法概念（定点数学、锁步帧同步、HPA*/流场思想、调色盘着色器原理）及架构复盘；
- ✅ 必须在 Java 中**完全独立设计并从零实现**；
- ❌ **严禁**把 OpenRA 的 C# 源代码直接复制、粘贴或逐行直译成 Java 后继续保留 Apache-2.0 协议。

### 4.2 若未来决定直接移植/照抄 OpenRA 源码的强制前置步骤

若项目维护者明确指示对某个模块直接翻译/照抄 OpenRA 源码（例如 RA2 复杂武器行为、格式边角兼容或特定算法）：

1. **必须先变更仓库许可证**：将根目录 `LICENSE` 切换为 **GNU GPL v3.0 or later**（并与仓库已有贡献兼容性核对）；
2. **必须在 `README.md` 与 `NOTICE` 中显式声明**派生自 OpenRA 及对应版权归属；
3. **必须在每个移植文件的头部注释中标明**源自 OpenRA 的具体文件路径与协议声明。

### 4.3 明确禁止照抄的 OpenRA 设计（无论协议是否变更）

以下 OpenRA 历史包袱明确**不得照抄**：

- ❌ OpenRA 的 `Actor + Trait` 深层 OOP 组件树与大量虚方法/反射分发（改用扁平数组 / DOD 结构体）；
- ❌ OpenRA 的 MiniYAML 取代原版 `rules(md).ini`（OpenRA2 以原版 INI 及其现代扩展为一等公民）；
- ❌ OpenRA 单线程逐单位 A*（OpenRA2 必须演进至 HPA* + 流场 + 确定性并行批查询）；
- ❌ OpenRA 的固定像素旧式 Chrome UI 布局系统；
- ❌ 用 Lua 脚本替代原版 `.map`/`.yrm` 触发器（OpenRA2 必须原生实现原版触发器虚拟机，现代 MOD 扩展脚本另行设计）。

---

## 5. 里程碑推进与强制更新制度

**这是所有代理必须严格执行的硬性流程，不得跳过：**

1. **开工前核对里程碑**：开始任何开发前，打开 [docs/ROADMAP.md](docs/ROADMAP.md)，明确当前工作归属的里程碑编号（如 `M12`）及其子项、前置依赖与硬性验收标准。
2. **完成里程碑必须同步标注**：每完成一个里程碑（或完成其中关键子阶段），代理**必须在同一个提交中**更新 [docs/ROADMAP.md](docs/ROADMAP.md)：
   - 将里程碑状态更新为 `🟡 进行中` 或 `✅ 已完成（YYYY-MM-DD）`；
   - 勾选已完成的子项与验收标准，并附上实际执行的验证命令和关键结果；
   - 在文档末尾的「**里程碑调整与偏差记录**」表格中追加一条记录（日期、里程碑编号、完成摘要、是否偏离原计划、后续里程碑影响）。
3. **发生范围或架构调整必须记录**：如果在实现过程中发现原里程碑拆解不合理、依赖顺序需调整、或发现新的技术隐患，**必须立刻记录到「里程碑调整与偏差记录」**，并同步修订受影响的后续里程碑及 [ARCHITECTURE.md](ARCHITECTURE.md) / [docs/RENDERING_AUDIT.md](docs/RENDERING_AUDIT.md)。
4. **未更新文档不得宣布里程碑完成**：代码跑通但未更新 `docs/ROADMAP.md`（以及受影响的架构/审计文档）的任务，一律视为未完成。

---

## 6. 编码、测试与提交门禁

1. **语言与注释**：所有标识符用英文；所有 JavaDoc 与代码注释用中文。每个 `public`/`protected` 类型、构造器、方法和字段必须有以 `.` 或 `。` 结尾的首句 JavaDoc 及完整 `@param`/`@return`/`@throws`。
2. **禁止占位符**：严禁在代码中留下 `TODO`、`FIXME`、`HACK`、`XXX`、`System.out`、`System.err`、空的 `catch` 块或抛出 `UnsupportedOperationException` 的半成品。
3. **回归测试随代码交付**：修复任何性能隐患、确定性缺陷或渲染 Bug 时，必须补充针对性的 JUnit 5 单元或回归测试。
4. **提交前必跑全量门禁**：
   ```bash
   ./gradlew spotlessApply && ./gradlew check
   ```
   Spotless、Checkstyle（含 `checkstyle-logic.xml`）、Error Prone 与全部 JUnit 5 测试必须 **100% 通过**后方可提交。
5. **不越权推送**：若用户未明确要求 `git push` 或当前环境无推送凭据，只提交干净的本地 commit 并向用户汇报待推送分支与提交哈希。
