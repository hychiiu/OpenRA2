# OpenRA2 渲染管线全面审计报告（vs OpenRA & 原版 gamemd.exe）

> 审计基准提交：`5a34697`（**M11** 修复 R-01/R-02；**M12** 已于 `2026-12-05` 全面完成 R-03 至 R-07，并于 `2026-12-06` 在 macOS Apple M1 / MoltenVK 1.4.2 真机完成 Vulkan 与软件后端像素级等价对齐并修复 `VkSubpassDescription.colorAttachmentCount` 遗漏缺陷；**M13-4** 已于 `2026-12-06` 全面关闭 **R-08** 全部剩余项，实现 R-01..R-08 全部清零）
> 维护规则：每当后续里程碑发现新渲染差异或调整管线时，必须同步更新本文档并在 [ROADMAP.md](ROADMAP.md) 的「里程碑调整与偏差记录」中标注。

---

## 1. 当前渲染管线总览

OpenRA2 目前采用「**战争迷雾裁剪与帧间插值 → 逐格光照/时钟动画/脚点 AABB 排序 → 增量双通道多页合批 → 持久化 GPU 深度/混合多后端**」的四段式管线：

```text
(prevWorldView, currWorldView, alpha, elapsedSeconds, fogOptions, lightingMap) / 零售地图
   ↓ WorldViewInterpolator + WorldViewIsoScene.fromVisibleInterpolated + FogVisibility + CellLightingMap
IsoScene (CellPlacement / SpritePlacement [含 zAdjust / BlendMode / opacity / RgbTint / SpriteAnimation] + ShroudOverlayAssets 16 帧黑幕/迷雾边缘)
   ↓ IsoSceneBuilder.build(..., elapsedSeconds)（时钟步进 + 脚点 sortY 排序 + 零分配视口 AABB 剔除）
DrawPlan (TerrainDraw + SpriteDraw，含 BlendMode / RgbTint / 像素深度标尺输入 + OverlayRenderPass)
   ↓ PagedSpriteBatch.pack + DynamicSceneAssets.getOrUpdate + VoxelAtlasCache（32/64 朝向 + 双通道 R8G8_UINT PagedIndexAtlas + ResidentPaletteTable）
PagedSpriteBatch (多页 R8G8_UINT 图集原位局部刷新 + 常驻 RGBA8 调色盘 + 同页/同混合 DrawRun[] + 72B SpriteInstance[含 inTint])
   ↓
SoftwareIsoSceneRenderer (CPU 深度缓冲 + 5 BlendMode + RGB Tint) | GpuSceneRenderer → VulkanRenderBackend (硬件 Depth Buffer + 5 条 BlendMode 管线 + palette_sprite.vert/frag 逐实例 inTint + 双帧零回读呈现)
```

---

## 2. 本次审计发现并已在 M11 修复的缺陷

### 缺陷 R-01：`TerrainDraw.extraOnly = true` 在 `SpriteBatch.pack` 中查错图集键（已修复）

- **位置**：`openra2-renderer/src/main/java/org/openra2/renderer/scene/SpriteBatch.java`
- **现象**：打包阶段第 82 行调用 `IndexedBitmap.fromTile(tile, draw.tile(), draw.extraOnly())`，当 `extraOnly = true`（悬崖立面、地表突起等附加图块）时会生成 `AtlasKey.tileExtra(...)` 放入图集；但生成实例阶段（原第 102 行）无条件使用 `AtlasKey.tile(...)` 查询，导致：
  - 若同格没有先画 `extraOnly = false` 的底图，直接抛 `RenderException` 崩溃；
  - 若同格先画了底图，则会把底图菱形再画一遍，而不是只画 `extraOnly` 附加立面。
- **M11 修复**：按 `draw.extraOnly()` 分支查询 `AtlasKey.tileExtra(...)` 或 `AtlasKey.tile(...)`，并补充 `SpriteBatchTest` 回归测试。

