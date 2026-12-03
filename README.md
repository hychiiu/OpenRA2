# OpenRA2

OpenRA2 是一个用 Java 21 编写的通用即时战略引擎骨架。它把确定性模拟与渲染彻底分开，默认逻辑帧率为 30Hz，画面帧可以更高，并在渲染层做插值。YR 只是默认内容包，不是引擎本身。

本项目是独立实现，不依赖、不复制、不引用其他现有引擎的源码、着色器或测试向量。若要加载原版地图和单位，请自备正版游戏资源；仓库禁止提交这些文件。

## 模块

| 模块 | 职责 |
|------|------|
| `openra2-core` | 定点数学、确定性 RNG、逻辑时钟、指令、快照缓冲、公共接口。不含玩法，零原生库。 |
| `openra2-assets` | MIX、SHP、PAL、TMP、CSF、VXL、HVA、AUD 的 CPU 侧解析与写出。 |
| `openra2-simulation` | 地图、战斗、经济、寻路、系统顺序、存档与锁步契约。 |
| `openra2-renderer` | 绘制计划与 `RenderBackend`；Vulkan 只能出现在 `vulkan` 包。 |
| `openra2-client` | 桌面入口、输入到指令的映射、界面与音频契约。 |
| `openra2-mod` | 内容包契约与加载器接口。 |
| `openra2-tools` | 资源查看器与回放契约。 |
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

## 许可证

以 [Apache License 2.0](LICENSE) 发布。
