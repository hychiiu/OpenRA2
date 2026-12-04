# OpenRA2

OpenRA2 是一个用 Java 21 写的即时战略引擎，目标是完整重现《红色警戒 2》和《尤里的复仇》。代码是独立实现的，和 EA、原版游戏没有关系，仓库里也不包含原版游戏文件。

许可证是 [Apache License 2.0](LICENSE)。引擎把确定性模拟与渲染分开：默认逻辑帧率为 30Hz，画面可以更高，并在渲染层做插值。YR 只是默认内容包，不是引擎本身。实现不依赖、也不复制其他现有引擎的源码、着色器或测试向量。

## 预览

本机有《尤里的复仇》安装目录时，可以从里面读取官方地图、单位图和侧边栏。仓库只收录这些预览 PNG，不收录 MIX、地图文件或解出的 SHP、TMP、PAL、INI、FNT。

游戏里按原版一比一取景：瓦片仍是 60×30 像素，镜头平移，不会随窗口大小改变世界缩放。窗口比地图小时，只画视口里的部分；窗口比地图大时，地图居中，周围用背景色铺满，不会拉伸或把地块重复拼接。完整地图导出用的是同一比例，画布会按包围盒放大，用来验收整张图，不是把地图缩小塞进窗口。整图朝向按官方落点（Dx×30、(Dy-高度)×15），导出是宽矩形，和原版地图渲染一致。

下面前两张是完整导出：第一张是温带官方图 *IsleLand*（89×88）上的放置场景，能看到树木、阴影、官方图块自带的悬崖立面、岸滩和低桥，以及地图里的平民小屋；这张图的内陆以剧场里的 Green（LAT 沙地）为主，其间有被 pack 省略后还原的 Clear 草皮斑，沿岸是 Shore 岸滩，所以整岛偏沙色，并不是 *RiverRam* 那种成片空地草皮。右侧是按原版布局对齐的盟军侧边栏。第二张是另一张更小的官方图 *RiverRam*（52×61）上的绕障移动，空地草皮、岩壁高差和图块自带的悬崖立面都比较清楚。第三张是 1280×800 的游戏窗口视角，镜头对准 IsleLand 上的放置位置，侧边栏和单位都是真实像素大小。

![在完整的 IsleLand 上放置盟军发电厂与兵营，可见树木、阴影、沙地与岸滩、低桥和小屋，右侧为盟军侧边栏](docs/previews/openra2-retail-place.png)

![在完整的 RiverRam 上绕障移动，可见空地草皮、岩壁高差和图块自带的悬崖立面，右侧为盟军侧边栏](docs/previews/openra2-retail-path.png)

![在 1280×800 的固定比例窗口里对准 IsleLand 的放置位置，侧边栏和单位为真实像素大小](docs/previews/openra2-retail-window.png)

## 特性

- Java 21 引擎，Gradle 多模块构建，模拟层使用定点算术以保持确定性。
- 网格地图、占格、确定性寻路、攻击与弹道、预扣费用的生产队列、建筑放置与电力，以及完整的二进制存档往返。
- 进程内锁步对账；不提供互联网多人传输。
- 软件等距渲染（无窗口环境可导出 PNG）；Vulkan 路径仅在本机具备相应设备时可用。
- 运行时解析原版 MIX、SHP、PAL、TMP、CSF、VXL、HVA、AUD，以及部分 rules/art INI。
- 运行时加载官方地图：解码 IsoMapPack5 地形，以及 OverlayPack、OverlayDataPack 和 [Terrain] 里的树木等物件，并画出对应阴影。默认画出完整 Size 范围，而不是裁一小块窗口。
- 盟军侧边栏按原版 Y158 铬件布局锚在窗口右缘，在不同窗口尺寸和世界缩放下保持位置，不随世界缩放或地图尺寸错位。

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

## 从本机游戏目录出图

本机有《尤里的复仇》安装目录时，可以从里面读取地图、单位图和侧边栏。查找顺序为：环境变量 `OPENRA2_RETAIL`、系统属性 `openra2.retail`、被 git 忽略的 `openra2-local.properties` 中的 `retail.dir`，以及默认路径 `/workspace/yr-retail`。找不到目录或指定地图时，命令会失败并说明原因，不会退回合成棋盘格或合成文字侧边栏。

未指定 `--width` / `--height` 时，画布按完整地图的包围盒自动放大，比例仍是一比一，不会为了塞进默认窗口而去缩放。若指定的窗口比地图大，地图居中，周围用现有背景色铺满，不拉伸地形，也不把地块重复拼接。若指定的窗口比地图小，镜头平移到当前场景发生的位置，只画视口内的部分，世界缩放保持 1。侧边栏始终贴在窗口右缘。`:openra2-tools:run` 的工作目录是仓库根，因此下面的相对路径会写到 `docs/previews/`。

