# OpenRA2

OpenRA2 是一个用 Java 21 编写的通用即时战略引擎骨架。它把确定性模拟与渲染彻底分开，默认逻辑帧率为 30Hz，画面帧可以更高，并在渲染层做插值。YR 只是默认内容包，不是引擎本身。

本项目是独立实现，不依赖、不复制、不引用其他现有引擎的源码、着色器或测试向量。若要加载原版地图和单位，请自备正版游戏资源；仓库禁止提交这些文件。

## 模块

| 模块 | 职责 |
|------|------|
| `openra2-core` | 定点数学、确定性 RNG、逻辑时钟、指令、快照缓冲、公共接口。不含玩法，零原生库。 |
| `openra2-assets` | MIX/SHP/PAL/TMP/VXL/AUD/CSF 等 CPU 侧资源契约。 |
| `openra2-simulation` | 地图、战斗、经济、寻路、系统顺序、存档与锁步契约。 |
| `openra2-renderer` | 绘制计划与 `RenderBackend`；Vulkan 只能出现在 `vulkan` 包。 |
| `openra2-client` | 桌面入口、输入到指令的映射、界面与音频契约。 |
| `openra2-mod` | 内容包契约与加载器接口。 |
| `openra2-tools` | 资源查看与回放契约。 |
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

## 许可证

以 [Apache License 2.0](LICENSE) 发布。
