# OpenRA2 渲染管线全面审计报告（vs OpenRA & 原版 gamemd.exe）

> 审计基准提交：`5a34697`（并在 **M11** 中修复了其中 2 项明确缺陷）
> 维护规则：每当 M12/M13 完成渲染架构改造或发现新渲染差异时，必须同步更新本文档并在 [ROADMAP.md](ROADMAP.md) 的「里程碑调整与偏差记录」中标注。

---

## 1. 当前渲染管线总览

OpenRA2 目前采用「**视口裁剪装配 → 精确 AABB 剔除与排序 → 增量多页合批 → 持久化 GPU / 软件双后端**」的四段式管线：

```text
WorldView / 零售地图
   ↓ WorldViewIsoScene.fromVisible / RetailMapLoader（按 VisibleCellRange + IsoViewportCuller 反算可见格与实体）
IsoScene (CellPlacement + SpritePlacement)
   ↓ IsoSceneBuilder.build / buildCentered / buildLookingAt（视口 AABB 精确剔除）
DrawPlan (TerrainDraw + SpriteDraw，按 z 与 sortY 画家算法排序)
   ↓ PagedSpriteBatch.pack（缓存优先命中 PagedIndexAtlas 与 ResidentPaletteTable）
PagedSpriteBatch (多页 R8_UINT PagedIndexAtlas + 常驻 RGBA8 ResidentPaletteTable + 同页 DrawRun[] + 40B SpriteInstance[])
   ↓
SoftwareIsoSceneRenderer (CPU 最近邻多页栅格化)  |  GpuSceneRenderer → VulkanRenderBackend (双帧并行 / 缓存描述符 / 增量区域上传 / 离屏回读或零回读窗口呈现)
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
| **R-06** | 🟠 中高 | `IsoSceneBuilder.java:203-205` | **精灵深度排序锚点语义偏差且缺少像素级深度缓冲**：`collectSprites()` 使用画布顶边 `anchorY = top.y - height/2` 计算 `sortY = anchorY + elevationOffset`，而不是使用单元格落脚点（footpoint `top.y`）。这导致同一格或相邻格中**更高的精灵反而算出更小的 `sortY` 而被画到矮精灵后面**，迫使上层（如 `MapLayerDepths`）硬编码大量 `z` 阶梯（`DAMAGE_FIRE_Z`、`STRUCTURE_ANIM_Z` 等）来手工补救；此外尚未解析/消费 `TMP` 图块的 `zData`/`extraZData`，无法实现原版悬崖/桥梁/高大建筑的像素级遮挡。 | **M12-4** |
| **R-07** | 🟠 中高 | `openra2-assets` (`vxl.VplFile`)<br>`openra2-renderer` (`voxel.*`, `palette.*`, `terrain.*`, `TacticalOffsetProjection`)<br>`mods/yr` (`ini.*`, `map.*`)<br>`openra2-tools` (`RetailMapLoader`, `RetailTerrainAssembler`, `RetailMapObjectAssembler`) | **核心渲染代码自 `openra2-tools` 回迁与模块职责解耦**：已将 `VplFile` 迁至 `openra2-assets`，将 `VoxelRasterizer`/`VoxelLighting`/`VoxelNormals`/`VoxelRaster`、`ShadowPalette`/`HouseColorHsv`/`HouseColorPaletteRemapper`/`AmbientPaletteLighting`、`TacticalOffsetProjection` 及 `IsoGridBounds`/`IsoMapTerrainAppearance`/`TerrainCliffFaceBuilder`/`TerrainUnderlayBuilder` 迁至 `openra2-renderer`，将纯 INI/地图规则（`HouseColorRules`、`DamageFireRules`、`OverlayVisualRules`、`StructureVisualRules`、`UnitVisualRules`、`MapLightingSpec`、`TerrainLatResolver` 等）迁入 `mods/yr`，并将原上帝类拆分为 `RetailMapLoader`/`RetailTerrainAssembler`/`RetailMapObjectAssembler`/`ScenarioPadSelector`/`RetailMapSession`/`MapLayerDepths`，同步完成仓库级领域命名规范化（消除 `Official*` 与冗余 `Yr*` 前缀）。 | ✅ **M12-1 已完成（2026-12-05）** |
| **R-08** | 🟡 中 | `WorldViewIsoScene.java`<br>`PagedSpriteBatch.java`<br>`palette_sprite.frag` | **实时游戏视觉要素缺失**：尚未接入 `(prevWorldView, currWorldView, alpha)` 渲染插值、动画帧随时间推进、建筑/地图逐格 `[Lighting]` 与 `LightPost` 染色、战争迷雾/黑幕（Shroud/Fog）边缘遮罩，以及半透明/加法混合管线（激光、光棱、磁暴、超时空、`AlphaImage` 聚光灯等）。 | **M12-4 / M13** |

---

## 4. OpenRA2 vs OpenRA vs 原版 `gamemd.exe` 渲染对比

| 维度 | 原版 `gamemd.exe` (DirectDraw) | OpenRA (OpenGL 3 / ANGLE) | OpenRA2 当前状态 (M12-3) | OpenRA2 目标演进 (M12-4+) |
|------|-------------------------------|---------------------------|--------------------------|---------------------------|
| **底层图形 API** | DirectDraw 7 CPU 软件合成 + 16位色表面 | OpenGL 3 / ANGLE（跨平台但受旧 GL 状态机与驱动开销约束） | **持久化 Vulkan 主渲染**：双帧并行飞行窗口呈现（零回读、缓存描述符、可复用暂存区）+ 离屏回读校验 + 软件双后端 | M12-4 补齐深度附件与多混合管线变体 |
| **图集与纹理管理** | 运行时内存表面逐个 Blit | 持久化多页 `SheetBuilder`（通常 2048×2048 多页常驻 GPU） | **已对等并超越**：`PagedIndexAtlas`（默认 2048×2048 多页货架 + `DirtyRowRange` 局部上传）+ `ResidentPaletteTable`（只增不减常驻表）+ `DrawRun` 按页归并提交 | M12-4 增加体素 32/64 朝向图集缓存（与多页图集无缝衔接） |
| **调色盘与阵营色** | 8位索引表面 + 预生成多套 16位色查找表（含亮度级与阵营 Remap） | GPU 着色器调色盘查找（`PaletteTexture` + `Remap`） | 与 OpenRA 路线一致：GPU `R8_UINT` + 常驻 `RGBA8` 调色盘表，`HouseColorPaletteRemapper` / `AmbientPaletteLighting` 已归位 `openra2-renderer` | 保持 GPU 调色盘查表，增加逐实例/逐格 `Lighting` 染色系数与多色阶雾效 |
| **VXL 体素渲染** | 软件体素光栅化 + `voxels.vpl` 查表 + 预缓存方向帧 | 实时 3D VXL Mesh/Shader 渲染（现代光照，但观感略偏离原版像素风） | `VoxelRasterizer`（`openra2-renderer`）按 `VplFile`（`openra2-assets`）+ 8.8 定点步进精确还原原版像素观感 | **保留原版 `voxels.vpl` 精确像素还原优势**，在 M12-4 实现**按需 32/64 朝向图集缓存**（运行时零逐帧软件光栅化） |
| **深度与遮挡** | 像素级 Z-Buffer（`TMP.zData` / `extraZData` + `ZAdjust`） | GPU Depth Buffer + `DepthSprite` 深度偏移 | 纯 2D 画家算法（`DrawPlan` 排序），且精灵 `sortY` 误用画布顶边 | M12-4 修正精灵脚点 `sortY` + 启用 Vulkan Depth Buffer 与 `TMP.zData` / `ZAdjust` 像素级深度写入 |
| **阴影与半透明特效** | 专有 50% 暗化表（阴影）+ 半透明/加法表（激光/光棱/`AlphaImage`） | 着色器多混合模式（Alpha / Additive / Multiply / Shadow） | M11 已修复阴影 50% 暗化（软件与 Vulkan 一致）；尚缺加法/半透明/光照贴图管线 | M12-4 在 Vulkan 后端提供标准多管线变体（不透明/阴影、加法光效、Alpha 混合、`AlphaImage` 调制） |
| **视口裁剪与大场面吞吐** | 仅遍历视口矩形覆盖的等距单元格 | 按视口 `CellRegion` 裁剪并收集 `IRenderable` | **已就位**：`VisibleCellRange` + `IsoViewportCuller` + `WorldViewIsoScene.fromVisible`（次线性大地图地形遍历）+ `IsoSceneBuilder` 精确 AABB 裁剪 | 配合 M15 空间哈希实现万级实体的视口零线性扫描查询 |
| **渲染插值与高刷** | 锁死游戏逻辑帧率（15–60 FPS 耦合） | 逻辑与渲染解耦，支持高刷与平滑插值 | GPU 呈现已解除回读阻塞；`WorldViewIsoScene` 尚未消费前后两帧做插值 | M12-4 实现 `WorldViewInterpolator(prev, curr, alpha)` 在渲染层平滑插值实体、炮塔与弹道，支持 144Hz+ 无锯齿移动 |

---

## 5. 核心结论

1. **OpenRA2 在渲染底层选型、图集管理与视口裁剪上已全面具备高帧率大地图运行条件**：随着 M12-1 完成核心归位、M12-2 完成多页增量图集 + 双帧并行 Vulkan 后端、M12-3 完成等距视口精确裁剪（R-04 关闭），实时渲染热路径已消除全图遍历、每帧图集重建、描述符分配与像素回读阻塞。
2. **M12 最后一段收敛焦点已锁定在 M12-4**：完成精灵脚点深度排序与 Vulkan 像素级 Z-Buffer（R-06）、体素 32/64 朝向图集缓存、多混合模式管线与 `(prevWorldView, currWorldView, alpha)` 渲染插值（R-08）后，即可收官 M12 并进入 M13 实时可玩客户端。