```bash
# 默认加载温带官方图 IsleLand，按一比一导出完整地图并叠画盟军侧边栏
./gradlew :openra2-tools:run --args="retail-png docs/previews/openra2-retail-place.png"

# 另一张更小的官方图 RiverRam，走绕障寻路
./gradlew :openra2-tools:run --args="retail-png docs/previews/openra2-retail-path.png --map RiverRam --scenario path"

# 固定 1:1 比例的游戏窗口视角，镜头对准放置发生的位置，不把整张地图缩小塞进窗口
./gradlew :openra2-tools:run --args="retail-png docs/previews/openra2-retail-window.png --width 1280 --height 800"

# 指定地图名（逻辑名，或 maps/ 下的 .yro / .mmx 文件名）
./gradlew :openra2-tools:run --args="retail-png /tmp/openra2-map.png --map IsleLand"
```

约定与用到的 MIX 条目见 [docs/RETAIL.md](docs/RETAIL.md)。不带 `--retail` 的合成场景命令在没有本机游戏目录时仍可运行，用于检查模拟与工具链。资源查看、存档往返等其他子命令见 `InspectApplication` 的说明。

## 模块

| 模块 | 职责 |
|------|------|
| `openra2-core` | 定点数学、确定性 RNG、逻辑时钟、指令、快照缓冲、公共接口。不含玩法，零原生库。 |
| `openra2-assets` | MIX、SHP、PAL、TMP、CSF、VXL、HVA、AUD 的解析，以及 IsoMapPack5、OverlayPack 的解码。 |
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
- 单元格高度已按等距约定抬升地表、覆层、阴影、单位和建筑。官方图会按 LAT 规则先把连接块还原成对应底图（节号和画面都换成底图第一块模板），再按四个对角邻格改画过渡模板（文件序号为掩码加一，与游戏 GetTileNumFromSet 一致；不改写节号）；没有邻接需要时保持还原后的底图，不再保留地图里预写的方块状 glat 画面。并把 IsoMapPack 里的半格记录画上。IsoMapPack 里未写出的格子和编号 0xFFFF 会按游戏约定还原成线性编号 0 的空地（Clear、高度 0），不再按邻格投票填成沙地或水面，因此 IsleLand 岛上被压缩掉的空地草皮斑会画出来；随后仍按 LAT 规则在 Clear 与 Green 邻接处画过渡。显示网格上因官方间距拉开的半格或落差垫图仍然保留。悬崖立面主要来自 TMP 图块自带的附加图形（含多格子图补全），不再在低格普遍加贴 1×1 侧面。低桥只画覆层数据指向的非空白帧，每个覆层格至多一次；空白的 0、2 以及越界掩码、阴影空帧都不回退成主体，以免大块桥面在邻格上叠画。矿树（SpawnsTiberium）使用单位调色盘，并按游戏的 16 lepton 上移（RA2 格子上为 1 像素，而不是 16 屏幕像素）。引擎把 102–121 等矿石编号区间按 TIB/GEM 池图绘制（单元格数据是生长阶段），并使用剧场覆层调色盘、相对其他覆层再向下平移 3 像素；IsleLand 上编号 102 的金黄矿区因此按矿石画出，而不是 LOBRDG26 着陆块。高桥会按覆层类型抬升并在完整跨段上互换帧。树木、覆层和建筑等 SHP 把画布中心对到单元格菱形顶点（官方落点），不再把画布底边对到菱形中心，以免树脚画进水里、完整低桥段错位留缝；地图 [Structures] 里的建筑按建筑 SHP 和单位调色盘绘制。温带里空地草皮是 Clear，Green 是 LAT 沙地，所以 *IsleLand* 的内陆以沙色为主，其间会露出被 pack 省略的 Clear 草皮斑；*RiverRam* 则能看到成片绿地。这还不是完整的地形编辑器，地图外缘因矩形 pack 产生的锯齿边界、个别悬崖接缝或地面色块仍可能和原版不完全一致。
- 规则导入覆盖造价、占地、电力和部分图像绑定，并未与全部原版 INI 对齐。
- 锁步只在同一进程内对账，没有互联网多人传输。
- 部分剧场（例如新城市、沙漠、月球）在不完整的安装目录中可能缺少对应 INI 或等距 MIX；本仓库用来出图的默认图是温带 *IsleLand*，第二张预览是 *RiverRam*。

GLFW 窗口演示仍需要可用的显示服务器和 Vulkan 设备。没有声卡时请使用记录式音频路径，不要把设备回放当作 `check` 的前提。

## 许可证

以 [Apache License 2.0](LICENSE) 发布。《红色警戒 2》与《尤里的复仇》的商标、资源和版权归其权利人所有。本项目不是 EA 或原版游戏的官方产品。
