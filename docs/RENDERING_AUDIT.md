# OpenRA2 渲染管线全面审计报告（vs OpenRA & 原版 gamemd.exe）

> 审计基准提交：`5a34697`（**M11** 修复 R-01/R-02；**M12** 已于 `2026-12-05` 全面完成 R-03 至 R-07 与 R-08 插值/多混合管线；`2026-12-06` 已在 macOS Apple M1 / MoltenVK 1.4.2 真机完成 Vulkan 与软件后端像素级等价对齐并修复 `VkSubpassDescription.colorAttachmentCount` 遗漏缺陷）
> 维护规则：每当 M13 完成剩余视觉改造或发现新渲染差异时，必须同步更新本文档并在 [ROADMAP.md](ROADMAP.md) 的「里程碑调整与偏差记录」中标注。

---

## 1. 当前渲染管线总览

OpenRA2 目前采用「**帧间视觉插值与视口裁剪 → 脚点精确 AABB 剔除与排序 → 增量双通道多页合批 → 持久化 GPU 深度/混合多后端**」的四段式管线：

```text
(prevWorldView, currWorldView, alpha) / 零售地图
   ↓ WorldViewInterpolator + WorldViewIsoScene.fromVisibleInterpolated / RetailMapLoader（平滑插值 + 可见格/实体视口反算）
IsoScene (CellPlacement + SpritePlacement [含 zAdjust / BlendMode / opacity])
   ↓ IsoSceneBuilder.build / buildCentered / buildLookingAt（单元格脚点 sortY 排序 + 零分配视口 AABB 剔除）
DrawPlan (TerrainDraw + SpriteDraw，含 BlendMode 与像素深度标尺输入)
   ↓ PagedSpriteBatch.pack + VoxelAtlasCache（32/64 朝向体素缓存 + 双通道 R8G8_UINT PagedIndexAtlas + ResidentPaletteTable）
PagedSpriteBatch (多页 R8G8_UINT [索引+深度] 图集 + 常驻 RGBA8 调色盘 + 同页/同混合 DrawRun[] + 56B SpriteInstance[])
   ↓
SoftwareIsoSceneRenderer (CPU 深度缓冲 + 5 种 BlendMode) | GpuSceneRenderer → VulkanRenderBackend (硬件 Depth Buffer + 5 条 BlendMode 管线 + 零回读双帧并行呈现)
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
| **R-08** | 🟡 中 | `WorldViewInterpolator.java`<br>`WorldViewIsoScene.java`<br>`VoxelAtlasCache.java`<br>`BlendMode.java`<br>`GpuSceneRenderer.java` | **实时游戏视觉要素补齐**：M12-4 已落地 `(prevWorldView, currWorldView, alpha)` 帧间插值（`WorldViewInterpolator`、`fromInterpolated`/`fromVisibleInterpolated`）、5 种混合模式管线（`OPAQUE`、`SHADOW`、`ADDITIVE`、`ALPHA`、`ALPHA_IMAGE`）与 `VoxelAtlasCache` 32/64 朝向图集缓存；**剩余**：随实时时钟推进的动画帧步进、逐格 `[Lighting]`/`LightPost` 动态染色、以及战争迷雾/黑幕（Shroud/Fog）边缘过渡遮罩。 | 🟡 **M12-4 已部分完成，剩余项归入 M13** |

---

## 4. OpenRA2 vs OpenRA vs 原版 `gamemd.exe` 渲染对比

| 维度 | 原版 `gamemd.exe` (DirectDraw) | OpenRA (OpenGL 3 / ANGLE) | OpenRA2 当前状态 (M12 已完成) | OpenRA2 目标演进 (M13+) |
|------|-------------------------------|---------------------------|------------------------------|------------------------|
| **底层图形 API** | DirectDraw 7 CPU 软件合成 + 16位色表面 | OpenGL 3 / ANGLE（跨平台但受旧 GL 状态机与驱动开销约束） | **持久化 Vulkan 主渲染**：双帧并行飞行窗口呈现（零回读、缓存描述符、可复用暂存区）+ 硬件 Depth Buffer + 5 条 `BlendMode` 管线 + 软件全等价双后端 | M13 接入实机 GLFW 游戏循环与动态 UI 叠画 |
| **图集与纹理管理** | 运行时内存表面逐个 Blit | 持久化多页 `SheetBuilder`（通常 2048×2048 多页常驻 GPU） | **已对等并超越**：多页 `R8G8_UINT` 货架图集 `PagedIndexAtlas`（默认 2048×2048 + `DirtyRowRange` 局部上传）+ 常驻 `ResidentPaletteTable` + 同页同混合 `DrawRun` 归并 | 保持增量常驻并随 M13 接入动态动画/特效表项 |
| **调色盘与阵营色** | 8位索引表面 + 预生成多套 16位色查找表（含亮度级与阵营 Remap） | GPU 着色器调色盘查找（`PaletteTexture` + `Remap`） | 与 OpenRA 路线一致：GPU `R8G8_UINT` 查常驻 `RGBA8` 调色盘表，`HouseColorPaletteRemapper` / `AmbientPaletteLighting` 已归位 `openra2-renderer` | M13 增加逐实例/逐格 `[Lighting]`/`LightPost` 染色系数与多色阶雾效 |
| **VXL 体素渲染** | 软件体素光栅化 + `voxels.vpl` 查表 + 预缓存方向帧 | 实时 3D VXL Mesh/Shader 渲染（现代光照，但观感略偏离原版像素风） | **原版观感与实时零逐帧光栅兼得**：`VoxelAtlasCache` 保留 `VoxelRasterizer` + `voxels.vpl` 精确像素投影，按需量化至 32/64 朝向写入 `PagedIndexAtlas`（256 方向内有界触发） | M13 与实时单位朝向/炮塔独立转向联动 |
| **深度与遮挡** | 像素级 Z-Buffer（`TMP.zData` / `extraZData` + `ZAdjust`） | GPU Depth Buffer + `DepthSprite` 深度偏移 | **已齐平并软件等价**：脚点 `sortY` + `zAdjust`、`TMP.zData`/`extraZData` 解析入图集 G 通道、`SceneDepth` + Vulkan `gl_FragDepth` 硬件深度测试 + `SoftwareIsoSceneRenderer` 浮点深度缓冲 | 稳定服务桥梁/悬崖/多格建筑与飞行器层级渲染 |
| **阴影与半透明特效** | 专有 50% 暗化表（阴影）+ 半透明/加法表（激光/光棱/`AlphaImage`） | 着色器多混合模式（Alpha / Additive / Multiply / Shadow） | **5 种模式全就位**：`BlendMode`（`OPAQUE`、`SHADOW`、`ADDITIVE`、`ALPHA`、`ALPHA_IMAGE`），非不透明模式禁用深度写入、支持 Vulkan 与软件像素级等价 | M13–M16 直接用于激光/光棱/磁暴/超时空与光照贴图特效 |
| **视口裁剪与大场面吞吐** | 仅遍历视口矩形覆盖的等距单元格 | 按视口 `CellRegion` 裁剪并收集 `IRenderable` | **已就位**：`VisibleCellRange` + `IsoViewportCuller` + `WorldViewIsoScene.fromVisible`（次线性大地图地形遍历）+ `IsoSceneBuilder` 精确 AABB 裁剪 | 配合 M15 空间哈希实现万级实体的视口零线性扫描查询 |
| **渲染插值与高刷** | 锁死游戏逻辑帧率（15–60 FPS 耦合） | 逻辑与渲染解耦，支持高刷与平滑插值 | **已就位**：`WorldViewInterpolator` + `WorldViewIsoScene.fromInterpolated`/`fromVisibleInterpolated` 支持位置、65536 最短弧朝向、弹道与瞬移保护平滑插值 | M13 结合 30Hz 模拟与 60/144Hz 渲染主循环实机跑通 |

---

## 5. 核心结论

1. **M12（M12-1 至 M12-4）渲染基建全面收官并完成 macOS 真机 Vulkan 验证**：随着核心渲染迁回、多页 `R8G8_UINT` 持久化图集、双帧并行零回读 Vulkan 呈现、等距视口精确裁剪、脚点 `sortY` + 像素级 `TMP.zData` 深度缓冲、32/64 朝向体素缓存、5 种 `BlendMode` 管线与 `WorldViewInterpolator` 全部落地，并于 `2026-12-06` 接入 macOS `lwjgl-vulkan`（MoltenVK 1.4.2 / LWJGL 3.4.1）与便携性扩展、修复 `VulkanRenderBackend.createRenderPass()` 遗漏 `colorAttachmentCount` 缺陷后，已在 Apple M1（macOS 26.5）真机跑通 `VulkanOffscreenRendererTest`、`VulkanDepthBlendParityTest`（硬件深度与 5 种混合模式全像素对齐）及 `scene-png --backend vulkan/software` 等价校验（`checksum=6cd2bc73f00bbb28`）。
2. **下一步进入 M13 实时可玩垂直切片**：在 M13 中将现有渲染管线接入 `openra2-client` 的 GLFW + Vulkan + OpenAL 主循环，并补全 **R-08** 剩余的动画时序推进、逐格 `[Lighting]`/`LightPost` 染色与战争迷雾（Shroud/Fog）边缘遮罩，同步在已就绪的 macOS Apple M1 真机环境及 Linux/Windows 环境下实测 128×128+ 官方地图的实时帧率。
