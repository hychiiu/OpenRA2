# OpenRA2 渲染管线全面审计报告（vs OpenRA & 原版 gamemd.exe）

> 审计基准提交：`5a34697`（并在 **M11** 中修复了其中 2 项明确缺陷）
> 维护规则：每当 M12/M13 完成渲染架构改造或发现新渲染差异时，必须同步更新本文档并在 [ROADMAP.md](ROADMAP.md) 的「里程碑调整与偏差记录」中标注。

---

## 1. 当前渲染管线总览

OpenRA2 目前采用「**场景装配 → 投影排序 → 单图集批打包 → 软件 / Vulkan 双后端**」的四段式管线：

```text
WorldView / 零售地图
   ↓ WorldViewIsoScene / RetailMapLoader（渲染核心已在 M12-1 迁至 openra2-assets、openra2-renderer 与 mods/yr）
IsoScene (CellPlacement + SpritePlacement)
   ↓ IsoSceneBuilder.buildCentered / buildLookingAt
DrawPlan (TerrainDraw + SpriteDraw，按 z 与 sortY 画家算法排序)
   ↓ SpriteBatch.pack
SpriteBatch (单张 R8_UINT IndexAtlas + 单张 RGBA8 PaletteTable + 40B SpriteInstance[])
   ↓
SoftwareIsoSceneRenderer (CPU 最近邻栅格化)  |  VulkanIsoSceneRenderer (LWJGL Vulkan 实例化四边形)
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
| **R-03** | 🔴 极高 | `VulkanIsoSceneRenderer.java:89-143`<br>`VulkanRenderBackend.java:396-437, 684-706, 725-769` | **每帧全量重建 GPU 资源并强制 CPU 回读阻塞**：每次 `render()` 都重新运行 `SpriteBatch.pack()`，创建新的 `atlasImage` / `paletteImage` / `instanceBuffer`，同步创建 staging buffer 上传，渲染结束后立即销毁；`endFrame()` 无论是否处于窗口模式都无条件执行 `copyColorToReadback()` 与 `device.waitFence(frameFence)`，且 `bindSampledImages()` 每次分配描述符集，无法支撑实时 60/144 FPS 窗口运行。 | **M12** |
| **R-04** | 🔴 高 | `IsoSceneBuilder.java:130-222`<br>`WorldViewIsoScene.java:97-129` | **零视口裁剪（Frustum Culling）**：无论窗口多小，每帧都会遍历并提交整张地图的所有单元格和所有实体精灵到 `DrawPlan` 与 `SpriteBatch`，大地图（如 256×256 以上）CPU 构批耗时随地图总面积线性爆炸。 | **M12** |
| **R-05** | 🔴 高 | `AtlasPacker.java:22, 68-71` | **单图集 4096×4096 硬上限**：`SpriteBatch` 强制把全场景打包进单张纹理。真实 YR 对局包含大量地形、建筑多帧动画、步兵/载具 32 朝向、炮塔、VXL 光栅图与特效，单张 4096 纹理很快溢出报错，必须升级为多页持久化纹理图集（Paged Atlas / Texture Array）+ 按需驻留/LRU 淘汰。 | **M12** |
| **R-06** | 🟠 中高 | `IsoSceneBuilder.java:203-205` | **精灵深度排序锚点语义偏差且缺少像素级深度缓冲**：`collectSprites()` 使用画布顶边 `anchorY = top.y - height/2` 计算 `sortY = anchorY + elevationOffset`，而不是使用单元格落脚点（footpoint `top.y`）。这导致同一格或相邻格中**更高的精灵反而算出更小的 `sortY` 而被画到矮精灵后面**，迫使上层（如 `MapLayerDepths`）硬编码大量 `z` 阶梯（`DAMAGE_FIRE_Z`、`STRUCTURE_ANIM_Z` 等）来手工补救；此外尚未解析/消费 `TMP` 图块的 `zData`/`extraZData`，无法实现原版悬崖/桥梁/高大建筑的像素级遮挡。 | **M12** |
| **R-07** | 🟠 中高 | `openra2-assets` (`vxl.VplFile`)<br>`openra2-renderer` (`voxel.*`, `palette.*`, `terrain.*`, `TacticalOffsetProjection`)<br>`mods/yr` (`ini.*`, `map.*`)<br>`openra2-tools` (`RetailMapLoader`, `RetailTerrainAssembler`, `RetailMapObjectAssembler`) | **核心渲染代码自 `openra2-tools` 回迁与模块职责解耦**：已将 `VplFile` 迁至 `openra2-assets`，将 `VoxelRasterizer`/`VoxelLighting`/`VoxelNormals`/`VoxelRaster`、`ShadowPalette`/`HouseColorHsv`/`HouseColorPaletteRemapper`/`AmbientPaletteLighting`、`TacticalOffsetProjection` 及 `IsoGridBounds`/`IsoMapTerrainAppearance`/`TerrainCliffFaceBuilder`/`TerrainUnderlayBuilder` 迁至 `openra2-renderer`，将纯 INI/地图规则（`HouseColorRules`、`DamageFireRules`、`OverlayVisualRules`、`StructureVisualRules`、`UnitVisualRules`、`MapLightingSpec`、`TerrainLatResolver` 等）迁入 `mods/yr`，并将原上帝类拆分为 `RetailMapLoader`/`RetailTerrainAssembler`/`RetailMapObjectAssembler`/`ScenarioPadSelector`/`RetailMapSession`/`MapLayerDepths`，同步完成仓库级领域命名规范化（消除 `Official*` 与冗余 `Yr*` 前缀）。 | ✅ **M12-1 已完成（2026-12-05）** |
| **R-08** | 🟡 中 | `WorldViewIsoScene.java`<br>`SpriteBatch.java`<br>`palette_sprite.frag` | **实时游戏视觉要素缺失**：尚未接入 `(prevWorldView, currWorldView, alpha)` 渲染插值、动画帧随时间推进、建筑/地图逐格 `[Lighting]` 与 `LightPost` 染色、战争迷雾/黑幕（Shroud/Fog）边缘遮罩，以及半透明/加法混合管线（激光、光棱、磁暴、超时空、`AlphaImage` 聚光灯等）。 | **M12–M13** |

---

## 4. OpenRA2 vs OpenRA vs 原版 `gamemd.exe` 渲染对比

| 维度 | 原版 `gamemd.exe` (DirectDraw) | OpenRA (OpenGL 3 / ANGLE) | OpenRA2 当前状态 (M12-1) | OpenRA2 目标演进 (M12+) |
|------|-------------------------------|---------------------------|--------------------------|-------------------------|
| **底层图形 API** | DirectDraw 7 CPU 软件合成 + 16位色表面 | OpenGL 3 / ANGLE（跨平台但受旧 GL 状态机与驱动开销约束） | LWJGL Vulkan + 软件双后端（后端能力领先，尚未持久化） | **持久化 Vulkan 主渲染**（多帧并行飞行、零回读呈现）+ 软件离屏黄金帧回归验证 |
| **图集与纹理管理** | 运行时内存表面逐个 Blit | 持久化多页 `SheetBuilder`（通常 2048×2048 多页常驻 GPU） | 每帧从零打包单张 ≤4096 `IndexAtlas`，帧末销毁 | 多页持久化 `R8_UINT` 索引图集 + `Texture2DArray` / 多页批提交 + 持久化调色盘表 |
| **调色盘与阵营色** | 8位索引表面 + 预生成多套 16位色查找表（含亮度级与阵营 Remap） | GPU 着色器调色盘查找（`PaletteTexture` + `Remap`） | 与 OpenRA 路线一致：GPU `R8_UINT` + `RGBA8` 调色盘表，`HouseColorPaletteRemapper` / `AmbientPaletteLighting` 已归位 `openra2-renderer` | 保持 GPU 调色盘查表，增加逐实例/逐格 `Lighting` 染色系数与多色阶雾效 |
| **VXL 体素渲染** | 软件体素光栅化 + `voxels.vpl` 查表 + 预缓存方向帧 | 实时 3D VXL Mesh/Shader 渲染（现代光照，但观感略偏离原版像素风） | `VoxelRasterizer`（`openra2-renderer`）按 `VplFile`（`openra2-assets`）+ 8.8 定点步进精确还原原版像素观感 | **保留原版 `voxels.vpl` 精确像素还原优势**，在 `openra2-renderer` 中实现**按需 32/64 朝向图集缓存**（运行时零逐帧软件光栅化） |
| **深度与遮挡** | 像素级 Z-Buffer（`TMP.zData` / `extraZData` + `ZAdjust`） | GPU Depth Buffer + `DepthSprite` 深度偏移 | 纯 2D 画家算法（`DrawPlan` 排序），且精灵 `sortY` 误用画布顶边 | 修正精灵脚点 `sortY` + 启用 Vulkan Depth Buffer 与 `TMP.zData` / `ZAdjust` 像素级深度写入 |
| **阴影与半透明特效** | 专有 50% 暗化表（阴影）+ 半透明/加法表（激光/光棱/`AlphaImage`） | 着色器多混合模式（Alpha / Additive / Multiply / Shadow） | M11 已修复阴影 50% 暗化（软件与 Vulkan 一致）；尚缺加法/半透明/光照贴图管线 | 在 Vulkan 后端提供标准多管线变体（不透明/阴影、加法光效、Alpha 混合、`AlphaImage` 调制） |
| **视口裁剪与大场面吞吐** | 仅遍历视口矩形覆盖的等距单元格 | 按视口 `CellRegion` 裁剪并收集 `IRenderable` | 无裁剪，全图提交 | 等距视口边界精确反算单元格范围 + 空间索引实体裁剪 + 双缓冲动态实例缓冲 |
| **渲染插值与高刷** | 锁死游戏逻辑帧率（15–60 FPS 耦合） | 逻辑与渲染解耦，支持高刷与平滑插值 | 架构已支持三缓冲只读快照，但 `WorldViewIsoScene` 尚未消费前后两帧做插值 | `WorldViewInterpolator(prev, curr, alpha)` 在渲染层平滑插值实体、炮塔与弹道，支持 144Hz+ 无锯齿移动 |

---

## 5. 核心结论

1. **OpenRA2 在渲染底层选型上具备后发优势**：LWJGL Vulkan + 调色盘查表着色器 + `VoxelRasterizer`（`voxels.vpl` 原版级像素还原）的组合，在 M12-1 已正式归位 `openra2-renderer`；一旦补齐持久化 GPU 资源与视口裁剪，将在**原版画面还原度**与**现代显卡高帧率吞吐**两方面同时优于 OpenRA。
2. **当前最大短板不在画质算法，而在实时架构**：静态离线渲染效果已经非常扎实（6 大剧场地图均已通过黄金预览），R-07 也已在 M12-1 解决；在进入实时可游玩客户端（M13）之前，必须在 **M12 后续子阶段**集中解决 **R-03（每帧重建+强制回读）、R-04（视口裁剪）、R-05（多页图集）与 R-06（深度排序/Z-Buffer）**。
