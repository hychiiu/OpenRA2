# OpenRA2

OpenRA2 是一个用 Java 21 编写的清洁室即时战略引擎。项目的目标，是在使用者自备合法零售资源的前提下，重现《命令与征服：红色警戒 2》及其资料片《尤里的复仇》的完整体验。本仓库以 [Apache License 2.0](LICENSE) 发布，是独立实现，与 Electronic Arts 或原版游戏无关，也不包含任何原版资源。

引擎把确定性模拟与渲染分开：默认逻辑帧率为 30Hz，画面可以更高，并在渲染层做插值。YR 只是默认内容包，不是引擎本身。实现不依赖、不复制其他现有引擎的源码、着色器或测试向量。

## 预览

下面两张图使用本机合法的尤里的复仇零售资源，在官方温带地图 *IsleLand* 上渲染，并叠画对齐原版布局的盟军侧边栏。仓库只收录这些预览 PNG，不收录 MIX、地图文件或解出的 SHP/TMP/PAL/INI/FNT。

![在 IsleLand 上放置盟军发电厂与兵营，右侧为原版盟军侧边栏](docs/previews/openra2-retail-place.png)

![同一张官方地图上的绕障移动与原版侧边栏](docs/previews/openra2-retail-path.png)

## 特性

- 清洁室 Java 21 引擎，Gradle 多模块构建，模拟层使用定点算术以保持确定性。
- 网格地图、占格、确定性寻路、攻击与弹道、预扣费用的生产队列、建筑放置与电力，以及完整的二进制存档往返。
- 进程内锁步对账；不提供互联网多人传输。
- 软件等距渲染（无窗口环境可导出 PNG）；Vulkan 路径仅在本机具备相应设备时可用。
- 运行时解析原版 MIX、SHP、PAL、TMP、CSF、VXL、HVA、AUD，以及部分 rules/art INI。
- 运行时从零售目录的 `.yro` / `.mmx` 或战役 MIX 加载官方地图，解码 IsoMapPack5 地形并用原版 TMP/PAL 绘制。
- 盟军侧边栏按原版 Y158 铬件布局对齐，在不同窗口尺寸和世界缩放下保持锚点，不随世界缩放错位。

## 构建

需要 JDK 21 LTS（主构建禁止 `--enable-preview`）以及本仓库附带的 Gradle Wrapper。

```bash
./gradlew check
```

`check` 会同时运行测试、Spotless、Checkstyle 和 Error Prone。其中任何一项失败，构建即视为失败。只格式化源码：

```bash
./gradlew spotlessApply
```

分层、依赖规则与编码约定见 [ARCHITECTURE.md](ARCHITECTURE.md) 和 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md)。

## 使用本地零售资源出图

若要加载原版地图、单位图和侧边栏，请自备正版《尤里的复仇》安装目录。查找顺序为：环境变量 `OPENRA2_RETAIL`、系统属性 `openra2.retail`、被 git 忽略的 `openra2-local.properties` 中的 `retail.dir`，以及默认路径 `/workspace/yr-retail`。找不到目录或指定地图时，命令会失败并说明原因，不会退回合成棋盘格或合成文字侧边栏。

`:openra2-tools:run` 的工作目录是仓库根，因此下面的相对路径会写到 `docs/previews/`。

```bash
# 默认加载温带官方图 IsleLand，放置建筑并叠画原版侧边栏
./gradlew :openra2-tools:run --args="retail-png docs/previews/openra2-retail-place.png"

# 同一张图上的绕障寻路
./gradlew :openra2-tools:run --args="sim-png docs/previews/openra2-retail-path.png --scenario path --retail --sidebar --width 960 --height 720"

# 指定地图名（逻辑名，或 maps/ 下的 .yro / .mmx 文件名）
./gradlew :openra2-tools:run --args="retail-png /tmp/openra2-map.png --map IsleLand"
```

约定与用到的 MIX 条目见 [docs/RETAIL.md](docs/RETAIL.md)。不带 `--retail` 的合成场景命令在没有零售目录时仍可运行，用于检查模拟与工具链。资源查看、存档往返等其他子命令见 `InspectApplication` 的说明。

## 模块

| 模块 | 职责 |
|------|------|
| `openra2-core` | 定点数学、确定性 RNG、逻辑时钟、指令、快照缓冲、公共接口。不含玩法，零原生库。 |
| `openra2-assets` | MIX、SHP、PAL、TMP、CSF、VXL、HVA、AUD 的解析，以及 IsoMapPack5 地形包解码。 |
| `openra2-simulation` | 地图、占格、寻路、战斗、生产、放置、存档、进程内锁步与合成战役。 |
| `openra2-renderer` | 等距绘制计划与软件离屏渲染；Vulkan 只能出现在 `vulkan` 包。 |
| `openra2-client` | 无窗口软件入口、输入映射、由快照绘制的侧边栏，以及记录式/可选 OpenAL 音频。 |
| `openra2-mod` | 内容包契约与加载器接口。 |
| `openra2-tools` | 资源查看、预览出图、回放与存档往返。 |
| `mods/yr` | 默认内容包。原版风格 INI 只在这里转换为引擎 `Rules`。 |

存档布局见 [docs/SAVE_FORMAT.md](docs/SAVE_FORMAT.md)，建筑放置见 [docs/PLACEMENT.md](docs/PLACEMENT.md)，锁步交换帧见 [docs/LOCKSTEP_FORMAT.md](docs/LOCKSTEP_FORMAT.md)。

## 当前限制

OpenRA2 还不是可游玩的完整游戏，下列能力尚未实现或仅部分可用：

- 没有与原版对等的战役、遭遇战流程，也没有音乐、视频或完整的音效编排。
- 官方地图目前解码并绘制 IsoMapPack5 地形；覆层、阴影等图层尚未解析，单元格高度也尚未用于立体抬升。
- 规则导入覆盖造价、占地、电力和部分图像绑定，并未与全部原版 INI 对齐。
- 锁步只在同一进程内对账，没有互联网多人传输。
- 默认预览会从官方地图的可玩区域裁出适合当前放置/绕障场景的窗口，而不是一次铺开整张大地图。
- 部分剧场（例如新城市、沙漠、月球）在不完整的零售目录中可能缺少对应 INI 或等距 MIX；本仓库用来出图的默认图是温带 *IsleLand*。

GLFW 窗口演示仍需要可用的显示服务器和 Vulkan 设备。没有声卡时请使用记录式音频路径，不要把设备回放当作 `check` 的前提。

## 许可证

以 [Apache License 2.0](LICENSE) 发布。《红色警戒 2》与《尤里的复仇》的商标、资源和版权归其权利人所有。使用本引擎加载这些资源时，请确保你拥有合法副本；本项目不是 EA 或原版游戏的官方产品。
