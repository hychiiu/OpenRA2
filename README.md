# OpenRA2

[![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)
[![Build](https://img.shields.io/badge/Build-Gradle-02303A?logo=gradle&logoColor=white)](https://gradle.org/)

用 Java 21 写的即时战略引擎，目标是还原《红色警戒 2》与《尤里的复仇》的游戏体验。

独立实现，与 EA 或原版游戏没有从属关系，仓库也不包含原版游戏文件。以 [Apache License 2.0](LICENSE) 发布。

引擎已经能从本机《尤里的复仇》目录读取原版资源，加载官方地图，并驱动占格、寻路、战斗、生产、放置和进程内锁步。战役流程、互联网联机，以及与原版完全一致的画面和手感，都还在推进中——它还不是一款可完整游玩的游戏。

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

引擎是通用的 RTS 骨架，`mods/yr` 只是默认内容包，不是引擎本身。模拟与渲染分开：逻辑默认 30Hz，使用定点算术以保持确定性；画面可以更高，并在渲染层插值，但插值结果不会写回模拟。

```mermaid
flowchart TB
    subgraph 表现层
        direction LR
        CLIENT["openra2-client<br/>窗口 · 输入 · 界面 · 音频"]
        REND["openra2-renderer<br/>等距绘制 · 软件 / Vulkan"]
    end

    subgraph 规则层
        direction LR
        SIM["openra2-simulation<br/>地图 · 战斗 · 生产 · 锁步"]
        MOD["openra2-mod<br/>内容包契约"]
        YR["mods/yr<br/>尤里的复仇内容包"]
    end

    subgraph 基础层
        direction LR
        ASSETS["openra2-assets<br/>MIX · SHP · PAL · VXL …"]
        CORE["openra2-core<br/>定点数学 · 指令 · 快照"]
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

`openra2-tools` 用于资源查看和调试，不参与游戏运行时的主路径。更完整的分层、依赖规则和线程模型见 [ARCHITECTURE.md](ARCHITECTURE.md)。存档、建筑放置和锁步帧布局见 [docs/SAVE_FORMAT.md](docs/SAVE_FORMAT.md)、[docs/PLACEMENT.md](docs/PLACEMENT.md) 与 [docs/LOCKSTEP_FORMAT.md](docs/LOCKSTEP_FORMAT.md)。

## 实现方式

输入先变成带玩家和逻辑帧号的指令，由模拟线程按固定帧取出并执行；每帧结束发布一份只读快照，再交给渲染、界面和音频。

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

- **确定性优先**：逻辑使用定点算术，避免浮点误差破坏锁步对账。进程内锁步已经可以交换指令并以校验和对账；互联网传输仍在后面。
- **模拟不依赖画面**：渲染只读快照，不得回写模拟，也不得依赖 `openra2-simulation` 的实现细节。
- **内容与引擎分离**：原版规则在 `mods/yr` 中导入；原版美术在运行时从本机游戏目录读取，不会进入仓库。约定见 [docs/RETAIL.md](docs/RETAIL.md)。

## 构建

需要 JDK 21 LTS（主构建禁止 `--enable-preview`）以及仓库附带的 Gradle Wrapper。

```bash
./gradlew check
```

`check` 会运行测试、Spotless、Checkstyle 和 Error Prone，任一项失败即视为构建失败。编码约定见 [CONTRIBUTING.md](CONTRIBUTING.md) 与 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md)。

## 许可证

以 [Apache License 2.0](LICENSE) 发布。《红色警戒 2》与《尤里的复仇》的商标、资源和版权归其权利人所有。本项目不是 EA 或原版游戏的官方产品。