### 缺陷 R-02：Vulkan 路径完全忽略阴影半暗标记，与软件渲染结果不一致（已修复）

- **位置**：
  - `openra2-renderer/src/main/java/org/openra2/renderer/vulkan/VulkanRenderBackend.java`
  - `openra2-renderer/src/main/resources/shaders/palette_sprite.vert`
  - `openra2-renderer/src/main/resources/shaders/palette_sprite.frag`
- **现象**：`SpriteInstance` 步长为 40 字节，偏移 36 的 `uint` 为 `darkenDestination`（标志 `ShadowPalette` 阴影），软件渲染器（`SoftwareIsoSceneRenderer.java:140-144`）按原版 `gamemd.exe` / `ccmaps-net` 规则将目标像素 RGB 整除 2；但 Vulkan 管线此前只绑定了 `location 0..3`、关闭了混合（`blendEnable(false)`），导致 GPU 路径下阴影全部画成不透明纯黑，而非半暗叠画。
- **M11 修复**：
  - 在 `VulkanRenderBackend` 顶点属性中接入 `location = 4`（`VK_FORMAT_R32_UINT`, offset 36）；
  - 开启硬件混合：`srcColor = ONE, dstColor = ONE_MINUS_SRC_ALPHA, colorOp = ADD`（`srcAlpha = ZERO, dstAlpha = ONE`）；
  - 片段着色器中普通不透明像素输出 `vec4(rgb, 1.0)`（精确覆盖目标），`inDarkenDestination != 0` 像素输出 `vec4(0.0, 0.0, 0.0, 0.5)`（精确将目标 RGB 衰减至 50%，与软件路径语义一致）。

---

## 3. 渲染架构与性能问题追踪（M12–M13）

