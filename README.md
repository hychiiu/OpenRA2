# OpenRA2

[![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)
[![Build](https://img.shields.io/badge/Build-Gradle-02303A?logo=gradle&logoColor=white)](https://gradle.org/)

用 **Java 21 LTS + LWJGL (GLFW / Vulkan / OpenAL)** 编写的《红色警戒 2》与《尤里的复仇》（RA2 / YR）原生级还原与现代扩展引擎。

独立净室实现，与 EA 或原版游戏没有从属关系，仓库也不包含任何原版游戏文件。当前以 [Apache License 2.0](LICENSE) 发布。

引擎已经能从本机《尤里的复仇》目录读取原版资源，加载 6 大剧场官方地图，并驱动占格、确定性寻路、战斗、生产、放置、二进制存档、原版侧边栏与进程内锁步。实时窗口玩法、完整原版规则、原生战役触发器与互联网联机正按 [docs/ROADMAP.md](docs/ROADMAP.md) 逐里程碑推进——当前还不是一款可完整游玩的游戏。

## 开发目标

OpenRA2 的最终目标是**在现代多核桌面硬件上完整还原 RA2 / YR，并突破原版引擎与 OpenRA 的性能及扩展上限**：

1. **原版级 100% 玩法与战役还原**：完整支持 RA2 与 YR 全部阵营、单位、建筑、超武、遭遇战机制与官方战役（直接原生解析并执行 `.map` / `.yrm` 触发器与脚本小队，支持过场 `.bik`）。
2. **原生 RA2/YR 一等公民架构**：高度/悬崖/桥梁、步兵 5 子格、炮塔独立旋转、Locomotor、弹头护甲与原生 INI 均作为引擎一等公民设计，不为了“通用 RTS”而牺牲还原精度或热路径性能。
3. **万级单位多核高帧率**：固定 30Hz 定点模拟 + 数据导向扁平布局 + HPA*/流场寻路 + 确定性帧内只读并行；Vulkan 持久化 GPU 渲染 + 渲染层平滑插值，支持 60/144Hz+ 高刷显示。
4. **无原版硬编码上限 & 现代 MOD 生态**：解除地图尺寸、阵营、单位与科技树数量限制，原生兼容 `rules(md).ini` / `art(md).ini` 并向 Ares / Phobos 风格现代扩展演进。
5. **跨平台桌面与互联网锁步联机**：支持 Windows / Linux / macOS，提供跨平台互联网锁步对战、观战与可校验回放。

完整里程碑（M1–M20）与当前进度见 **[docs/ROADMAP.md](docs/ROADMAP.md)**；渲染现状审计与对比见 **[docs/RENDERING_AUDIT.md](docs/RENDERING_AUDIT.md)**。

## 预览

下面是引擎当前对官方地图的渲染，覆盖温带、城市、新城市、雪地、沙漠和月球剧场。仓库只收录这些预览，不收录 MIX、地图或解出的美术文件。

<table>
  <tr>
    <td align="center" valign="top" width="50%">
      <img src="docs/previews/preview-temperate-riverram.png" alt="温带官方图 RiverRam：河谷、悬崖与岸滩" width="100%" />
      <br />
      <strong>温带</strong> · RiverRam
    </td>
    <td align="center" valign="top" width="50%">
      <img src="docs/previews/preview-urban-crctbrd.png" alt="城市官方图 CrctBrd：好莱坞标志、埃菲尔铁塔与运河" width="100%" />
      <br />
      <strong>城市</strong> · CrctBrd
    </td>
  </tr>
  <tr>
    <td align="center" valign="top" width="50%">
      <img src="docs/previews/preview-newurban-transylv.png" alt="新城市官方图 Transylv：城堡、街区与阵营建筑" width="100%" />
      <br />
      <strong>新城市</strong> · Transylv
    </td>
    <td align="center" valign="top" width="50%">
      <img src="docs/previews/preview-snow-iceage.png" alt="雪地官方图 Ice_Age：冰湖、悬崖与矿区" width="100%" />
      <br />
      <strong>雪地</strong> · Ice_Age
    </td>
  </tr>
  <tr>
    <td align="center" valign="top" width="50%">
      <img src="docs/previews/preview-desert-sinkswim.png" alt="沙漠官方图 SinkSwim：公路、棕榈与建筑" width="100%" />
      <br />
      <strong>沙漠</strong> · SinkSwim
    </td>
    <td align="center" valign="top" width="50%">
      <img src="docs/previews/preview-lunar-moonpatr.png" alt="月球官方图 MoonPatr：陨石坑、着陆器与旗帜" width="100%" />
      <br />
      <strong>月球</strong> · MoonPatr
    </td>
  </tr>
</table>

## 架构

模拟与渲染严格分离：逻辑默认 30Hz，采用定点算术（`Fixed16` / `Angle`）以保证跨平台确定性；渲染层只读三缓冲快照 `WorldView`，可通过 Vulkan 独立以更高帧率插值绘制，且插值结果绝不写回模拟。

```mermaid
flowchart TB
    subgraph 表现层
        direction LR
        CLIENT["openra2-client<br/>窗口 · 输入 · 界面 · 音频"]
        REND["openra2-renderer<br/>等距绘制 · 软件 / Vulkan"]
    end

    subgraph 规则层
        direction LR
        SIM["openra2-simulation<br/>RA2/YR 物理 · 寻路 · 战斗 · 生产 · 锁步"]
        MOD["openra2-mod<br/>内容包与现代 MOD 契约"]
        YR["mods/yr<br/>原版 INI 导入与尤里的复仇内容包"]
    end

    subgraph 基础层
        direction LR
        ASSETS["openra2-assets<br/>MIX · SHP · PAL · TMP · VXL · HVA · AUD …"]
        CORE["openra2-core<br/>定点数学 · 指令 · 快照 · 校验和"]
    end

    YR --> MOD
    CLIENT --> MOD
    CLIENT --> SIM
    CLIENT --> REND
    SIM --> ASSETS
    SIM --> CORE
    REND --> ASSETS
    REND --> CORE
    MOD --> CORE
    ASSETS --> CORE
```

`openra2-tools` 仅用于离线资源查看、黄金帧验证与调试，不参与游戏运行时主路径。完整的锁定架构、性能红线与线程模型见 [ARCHITECTURE.md](ARCHITECTURE.md)。存档、建筑放置和锁步帧布局见 [docs/SAVE_FORMAT.md](docs/SAVE_FORMAT.md)、[docs/PLACEMENT.md](docs/PLACEMENT.md) 与 [docs/LOCKSTEP_FORMAT.md](docs/LOCKSTEP_FORMAT.md)。

## 实现方式

输入先变成带玩家和逻辑帧号的指令，由模拟线程按固定帧取出并执行；每帧结束发布一份版本号缓存的只读快照，再交给渲染、界面和音频。

```mermaid
flowchart LR
    IN[输入]
    CMD[指令队列]
    SIM[模拟 30Hz · 定点]
    VIEW[只读快照 WorldView]
    DRAW[渲染与插值]
    UI[界面与音频]
    IN --> CMD --> SIM --> VIEW
    VIEW --> DRAW
    VIEW --> UI
```

- **确定性优先**：逻辑全面采用定点算术与确定性容器（由 Checkstyle 静态规则强制校验），确保单线程与后续帧内只读并行、跨平台联机与回放校验和逐位一致。
- **模拟不依赖画面**：渲染只读快照，不得回写模拟，也不得依赖 `openra2-simulation` 的实现细节。
- **内容与引擎分离**：原版规则在 `mods/yr` 中导入；原版美术在运行时从本机游戏目录读取，绝不进入仓库。约定见 [docs/RETAIL.md](docs/RETAIL.md)。

## 与 OpenRA 的关系及开源协议边界

`OpenRA2` 并非 [OpenRA](https://github.com/OpenRA/OpenRA) 的分支或直接移植；两者关系与协议边界明确约定如下：

| 类别 | 约定内容 |
|------|----------|
| **当前协议模式（Apache-2.0 净室实现）** | 可以参考 OpenRA 的公开文档、原版文件格式说明（MIX/SHP/TMP/VXL/HVA/CSF/AUD）、算法概念（定点数学、锁步帧同步、多页图集与调色盘着色器思想）与工程经验，但所有 Java 代码必须**独立净室实现**，不得直接复制或逐行直译 OpenRA 的 C# 源码。 |
| **若未来直接移植/照抄 OpenRA 源码** | OpenRA 采用 **GPL-3.0** 协议。若后续任何里程碑决定直接复制或翻译 OpenRA 源代码，**必须先将本仓库许可证切换为 GNU GPL v3.0 or later**，更新 `LICENSE` 与本 `README.md`，并在对应移植文件顶部显式注明源自 OpenRA 的路径与版权声明。 |
| **明确不照抄的 OpenRA 设计** | 不照抄 OpenRA 的深层 OOP `Actor + Trait` 组件树、不用 MiniYAML 替代原版 `rules(md).ini`、不照抄单线程逐单位 A*、不照抄固定像素旧 Chrome UI、也不用 Lua 替代原版 `.map`/`.yrm` 触发器系统。 |

## 文档索引

- [AGENTS.md](AGENTS.md)：AI 编程代理与协作者的强制开发规范与里程碑更新制度
- [ARCHITECTURE.md](ARCHITECTURE.md)：锁定版整体架构、模块红线与性能约束
- [docs/ROADMAP.md](docs/ROADMAP.md)：M1–M20 全量开发里程碑、验收标准与偏差记录
- [docs/RENDERING_AUDIT.md](docs/RENDERING_AUDIT.md)：渲染管线审计报告及与 OpenRA / 原版 `gamemd.exe` 差异对比
- [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md)：编码、JavaDoc、Checkstyle 与确定性门禁
- [docs/RETAIL.md](docs/RETAIL.md)：本机零售资源探测与测试约定

## 构建

需要 JDK 21 LTS（主构建禁止 `--enable-preview`）以及仓库附带的 Gradle Wrapper。

```bash
./gradlew spotlessApply && ./gradlew check
```

`check` 会运行单元测试、Spotless、Checkstyle（含模拟确定性规则）和 Error Prone，任一项失败即视为构建失败。参与指南见 [CONTRIBUTING.md](CONTRIBUTING.md) 与 [AGENTS.md](AGENTS.md)。

## 许可证

当前以 [Apache License 2.0](LICENSE) 发布（若未来直接引入 GPL-3.0 派生代码，将同步按上文约定切换为 GPL-3.0-or-later）。《红色警戒 2》与《尤里的复仇》的商标、资源和版权归其权利人所有。本项目不是 EA 或原版游戏的官方产品。
