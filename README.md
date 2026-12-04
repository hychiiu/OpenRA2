# OpenRA2

用 Java 21 写的即时战略引擎，目标是以官方地图的视觉完成度重现《红色警戒 2》与《尤里的复仇》。

独立实现，与 EA 或原版游戏没有从属关系，仓库也不包含原版游戏文件。以 [Apache License 2.0](LICENSE) 发布。

引擎已经可以从本机《尤里的复仇》目录加载官方地图，并用原版美术画出地形、覆层、树木、建筑、载具和阴影。模拟层具备占格、寻路、战斗、生产、放置和进程内锁步。它还不是一款可完整游玩的游戏：战役流程、互联网联机，以及与原版画面完全一致，都仍在进行中。

## 预览

下面是 OpenRA2 对官方地图的渲染，覆盖温带、城市、新城市、雪地、沙漠和月球剧场。需要本机游戏目录才能重新出图；仓库只收录这些预览，不收录 MIX、地图或解出的美术文件。

<table>
  <tr>
    <td align="center" width="50%">
      <p><strong>温带</strong> · RiverRam</p>
      <img src="docs/previews/preview-temperate-riverram.png" alt="温带官方图 RiverRam：河谷、悬崖与岸滩" width="100%" />
    </td>
    <td align="center" width="50%">
      <p><strong>城市</strong> · CrctBrd</p>
      <img src="docs/previews/preview-urban-crctbrd.png" alt="城市官方图 CrctBrd：好莱坞标志、埃菲尔铁塔与运河" width="100%" />
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <p><strong>新城市</strong> · Transylv</p>
      <img src="docs/previews/preview-newurban-transylv.png" alt="新城市官方图 Transylv：城堡、街区与阵营建筑" width="100%" />
    </td>
    <td align="center" width="50%">
      <p><strong>雪地</strong> · Ice_Age</p>
      <img src="docs/previews/preview-snow-iceage.png" alt="雪地官方图 Ice_Age：冰湖、悬崖与矿区" width="100%" />
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <p><strong>沙漠</strong> · SinkSwim</p>
      <img src="docs/previews/preview-desert-sinkswim.png" alt="沙漠官方图 SinkSwim：公路、棕榈与建筑" width="100%" />
    </td>
    <td align="center" width="50%">
      <p><strong>月球</strong> · MoonPatr</p>
      <img src="docs/previews/preview-lunar-moonpatr.png" alt="月球官方图 MoonPatr：陨石坑、着陆器与旗帜" width="100%" />
    </td>
  </tr>
</table>

## 架构

模拟与渲染分开。逻辑默认 30Hz，使用定点算术以保持确定性；画面可以更高，并在渲染层插值。`mods/yr` 是默认内容包，不是引擎本身。

```
OpenRA2
├── openra2-core          定点数学、逻辑时钟、指令与快照
├── openra2-assets        MIX、SHP、PAL、TMP、VXL 等资源解析
├── openra2-simulation    地图、寻路、战斗、生产、存档与锁步
├── openra2-renderer      等距绘制计划与软件离屏渲染（Vulkan 可选）
├── openra2-client        窗口、输入、侧边栏与音频
├── openra2-mod           内容包契约
├── openra2-tools         资源查看与预览出图
└── mods/yr               默认的尤里的复仇内容包
```

更完整的分层、依赖规则和线程模型见 [ARCHITECTURE.md](ARCHITECTURE.md)。存档、建筑放置和锁步帧布局见 [docs/SAVE_FORMAT.md](docs/SAVE_FORMAT.md)、[docs/PLACEMENT.md](docs/PLACEMENT.md) 与 [docs/LOCKSTEP_FORMAT.md](docs/LOCKSTEP_FORMAT.md)。

## 构建

需要 JDK 21 LTS（主构建禁止 `--enable-preview`）以及仓库附带的 Gradle Wrapper。

```bash
./gradlew check
```

`check` 会运行测试、Spotless、Checkstyle 和 Error Prone，任一项失败即视为构建失败。编码约定见 [CONTRIBUTING.md](CONTRIBUTING.md) 与 [docs/CODING_STANDARDS.md](docs/CODING_STANDARDS.md)。

### 从本机游戏目录出图

设置 `OPENRA2_RETAIL` 指向《尤里的复仇》安装目录（也可以使用系统属性 `openra2.retail`，或被 git 忽略的 `openra2-local.properties` 中的 `retail.dir`；默认还会查找 `/workspace/yr-retail`）。找不到目录时命令会失败并说明原因，不会退回合成画面。约定见 [docs/RETAIL.md](docs/RETAIL.md)。

```bash
export OPENRA2_RETAIL=/path/to/yr

# 默认加载温带官方图 IsleLand，按一比一导出完整地图并叠画盟军侧边栏
./gradlew :openra2-tools:run --args="retail-png docs/previews/openra2-retail-place.png"

# 指定地图名（逻辑名，或 maps/ 下的 .yro / .mmx 文件名）
./gradlew :openra2-tools:run --args="retail-png /tmp/openra2-map.png --map RiverRam"
```

## 许可证

以 [Apache License 2.0](LICENSE) 发布。《红色警戒 2》与《尤里的复仇》的商标、资源和版权归其权利人所有。本项目不是 EA 或原版游戏的官方产品。
