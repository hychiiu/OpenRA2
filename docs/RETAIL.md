# 本机原版资源预览

OpenRA2 可以在本机读取用户自备的尤里的复仇零售资源，用原版 TMP 地形和 SHP+PAL 精灵画出等距预览。仓库、提交和 GitHub 推送中不得出现这些文件，也不得加入解出的 SHP/TMP/PAL 或原版像素测试向量。

## 查找顺序

1. 环境变量 `OPENRA2_RETAIL`
2. 系统属性 `openra2.retail`
3. 被 git 忽略的 `openra2-local.properties` 中的 `retail.dir`
4. 默认目录 `/workspace/yr-retail`

目录必须包含可读的 `ra2.mix`。本机资源包是不完整副本：主 MIX 可用，但 `thememd.mix` / 影视包几乎为空，也没有散落的 `maps/` 目录。不要假定能播音乐或影片。

## 预览用到的条目

都从 `ra2.mix` 的内嵌包按 RA2 文件名哈希解析，只在运行时读取：

| 条目 | 所在 MIX | 用途 |
| --- | --- | --- |
| `unittem.pal` | `cache.mix` | 单位与建筑调色盘（6 位 VGA） |
| `isotem.pal` | `cache.mix` | 温带地形调色盘 |
| `clear01.tem` | `isotemp.mix` | 可走格子（地形标识 0） |
| `green01.tem` | `isotemp.mix` | 棋盘深色格（地形标识 1） |
| `ruff01.tem` | `isotemp.mix` | 障碍格（地形标识 2） |
| `pave01.tem`、`water01.tem` | `isotemp.mix` | 验收时核对存在，默认模板未铺开 |
| `gi.shp` | `conquer.mix` | 步兵 |
| `ggpowr.shp` | `generic.mix` | 盟军发电厂温带完成态（通用剧院回退） |
| `ggpile.shp` | `generic.mix` | 盟军兵营温带完成态（通用剧院回退） |
| `ggpowr_a.shp` / `ggpile_a.shp` | `generic.mix` | 对应 `ActiveAnim`，叠画在完成态之上 |

## 运行时规则导入

`mods/yr` 的 `YrIniRulesImporter` 在运行时读取零售规则与艺术，用于图像名、占地、电力和造价。查找顺序同样是 MIX 内条目，不会把 INI 正文写入仓库：

| 文档 | 所在位置 | 用途 |
| --- | --- | --- |
| `rules.ini` | `ra2.mix` → `local.mix` | 原版对象规则 |
| `art.ini` | `ra2.mix` → `local.mix` | 图像名、`NewTheater`、`Foundation`、建造/活动动画 |
| `rulesmd.ini` | `expandmd01.mix` | 尤里的复仇规则覆盖与追加 |
| `artmd.ini` | 扩展包（若存在） | 尤里的复仇艺术覆盖；本 Incomplete 包中未找到 |
| `RA2MD.INI` | 零售目录根 | 游戏选项，导入时打开但跳过，不并入对象规则 |

`NewTheater=yes` 会替换文件名的第二个字母：温带为 `t`，通用回退为 `g`，雪地为 `a`。温带预览先找 `gtpowr.shp` / `gtpile.shp`，找不到再使用 `generic.mix` 里的 `ggpowr.shp` / `ggpile.shp`，并叠画 `ActiveAnim`。当前这份 Incomplete 包没有独立的温带 `gtpowr.shp` / `gtpile.shp`。建造动画 `gtpowrmk.shp` / `gtpilemk.shp` 的最后一帧不是完成态，外形与待机第 0 帧有明显差距，因此不再作为验收图。雪地 `snow.mix` 中的 `gapowr.shp` / `gapile.shp` 不得当作温带验收图。

多格建筑只在占地矩形的几何中心放置一个 SHP，不会按格重复盖章。

## 原版侧边栏

`retail-png` 与 `sim-png --retail --sidebar` 会在画面右侧叠画盟军原版界面，而不是合成的深蓝条和 5×7 黄字。条目同样只在运行时按文件名哈希读取，不写入仓库。温带验收使用盟军 `sidec01.mix` 与 `sidebar.pal` / `cameo.pal`，不得用苏联 `sidec02.mix` 或雪地调色盘冒充。

| 条目 | 所在 MIX | 用途 |
| --- | --- | --- |
| `credits.shp`、`top.shp`、`diplobtn.shp`、`optbtn.shp` | `ra2.mix` → `sidec01.mix` | 资金条与顶部外交/选项按钮（顶 48 像素） |
| `radar.shp` | `sidec01.mix` | 雷达框，位于 `Y=48`，高 110，与中段在 `Y=158` 相接 |
| `side1.shp`、`repair.shp`、`sell.shp`、`tab00.shp`–`tab03.shp` | `sidec01.mix` | 中段面板：修理/出售在上、四个页签在下 |
| `side2.shp`、`side2b.shp`、`side3.shp`、`addon.shp` | `sidec01.mix` | 图标行底板（占用/空闲）、行末收口与页脚，从 `Y=227` 铺到画面底部，不留空隙 |
| `r-dn.shp`、`r-up.shp` | `sidec01.mix` | 图标列底缘下方的翻页按钮 |
| `gclock2.shp` | `sidec01.mix` | 生产进度时钟，60×48、55 帧，叠在进行中的图标上 |
| `powerp.shp` | `sidec01.mix` | 图标列左侧电力格 |
| `sidebar.pal` | `sidec01.mix` | 侧边栏铬件与数字的调色盘 |
| `cameo.pal` | `cache.mix` | 生产图标调色盘 |
| `grad6fnt.fnt`、`12metfnt.fnt` | `cache.mix` | 资金数字与说明文字（FONT 第 2 版，每像素一字节） |
| `powricon.shp`、`brrkicon.shp`、`giicon.shp` 等 | `language.mix` → `cameo.mix` | 生产图标；文件名来自运行时 `art.ini` 的 `Cameo` 字段 |

缺少零售目录或上述必需界面条目时，命令失败并说明原因，不会退回合成文字侧边栏。验收预览图放在 [docs/previews/](previews/)，可用下面的命令重新生成。`:openra2-tools:run` 以仓库根目录为工作目录，因此相对路径会写到该文件夹，而不是模块目录。不要把 `ra2.mix` 或解出的 SHP/TMP/PAL/INI/FNT 提交进仓库。

## 命令

```bash
# 默认跑放置场景、叠画原版侧边栏，并用原版美术导出 PNG
./gradlew :openra2-tools:run --args="retail-png docs/previews/openra2-retail-place.png"
./gradlew :openra2-tools:run --args="sim-png docs/previews/openra2-retail-path.png --scenario path --retail --sidebar --width 960 --height 720"

# 在任意 sim-png 场景上启用原版资源
./gradlew :openra2-tools:run --args="sim-png /tmp/openra2-retail-path.png --scenario path --retail"

# 显式指定目录
./gradlew :openra2-tools:run --args="retail-png /tmp/openra2-retail.png --retail-dir /workspace/yr-retail"
```

找不到零售目录时命令失败并写明原因，不会退回绿格子和红色十字。合成 `scene-png` / 不带 `--retail` 的 `sim-png` 仍可在没有原版资源时使用，例如 GitHub CI；它们不是本节点的验收依据。

## 测试

检测到本机零售目录时，资源解析、场景装配和 `retail-png` 必须真正加载并校验原版输出。没有零售目录时（例如 CI）这些检查用 `assumeTrue` 跳过并写明原因。合成夹具测试继续作为无资源时的回退。
