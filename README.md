# OpenRA2

OpenRA2 是一个用 Java 21 编写的通用即时战略引擎骨架。它把确定性模拟与渲染彻底分开，默认逻辑帧率为 30Hz，画面帧可以更高，并在渲染层做插值。YR 只是默认内容包，不是引擎本身。

本项目是独立实现，不依赖、不复制、不引用其他现有引擎的源码、着色器或测试向量。若要加载原版地图和单位，请自备正版游戏资源；仓库禁止提交这些文件。

## 模块

| 模块 | 职责 |
|------|------|
| `openra2-core` | 定点数学、确定性 RNG、逻辑时钟、指令、快照缓冲、公共接口。不含玩法，零原生库。 |
| `openra2-assets` | MIX、SHP、PAL、TMP、CSF、VXL、HVA、AUD 的 CPU 侧解析与写出。 |
| `openra2-simulation` | 地图、占格、确定性 A* 寻路、攻击与弹道、预扣费用的生产队列、建筑放置与电力、二进制存档、进程内锁步与合成战役。 |
| `openra2-renderer` | 等距绘制计划、调色盘精灵批、软件离屏渲染；Vulkan 只能出现在 `vulkan` 包。 |
| `openra2-client` | 无窗口软件入口、输入到指令的映射、由快照绘制的侧边栏，以及记录式/可选 OpenAL 音频引擎。 |
| `openra2-mod` | 内容包契约与加载器接口。 |
| `openra2-tools` | 资源查看器、回放播放器、合成模拟 PNG、侧边栏导出与存档往返。 |
| `mods/yr` | 默认内容包。原版风格 INI 只在这里转换为引擎 `Rules`。 |

更完整的分层与依赖规则见 [ARCHITECTURE.md](ARCHITECTURE.md)。编码规范见 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md)。

## 要求

- JDK 21 LTS（主构建禁止 `--enable-preview`）
- 本仓库附带的 Gradle Wrapper

## 构建

```bash
./gradlew check
```

`check` 会同时运行测试、Spotless、Checkstyle 和 Error Prone。其中任何一项失败，构建即视为失败。

只格式化源码：

```bash
./gradlew spotlessApply
```

## 资源查看器

`openra2-tools` 提供命令行查看器，用于检查自有或合成夹具。不要把原版游戏文件提交进仓库。

```bash
# 列出 MIX 条目（可用 --names 提供候选文件名）
./gradlew :openra2-tools:run --args="list path/to/file.mix --names names.txt"

# 提取指定条目
./gradlew :openra2-tools:run --args="extract path/to/file.mix units.shp /tmp/units.shp"

# 将 SHP 与 PAL 渲成逐帧 PNG；也支持 mix文件::条目名
./gradlew :openra2-tools:run --args="shp-png units.shp unittem.pal /tmp/shp"
./gradlew :openra2-tools:run --args="shp-png file.mix::units.shp file.mix::unittem.pal /tmp/shp"

# 将 TMP 与 PAL 渲成图块 PNG
./gradlew :openra2-tools:run --args="tmp-png clear00.tmp isotem.pal /tmp/tmp"

# 将 PAL 渲成 16×16 色板 PNG
./gradlew :openra2-tools:run --args="pal-png unittem.pal /tmp/palette.png"

# 列出 CSF 字符串
./gradlew :openra2-tools:run --args="csf-list ra2.csf"

# 将 VXL 体素投影为等距 PNG；调色盘写成 - 时使用文件内嵌调色盘
./gradlew :openra2-tools:run --args="vxl-png unit.vxl unittem.pal /tmp/unit.png"
./gradlew :openra2-tools:run --args="vxl-png file.mix::unit.vxl - /tmp/unit.png --hva file.mix::unit.hva --frame 0"

# 查看 AUD 信息，或解码为可播放的 16 位 PCM WAV
./gradlew :openra2-tools:run --args="aud-info file.mix::tone.aud"
./gradlew :openra2-tools:run --args="aud-wav tone.aud /tmp/tone.wav"
```

更完整的参数说明见 `InspectApplication` 的 JavaDoc。

## 等距场景演示

下列命令会渲染一块合成的 5×5 等距小地图（棋盘地形 + 三个标记精灵），不需要原版游戏资源。默认使用纯 CPU 渲染，因此在没有显示服务器或 Vulkan 设备时也能导出 PNG。

```bash
# 软件离屏渲染（默认，适合无窗口环境验收）
./gradlew :openra2-tools:run --args="scene-png /tmp/openra2-scene.png"

# 指定尺寸与缩放
./gradlew :openra2-tools:run --args="scene-png /tmp/openra2-scene.png --width 800 --height 600 --zoom 2"

# 若本机有可用的 Vulkan 设备，可改用 GPU 离屏路径
./gradlew :openra2-tools:run --args="scene-png /tmp/openra2-scene.png --backend vulkan"

# GLFW 窗口预览（需要 Vulkan 设备和显示服务器；关闭窗口后结束）
./gradlew :openra2-tools:run --args="scene-window --width 640 --height 480"
```