| 编号 | 严重度 | 位置 | 问题描述 | 状态 / 计划修复里程碑 |
|------|--------|------|----------|----------------------|
| **R-03** | 🔴 极高 | `GpuSceneRenderer.java`<br>`VulkanIsoSceneRenderer.java`<br>`VulkanRenderBackend.java`<br>`VulkanFrameSlot.java`<br>`VulkanDescriptorCache.java`<br>`IsoSceneWindow.java` | **持久化 GPU 管线、零回读窗口呈现与帧并行**：已在 M12-2 通过 `GpuSceneRenderer`、`VulkanFrameSlot`、`VulkanDescriptorCache` 与 `VulkanRenderBackend` 双模式改造彻底消除每帧重建与窗口回读阻塞：窗口模式启用 2 槽位 Frames-in-Flight（信号量同步交换链、无 `readbackBuffer`、无 `copyColorToReadback()` 与呈现 `waitFence()`），描述符集按 `(atlasView, paletteView)` 持久缓存，图像上传复用专用传输命令与中转缓冲按脏行区 `writeImageRegion` 同步，每槽位环形实例缓冲跨帧复用，`IsoSceneWindow` 改为调用 `present()`。 | ✅ **M12-2 已完成（2026-12-05）** |
| **R-04** | 🔴 高 | `VisibleCellRange.java`<br>`IsoViewportCuller.java`<br>`IsoSceneBuilder.java`<br>`WorldViewIsoScene.java`<br>`CellTerrainAppearance.java`<br>`IsoMapTerrainAppearance.java` | **等距视口裁剪（Frustum Culling）**：已在 M12-3 引入 `VisibleCellRange` 与 `IsoViewportCuller` 反算等距菱形格与 `IsoGridBounds` 矩形网格的可见单元格范围（考虑 `maxElevation` 高地拉入与 TMP 附加图形外边距），提供 `WorldViewIsoScene.fromVisible`（次线性大地图地形遍历 + 实体/弹道/额外立面视口粗筛）与 `IsoSceneBuilder.build` / `buildCentered` / `buildLookingAt`（零分配 `tileScreenBounds` + 精确视口 AABB 剔除），并兼容空视口计划软件渲染。 | ✅ **M12-3 已完成（2026-12-05）** |
| **R-05** | 🔴 高 | `PagedIndexAtlas.java`<br>`ResidentPaletteTable.java`<br>`PagedSpriteBatch.java` | **多页持久化图集与常驻调色盘表**：已在 M12-2 解除单张 4096×4096 硬上限：引入 2048×2048（可配 `64..4096`）多页货架图集 `PagedIndexAtlas`（缓存优先命中跳过解包、每页跟踪 `DirtyRowRange`）与只增不减的 `ResidentPaletteTable`（初始 64 行翻倍扩容、行下标稳态），`PagedSpriteBatch` 按页归并连续 `DrawRun` 并保持画家算法顺序，软件渲染同步支持 `rasterize(PagedSpriteBatch, ...)` 一致性验证。 | ✅ **M12-2 已完成（2026-12-05）** |
| **R-06** | 🟠 中高 | `IsoSceneBuilder.java`<br>`SpritePlacement.java`<br>`TmpTile.java` / `TmpFile.java`<br>`SceneDepth.java`<br>`VulkanRenderBackend.java`<br>`SoftwareIsoSceneRenderer.java` | **脚点深度排序与双后端像素级 Z-Buffer**：已在 M12-4 全面解决，并在 2026-12-06 本机零售资产实图核验中校准了 Westwood `TMP.zData` 符号语义：1) 将 `IsoSceneBuilder.collectSprites()` 排序键修正为单元格脚点 `top.y + elevationOffset - zAdjust * zoom`，并让 `RetailMapObjectAssembler` 以 `zAdjust` 替代伪 `z` 阶梯（保持同格建筑活动动画压盖又不越过前景单元格）；2) `openra2-assets` 解析/写出 `TMP.zData` 与 `extraZData` 并提供 `IsoDiamondLayout.packedIndex`；3) 图集升级为 `ImageFormat.R8G8_UINT`（R 索引 + G 深度偏移），`IndexedBitmap` 按 `z < (height - 1) - tileY` 扣除平坦地表斜坡梯度仅保留真实突出悬崖/立面，`SceneDepth` 与 `palette_sprite.frag` 按 `worldDepthBase + depthOffset * depthOffsetScale` 与硬件深度附件（`D32_SFLOAT` 回退探测、`VK_COMPARE_OP_LESS_OR_EQUAL`）同步写入并保持软件/Vulkan 严格等价。 | ✅ **M12-4 已完成（2026-12-06 校准）** |
| **R-07** | 🟠 中高 | `openra2-assets` (`vxl.VplFile`)<br>`openra2-renderer` (`voxel.*`, `palette.*`, `terrain.*`, `TacticalOffsetProjection`)<br>`mods/yr` (`ini.*`, `map.*`)<br>`openra2-tools` (`RetailMapLoader`, `RetailTerrainAssembler`, `RetailMapObjectAssembler`) | **核心渲染代码自 `openra2-tools` 回迁与模块职责解耦**：已将 `VplFile` 迁至 `openra2-assets`，将 `VoxelRasterizer`/`VoxelLighting`/`VoxelNormals`/`VoxelRaster`、`ShadowPalette`/`HouseColorHsv`/`HouseColorPaletteRemapper`/`AmbientPaletteLighting`、`TacticalOffsetProjection` 及 `IsoGridBounds`/`IsoMapTerrainAppearance`/`TerrainCliffFaceBuilder`/`TerrainUnderlayBuilder` 迁至 `openra2-renderer`，将纯 INI/地图规则（`HouseColorRules`、`DamageFireRules`、`OverlayVisualRules`、`StructureVisualRules`、`UnitVisualRules`、`MapLightingSpec`、`TerrainLatResolver` 等）迁入 `mods/yr`，并将原上帝类拆分为 `RetailMapLoader`/`RetailTerrainAssembler`/`RetailMapObjectAssembler`/`ScenarioPadSelector`/`RetailMapSession`/`MapLayerDepths`，同步完成仓库级领域命名规范化（消除 `Official*` 与冗余 `Yr*` 前缀）。 | ✅ **M12-1 已完成（2026-12-05）** |
| **R-08** | 🟡 中 | `RgbTint.java`<br>`CellLightingMap.java`<br>`SpriteAnimation.java`<br>`ShroudOverlayAssets.java`<br>`FogRenderOptions.java`<br>`FogVisibility.java`<br>`DynamicSceneAssets.java`<br>`PagedIndexAtlas.java`<br>`SpriteInstance.java`<br>`palette_sprite.vert` / `.frag`<br>`RetailMapObjectAssembler.java`<br>`RadarMinimapRenderer.java` | **实时游戏视觉要素补齐**：M12-4 已完成帧间插值、`5` 种混合模式与 `VoxelAtlasCache`；**M13-4 已全面闭环剩余项**：1) 引入 `RgbTint`（`[0.0, 2.0]` 线性调制 + `FOG_DIM`）、`CellLightingMap`（全局 `[Lighting]` + 地图 `LightPost` 点光源正负光强及 `RED/NEGLAMP` RGB 色度距离衰减）、72B `SpriteInstance` 与双后端（Vulkan `location = 6` `inTint` + 软件 blit 乘法）；2) 引入 `SpriteAnimation` 与 `IsoSceneBuilder.build(..., elapsedSeconds)`，接入零售 `art(md).ini` 动画 `Rate` 与受损建筑火焰时钟步进（严格保留 `t=0` 首帧等价）；3) 引入 `ShroudOverlayAssets`、`FogRenderOptions`、`FogVisibility` 与 `WorldViewIsoScene` 黑幕纯黑菱形、16 帧 4 向连通羽化边缘过渡遮罩、探索区 0.5× 压暗与未进入当前视野敌方单位隐藏；4) 引入 `DynamicSceneAssets` + `PagedIndexAtlas.getOrUpdate` 实现实时雷达小地图与动态图元零图集泄漏原位局部刷新。 | ✅ **M13-4 已完成（2026-12-06）** |
| **R-09** | 🟠 中高 | `IsoSceneBinding.java`<br>`WorldViewIsoScene.java`<br>`RetailScenarioLoader.java`<br>`RetailMapObjectAssembler.java`<br>`StructureVisualRules.java` | **建筑渲染不完整**：实机建筑只画主体 + 第一个活动动画，从不绘制 `BibShape` 地基（战车工厂缺出口坡道），第二个及以后的 `*Anim` 图层丢失；多格建筑以占地中心格为深度脚点且画布未对齐占地区域，占地前半部物件会切掉建筑下半部。修复为多图层绑定（地基压阴影之下、动画按 `*ZAdjust` 叠在主体之上）、画布中心偏移 `(-(W-H)·15, 30-(W+H)·7.5)` 使地基菱形中心对齐占地区域中心、深度脚点移至占地最前格。 | ✅ **2026-12-07 已修复** |
| **R-10** | 🟡 中 | `PlayableAreaBounds.java`<br>`PlayableAreaMask.java`<br>`PlayableScenario.java`<br>`DesktopGameApplication.java` | **地图外缘半菱形锯齿**：摄像机钳制在完整地图包围盒，可看到 `Size` 外缘的半菱形锯齿。修复为按原版 `[Map] LocalSize` 计算直边可视区（引擎 x = `L·60-30`、y = `L·30`），摄像机钳制其中，视口大于可视区时以界面通道纯黑条带遮罩（不改动 Vulkan 后端与着色器）。 | ✅ **2026-12-07 已修复** |
| **R-11** | 🟠 中高 | `WorldViewIsoScene.java`<br>`IsoScenePicker.java`<br>`TacticalHudOverlay.java` | **单格实体半格错位**：步兵/载具/抛射体精灵中心对齐所占 TMP 菱形顶点而非格中心，高出 15 像素×缩放，与点击格、指令落点不一致。修复为 `UNIT_DISPLAY_CENTRE_OFFSET` 半格中心偏移并同步拾取、生命条与指令连线终点。 | ✅ **2026-12-07 已修复** |
| **R-12** | 🟠 中高 | `Camera.java`<br>`IsoSceneBuilder.java`<br>`VulkanRenderBackend.java`<br>`GlfwGameWindow.java`<br>`DesktopGameApplication.java` | **Retina 下画面发虚与锯齿**：摄像机原点与奇数尺寸精灵锚点落在半像素，最近邻采样在纹素边界抖动；交换链未随表面尺寸变化重建时合成器会线性拉伸；且原画布按窗口点渲染后整体 2× 放大。修复为渲染期 `Camera.pixelSnapped()`、整数缩放下精灵锚点取整（非整数缩放保留亚像素避免迷雾拼缝）、每帧核对 `currentExtent` 重建交换链，以及 `--pixel-scale`（默认原生物理像素画布）。 | ✅ **2026-12-07 已修复** |

