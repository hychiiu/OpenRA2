# Shaders

本目录存放 OpenRA2 自行编写的 GLSL 着色器，由 `org.openra2.renderer.vulkan.GlslShaderCompiler` 在运行时通过 shaderc 编译为 SPIR-V。不要引入或转译其他项目的 WGSL 或着色器源。

| 文件 | 阶段 | 用途 |
|------|------|------|
| `palette_sprite.vert` | 顶点 | 读取 72 字节实例布局（目标矩形、图集 UV、深度与透明度参数、调色盘行、混合模式、逐实例 RGB 染色），变换至 Vulkan NDC |
| `palette_sprite.frag` | 片段 | 近邻采样 `R8G8_UINT` 索引+深度偏移图集，计算 `gl_FragDepth`，并按 `BlendMode` 与 RGB 染色倍率输出不透明、阴影半暗、加法、Alpha 与 `AlphaImage` 调制颜色 |

构建可复现性由仓库中的 GLSL 源和锁定的 LWJGL/shaderc 版本保证，不提交预编译的 SPIR-V。
