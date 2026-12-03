plugins {
    id("openra2.java-conventions")
}

description = "OpenRA2 渲染：绘制计划与 RenderBackend 契约；Vulkan/LWJGL 实现仅允许出现在 vulkan 包。"

dependencies {
    api(project(":openra2-core"))
    api(project(":openra2-assets"))
}

// LWJGL 3 版本已锁定在 gradle/libs.versions.toml（lwjgl、glfw、vulkan、vma、shaderc、openal、stb）。
// 本骨架不引入 implementation 依赖，以免在尚无 vulkan 实现时拉取各平台 natives、拖慢 check。
// 实现 vulkan 包时再按需要改为 implementation，并附加对应平台的 natives。