---

## 4. OpenRA2 vs OpenRA vs 原版 `gamemd.exe` 渲染对比

| 维度 | 原版 `gamemd.exe` (DirectDraw) | OpenRA (OpenGL 3 / ANGLE) | OpenRA2 当前状态 (M13-4 渲染全闭环) | OpenRA2 后续演进 (M14+) |
|------|-------------------------------|---------------------------|------------------------------------|------------------------|
| **底层图形 API** | DirectDraw 7 CPU 软件合成 + 16位色表面 | OpenGL 3 / ANGLE（跨平台但受旧 GL 状态机与驱动开销约束） | **持久化 Vulkan 主渲染**：双帧并行飞行窗口呈现（零回读、缓存描述符、可复用暂存区）+ 硬件 Depth Buffer + 5 条 `BlendMode` 管线 + 逐实例 `inTint` + 实时 GLFW 游戏循环 | 持续稳定服务后续战役/遭遇战实机畅玩 |
| **图集与纹理管理** | 运行时内存表面逐个 Blit | 持久化多页 `SheetBuilder`（通常 2048×2048 多页常驻 GPU） | **已对等并超越**：多页 `R8G8_UINT` 货架图集 `PagedIndexAtlas`（默认 2048×2048 + `DirtyRowRange` 局部上传）+ `DynamicSceneAssets`/`getOrUpdate` 修订号原位覆写 + 常驻 `ResidentPaletteTable` | M14–M16 扩展动态动画与战斗特效表项 |
| **调色盘与光照染色** | 8位索引表面 + 预生成多套 16位色查找表（含亮度级与 `LightPost` 染光） | GPU 着色器调色盘查找 + 色彩调制（`Tint`） | **已全面齐平**：GPU `R8G8_UINT` 查常驻 `RGBA8` 调色盘表，`HouseColorPaletteRemapper`/`AmbientPaletteLighting` + `CellLightingMap`/`RgbTint` 逐格 `[Lighting]`/`LightPost` 正负点光源与迷雾压暗直传着色器 | M15–M16 扩展超武瞬时全屏闪光与天气变暗 |
| **VXL 体素渲染** | 软件体素光栅化 + `voxels.vpl` 查表 + 预缓存方向帧 | 实时 3D VXL Mesh/Shader 渲染（现代光照，但观感略偏离原版像素风） | **原版观感与实时零逐帧光栅兼得**：`VoxelAtlasCache` 保留 `VoxelRasterizer` + `voxels.vpl` 精确像素投影，按需量化至 32/64 朝向写入 `PagedIndexAtlas` 并联动平滑插值 | M14–M15 接入炮塔独立朝向与倾斜斜坡投影 |
| **深度与遮挡** | 像素级 Z-Buffer（`TMP.zData` / `extraZData` + `ZAdjust`） | GPU Depth Buffer + `DepthSprite` 深度偏移 | **已齐平并软件等价**：脚点 `sortY` + `zAdjust`、`TMP.zData`/`extraZData` 解析入图集 G 通道、`SceneDepth` + Vulkan `gl_FragDepth` 硬件深度测试 + `SoftwareIsoSceneRenderer` 浮点深度缓冲 | 稳定服务桥梁/悬崖/多格建筑与飞行器层级渲染 |
| **阴影、迷雾与半透明特效** | 专有 50% 暗化表（阴影）+ 半透明/加法表 + 纯黑菱形黑幕与锯齿边缘遮罩 | 着色器多混合模式 + 多色阶迷雾/黑幕瓦片 | **5 种混合与全功能战争迷雾全就位**：`BlendMode`（5 模式）+ `FogOfWarCollaborator` 实时每玩家视野 + `ShroudOverlayAssets` 黑幕菱形、16 帧边缘过渡与 0.5× 探索迷雾压暗 + 拾取/HUD/雷达协同隐匿 | M15–M16 接入雷达间谍卫星全图显隐、Gap Generator 干扰与超武脉冲波特效 |
| **视口裁剪与大场面吞吐** | 仅遍历视口矩形覆盖的等距单元格 | 按视口 `CellRegion` 裁剪并收集 `IRenderable` | **已就位**：`VisibleCellRange` + `IsoViewportCuller` + `WorldViewIsoScene.fromVisible`（次线性大地图地形遍历）+ `IsoSceneBuilder` 精确 AABB 裁剪与 `SpriteAnimation` 时钟推进 | 配合 M15 空间哈希实现万级实体的视口零线性扫描查询 |
| **渲染插值与高刷** | 锁死游戏逻辑帧率（15–60 FPS 耦合） | 逻辑与渲染解耦，支持高刷与平滑插值 | **已就位**：`WorldViewInterpolator` + `WorldViewIsoScene.fromVisibleInterpolated` 结合 30Hz 独立模拟线程与 GLFW/Vulkan 主渲染循环，平滑驱动位置、朝向、弹道与动画时钟 | 稳定支持高刷新率显示器顺滑渲染 |

