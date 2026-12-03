# Shaders

本目录存放 OpenRA2 自行编写的 GLSL 着色器，由 `org.openra2.renderer.vulkan.GlslShaderCompiler` 在运行时通过 shaderc 编译为 SPIR-V。不要引入或转译其他项目的 WGSL 或着色器源。

| 文件 | 阶段 | 用途 |
|------|------|------|
| `palette_sprite.vert` | 顶点 | 把实例矩形从屏幕像素变换到 Vulkan NDC，并输出图集 UV 与调色盘行 |
| `palette_sprite.frag` | 片段 | 近邻采样索引图集，索引 0 丢弃，其余在调色盘表中查找 RGBA |

构建可复现性由仓库中的 GLSL 源和锁定的 LWJGL/shaderc 版本保证，不提交预编译的 SPIR-V。