着色器源文件位于 `openra2-renderer/src/main/resources/shaders/`，由 shaderc 在运行时编译为 SPIR-V。

## 合成模拟演示

下列命令会加载合成地图，推进若干逻辑帧，再把只读快照用软件等距渲染写成 PNG。不需要原版游戏资源。默认场景 `move` 把一个单位从 (1, 1) 移动到 (3, 3)。

```bash
# 默认推进 60 帧并导出 PNG
./gradlew :openra2-tools:run --args="sim-png /tmp/openra2-sim.png"

# 指定帧数与视口
./gradlew :openra2-tools:run --args="sim-png /tmp/openra2-sim.png --ticks 90 --width 800 --height 600 --zoom 2"

# 绕开墙壁的寻路
./gradlew :openra2-tools:run --args="sim-png /tmp/openra2-path.png --scenario path"

# 一次对射（弹道尚未命中或已命中，取决于帧数）
./gradlew :openra2-tools:run --args="sim-png /tmp/openra2-attack.png --scenario attack --ticks 20"

# 预扣费用并完成一件步兵生产
./gradlew :openra2-tools:run --args="sim-png /tmp/openra2-produce.png --scenario produce"

# 叠画由快照生成的侧边栏（资源、电力、队列、待放置、选中单位）
./gradlew :openra2-tools:run --args="sim-png /tmp/openra2-sidebar.png --scenario produce --sidebar"
./gradlew :openra2-tools:run --args="sidebar-png /tmp/openra2-sidebar.png --scenario produce"

# 生产发电厂与兵营并放置，侧边栏显示真实电力
./gradlew :openra2-tools:run --args="sim-png /tmp/openra2-place.png --scenario place --sidebar"
./gradlew :openra2-tools:run --args="place-png /tmp/openra2-place.png"

# 写出再读回二进制存档，并与对照局继续推进以校验 checksum
./gradlew :openra2-tools:run --args="save-roundtrip /tmp/openra2-game.or2s --scenario move --ticks 20 --continue-ticks 20"

# 用记录式引擎列出开火、死亡或生产完成等声音提示（不打开声卡）
./gradlew :openra2-tools:run --args="audio-cues --scenario attack"

# 合成歼灭任务，导出带侧边栏的胜负画面
./gradlew :openra2-tools:run --args="mission-png /tmp/openra2-mission.png --mission first-strike"

# 到达指定单元格的侦察任务
./gradlew :openra2-tools:run --args="mission-png /tmp/openra2-recon.png --mission recon"

# 两个独立模拟做进程内锁步，对账后导出其中一侧画面
./gradlew :openra2-tools:run --args="lockstep-png /tmp/openra2-lockstep.png"
```

## 原版资源预览

若本机有尤里的复仇零售目录（查找顺序：环境变量 `OPENRA2_RETAIL`、系统属性 `openra2.retail`、被 git 忽略的 `openra2-local.properties` 中的 `retail.dir`、默认 `/workspace/yr-retail`），可以用原版温带 TMP、单位/建筑完成态 SHP、盟军侧边栏与生产图标，以及运行时导入的规则导出预览。仓库不包含原版 MIX，也不会提交解出的 SHP/TMP/PAL/INI/FNT。找不到目录或原版界面条目时命令失败并说明原因，不会退回绿格子或合成黄字侧边栏。不带 `--retail` 的合成命令在 CI 中仍可运行。

当前验收预览如下。这些 PNG 是用本机零售资源渲染后放进 `docs/previews/` 的，可用下面的命令重新生成。

![放置场景：温带完成态建筑与原版侧边栏](docs/previews/openra2-retail-place.png)

![绕障寻路场景与原版侧边栏](docs/previews/openra2-retail-path.png)

```bash
# 放置场景 + 原版侧边栏（默认写入仓库预览目录）
./gradlew :openra2-tools:run --args="retail-png docs/previews/openra2-retail-place.png"

# 绕障寻路 + 原版侧边栏
./gradlew :openra2-tools:run --args="sim-png docs/previews/openra2-retail-path.png --scenario path --retail --sidebar --width 960 --height 720"

# 也可以写到仓库外的工作目录，例如 /workspace/openra2-previews/
./gradlew :openra2-tools:run --args="retail-png /workspace/openra2-previews/openra2-retail-place.png"
```

约定与用到的 MIX 条目见 [docs/RETAIL.md](docs/RETAIL.md)。

存档的显式二进制布局见 [docs/SAVE_FORMAT.md](docs/SAVE_FORMAT.md)。建筑放置规则见 [docs/PLACEMENT.md](docs/PLACEMENT.md)。锁步交换帧布局见 [docs/LOCKSTEP_FORMAT.md](docs/LOCKSTEP_FORMAT.md)。GLFW 窗口演示仍需要可用的显示服务器和 Vulkan 设备；没有声卡时请使用记录式音频路径，不要把设备回放当作 `check` 的前提。


## 许可证

以 [Apache License 2.0](LICENSE) 发布。