---

## 5. 核心结论

1. **审计清单 `R-01` 至 `R-08` 已全部修复关闭，且已完成 M12 macOS Apple M1 真机 Vulkan 对齐**：经过 M11、M12（含 macOS MoltenVK 1.4.2 / LWJGL 3.4.1 真机验证及 `colorAttachmentCount` 修复，实测 `VulkanOffscreenRendererTest`、`VulkanDepthBlendParityTest` 与 `scene-png` 校验和 `6cd2bc73f00bbb28` 全对齐）与 M13（M13-1a 至 M13-4）的系统性重构，OpenRA2 的渲染后端与实时桌面管线已实现持久化多页图集原位热更、双帧并行零回读 Vulkan 呈现、等距视口次线性裁剪、脚点 `sortY` + 像素级 `TMP.zData` 深度缓冲、32/64 朝向体素缓存、5 种混合模式、帧间平滑插值、实时动画时钟、`[Lighting]`/`LightPost` 动态染光及每玩家战争迷雾/黑幕（Shroud/Fog）全闭环。
2. **渲染侧无阻塞性技术债务，进入 M13 最后收官阶段（M13-5）**：在 M13-4 同步完成交互式雷达小地图与全链路迷雾裁剪后，M13 垂直切片仅剩最后一步 **M13-5**（原版 `sound(md).ini`/`eva(md).ini` 解析、WAV/ADPCM/AUD 解码与 `OpenAlAudioEngine` 多声道并发接入），并已在 macOS Apple M1 与 Linux/Windows 平台就绪实时实机测试条件。
